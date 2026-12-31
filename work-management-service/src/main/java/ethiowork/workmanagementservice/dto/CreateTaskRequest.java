package ethiowork.workmanagementservice.dto;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateTaskRequest(
        @NotNull(message = "projectId is required.")
        UUID projectId,

        @NotBlank(message = "title is required.")
        @Size(max = 160, message = "Title must not exceed 160 characters.")
        String title,

        @Size(max = 2000, message = "Description must not exceed 2000 characters.")
        String description,

        @NotNull(message = "deadline is required.")
        LocalDate deadline,

        @NotNull(message = "assigneeEmployeeId is required.")
        UUID assigneeEmployeeId
) {
}
