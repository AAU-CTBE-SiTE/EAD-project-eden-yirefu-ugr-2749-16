package ethiowork.workmanagementservice.dto;

import java.math.BigDecimal;

public record EmployeeDashboardResponse(
        long assignedProjects,
        long totalTasks,
        long todoTasks,
        long inProgressTasks,
        long inReviewTasks,
        long completedTasks,
        long overdueTasks,
        long pendingTimesheets,
        long approvedTimesheets,
        long rejectedTimesheets,
        BigDecimal approvedHours
) {
}
