package ethiowork.aiservice.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withUnauthorizedRequest;

import org.springframework.http.HttpMethod;

class WorkManagementClientTest {

    private MockRestServiceServer server;
    private WorkManagementClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("http://localhost:8082");

        server = MockRestServiceServer.bindTo(builder).build();
        client = new WorkManagementClient(builder.build());
    }

    @Test
    void shouldForwardBearerTokenAndReturnCallerContext() {
        server.expect(requestTo(
                        "http://localhost:8082/api/work-management/me"
                ))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer test-token"
                ))
                .andRespond(withSuccess(
                        """
                        {
                            "userId": "user-123",
                            "email": "employee@example.com",
                            "role": "EMPLOYEE"
                        }
                        """,
                        MediaType.APPLICATION_JSON
                ));

        CallerContextResponse response =
                client.getCallerContext("test-token");

        assertEquals("user-123", response.userId());
        assertEquals("employee@example.com", response.email());
        assertEquals("EMPLOYEE", response.role());

        server.verify();
    }

    @Test
    void shouldRejectMissingBearerTokenWithoutCallingWorkManagement() {
        assertThrows(
                IllegalArgumentException.class,
                () -> client.getCallerContext(" ")
        );

        server.verify();
    }

    @Test
    void shouldRejectUnauthorizedWorkManagementResponse() {
        server.expect(requestTo(
                        "http://localhost:8082/api/work-management/me"
                ))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withUnauthorizedRequest());

        assertThrows(
                RuntimeException.class,
                () -> client.getCallerContext("revoked-token")
        );

        server.verify();
    }
}