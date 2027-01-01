package ethiowork.aiservice.config;

import java.nio.charset.StandardCharsets;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(
        @NotBlank(message = "JWT_SECRET must not be empty")
        String secret,

        @NotBlank(message = "JWT_ISSUER must not be empty")
        String issuer
) {
    public void validate() {
        if (secret == null ||
                secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET must contain at least 32 UTF-8 bytes."
            );
        }
    }
}