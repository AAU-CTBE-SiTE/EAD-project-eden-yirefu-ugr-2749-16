package ethiowork.workmanagementservice.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.security.revocation")
public record RevocationSyncProperties(
        boolean enabled,

        @NotBlank(message = "IDENTITY_INTERNAL_URL must not be empty")
        String identityBaseUrl,

        @NotBlank(message = "Service ID must not be empty")
        String serviceId,

        @NotBlank(message = "WORK_MANAGEMENT_INTERNAL_SERVICE_KEY must not be empty")
        String serviceKey,

        @NotNull
        Duration pollInterval,

        @NotNull
        Duration requestTimeout,

        @NotNull
        Duration maxSnapshotAge
) {
    private static final int MIN_KEY_BYTES = 32;

    public void validateAgainst(JwtProperties jwtProperties) {
        if (serviceKey == null || serviceKey.isBlank()
                || serviceKey.getBytes(StandardCharsets.UTF_8).length < MIN_KEY_BYTES) {
            throw new IllegalStateException(
                    "WORK_MANAGEMENT_INTERNAL_SERVICE_KEY must contain at least " + MIN_KEY_BYTES + " UTF-8 bytes."
            );
        }
        if (MessageDigest.isEqual(
                serviceKey.getBytes(StandardCharsets.UTF_8),
                jwtProperties.secret().getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalStateException(
                    "WORK_MANAGEMENT_INTERNAL_SERVICE_KEY must not reuse JWT_SECRET."
            );
        }
        if (pollInterval.isZero() || pollInterval.isNegative()) {
            throw new IllegalStateException("Revocation pollInterval must be positive.");
        }
        if (requestTimeout.isZero() || requestTimeout.isNegative()) {
            throw new IllegalStateException("Revocation requestTimeout must be positive.");
        }
        if (maxSnapshotAge.isZero() || maxSnapshotAge.isNegative()) {
            throw new IllegalStateException("Revocation maxSnapshotAge must be positive.");
        }
    }
}
