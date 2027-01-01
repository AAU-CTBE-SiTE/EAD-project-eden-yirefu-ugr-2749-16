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

class WorkManagementProjectClientTest {

    private MockRestServiceServer server;
    private WorkManagementProjectClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("http://localhost:8082");

        server = MockRestServiceServer.bindTo(builder).build();
        client = new WorkManagementProjectClient(builder.build());
    }

    @Test
    void shouldRetrieveProjectProgressAndForwardToken() {
        server.expect(requestTo(
                        "http://localhost:8082/api/projects?search=EthioWork&page=0&size=100&sort=name"
                ))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-token"))
                .andExpect(queryParam("search", "EthioWork"))
                .andExpect(queryParam("page", "0"))
                .andExpect(queryParam("size", "100"))
                .andRespond(withSuccess(
                        """
                        {
                          "totalElements": 1,
                          "content": [
                            {
                              "id": "550e8400-e29b-41d4-a716-446655440000",
                              "name": "EthioWork AI",
                              "status": "ACTIVE"
                            }
                          ]
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        server.expect(requestTo(
                        "http://localhost:8082/api/projects/550e8400-e29b-41d4-a716-446655440000/dashboard"
                ))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-token"))
                .andRespond(withSuccess(
                        """
                        {
                          "totalTasks": 20,
                          "completedTasks": 8,
                          "inProgressTasks": 5
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        var result = client.getProjectProgress("EthioWork", "test-token");

        assertTrue((Boolean) result.get("found"));

        var dashboard = (java.util.Map<?, ?>) result.get("project");

        assertEquals(20, dashboard.get("totalTasks"));
        assertEquals(8, dashboard.get("completedTasks"));

        server.verify();
    }

    @Test
    void shouldReturnNotFoundWhenNoProjectMatches() {
        server.expect(requestTo(
                        "http://localhost:8082/api/projects?search=Unknown&page=0&size=100&sort=name"
                ))
                .andRespond(withSuccess(
                        """
                        {
                          "totalElements": 0,
                          "content": []
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        var result = client.getProjectProgress("Unknown", "test-token");

        assertFalse((Boolean) result.get("found"));
        assertEquals(
                "No accessible project matched that name.",
                result.get("message")
        );

        server.verify();
    }

    @Test
    void shouldReturnAmbiguousWhenMultipleProjectsMatch() {
        server.expect(requestTo(
                        "http://localhost:8082/api/projects?search=Project&page=0&size=100&sort=name"
                ))
                .andRespond(withSuccess(
                        """
                        {
                          "totalElements": 2,
                          "content": [
                            {
                              "id": "550e8400-e29b-41d4-a716-446655440000",
                              "name": "Project Alpha",
                              "status": "ACTIVE"
                            },
                            {
                              "id": "650e8400-e29b-41d4-a716-446655440000",
                              "name": "Project Beta",
                              "status": "COMPLETED"
                            }
                          ]
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        var result = client.getProjectProgress("Project", "test-token");

        assertFalse((Boolean) result.get("found"));
        assertTrue((Boolean) result.get("ambiguous"));
        assertEquals(2L, result.get("totalMatches"));
        assertEquals(2, ((java.util.List<?>) result.get("matches")).size());

        server.verify();
    }

    @Test
    void shouldReturnAmbiguousWhenMoreMatchesExistOnLaterPages() {
        server.expect(requestTo(
                        "http://localhost:8082/api/projects?search=Project&page=0&size=100&sort=name"
                ))
                .andRespond(withSuccess(
                        """
                        {
                          "totalElements": 101,
                          "content": [
                            {
                              "id": "550e8400-e29b-41d4-a716-446655440000",
                              "name": "Project Alpha",
                              "status": "ACTIVE"
                            }
                          ]
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        var result = client.getProjectProgress("Project", "test-token");

        assertFalse((Boolean) result.get("found"));
        assertTrue((Boolean) result.get("ambiguous"));
        assertEquals(101L, result.get("totalMatches"));
        assertEquals(1, ((java.util.List<?>) result.get("matches")).size());

        server.verify();
    }

    @Test
    void shouldRejectInvalidSearchResponse() {
        server.expect(requestTo(
                        "http://localhost:8082/api/projects?search=Project&page=0&size=100&sort=name"
                ))
                .andRespond(withSuccess(
                        """
                        {"results": []}
                        """,
                        MediaType.APPLICATION_JSON
                ));

        assertThrows(
                IllegalStateException.class,
                () -> client.getProjectProgress("Project", "test-token")
        );

        server.verify();
    }

    @Test
    void shouldRejectProjectWithoutId() {
        server.expect(requestTo(
                        "http://localhost:8082/api/projects?search=Project&page=0&size=100&sort=name"
                ))
                .andRespond(withSuccess(
                        """
                        {
                          "totalElements": 1,
                          "content": [
                            {
                              "name": "Project Alpha",
                              "status": "ACTIVE"
                            }
                          ]
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        assertThrows(
                IllegalStateException.class,
                () -> client.getProjectProgress("Project", "test-token")
        );

        server.verify();
    }

    @Test
    void shouldRejectInvalidProjectId() {
        server.expect(requestTo(
                        "http://localhost:8082/api/projects?search=Project&page=0&size=100&sort=name"
                ))
                .andRespond(withSuccess(
                        """
                        {
                          "totalElements": 1,
                          "content": [
                            {
                              "id": "invalid-id",
                              "name": "Project Alpha"
                            }
                          ]
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        assertThrows(
                IllegalStateException.class,
                () -> client.getProjectProgress("Project", "test-token")
        );

        server.verify();
    }

    @Test
    void shouldRejectEmptyDashboard() {
        server.expect(requestTo(
                        "http://localhost:8082/api/projects?search=Project&page=0&size=100&sort=name"
                ))
                .andRespond(withSuccess(
                        """
                        {
                          "totalElements": 1,
                          "content": [
                            {
                              "id": "550e8400-e29b-41d4-a716-446655440000",
                              "name": "Project Alpha"
                            }
                          ]
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        server.expect(requestTo(
                        "http://localhost:8082/api/projects/550e8400-e29b-41d4-a716-446655440000/dashboard"
                ))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThrows(
                IllegalStateException.class,
                () -> client.getProjectProgress("Project", "test-token")
        );

        server.verify();
    }

    @Test
    void shouldRejectMissingProjectNameWithoutCallingWorkManagement() {
        assertThrows(
                IllegalArgumentException.class,
                () -> client.getProjectProgress(" ", "test-token")
        );

        server.verify();
    }

    @Test
    void shouldRejectMissingTokenWithoutCallingWorkManagement() {
        assertThrows(
                IllegalArgumentException.class,
                () -> client.getProjectProgress("Project", " ")
        );

        server.verify();
    }
}