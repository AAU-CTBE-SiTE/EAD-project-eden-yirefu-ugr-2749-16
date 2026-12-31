package ethiowork.workmanagementservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectTimesheetRequest(
        @NotBlank(message = "reason is required when rejecting a timesheet.")
        @Size(max = 1000, message = "Reason must not exceed 1000 characters.")
        String reason
) {
}
