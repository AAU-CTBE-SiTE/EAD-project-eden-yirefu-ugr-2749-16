package ethiowork.workmanagementservice.dto;

import java.math.BigDecimal;

public record AdminDashboardResponse(
        long totalEmployees,
        long activeEmployees,
        long inactiveEmployees,
        long totalClients,
        long activeClients,
        long totalProjects,
        long activeProjects,
        long completedProjects,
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
