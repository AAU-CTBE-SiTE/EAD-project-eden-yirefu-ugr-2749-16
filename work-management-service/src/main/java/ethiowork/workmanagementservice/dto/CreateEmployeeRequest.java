package ethiowork.workmanagementservice.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateEmployeeRequest(
        @NotBlank(message = "Full name is required")
        @Size(max = 120, message = "Full name must not exceed 120 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        @Size(max = 255, message = "Email must not exceed 255 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        String password,

        @NotBlank(message = "Position is required")
        @Size(max = 120, message = "Position must not exceed 120 characters")
        String position,

        @Size(max = 40, message = "Contact phone must not exceed 40 characters")
        String contactPhone,

        @Size(max = 255, message = "Contact address must not exceed 255 characters")
        String contactAddress
) {
}
