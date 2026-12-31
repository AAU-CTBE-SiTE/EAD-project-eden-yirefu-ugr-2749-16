package ethiowork.workmanagementservice.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.internal")
public record InternalManagerProperties(
        @NotBlank(message = "IDENTITY_INTERNAL_SERVICE_KEY must not be empty")
        String identityServiceKey
) {
    public static final String IDENTITY_SERVICE_ID = "identity-service";
    private static final int MIN_KEY_BYTES = 32;

    public void validateAgainst(JwtProperties jwtProperties, RevocationSyncProperties revocationProperties) {
        if (identityServiceKey == null || identityServiceKey.isBlank()
                || identityServiceKey.getBytes(StandardCharsets.UTF_8).length < MIN_KEY_BYTES) {
            throw new IllegalStateException(
                    "IDENTITY_INTERNAL_SERVICE_KEY must contain at least " + MIN_KEY_BYTES + " UTF-8 bytes."
            );
        }
        byte[] keyBytes = identityServiceKey.getBytes(StandardCharsets.UTF_8);
        if (MessageDigest.isEqual(keyBytes, jwtProperties.secret().getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalStateException("IDENTITY_INTERNAL_SERVICE_KEY must not reuse JWT_SECRET.");
        }
        if (MessageDigest.isEqual(keyBytes, revocationProperties.serviceKey().getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalStateException(
                    "IDENTITY_INTERNAL_SERVICE_KEY must be distinct from WORK_MANAGEMENT_INTERNAL_SERVICE_KEY."
            );
        }
    }
}
