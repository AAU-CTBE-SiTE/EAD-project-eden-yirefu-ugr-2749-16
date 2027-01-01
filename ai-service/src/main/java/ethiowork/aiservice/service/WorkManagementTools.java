package ethiowork.aiservice.service;

import java.util.LinkedHashMap;
import java.util.Map;

import ethiowork.aiservice.client.WorkManagementDashboardClient;
import ethiowork.aiservice.client.WorkManagementProjectClient;
import ethiowork.aiservice.client.WorkManagementTaskClient;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

@Component
public class WorkManagementTools {

    private final WorkManagementDashboardClient dashboardClient;
    private final WorkManagementTaskClient taskClient;
    private final WorkManagementProjectClient projectClient;

    public WorkManagementTools(
            WorkManagementDashboardClient dashboardClient,
            WorkManagementTaskClient taskClient,
            WorkManagementProjectClient projectClient
    ) {
        this.dashboardClient = dashboardClient;
        this.taskClient = taskClient;
        this.projectClient = projectClient;
    }

    @Tool(description = """
            Retrieves the authenticated user's own workforce dashboard.
            Use this for dashboard, workload, project totals, task totals,
            employee totals, and work statistics.
            """)
    public Map<String, Object> getMyDashboard(ToolContext toolContext) {
        Caller caller = getCaller(toolContext);

        Map<String, Object> dashboard = dashboardClient.getDashboard(
                caller.role(),
                caller.bearerToken()
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("role", caller.role());
        result.putAll(dashboard);

        return result;
    }

    @Tool(description = """
            Retrieves overdue tasks visible to the authenticated user.
            Use this when the user asks about overdue, late, or past-deadline
            tasks. Only report tasks returned by this tool.
            """)
    public Map<String, Object> getOverdueTasks(ToolContext toolContext) {
        Caller caller = getCaller(toolContext);
        return taskClient.getOverdueTasks(caller.bearerToken());
    }

    @Tool(description = """
            Retrieves tasks with a specific status visible to the
            authenticated user. Supported statuses are TODO, IN_PROGRESS,
            IN_REVIEW, and COMPLETED.
            """)
    public Map<String, Object> getTasksByStatus(
            String status,
            ToolContext toolContext
    ) {
        Caller caller = getCaller(toolContext);

        return taskClient.getTasksByStatus(
                status,
                caller.bearerToken()
        );
    }

    @Tool(description = """
            Retrieves progress information for a project by its name.
            Use this when the user asks about a specific project's progress,
            completion, status, task totals, or project performance.
            If multiple projects match, return the matches and ask the user
            to identify the intended project.
            """)
    public Map<String, Object> getProjectProgress(
            String projectName,
            ToolContext toolContext
    ) {
        Caller caller = getCaller(toolContext);

        return projectClient.getProjectProgress(
                projectName,
                caller.bearerToken()
        );
    }

    private Caller getCaller(ToolContext toolContext) {
        if (toolContext == null || toolContext.getContext() == null) {
            throw new IllegalStateException(
                    "Authenticated tool context is required."
            );
        }

        Map<String, Object> context = toolContext.getContext();

        Object authorization = context.get("authorization");
        Object role = context.get("role");

        if (!(authorization instanceof String bearerToken)
                || bearerToken.isBlank()) {
            throw new IllegalStateException(
                    "An authenticated bearer token is required."
            );
        }

        if (!(role instanceof String callerRole)
                || callerRole.isBlank()) {
            throw new IllegalStateException(
                    "An authenticated user role is required."
            );
        }

        if (!callerRole.equals("ADMIN")
                && !callerRole.equals("MANAGER")
                && !callerRole.equals("EMPLOYEE")) {
            throw new IllegalArgumentException(
                    "Unsupported authenticated user role."
            );
        }

        return new Caller(bearerToken, callerRole);
    }

    private record Caller(String bearerToken, String role) {
    }
}
