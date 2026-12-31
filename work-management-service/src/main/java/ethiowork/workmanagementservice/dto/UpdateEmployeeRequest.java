package ethiowork.workmanagementservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateEmployeeRequest(
        @NotBlank(message = "Full name is required")
        @Size(max = 120, message = "Full name must not exceed 120 characters")
        String fullName,

        @NotBlank(message = "Position is required")
        @Size(max = 120, message = "Position must not exceed 120 characters")
        String position,

        @Size(max = 40, message = "Contact phone must not exceed 40 characters")
        String contactPhone,

        @Size(max = 255, message = "Contact address must not exceed 255 characters")
        String contactAddress
) {
}
