package ethiowork.aiservice.service;

import java.util.LinkedHashMap;
import java.util.Map;

import ethiowork.aiservice.client.WorkManagementDashboardClient;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

@Component
public class WorkManagementTools {

    private final WorkManagementDashboardClient dashboardClient;

    public WorkManagementTools(
            WorkManagementDashboardClient dashboardClient
    ) {
        this.dashboardClient = dashboardClient;
    }

    @Tool(description = """
            Retrieves the authenticated user's own workforce dashboard.
            The dashboard contains role-appropriate aggregate information
            about projects, tasks, employees, clients, and timesheets.
            Use this tool when the user asks about their dashboard,
            workload, project totals, task totals, or work statistics.
            """)
    public Map<String, Object> getMyDashboard(
            ToolContext toolContext
    ) {
        Map<String, Object> context = toolContext.getContext();

        Object authorization = context.get("authorization");
        Object role = context.get("role");

        if (!(authorization instanceof String bearerToken)
                || bearerToken.isBlank()) {
            throw new IllegalStateException(
                    "Authenticated user authorization is unavailable."
            );
        }

        if (!(role instanceof String callerRole)
                || callerRole.isBlank()) {
            throw new IllegalStateException(
                    "Authenticated caller role is unavailable."
            );
        }

        if (!callerRole.equals("ADMIN")
                && !callerRole.equals("MANAGER")
                && !callerRole.equals("EMPLOYEE")) {
            throw new IllegalArgumentException(
                    "Unsupported caller role."
            );
        }

        Map<String, Object> dashboard =
                dashboardClient.getDashboard(callerRole, bearerToken);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("role", callerRole);
        result.putAll(dashboard);

        return result;
    }
}
