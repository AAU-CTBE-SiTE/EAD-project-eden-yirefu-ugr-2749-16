package ethiowork.workmanagementservice.dto;

import jakarta.validation.constraints.NotNull;

import ethiowork.workmanagementservice.entity.TaskStatus;

public record UpdateTaskStatusRequest(
        @NotNull(message = "status is required.")
        TaskStatus status
) {
}
