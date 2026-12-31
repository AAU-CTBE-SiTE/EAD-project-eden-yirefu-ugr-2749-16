package ethiowork.identityservice.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ethiowork.identityservice.client.WorkManagementManagerClient.ActiveProjectSummary;
import ethiowork.identityservice.client.WorkManagementManagerClient.ReserveChangeResponse;
import ethiowork.identityservice.config.WorkManagementClientProperties;
import ethiowork.identityservice.exception.WorkManagementUnavailableException;

class WorkManagementManagerClientTest {

    private HttpServer server;
    private String responseBody;
    private int responseStatus;
    private WorkManagementManagerClient client;

    @BeforeEach
    void setUp() throws IOException {
        responseBody = "";
        responseStatus = 200;

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(responseStatus, body.length);

            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.start();

        WorkManagementClientProperties properties = new WorkManagementClientProperties(
                "http://127.0.0.1:" + server.getAddress().getPort(),
                "test-identity-internal-service-key-32-bytes",
                Duration.ofSeconds(3),
                300
        );

        client = new WorkManagementManagerClient(properties);
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void acceptsResponseWhenRequestAndManagerIdsMatch() {
        UUID managerId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();

        responseBody = response(
                requestId,
                managerId,
                "[{\"id\":\"" + projectId + "\",\"name\":\"Alpha Project\"}]"
        );

        ReserveChangeResponse result =
                client.reserveAndCheckActiveProjects(managerId, requestId);

        assertThat(result.requestId()).isEqualTo(requestId);
        assertThat(result.managerId()).isEqualTo(managerId);
        assertThat(result.activeProjects())
                .containsExactly(new ActiveProjectSummary(projectId, "Alpha Project"));
    }

    @Test
    void rejectsMismatchedRequestId() {
        UUID managerId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();

        responseBody = response(UUID.randomUUID(), managerId, "[]");

        assertThatThrownBy(() -> client.reserveAndCheckActiveProjects(managerId, requestId))
                .isInstanceOf(WorkManagementUnavailableException.class)
                .hasMessageContaining("mismatched reservation request ID");
    }

    @Test
    void rejectsMismatchedManagerId() {
        UUID managerId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();

        responseBody = response(requestId, UUID.randomUUID(), "[]");

        assertThatThrownBy(() -> client.reserveAndCheckActiveProjects(managerId, requestId))
                .isInstanceOf(WorkManagementUnavailableException.class)
                .hasMessageContaining("mismatched reservation manager ID");
    }

    @Test
    void rejectsResponseWithMissingActiveProjects() {
        UUID managerId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();

        responseBody = response(requestId, managerId, "null");

        assertThatThrownBy(() -> client.reserveAndCheckActiveProjects(managerId, requestId))
                .isInstanceOf(WorkManagementUnavailableException.class)
                .hasMessageContaining("without active projects");
    }

    @Test
    void rejectsEmptyResponseBody() {
        UUID managerId = UUID.randomUUID();
        UUID requestId = UUID.randomUUID();

        responseBody = "";

        assertThatThrownBy(() -> client.reserveAndCheckActiveProjects(managerId, requestId))
                .isInstanceOf(WorkManagementUnavailableException.class)
                .hasMessageContaining("empty reservation response");
    }

    private String response(UUID requestId, UUID managerId, String activeProjects) {
        return "{\"requestId\":\"" + requestId
                + "\",\"managerId\":\"" + managerId
                + "\",\"activeProjects\":" + activeProjects + "}";
    }
}