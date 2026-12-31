package ethiowork.workmanagementservice.dto;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ManagerChangeCheckRequest(
        @NotNull(message = "requestId is required.")
        UUID requestId,

        @Min(value = 1, message = "ttlSeconds must be at least 1.")
        @Max(value = 3600, message = "ttlSeconds must not exceed 3600.")
        long ttlSeconds
) {
}
