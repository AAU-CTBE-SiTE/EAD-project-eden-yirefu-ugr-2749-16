package ethiowork.identityservice.config;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.work-management")
public record WorkManagementClientProperties(
        @NotBlank(message = "WORK_MANAGEMENT_INTERNAL_URL must not be empty")
        String baseUrl,

        @NotBlank(message = "IDENTITY_INTERNAL_SERVICE_KEY must not be empty")
        String serviceKey,

        @NotNull
        Duration requestTimeout,

        long reservationTtlSeconds
) {
    public static final String IDENTITY_SERVICE_ID = "identity-service";
    private static final int MIN_KEY_BYTES = 32;

    public void validateAgainst(JwtProperties jwtProperties, InternalSecurityProperties internalProps) {
        if (serviceKey == null || serviceKey.isBlank()
                || serviceKey.getBytes(StandardCharsets.UTF_8).length < MIN_KEY_BYTES) {
            throw new IllegalStateException(
                    "IDENTITY_INTERNAL_SERVICE_KEY must contain at least " + MIN_KEY_BYTES + " UTF-8 bytes."
            );
        }
        byte[] keyBytes = serviceKey.getBytes(StandardCharsets.UTF_8);
        if (MessageDigest.isEqual(keyBytes, jwtProperties.secret().getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalStateException("IDENTITY_INTERNAL_SERVICE_KEY must not reuse JWT_SECRET.");
        }
        if (MessageDigest.isEqual(keyBytes, internalProps.gatewayServiceKey().getBytes(StandardCharsets.UTF_8))
                || MessageDigest.isEqual(keyBytes, internalProps.workManagementServiceKey().getBytes(StandardCharsets.UTF_8))) {
            throw new IllegalStateException("IDENTITY_INTERNAL_SERVICE_KEY must be distinct from other internal keys.");
        }
        if (requestTimeout.isZero() || requestTimeout.isNegative()) {
            throw new IllegalStateException("Work Management requestTimeout must be positive.");
        }
        if (reservationTtlSeconds <= 0) {
            throw new IllegalStateException("Work Management reservationTtlSeconds must be positive.");
        }
    }
}
