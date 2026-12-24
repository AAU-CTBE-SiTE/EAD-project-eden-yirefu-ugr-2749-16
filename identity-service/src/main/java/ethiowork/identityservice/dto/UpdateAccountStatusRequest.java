package ethiowork.identityservice.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateAccountStatusRequest(
        @NotNull(message = "Active status is required")
        Boolean active
) {
}
