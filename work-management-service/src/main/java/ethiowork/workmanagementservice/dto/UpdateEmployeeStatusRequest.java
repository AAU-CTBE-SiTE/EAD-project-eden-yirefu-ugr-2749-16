package ethiowork.workmanagementservice.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateEmployeeStatusRequest(
        @NotNull(message = "Active status is required")
        Boolean active
) {
}
