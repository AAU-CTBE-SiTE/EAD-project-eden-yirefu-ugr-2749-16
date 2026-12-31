package ethiowork.identityservice.config;

import java.nio.charset.StandardCharsets;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.internal")
public record InternalSecurityProperties(
        @NotBlank(message = "GATEWAY_INTERNAL_SERVICE_KEY must not be empty")
        String gatewayServiceKey,

        @NotBlank(message = "WORK_MANAGEMENT_INTERNAL_SERVICE_KEY must not be empty")
        String workManagementServiceKey
) {
    public static final String GATEWAY_SERVICE_ID = "api-gateway";
    public static final String WORK_MANAGEMENT_SERVICE_ID = "work-management-service";
    private static final int MIN_KEY_BYTES = 32;

    public void validateAgainst(JwtProperties jwtProperties) {
        validateKey(gatewayServiceKey, "GATEWAY_INTERNAL_SERVICE_KEY");
        validateKey(workManagementServiceKey, "WORK_MANAGEMENT_INTERNAL_SERVICE_KEY");

        byte[] jwtSecretBytes = jwtProperties.secret().getBytes(StandardCharsets.UTF_8);
        byte[] gatewayKeyBytes = gatewayServiceKey.getBytes(StandardCharsets.UTF_8);
        byte[] workKeyBytes = workManagementServiceKey.getBytes(StandardCharsets.UTF_8);

        if (java.security.MessageDigest.isEqual(gatewayKeyBytes, jwtSecretBytes)) {
            throw new IllegalStateException(
                    "GATEWAY_INTERNAL_SERVICE_KEY must not reuse JWT_SECRET."
            );
        }
        if (java.security.MessageDigest.isEqual(workKeyBytes, jwtSecretBytes)) {
            throw new IllegalStateException(
                    "WORK_MANAGEMENT_INTERNAL_SERVICE_KEY must not reuse JWT_SECRET."
            );
        }
        if (java.security.MessageDigest.isEqual(gatewayKeyBytes, workKeyBytes)) {
            throw new IllegalStateException(
                    "GATEWAY_INTERNAL_SERVICE_KEY and WORK_MANAGEMENT_INTERNAL_SERVICE_KEY must be distinct."
            );
        }
    }

    private static void validateKey(String key, String name) {
        if (key == null || key.isBlank() || key.getBytes(StandardCharsets.UTF_8).length < MIN_KEY_BYTES) {
            throw new IllegalStateException(
                    name + " must be configured with at least " + MIN_KEY_BYTES + " UTF-8 bytes."
            );
        }
    }
}
