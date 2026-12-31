package ethiowork.workmanagementservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReturnTaskRequest(
        @NotBlank(message = "feedback is required when returning a task.")
        @Size(max = 1000, message = "Feedback must not exceed 1000 characters.")
        String feedback
) {
}
