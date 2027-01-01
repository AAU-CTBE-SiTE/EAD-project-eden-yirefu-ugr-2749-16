package ethiowork.aiservice.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class WorkManagementDashboardClientTest {

    private MockRestServiceServer server;
    private WorkManagementDashboardClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("http://localhost:8082");

        server = MockRestServiceServer.bindTo(builder).build();
        client = new WorkManagementDashboardClient(builder.build());
    }

    @Test
    void shouldUseAdminDashboardAndForwardToken() {
        server.expect(requestTo(
                        "http://localhost:8082/api/dashboards/admin"
                ))
                .andExpect(header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer test-token"
                ))
                .andRespond(withSuccess(
                        """
                        {"totalEmployees": 10, "totalTasks": 20}
                        """,
                        MediaType.APPLICATION_JSON
                ));

        client.getDashboard("ADMIN", "test-token");

        server.verify();
    }

    @Test
    void shouldUseManagerDashboard() {
        server.expect(requestTo(
                        "http://localhost:8082/api/dashboards/manager"
                ))
                .andRespond(withSuccess(
                        """
                        {"managedProjects": 2, "totalTasks": 8}
                        """,
                        MediaType.APPLICATION_JSON
                ));

        client.getDashboard("MANAGER", "test-token");

        server.verify();
    }

    @Test
    void shouldUseEmployeeDashboard() {
        server.expect(requestTo(
                        "http://localhost:8082/api/dashboards/employee"
                ))
                .andRespond(withSuccess(
                        """
                        {"assignedProjects": 1, "totalTasks": 4}
                        """,
                        MediaType.APPLICATION_JSON
                ));

        client.getDashboard("EMPLOYEE", "test-token");

        server.verify();
    }

    @Test
    void shouldRejectUnsupportedRoleWithoutCallingWorkManagement() {
        assertThrows(
                IllegalArgumentException.class,
                () -> client.getDashboard("SUPERUSER", "test-token")
        );

        server.verify();
    }

    @Test
    void shouldRejectMissingTokenWithoutCallingWorkManagement() {
        assertThrows(
                IllegalArgumentException.class,
                () -> client.getDashboard("ADMIN", " ")
        );

        server.verify();
    }
}