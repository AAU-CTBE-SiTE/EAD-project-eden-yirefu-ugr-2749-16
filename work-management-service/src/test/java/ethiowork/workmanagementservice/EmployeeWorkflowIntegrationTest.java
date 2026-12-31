package ethiowork.workmanagementservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.EmployeeProvisioningStatus;
import ethiowork.workmanagementservice.repository.EmployeeRepository;
import ethiowork.workmanagementservice.repository.ProjectMemberRepository;
import ethiowork.workmanagementservice.repository.TaskRepository;
import ethiowork.workmanagementservice.repository.TimesheetRepository;
import ethiowork.workmanagementservice.security.TokenVersionCache;
import ethiowork.workmanagementservice.security.TokenVersionEntry;
import ethiowork.workmanagementservice.security.TokenVersionSnapshotResponse;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EmployeeWorkflowIntegrationTest {

    private static final Pattern ID_PATTERN = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-fA-F\\-]+)\"");
    private static final Pattern USER_ID_PATTERN = Pattern.compile("\"userId\"\\s*:\\s*\"([0-9a-fA-F\\-]+)\"");
    private static final Pattern REQ_ID_PATTERN = Pattern.compile("\"provisioningRequestId\"\\s*:\\s*\"([0-9a-fA-F\\-]+)\"");
    private static final Pattern FULL_NAME_PATTERN = Pattern.compile("\"fullName\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("\"email\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ACTIVE_PATTERN = Pattern.compile("\"active\"\\s*:\\s*(true|false)");

    private static final String EXPECTED_SERVICE_ID = "work-management-service";
    private static final String EXPECTED_SERVICE_KEY = "test-only-work-mgmt-internal-service-key-32bytes-min";

    private static final HttpServer IDENTITY_STUB;
    private static final Map<UUID, StubAccount> ACCOUNTS_BY_REQUEST = new ConcurrentHashMap<>();
    private static final Map<UUID, StubAccount> ACCOUNTS_BY_ID = new ConcurrentHashMap<>();

    private static final AtomicInteger CREATE_MODE = new AtomicInteger(0); // 0=ok, 1=503, 2=save-then-503, 3=409
    private static final AtomicBoolean COMPLETE_FAIL = new AtomicBoolean(false);
    private static final AtomicBoolean STATUS_FAIL = new AtomicBoolean(false);
    private static final AtomicBoolean DETAILS_FAIL = new AtomicBoolean(false);
    private static final AtomicInteger AUTH_FAILURES = new AtomicInteger(0);

    private static final class StubAccount {
        final UUID id;
        final UUID provisioningRequestId;
        volatile String fullName;
        final String email;
        volatile boolean active;
        volatile String provisioningState;

        StubAccount(UUID id, UUID provisioningRequestId, String fullName, String email) {
            this.id = id;
            this.provisioningRequestId = provisioningRequestId;
            this.fullName = fullName;
            this.email = email;
            this.active = false;
            this.provisioningState = "PENDING_PROFILE";
        }

        String toJson() {
            String now = Instant.now().toString();
            return "{"
                    + "\"id\":\"" + id + "\","
                    + "\"provisioningRequestId\":\"" + provisioningRequestId + "\","
                    + "\"fullName\":\"" + escapeJson(fullName) + "\","
                    + "\"email\":\"" + escapeJson(email) + "\","
                    + "\"role\":\"EMPLOYEE\","
                    + "\"active\":" + active + ","
                    + "\"provisioningState\":\"" + provisioningState + "\","
                    + "\"createdAt\":\"" + now + "\","
                    + "\"updatedAt\":\"" + now + "\""
                    + "}";
        }
    }

    static {
        try {
            IDENTITY_STUB = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            IDENTITY_STUB.createContext("/internal/accounts/employees", EmployeeWorkflowIntegrationTest::handleStubRequest);
            IDENTITY_STUB.start();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to start test Identity stub server.", ex);
        }
    }

    @DynamicPropertySource
    static void configureStubUrl(DynamicPropertyRegistry registry) {
        int port = IDENTITY_STUB.getAddress().getPort();
        registry.add("app.security.revocation.identity-base-url", () -> "http://127.0.0.1:" + port);
    }

    @AfterAll
    static void stopStubServer() {
        IDENTITY_STUB.stop(0);
    }

    private static void handleStubRequest(HttpExchange exchange) throws IOException {
        String serviceId = exchange.getRequestHeaders().getFirst("X-Service-Id");
        String serviceKey = exchange.getRequestHeaders().getFirst("X-Service-Key");
        if (!EXPECTED_SERVICE_ID.equals(serviceId) || !EXPECTED_SERVICE_KEY.equals(serviceKey)) {
            AUTH_FAILURES.incrementAndGet();
            sendJson(exchange, 401, "{\"title\":\"Unauthorized\",\"status\":401}");
            return;
        }

        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

        if ("POST".equals(method) && "/internal/accounts/employees".equals(path)) {
            int mode = CREATE_MODE.get();
            if (mode == 1) {
                sendJson(exchange, 503, "{\"title\":\"Unavailable\",\"status\":503}");
                return;
            }
            if (mode == 3) {
                sendJson(exchange, 409, "{\"title\":\"Email already exists\",\"status\":409}");
                return;
            }
            UUID reqId = UUID.fromString(extract(REQ_ID_PATTERN, body));
            String fullName = extract(FULL_NAME_PATTERN, body);
            String email = extract(EMAIL_PATTERN, body);
            StubAccount account = ACCOUNTS_BY_REQUEST.computeIfAbsent(reqId, key -> {
                StubAccount created = new StubAccount(UUID.randomUUID(), key, fullName, email);
                ACCOUNTS_BY_ID.put(created.id, created);
                return created;
            });
            if (mode == 2) {
                // Simulate dropped HTTP response after Identity committed the account!
                CREATE_MODE.set(0);
                sendJson(exchange, 503, "{\"title\":\"Dropped response\",\"status\":503}");
                return;
            }
            sendJson(exchange, 201, account.toJson());
            return;
        }

        if ("GET".equals(method) && path.startsWith("/internal/accounts/employees/by-request/")) {
            UUID reqId = UUID.fromString(path.substring("/internal/accounts/employees/by-request/".length()));
            StubAccount account = ACCOUNTS_BY_REQUEST.get(reqId);
            if (account == null) {
                sendJson(exchange, 404, "{\"title\":\"Not found\",\"status\":404}");
            } else {
                sendJson(exchange, 200, account.toJson());
            }
            return;
        }

        if ("PATCH".equals(method) && path.endsWith("/complete-provisioning")) {
            if (COMPLETE_FAIL.get()) {
                sendJson(exchange, 503, "{\"title\":\"Unavailable\",\"status\":503}");
                return;
            }
            UUID userId = UUID.fromString(path.substring("/internal/accounts/employees/".length(), path.length() - "/complete-provisioning".length()));
            StubAccount account = ACCOUNTS_BY_ID.get(userId);
            if (account == null) {
                sendJson(exchange, 404, "{\"title\":\"Not found\",\"status\":404}");
                return;
            }
            account.provisioningState = "READY";
            account.active = true;
            sendJson(exchange, 200, account.toJson());
            return;
        }

        if ("PATCH".equals(method) && path.endsWith("/status")) {
            if (STATUS_FAIL.get()) {
                sendJson(exchange, 503, "{\"title\":\"Unavailable\",\"status\":503}");
                return;
            }
            UUID userId = UUID.fromString(path.substring("/internal/accounts/employees/".length(), path.length() - "/status".length()));
            StubAccount account = ACCOUNTS_BY_ID.get(userId);
            if (account == null) {
                sendJson(exchange, 404, "{\"title\":\"Not found\",\"status\":404}");
                return;
            }
            boolean targetActive = Boolean.parseBoolean(extract(ACTIVE_PATTERN, body));
            if (targetActive && !"READY".equals(account.provisioningState)) {
                sendJson(exchange, 409, "{\"title\":\"Not ready\",\"status\":409}");
                return;
            }
            account.active = targetActive;
            sendJson(exchange, 200, account.toJson());
            return;
        }

        if ("PATCH".equals(method) && path.endsWith("/details")) {
            if (DETAILS_FAIL.get()) {
                sendJson(exchange, 503, "{\"title\":\"Unavailable\",\"status\":503}");
                return;
            }
            UUID userId = UUID.fromString(path.substring("/internal/accounts/employees/".length(), path.length() - "/details".length()));
            StubAccount account = ACCOUNTS_BY_ID.get(userId);
            if (account == null) {
                sendJson(exchange, 404, "{\"title\":\"Not found\",\"status\":404}");
                return;
            }
            account.fullName = extract(FULL_NAME_PATTERN, body);
            sendJson(exchange, 200, account.toJson());
            return;
        }

        sendJson(exchange, 404, "{\"title\":\"Not found\",\"status\":404}");
    }

    private static String extract(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        if (!matcher.find()) {
            throw new IllegalArgumentException("Pattern " + pattern + " not found in: " + text);
        }
        return matcher.group(1);
    }

    private static void sendJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private ProjectMemberRepository projectMemberRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private TimesheetRepository timesheetRepository;

    @Autowired
    private TokenVersionCache tokenVersionCache;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Value("${app.jwt.issuer}")
    private String jwtIssuer;

    private UUID adminUserId;
    private UUID managerUserId;
    private String adminToken;
    private String managerToken;

    @BeforeEach
    void setUp() {
        projectMemberRepository.deleteAll();
        taskRepository.deleteAll();
        timesheetRepository.deleteAll();
        employeeRepository.deleteAll();
        ACCOUNTS_BY_REQUEST.clear();
        ACCOUNTS_BY_ID.clear();
        CREATE_MODE.set(0);
        COMPLETE_FAIL.set(false);
        STATUS_FAIL.set(false);
        DETAILS_FAIL.set(false);
        AUTH_FAILURES.set(0);

        adminUserId = UUID.randomUUID();
        managerUserId = UUID.randomUUID();
        adminToken = mintToken(adminUserId, "ADMIN", 1L);
        managerToken = mintToken(managerUserId, "MANAGER", 1L);

        publishUsers(List.of(
                new TokenVersionEntry(adminUserId, true, "ADMIN", 1L),
                new TokenVersionEntry(managerUserId, true, "MANAGER", 1L)
        ));
    }

    private void publishUsers(List<TokenVersionEntry> entries) {
        tokenVersionCache.publishSnapshot(
                new TokenVersionSnapshotResponse(Instant.now(), entries.size(), entries),
                System.nanoTime()
        );
    }

    private String mintToken(UUID userId, String role, long tokenVersion) {
        SecretKeySpec key = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtIssuer)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(1800))
                .subject(userId.toString())
                .claim("email", role.toLowerCase() + "@ethiowork.test")
                .claim("role", role)
                .claim("tokenVersion", tokenVersion)
                .build();
        return encoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)
        ).getTokenValue();
    }

    @Test
    void createEmployeeHappyPathAndMeEndpoint() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Abebe Kebede",
                                  "email": "Abebe@EthioWork.Test",
                                  "password": "TempPassword123!",
                                  "position": "Backend Engineer",
                                  "contactPhone": "+251911000111",
                                  "contactAddress": "Addis Ababa"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("abebe@ethiowork.test"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.provisioningStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();

        assertThat(AUTH_FAILURES.get()).isZero();
        String userIdStr = extract(USER_ID_PATTERN, result.getResponse().getContentAsString());
        UUID employeeUserId = UUID.fromString(userIdStr);
        String employeeToken = mintToken(employeeUserId, "EMPLOYEE", 1L);

        publishUsers(List.of(
                new TokenVersionEntry(adminUserId, true, "ADMIN", 1L),
                new TokenVersionEntry(managerUserId, true, "MANAGER", 1L),
                new TokenVersionEntry(employeeUserId, true, "EMPLOYEE", 1L)
        ));

        mockMvc.perform(get("/api/employees/me")
                        .header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("abebe@ethiowork.test"))
                .andExpect(jsonPath("$.position").value("Backend Engineer"));

        // ADMIN and MANAGER cannot access employee self-profile endpoint
        mockMvc.perform(get("/api/employees/me")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/employees/me")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerAndEmployeeAreForbiddenFromAdminEmployeeRoutes() throws Exception {
        UUID anyId = UUID.randomUUID();
        UUID empUserId = UUID.randomUUID();
        String empToken = mintToken(empUserId, "EMPLOYEE", 1L);
        publishUsers(List.of(
                new TokenVersionEntry(adminUserId, true, "ADMIN", 1L),
                new TokenVersionEntry(managerUserId, true, "MANAGER", 1L),
                new TokenVersionEntry(empUserId, true, "EMPLOYEE", 1L)
        ));

        // Task 7.5: MANAGER can list only employees assigned to their projects (empty here); writes stay 403.
        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + managerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/employees/" + anyId)
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());

        for (String token : List.of(managerToken, empToken)) {
            mockMvc.perform(post("/api/employees")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "fullName": "Blocked",
                                      "email": "blocked@ethiowork.test",
                                      "password": "TempPassword123!",
                                      "position": "Analyst"
                                    }
                                    """))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/api/employees/" + anyId)
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"fullName\":\"X\",\"position\":\"Y\"}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(patch("/api/employees/" + anyId + "/status")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"active\":false}"))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/employees/" + anyId + "/retry")
                            .header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void identityUnavailableAtCreationLeavesIdentityPendingAndRetriesWithPassword() throws Exception {
        CREATE_MODE.set(1);

        MvcResult failed = mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Dawit Bekele",
                                  "email": "dawit@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "position": "QA Engineer"
                                }
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.provisioningStatus").value("IDENTITY_PENDING"))
                .andExpect(jsonPath("$.employeeId").exists())
                .andReturn();

        Employee saved = employeeRepository.findByEmailIgnoreCase("dawit@ethiowork.test").orElseThrow();
        assertThat(saved.getProvisioningStatus()).isEqualTo(EmployeeProvisioningStatus.IDENTITY_PENDING);
        assertThat(saved.isActive()).isFalse();
        assertThat(saved.getUserId()).isNull();
        assertThat(failed.getResponse().getContentAsString()).contains(saved.getId().toString());

        // Retry without password when Identity has no record -> 400
        mockMvc.perform(post("/api/employees/" + saved.getId() + "/retry")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isBadRequest());

        // Recover Identity and retry with password -> 200 ACTIVE
        CREATE_MODE.set(0);
        mockMvc.perform(post("/api/employees/" + saved.getId() + "/retry")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"TempPassword123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provisioningStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.userId").exists());
    }

    @Test
    void droppedResponseAfterIdentityCreateRecoversWithoutPassword() throws Exception {
        CREATE_MODE.set(2);

        mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Hanna Girma",
                                  "email": "hanna@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "position": "Designer"
                                }
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.provisioningStatus").value("IDENTITY_PENDING"));

        Employee pending = employeeRepository.findByEmailIgnoreCase("hanna@ethiowork.test").orElseThrow();
        assertThat(pending.getUserId()).isNull();

        // Retry with NO body (no password!) â€” recovers via GET /by-request/{id}
        mockMvc.perform(post("/api/employees/" + pending.getId() + "/retry")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provisioningStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.userId").exists());
    }

    @Test
    void definitiveIdentityConflictCleansUpPendingEmployee() throws Exception {
        CREATE_MODE.set(3);

        mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Conflict User",
                                  "email": "conflict@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "position": "Analyst"
                                }
                                """))
                .andExpect(status().isConflict());

        assertThat(employeeRepository.findByEmailIgnoreCase("conflict@ethiowork.test")).isEmpty();
    }

    @Test
    void activationFailureBlocksManualActivationAndRecoversOnRetry() throws Exception {
        COMPLETE_FAIL.set(true);

        mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Yonas Alemu",
                                  "email": "yonas@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "position": "DevOps Engineer"
                                }
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.provisioningStatus").value("ACTIVATION_PENDING"));

        Employee saved = employeeRepository.findByEmailIgnoreCase("yonas@ethiowork.test").orElseThrow();
        assertThat(saved.getUserId()).isNotNull();
        assertThat(saved.isActive()).isFalse();

        // Cannot manually activate while ACTIVATION_PENDING -> 409
        mockMvc.perform(patch("/api/employees/" + saved.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isConflict());

        // Retry completes activation without password
        COMPLETE_FAIL.set(false);
        mockMvc.perform(post("/api/employees/" + saved.getId() + "/retry")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provisioningStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void updateDetailsDeactivationFailureRecoveryAndReactivation() throws Exception {
        MvcResult createResult = mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Meron Tesfaye",
                                  "email": "meron@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "position": "Engineer"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String id = extract(ID_PATTERN, createResult.getResponse().getContentAsString());
        UUID userId = UUID.fromString(extract(USER_ID_PATTERN, createResult.getResponse().getContentAsString()));

        // Name sync fails transiently -> local update kept, nameSyncPending = true
        DETAILS_FAIL.set(true);
        mockMvc.perform(patch("/api/employees/" + id)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Meron Desta",
                                  "position": "Senior Engineer",
                                  "contactPhone": "+251922111222"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Meron Desta"))
                .andExpect(jsonPath("$.nameSyncPending").value(true))
                .andExpect(jsonPath("$.lastSyncError").value("NAME_SYNC_UNAVAILABLE"));

        // Retry clears nameSyncPending
        DETAILS_FAIL.set(false);
        mockMvc.perform(post("/api/employees/" + id + "/retry")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nameSyncPending").value(false));
        assertThat(ACCOUNTS_BY_ID.get(userId).fullName).isEqualTo("Meron Desta");

        // Deactivation sync fails -> 503 with DEACTIVATION_SYNC_PENDING
        STATUS_FAIL.set(true);
        mockMvc.perform(patch("/api/employees/" + id + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.provisioningStatus").value("DEACTIVATION_SYNC_PENDING"));

        // Opposite status change is rejected while deactivation synchronization is pending
        mockMvc.perform(patch("/api/employees/" + id + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isConflict());

        // Retry finishes deactivation
        STATUS_FAIL.set(false);
        mockMvc.perform(post("/api/employees/" + id + "/retry")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provisioningStatus").value("DEACTIVATED"))
                .andExpect(jsonPath("$.active").value(false));
        assertThat(ACCOUNTS_BY_ID.get(userId).active).isFalse();

        // Reactivation synchronization fails and remains pending
        STATUS_FAIL.set(true);
        mockMvc.perform(patch("/api/employees/" + id + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.provisioningStatus").value("REACTIVATION_SYNC_PENDING"));

        // Opposite status change is rejected while reactivation synchronization is pending
        mockMvc.perform(patch("/api/employees/" + id + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isConflict());

        // Retry completes reactivation
        STATUS_FAIL.set(false);
        mockMvc.perform(post("/api/employees/" + id + "/retry")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provisioningStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.active").value(true));
        assertThat(ACCOUNTS_BY_ID.get(userId).active).isTrue();

        // Reactivate succeeds cleanly
        mockMvc.perform(patch("/api/employees/" + id + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provisioningStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.active").value(true));
        assertThat(ACCOUNTS_BY_ID.get(userId).active).isTrue();
    }

    @Test
    void searchFilterPaginationWildcardEscapingSortAllowlistAndDuplicateEmail() throws Exception {
        mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Biniyam Assefa",
                                  "email": "biniyam@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "position": "Frontend Engineer"
                                }
                                """))
                .andExpect(status().isCreated());

        // Duplicate email -> 409
        mockMvc.perform(post("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Biniyam Two",
                                  "email": "BINIYAM@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "position": "Engineer"
                                }
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("search", "frontend")
                        .param("active", "true")
                        .param("provisioningStatus", "ACTIVE")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].email").value("biniyam@ethiowork.test"));

        // Literal '%' must be escaped and match zero rows
        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("search", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        // Unsupported sort property -> 400
        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("sort", "nonExistentField,asc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void staleRevocationSnapshotFailsClosedOnEmployeeEndpoints() throws Exception {
        @SuppressWarnings("unchecked")
        AtomicReference<Object> ref = (AtomicReference<Object>) ReflectionTestUtils.getField(tokenVersionCache, "currentSnapshot");
        assertThat(ref).isNotNull();
        ref.set(null);

        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isServiceUnavailable());
    }
}
