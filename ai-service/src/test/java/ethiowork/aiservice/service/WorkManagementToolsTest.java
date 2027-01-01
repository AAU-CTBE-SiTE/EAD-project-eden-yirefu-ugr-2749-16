
package ethiowork.aiservice.service;

import java.util.List;
import java.util.Map;

import ethiowork.aiservice.client.WorkManagementDashboardClient;
import ethiowork.aiservice.client.WorkManagementProjectClient;
import ethiowork.aiservice.client.WorkManagementTaskClient;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ToolContext;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class WorkManagementToolsTest {

    private final WorkManagementDashboardClient dashboardClient =
            mock(WorkManagementDashboardClient.class);

    private final WorkManagementTaskClient taskClient =
            mock(WorkManagementTaskClient.class);

    private final WorkManagementProjectClient projectClient =
            mock(WorkManagementProjectClient.class);

    private final WorkManagementTools tools =
            new WorkManagementTools(
                    dashboardClient,
                    taskClient,
                    projectClient
            );

    @Test
    void shouldRetrieveAdminDashboardUsingTrustedContext() {
        ToolContext context = new ToolContext(Map.of(
                "authorization", "admin-token",
                "role", "ADMIN"
        ));

        when(dashboardClient.getDashboard("ADMIN", "admin-token"))
                .thenReturn(Map.of("totalEmployees", 10));

        Map<String, Object> result = tools.getMyDashboard(context);

        assertEquals("ADMIN", result.get("role"));
        assertEquals(10, result.get("totalEmployees"));
        verify(dashboardClient).getDashboard("ADMIN", "admin-token");
    }

    @Test
    void shouldRetrieveEmployeeDashboardUsingTrustedContext() {
        ToolContext context = new ToolContext(Map.of(
                "authorization", "employee-token",
                "role", "EMPLOYEE"
        ));

        when(dashboardClient.getDashboard("EMPLOYEE", "employee-token"))
                .thenReturn(Map.of("totalTasks", 4));

        Map<String, Object> result = tools.getMyDashboard(context);

        assertEquals("EMPLOYEE", result.get("role"));
        assertEquals(4, result.get("totalTasks"));
        verify(dashboardClient).getDashboard(
                "EMPLOYEE",
                "employee-token"
        );
    }

    @Test
    void shouldRetrieveOverdueTasksUsingTrustedContext() {
        ToolContext context = new ToolContext(Map.of(
                "authorization", "manager-token",
                "role", "MANAGER"
        ));

        Map<String, Object> overdueTasks = Map.of(
                "tasks", List.of(Map.of("title", "Finish report")),
                "totalElements", 1L
        );

        when(taskClient.getOverdueTasks("manager-token"))
                .thenReturn(overdueTasks);

        Map<String, Object> result = tools.getOverdueTasks(context);

        assertEquals(overdueTasks, result);
        verify(taskClient).getOverdueTasks("manager-token");
    }

    @Test
    void shouldRetrieveTasksByStatusUsingTrustedContext() {
        ToolContext context = new ToolContext(Map.of(
                "authorization", "employee-token",
                "role", "EMPLOYEE"
        ));

        Map<String, Object> tasks = Map.of(
                "tasks", List.of(Map.of("title", "Implement login")),
                "totalElements", 1L
        );

        when(taskClient.getTasksByStatus("IN_PROGRESS", "employee-token"))
                .thenReturn(tasks);

        Map<String, Object> result = tools.getTasksByStatus(
                "IN_PROGRESS",
                context
        );

        assertEquals(tasks, result);
        verify(taskClient).getTasksByStatus(
                "IN_PROGRESS",
                "employee-token"
        );
    }

    @Test
    void shouldRetrieveProjectProgressUsingTrustedContext() {
        ToolContext context = new ToolContext(Map.of(
                "authorization", "manager-token",
                "role", "MANAGER"
        ));

        Map<String, Object> progress = Map.of(
                "found", true,
                "project", Map.of("name", "EthioWork", "progress", 75)
        );

        when(projectClient.getProjectProgress("EthioWork", "manager-token"))
                .thenReturn(progress);

        Map<String, Object> result = tools.getProjectProgress(
                "EthioWork",
                context
        );

        assertEquals(progress, result);
        verify(projectClient).getProjectProgress(
                "EthioWork",
                "manager-token"
        );
    }

    @Test
    void shouldRejectMissingAuthorization() {
        ToolContext context = new ToolContext(Map.of("role", "ADMIN"));

        assertThrows(
                IllegalStateException.class,
                () -> tools.getMyDashboard(context)
        );

        verifyNoInteractions(
                dashboardClient,
                taskClient,
                projectClient
        );
    }

    @Test
    void shouldRejectMissingRole() {
        ToolContext context = new ToolContext(
                Map.of("authorization", "admin-token")
        );

        assertThrows(
                IllegalStateException.class,
                () -> tools.getMyDashboard(context)
        );

        verifyNoInteractions(
                dashboardClient,
                taskClient,
                projectClient
        );
    }

    @Test
    void shouldRejectUnsupportedRole() {
        ToolContext context = new ToolContext(Map.of(
                "authorization", "test-token",
                "role", "SUPERUSER"
        ));

        assertThrows(
                IllegalArgumentException.class,
                () -> tools.getMyDashboard(context)
        );

        verifyNoInteractions(
                dashboardClient,
                taskClient,
                projectClient
        );
    }

    @Test
    void shouldRejectMissingAuthorizationForTaskTool() {
        ToolContext context = new ToolContext(Map.of("role", "EMPLOYEE"));

        assertThrows(
                IllegalStateException.class,
                () -> tools.getOverdueTasks(context)
        );

        verifyNoInteractions(
                dashboardClient,
                taskClient,
                projectClient
        );
    }
}
