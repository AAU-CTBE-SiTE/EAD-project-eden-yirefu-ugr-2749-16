package ethiowork.identityservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import ethiowork.identityservice.config.JwtProperties;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.security.JwtService;

class JwtServiceTest {

    private static final String VALID_SECRET =
            "unit-test-secret-key-with-at-least-32-bytes!";
    private static final String OTHER_SECRET =
            "different-secret-key-with-at-least-32-bytes!";

    private JwtService createJwtService(String secret, String issuer, long expirationSeconds) {
        SecretKeySpec key = new SecretKeySpec(
                secret.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );

        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(issuer));

        return new JwtService(
                encoder,
                decoder,
                new JwtProperties(secret, issuer, expirationSeconds)
        );
    }

    private UserAccount sampleUser() {
        UserAccount user = new UserAccount(
                "Meron Alemu",
                "meron@ethiowork.test",
                "hash",
                Role.ADMIN,
                true
        );

        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());

        return user;
    }

    @Test
    void generatesAndValidatesTokenClaims() {
        JwtService jwtService = createJwtService(VALID_SECRET, "ethiowork-test", 1800);
        UserAccount user = sampleUser();

        JwtService.IssuedToken issued = jwtService.generateToken(user);
        Jwt decoded = jwtService.parseAndValidate(issued.tokenValue());

        assertThat(decoded.getSubject()).isEqualTo(user.getId().toString());
        assertThat(decoded.getClaimAsString("email"))
                .isEqualTo("meron@ethiowork.test");
        assertThat(decoded.getClaimAsString("role")).isEqualTo("ADMIN");
        assertThat(((Number) decoded.getClaim("tokenVersion")).longValue()).isZero();
        assertThat(decoded.getExpiresAt()).isAfter(decoded.getIssuedAt());
    }

    @Test
    void generatesTokenWithUpdatedTokenVersion() {
        JwtService jwtService = createJwtService(VALID_SECRET, "ethiowork-test", 1800);
        UserAccount user = sampleUser();

        user.incrementTokenVersion();

        JwtService.IssuedToken issued = jwtService.generateToken(user);
        Jwt decoded = jwtService.parseAndValidate(issued.tokenValue());

        assertThat(((Number) decoded.getClaim("tokenVersion")).longValue()).isEqualTo(1L);
    }

    @Test
    void rejectsTokenSignedWithDifferentSecret() {
        JwtService issuer = createJwtService(VALID_SECRET, "ethiowork-test", 1800);
        JwtService verifier = createJwtService(OTHER_SECRET, "ethiowork-test", 1800);

        String token = issuer.generateToken(sampleUser()).tokenValue();

        assertThatThrownBy(() -> verifier.parseAndValidate(token))
                .isInstanceOf(Exception.class);
    }

    @Test
    void rejectsTokenWithUnexpectedIssuer() {
        JwtService issuer = createJwtService(VALID_SECRET, "other-issuer", 1800);
        JwtService verifier = createJwtService(VALID_SECRET, "ethiowork-test", 1800);

        String token = issuer.generateToken(sampleUser()).tokenValue();

        assertThatThrownBy(() -> verifier.parseAndValidate(token))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void rejectsExpiredToken() {
        SecretKeySpec key = new SecretKeySpec(
                VALID_SECRET.getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );

        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("ethiowork-test"));

        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("ethiowork-test")
                .issuedAt(now.minusSeconds(300))
                .expiresAt(now.minusSeconds(120))
                .subject(UUID.randomUUID().toString())
                .build();

        String expiredToken = encoder.encode(
                JwtEncoderParameters.from(
                        JwsHeader.with(MacAlgorithm.HS256).build(),
                        claims
                )
        ).getTokenValue();

        JwtService jwtService = new JwtService(
                encoder,
                decoder,
                new JwtProperties(VALID_SECRET, "ethiowork-test", 1800)
        );

        assertThatThrownBy(() -> jwtService.parseAndValidate(expiredToken))
                .isInstanceOf(JwtValidationException.class);
    }
}
