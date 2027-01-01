
package ethiowork.aiservice.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class WorkManagementTaskClientTest {

    private MockRestServiceServer server;
    private WorkManagementTaskClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("http://localhost:8082");

        server = MockRestServiceServer.bindTo(builder).build();
        client = new WorkManagementTaskClient(builder.build());
    }

    @Test
    void shouldRetrieveOverdueTasksAndForwardToken() {
        server.expect(requestTo("http://localhost:8082/api/tasks?page=0&size=100&sort=deadline&overdueOnly=true"))
                .andExpect(header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer test-token"
                ))
                .andExpect(queryParam("overdueOnly", "true"))
                .andExpect(queryParam("size", "100"))
                .andRespond(withSuccess(
                        """
                        {
                          "content": [{"id": "task-1", "status": "TODO"}],
                          "totalElements": 1,
                          "totalPages": 1,
                          "number": 0,
                          "size": 100
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        var result = client.getOverdueTasks("test-token");

        assertEquals(1L, result.get("totalElements"));
        assertEquals(1, result.get("returnedElements"));
        assertFalse((Boolean) result.get("partial"));

        server.verify();
    }

    @Test
    void shouldRetrieveTasksByStatus() {
        server.expect(requestTo("http://localhost:8082/api/tasks?page=0&size=100&sort=deadline&status=IN_PROGRESS"))
                .andExpect(header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer test-token"
                ))
                .andExpect(queryParam("status", "IN_PROGRESS"))
                .andExpect(queryParam("size", "100"))
                .andRespond(withSuccess(
                        """
                        {
                          "content": [{"id": "task-2", "status": "IN_PROGRESS"}],
                          "totalElements": 1,
                          "totalPages": 1,
                          "number": 0,
                          "size": 100
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        var result = client.getTasksByStatus(
                "IN_PROGRESS",
                "test-token"
        );

        assertEquals(1L, result.get("totalElements"));
        assertFalse((Boolean) result.get("partial"));

        server.verify();
    }

    @Test
    void shouldMarkResultsAsPartialWhenMoreThanOnePageExists() {
        server.expect(requestTo("http://localhost:8082/api/tasks?page=0&size=100&sort=deadline&status=TODO"))
                .andRespond(withSuccess(
                        """
                        {
                          "content": [{"id": "task-1"}],
                          "totalElements": 150,
                          "totalPages": 2,
                          "number": 0,
                          "size": 100
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        var result = client.getTasksByStatus("TODO", "test-token");

        assertEquals(150L, result.get("totalElements"));
        assertEquals(1, result.get("returnedElements"));
        assertTrue((Boolean) result.get("partial"));

        server.verify();
    }

    @Test
    void shouldRejectUnsupportedStatusWithoutCallingWorkManagement() {
        assertThrows(
                IllegalArgumentException.class,
                () -> client.getTasksByStatus("INVALID", "test-token")
        );

        server.verify();
    }

    @Test
    void shouldRejectMissingTokenWithoutCallingWorkManagement() {
        assertThrows(
                IllegalArgumentException.class,
                () -> client.getOverdueTasks(" ")
        );

        server.verify();
    }

    @Test
    void shouldRejectInvalidTaskResponse() {
        server.expect(requestTo("http://localhost:8082/api/tasks?page=0&size=100&sort=deadline&overdueOnly=true"))
                .andRespond(withSuccess(
                        """
                        {
                          "results": []
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        assertThrows(
                IllegalStateException.class,
                () -> client.getOverdueTasks("test-token")
        );

        server.verify();
    }

    @Test
    void shouldRejectNegativeTotalElements() {
        server.expect(requestTo("http://localhost:8082/api/tasks?page=0&size=100&sort=deadline&overdueOnly=true"))
                .andRespond(withSuccess(
                        """
                        {
                          "content": [],
                          "totalElements": -1
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        assertThrows(
                IllegalStateException.class,
                () -> client.getOverdueTasks("test-token")
        );

        server.verify();
    }
}
