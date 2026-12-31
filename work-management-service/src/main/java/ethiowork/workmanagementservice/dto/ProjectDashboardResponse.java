package ethiowork.workmanagementservice.dto;

import java.math.BigDecimal;
import java.util.UUID;

import ethiowork.workmanagementservice.entity.ProjectStatus;

public record ProjectDashboardResponse(
        UUID projectId,
        String projectName,
        ProjectStatus status,
        long memberCount,
        long totalTasks,
        long todoTasks,
        long inProgressTasks,
        long inReviewTasks,
        long completedTasks,
        long overdueTasks,
        BigDecimal approvedHours
) {
}
