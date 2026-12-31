package ethiowork.workmanagementservice.dto;

import jakarta.validation.constraints.Size;

public record RetryEmployeeRequest(
        @Size(min = 8, max = 72, message = "Password must be between 8 and 72 characters")
        String password
) {
}
