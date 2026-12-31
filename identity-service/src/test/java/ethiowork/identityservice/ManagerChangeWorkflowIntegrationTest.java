
package ethiowork.identityservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import ethiowork.identityservice.entity.ManagerChangeStatus;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.repository.AuditRecordRepository;
import ethiowork.identityservice.repository.ManagerChangeRequestRepository;
import ethiowork.identityservice.repository.UserAccountRepository;
import ethiowork.identityservice.security.InternalServiceKeyFilter;
import ethiowork.identityservice.security.TraceIdFilter;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ManagerChangeWorkflowIntegrationTest {

    private static final Pattern ACCESS_TOKEN_PATTERN =
            Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern REQUEST_ID_PATTERN =
            Pattern.compile("\"requestId\"\\s*:\\s*\"([^\"]+)\"");

    private static HttpServer wmServer;
    private static int wmPort;
    private static final AtomicBoolean RETURN_ACTIVE_PROJECT = new AtomicBoolean(false);
    private static final AtomicBoolean RETURN_UNAVAILABLE = new AtomicBoolean(false);
    private static final AtomicInteger RELEASE_CALLS = new AtomicInteger(0);
    private static final AtomicReference<String> LAST_TRACE_ID = new AtomicReference<>();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private ManagerChangeRequestRepository managerChangeRequestRepository;

    @Autowired
    private AuditRecordRepository auditRecordRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.internal.gateway-service-key}")
    private String gatewayKey;

    @Value("${app.internal.work-management-service-key}")
    private String workManagementKey;

    private UserAccount admin;
    private UserAccount manager;

    @BeforeAll
    static void startServer() throws Exception {
        wmServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        wmPort = wmServer.getAddress().getPort();

        wmServer.createContext("/internal/managers/", exchange -> {
            LAST_TRACE_ID.set(exchange.getRequestHeaders().getFirst(TraceIdFilter.TRACE_ID_HEADER));

            if ("DELETE".equals(exchange.getRequestMethod())) {
                RELEASE_CALLS.incrementAndGet();
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }

            if (RETURN_UNAVAILABLE.get()) {
                byte[] err = "{\"detail\":\"Down\"}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(503, err.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(err);
                }
                return;
            }

            String reqBody = new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8
            );

            Matcher m = REQUEST_ID_PATTERN.matcher(reqBody);
            String requestId = m.find() ? m.group(1) : UUID.randomUUID().toString();

            String[] parts = exchange.getRequestURI().getPath().split("/");
            String managerId = parts.length > 3 ? parts[3] : "";

            String projectsJson = RETURN_ACTIVE_PROJECT.get()
                    ? "[{\"id\":\"" + UUID.randomUUID() + "\",\"name\":\"Core ERP\"}]"
                    : "[]";

            String resp = "{\"requestId\":\"" + requestId + "\",\"managerId\":\"" + managerId
                    + "\",\"activeProjects\":" + projectsJson + "}";

            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);

            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        wmServer.start();
    }

    @AfterAll
    static void stopServer() {
        if (wmServer != null) {
            wmServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void configureProps(DynamicPropertyRegistry registry) {
        registry.add("app.work-management.base-url", () -> "http://127.0.0.1:" + wmPort);
    }

    @BeforeEach
    void setUp() {
        RETURN_ACTIVE_PROJECT.set(false);
        RETURN_UNAVAILABLE.set(false);
        RELEASE_CALLS.set(0);
        LAST_TRACE_ID.set(null);

        managerChangeRequestRepository.deleteAll();
        auditRecordRepository.deleteAll();
        userAccountRepository.deleteAll();

        admin = userAccountRepository.save(new UserAccount(
                "Admin",
                "admin@ethiowork.test",
                passwordEncoder.encode("AdminPass123!"),
                Role.ADMIN,
                true
        ));

        manager = userAccountRepository.save(new UserAccount(
                "Manager",
                "manager@ethiowork.test",
                passwordEncoder.encode("ManagerPass123!"),
                Role.MANAGER,
                true
        ));
    }

    @Test
    void activeProjectsBlockManagerDeactivationWith409AndReleaseReservation() throws Exception {
        RETURN_ACTIVE_PROJECT.set(true);
        String adminToken = login("admin@ethiowork.test", "AdminPass123!");

        mockMvc.perform(patch("/api/accounts/" + manager.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .header(TraceIdFilter.TRACE_ID_HEADER, "trace-mgr-block-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isConflict())
                .andExpect(header().string(
                        TraceIdFilter.TRACE_ID_HEADER,
                        "trace-mgr-block-1"
                ))
                .andExpect(jsonPath("$.traceId").value("trace-mgr-block-1"))
                .andExpect(jsonPath("$.blockingProjects[0]").exists());

        assertThat(LAST_TRACE_ID.get()).isEqualTo("trace-mgr-block-1");
        assertThat(RELEASE_CALLS.get()).isEqualTo(1);
        assertThat(userAccountRepository.findById(manager.getId()).orElseThrow().isActive()).isTrue();

        assertThat(managerChangeRequestRepository.findAll())
                .hasSize(1)
                .allMatch(r -> r.getStatus() == ManagerChangeStatus.CANCELLED);
    }

    @Test
    void workManagementUnavailableCancelsManagerChangeSafelyWith503() throws Exception {
        RETURN_UNAVAILABLE.set(true);
        String adminToken = login("admin@ethiowork.test", "AdminPass123!");

        mockMvc.perform(patch("/api/accounts/" + manager.getId() + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isServiceUnavailable());

        assertThat(userAccountRepository.findById(manager.getId()).orElseThrow().getRole())
                .isEqualTo(Role.MANAGER);

        assertThat(managerChangeRequestRepository.findAll())
                .hasSize(1)
                .allMatch(r -> r.
                        getStatus() == ManagerChangeStatus.CANCELLED);
    }

    @Test
    void managerPromotionSucceedsWhenNoActiveProjectsAndWritesAuditRecord() throws Exception {
        String adminToken = login("admin@ethiowork.test", "AdminPass123!");

        mockMvc.perform(patch("/api/accounts/" + manager.getId() + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .header(TraceIdFilter.TRACE_ID_HEADER, "trace-mgr-ok-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        assertThat(RELEASE_CALLS.get()).isEqualTo(1);

        UserAccount updated = userAccountRepository.findById(manager.getId()).orElseThrow();

        assertThat(updated.getRole()).isEqualTo(Role.ADMIN);
        assertThat(updated.getTokenVersion()).isEqualTo(1L);

        assertThat(auditRecordRepository.findAll())
                .anyMatch(a -> "ACCOUNT_ROLE_CHANGED".equals(a.getAction())
                        && admin.getId().equals(a.getActorId())
                        && "trace-mgr-ok-1".equals(a.getTraceId()));
    }

    @Test
    void internalManagerAccountSummaryEnforcesLeastPrivilege() throws Exception {
        mockMvc.perform(get("/internal/accounts/managers/" + manager.getId())
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, "api-gateway")
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, gatewayKey))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/internal/accounts/managers/" + manager.getId())
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, "work-management-service")
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(manager.getId().toString()))
                .andExpect(jsonPath("$.role").value("MANAGER"))
                .andExpect(jsonPath("$.active").value(true));
    }

    private String login(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();

        Matcher matcher = ACCESS_TOKEN_PATTERN.matcher(result.getResponse().getContentAsString());
        assertThat(matcher.find()).isTrue();

        return matcher.group(1);
    }
}
