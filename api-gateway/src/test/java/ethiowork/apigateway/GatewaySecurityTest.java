
package ethiowork.apigateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import com.sun.net.httpserver.HttpServer;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import ethiowork.apigateway.health.RevocationSyncHealthIndicator;
import ethiowork.apigateway.security.TokenVersionCache;
import ethiowork.apigateway.security.TokenVersionEntry;
import ethiowork.apigateway.security.TokenVersionSnapshotResponse;

@SpringBootTest(
        properties = {
                "spring.cloud.config.enabled=false",
                "eureka.client.enabled=false",
                "app.jwt.secret=test-only-signing-key-not-used-in-production-32bytes",
                "app.jwt.issuer=ethiowork-identity-service-test",
                "app.security.revocation.enabled=false",
                "app.security.revocation.identity-base-url=http://127.0.0.1:8081",
                "app.security.revocation.service-id=api-gateway",
                "app.security.revocation.service-key=test-only-gateway-internal-service-key-32bytes-min",
                "app.cors.allowed-origins=http://localhost:5173"
        }
)
@AutoConfigureMockMvc
class GatewaySecurityTest {

    private static final String TEST_SECRET =
            "test-only-signing-key-not-used-in-production-32bytes";

    private static final String TEST_ISSUER =
            "ethiowork-identity-service-test";

    private static final HttpServer IDENTITY_SERVER = startIdentityServer();

    private static HttpServer startIdentityServer() {
        try {
            HttpServer server = HttpServer.create(
                    new InetSocketAddress("127.0.0.1", 0),
                    0
            );

            server.createContext("/", exchange -> {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
            });

            server.start();
            return server;
        } catch (IOException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    @DynamicPropertySource
    static void registerIdentityService(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.cloud.discovery.client.simple.instances.identity-service[0].uri",
                () -> "http://127.0.0.1:" + IDENTITY_SERVER.getAddress().getPort()
        );
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenVersionCache tokenVersionCache;

    @Autowired
    private RevocationSyncHealthIndicator healthIndicator;

    private String mintToken(
            UUID userId,
            String role,
            long tokenVersion,
            String issuer,
            Instant expiresAt
    ) {
        SecretKeySpec key = new SecretKeySpec(
                TEST_SECRET.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );

        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        Instant now = expiresAt.minusSeconds(1800);

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .issuedAt(now)
                .expiresAt(expiresAt)
                .subject(userId.toString())
                .claim("email", "user@ethiowork.test")
                .claim("role", role)
                .claim("tokenVersion", tokenVersion)
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).build(),
                        claims
                )
        ).getTokenValue();
    }

    @Test
    void blocksInternalEndpointsAndFailsClosedWhenCacheIsUninitialized()
            throws Exception {

        ((java.util.concurrent.atomic.AtomicReference<?>)
                ReflectionTestUtils.getField(
                        tokenVersionCache,
                        "currentSnapshot"
                )).set(null);

        assertThat(healthIndicator.health().getStatus())
                .isEqualTo(Status.DOWN);

        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/internal/security/token-versions"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/config-health"))
                .andExpect(status().isUnauthorized());

        UUID userId = UUID.randomUUID();

        String validToken = mintToken(
                userId,
                "EMPLOYEE",
                0L,
                TEST_ISSUER,
                Instant.now().plusSeconds(1800)
        );

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + validToken))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void enforcesJwtIssuerRevocationAndCorsRules() throws Exception {

        UUID userId = UUID.randomUUID();

        tokenVersionCache.publishSnapshot(
                new TokenVersionSnapshotResponse(
                        Instant.now(),
                        1,
                        List.of(
                                new TokenVersionEntry(
                                        userId,
                                        true,
                                        "ADMIN",
                                        2L
                                )
                        )
                ),
                System.nanoTime()
        );

        assertThat(healthIndicator.health().getStatus())
                .isEqualTo(Status.UP);

        mockMvc.perform(get("/api/accounts"))
                .andExpect(status().isUnauthorized());

        String wrongIssuer = mintToken(
                userId,
                "ADMIN",
                2L,
                "bad-issuer",
                Instant.now().plusSeconds(1800)
        );

        mockMvc.perform(get("/api/accounts")
                        .header("Authorization", "Bearer " + wrongIssuer))
                .andExpect(status().isUnauthorized());

        String revoked = mintToken(
                userId,
                "ADMIN",
                1L,
                TEST_ISSUER,
                Instant.now().plusSeconds(1800)
        );

        mockMvc.perform(get("/api/accounts")
                        .header("Authorization", "Bearer " + revoked))
                .andExpect(status().isUnauthorized());

        String wrongRole = mintToken(
                userId,
                "MANAGER",
                2L,
                TEST_ISSUER,
                Instant.now().plusSeconds(1800)
        );

        mockMvc.perform(get("/api/accounts")
                        .header("Authorization", "Bearer " + wrongRole))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string(
                        "Access-Control-Allow-Origin",
                        "http://localhost:5173"
                ));

        mockMvc.perform(options("/api/auth/login")
                        .header("Origin", "https://untrusted.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());

        var loginResponse = mockMvc.perform(
                        post("/api/auth/login")
                                .contentType("application/json")
                                .content(
                                        "{\"email\":\"a@b.com\",\"password\":\"pass\"}"
                                )
                )
                .andReturn()
                .getResponse();

        assertThat(loginResponse.getStatus()).isEqualTo(404);

        assertThat(loginResponse.getContentAsString())
                .doesNotContain(
                        "Authentication state is temporarily unavailable."
                );
    }
}
