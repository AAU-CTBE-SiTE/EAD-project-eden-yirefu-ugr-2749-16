package ethiowork.aiservice.service;

import java.util.Map;

import ethiowork.aiservice.client.WorkManagementDashboardClient;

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

    private final WorkManagementTools tools =
            new WorkManagementTools(dashboardClient);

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
    void shouldRejectMissingAuthorization() {
        ToolContext context = new ToolContext(Map.of("role", "ADMIN"));

        assertThrows(
                IllegalStateException.class,
                () -> tools.getMyDashboard(context)
        );

        verifyNoInteractions(dashboardClient);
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

        verifyNoInteractions(dashboardClient);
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

        verifyNoInteractions(dashboardClient);
    }
}
