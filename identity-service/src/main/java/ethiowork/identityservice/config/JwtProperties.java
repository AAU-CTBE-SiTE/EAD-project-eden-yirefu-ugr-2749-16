package ethiowork.identityservice.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(

        @NotBlank(message = "JWT secret must not be empty")
        @Size(min = 32, message = "JWT secret must contain at least 32 characters")
        String secret,

        @NotBlank(message = "JWT issuer must not be empty")
        String issuer,

        @Min(value = 1, message = "JWT expiration must be greater than zero")
        long expirationSeconds

) {
}
