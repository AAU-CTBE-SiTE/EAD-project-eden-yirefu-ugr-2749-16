package ethiowork.aiservice.dto;

import java.math.BigDecimal;

public record DashboardData(
        String role,
        long primaryProjects,
        long activeProjects,
        long completedProjects,
        long teamMembers,
        long totalEmployees,
        long activeEmployees,
        long inactiveEmployees,
        long totalClients,
        long activeClients,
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