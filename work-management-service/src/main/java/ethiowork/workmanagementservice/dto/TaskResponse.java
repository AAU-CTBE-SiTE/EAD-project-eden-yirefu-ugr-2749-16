package ethiowork.workmanagementservice.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import ethiowork.workmanagementservice.entity.TaskEntity;
import ethiowork.workmanagementservice.entity.TaskStatus;

public record TaskResponse(
        UUID id,
        UUID projectId,
        String title,
        String description,
        LocalDate deadline,
        UUID assigneeEmployeeId,
        TaskStatus status,
        boolean overdue,
        UUID createdBy,
        UUID lastReviewedBy,
        Instant lastReviewedAt,
        String reviewFeedback,
        Instant createdAt,
        Instant updatedAt
) {
    public static TaskResponse from(TaskEntity task, LocalDate today) {
        boolean overdue = task.getStatus() != TaskStatus.COMPLETED && task.getDeadline().isBefore(today);
        return new TaskResponse(
                task.getId(),
                task.getProjectId(),
                task.getTitle(),
                task.getDescription(),
                task.getDeadline(),
                task.getAssigneeEmployeeId(),
                task.getStatus(),
                overdue,
                task.getCreatedBy(),
                task.getLastReviewedBy(),
                task.getLastReviewedAt(),
                task.getReviewFeedback(),
                task.getCreatedAt(),
                task.getUpdatedAt()
        );
    }
}
