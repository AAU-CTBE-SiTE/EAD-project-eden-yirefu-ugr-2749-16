package ethiowork.aiservice.config;

import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.work-management")
public record WorkManagementProperties(
        @NotBlank(message = "Work Management base URL must not be empty")
        String baseUrl
) {
}