package ethiowork.workmanagementservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import ethiowork.workmanagementservice.health.RevocationSyncHealthIndicator;
import ethiowork.workmanagementservice.security.TokenVersionCache;
import ethiowork.workmanagementservice.security.TokenVersionEntry;
import ethiowork.workmanagementservice.security.TokenVersionSnapshotResponse;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WorkManagementSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenVersionCache tokenVersionCache;

    @Autowired
    private RevocationSyncHealthIndicator healthIndicator;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.issuer}")
    private String jwtIssuer;

    private String mintToken(UUID userId, String role, long tokenVersion, String issuer, Instant expiresAt) {
        SecretKeySpec key = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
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
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)
        ).getTokenValue();
    }

    @Test
    void enforcesInitialSyncFailClosedLivenessAndRevocationChecks() throws Exception {
        UUID userId = UUID.randomUUID();
        String validToken = mintToken(userId, "MANAGER", 1L, jwtIssuer, Instant.now().plusSeconds(1800));

        // Reset cache to uninitialized state
        ((java.util.concurrent.atomic.AtomicReference<?>) ReflectionTestUtils.getField(tokenVersionCache, "currentSnapshot")).set(null);

        assertThat(healthIndicator.health().getStatus()).isEqualTo(Status.DOWN);
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/api/work-management/me")
                        .header("Authorization", "Bearer " + validToken))
                .andExpect(status().isServiceUnavailable());

        // Publish valid snapshot
        tokenVersionCache.publishSnapshot(new TokenVersionSnapshotResponse(
                Instant.now(),
                1,
                List.of(new TokenVersionEntry(userId, true, "MANAGER", 1L))
        ), System.nanoTime());

        assertThat(healthIndicator.health().getStatus()).isEqualTo(Status.UP);

        // Missing token -> 401
        mockMvc.perform(get("/api/work-management/me"))
                .andExpect(status().isUnauthorized());

        // Valid token -> 200
        mockMvc.perform(get("/api/work-management/me")
                        .header("Authorization", "Bearer " + validToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.role").value("MANAGER"));

        // Wrong issuer -> 401
        String wrongIssuerToken = mintToken(userId, "MANAGER", 1L, "wrong-issuer", Instant.now().plusSeconds(1800));
        mockMvc.perform(get("/api/work-management/me")
                        .header("Authorization", "Bearer " + wrongIssuerToken))
                .andExpect(status().isUnauthorized());

        // Expired token -> 401
        String expiredToken = mintToken(userId, "MANAGER", 1L, jwtIssuer, Instant.now().minusSeconds(60));
        mockMvc.perform(get("/api/work-management/me")
                        .header("Authorization", "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized());

        // Revoked token version -> 401
        tokenVersionCache.publishSnapshot(new TokenVersionSnapshotResponse(
                Instant.now(),
                1,
                List.of(new TokenVersionEntry(userId, true, "MANAGER", 2L))
        ), System.nanoTime());

        mockMvc.perform(get("/api/work-management/me")
                        .header("Authorization", "Bearer " + validToken))
                .andExpect(status().isUnauthorized());
    }
}
