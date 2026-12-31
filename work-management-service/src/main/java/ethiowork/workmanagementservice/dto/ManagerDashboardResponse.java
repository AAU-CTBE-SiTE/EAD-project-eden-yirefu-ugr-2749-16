package ethiowork.workmanagementservice.dto;

import java.math.BigDecimal;

public record ManagerDashboardResponse(
        long managedProjects,
        long activeProjects,
        long completedProjects,
        long teamMembers,
        long totalTasks,
        long todoTasks,
        long inProgressTasks,
        long inReviewTasks,
        long completedTasks,
        long overdueTasks,
        long pendingTimesheets,
        BigDecimal approvedHours
) {
}
