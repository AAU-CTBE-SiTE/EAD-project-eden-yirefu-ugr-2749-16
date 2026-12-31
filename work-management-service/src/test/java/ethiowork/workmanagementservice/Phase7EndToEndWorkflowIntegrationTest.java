package ethiowork.workmanagementservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.EmployeeProvisioningStatus;
import ethiowork.workmanagementservice.repository.AuditRecordRepository;
import ethiowork.workmanagementservice.repository.ClientRepository;
import ethiowork.workmanagementservice.repository.EmployeeRepository;
import ethiowork.workmanagementservice.repository.ManagerChangeReservationRepository;
import ethiowork.workmanagementservice.repository.ProjectMemberRepository;
import ethiowork.workmanagementservice.repository.ProjectRepository;
import ethiowork.workmanagementservice.repository.TaskRepository;
import ethiowork.workmanagementservice.repository.TimesheetRepository;
import ethiowork.workmanagementservice.security.InternalServiceKeyFilter;
import ethiowork.workmanagementservice.security.TokenVersionCache;
import ethiowork.workmanagementservice.security.TokenVersionEntry;
import ethiowork.workmanagementservice.security.TokenVersionSnapshotResponse;
import ethiowork.workmanagementservice.security.TraceIdFilter;

@SpringBootTest(properties = "spring.main.allow-bean-definition-overriding=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase7EndToEndWorkflowIntegrationTest {

    // Fixed clock: 2026-06-15 10:00:00 Africa/Addis_Ababa (UTC+3)
    private static final ZoneId ADDIS_ABABA = ZoneId.of("Africa/Addis_Ababa");
    private static final Instant FIXED_INSTANT = Instant.parse("2026-06-15T07:00:00Z");
    private static final LocalDate FIXED_TODAY = LocalDate.of(2026, 6, 15);
    private static final Pattern ID_PATTERN = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");

    @TestConfiguration
    static class FixedClockTestConfig {
        @Bean
        @Primary
        Clock fixedAddisClock() {
            return Clock.fixed(FIXED_INSTANT, ADDIS_ABABA);
        }
    }

    private record StubAccount(UUID id, String fullName, String role, boolean active) {
    }

    private static HttpServer identityStub;
    private static int identityPort;
    private static final Map<UUID, StubAccount> STUB_ACCOUNTS = new ConcurrentHashMap<>();

    @BeforeAll
    static void startIdentityStub() throws Exception {
        identityStub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        identityPort = identityStub.getAddress().getPort();
        identityStub.createContext("/internal/accounts/managers/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String idPart = path.substring(path.lastIndexOf('/') + 1);
            UUID userId = UUID.fromString(idPart);
            StubAccount account = STUB_ACCOUNTS.get(userId);
            if (account == null) {
                byte[] err = "{\"detail\":\"Not found\"}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(404, err.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(err);
                }
                return;
            }
            String json = "{\"id\":\"" + account.id() + "\",\"fullName\":\"" + account.fullName()
                    + "\",\"role\":\"" + account.role() + "\",\"active\":" + account.active() + "}";
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        identityStub.start();
    }

    @AfterAll
    static void stopIdentityStub() {
        if (identityStub != null) {
            identityStub.stop(0);
        }
    }

    @DynamicPropertySource
    static void configureIdentityUrl(DynamicPropertyRegistry registry) {
        registry.add("app.security.revocation.identity-base-url", () -> "http://127.0.0.1:" + identityPort);
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private TokenVersionCache tokenVersionCache;
    @Autowired private TimesheetRepository timesheetRepository;
    @Autowired private TaskRepository taskRepository;
    @Autowired private ProjectMemberRepository projectMemberRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private ClientRepository clientRepository;
    @Autowired private ManagerChangeReservationRepository reservationRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private AuditRecordRepository auditRecordRepository;

    @Value("${app.jwt.secret}") private String jwtSecret;
    @Value("${app.jwt.issuer}") private String jwtIssuer;
    @Value("${app.internal.identity-service-key}") private String identityInternalKey;

    private UUID adminId;
    private UUID manager1Id;
    private UUID manager2Id;
    private UUID emp1UserId;
    private UUID emp2UserId;
    private Employee emp1;
    private Employee emp2;
    private String adminToken;
    private String manager1Token;
    private String manager2Token;
    private String emp1Token;
    private String emp2Token;

    @BeforeEach
    void setUp() {
        timesheetRepository.deleteAll();
        taskRepository.deleteAll();
        projectMemberRepository.deleteAll();
        projectRepository.deleteAll();
        clientRepository.deleteAll();
        reservationRepository.deleteAll();
        employeeRepository.deleteAll();
        auditRecordRepository.deleteAll();
        STUB_ACCOUNTS.clear();

        adminId = UUID.randomUUID();
        manager1Id = UUID.randomUUID();
        manager2Id = UUID.randomUUID();
        emp1UserId = UUID.randomUUID();
        emp2UserId = UUID.randomUUID();

        STUB_ACCOUNTS.put(manager1Id, new StubAccount(manager1Id, "Manager One", "MANAGER", true));
        STUB_ACCOUNTS.put(manager2Id, new StubAccount(manager2Id, "Manager Two", "MANAGER", true));
        STUB_ACCOUNTS.put(emp1UserId, new StubAccount(emp1UserId, "Emp One", "EMPLOYEE", true));

        emp1 = createActiveEmployee(emp1UserId, "Emp One", "emp1@ethiowork.test");
        emp2 = createActiveEmployee(emp2UserId, "Emp Two", "emp2@ethiowork.test");

        adminToken = mintToken(adminId, "ADMIN", 1L);
        manager1Token = mintToken(manager1Id, "MANAGER", 1L);
        manager2Token = mintToken(manager2Id, "MANAGER", 1L);
        emp1Token = mintToken(emp1UserId, "EMPLOYEE", 1L);
        emp2Token = mintToken(emp2UserId, "EMPLOYEE", 1L);

        List<TokenVersionEntry> entries = List.of(
                new TokenVersionEntry(adminId, true, "ADMIN", 1L),
                new TokenVersionEntry(manager1Id, true, "MANAGER", 1L),
                new TokenVersionEntry(manager2Id, true, "MANAGER", 1L),
                new TokenVersionEntry(emp1UserId, true, "EMPLOYEE", 1L),
                new TokenVersionEntry(emp2UserId, true, "EMPLOYEE", 1L)
        );
        tokenVersionCache.publishSnapshot(
                new TokenVersionSnapshotResponse(Instant.now(), entries.size(), entries),
                System.nanoTime()
        );
    }

    @Test
    void fullPhase7LifecycleEnforcesScopingStateMachinesClockRulesAndAuditing() throws Exception {
        // 1. Task 7.3: Client creation, duplicate 409, and EMPLOYEE 403
        String clientId = extractId(mockMvc.perform(post("/api/clients")
                        .header("Authorization", "Bearer " + adminToken)
                        .header(TraceIdFilter.TRACE_ID_HEADER, "trace-e2e-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ethio Telecom\",\"contactName\":\"Sara\",\"contactEmail\":\"sara@example.com\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string(TraceIdFilter.TRACE_ID_HEADER, "trace-e2e-1"))
                .andReturn());

        mockMvc.perform(post("/api/clients")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"ethio telecom\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/clients")
                        .header("Authorization", "Bearer " + emp1Token))
                .andExpect(status().isForbidden());

        // 2. Task 7.4: Project creation rejects non-MANAGER; succeeds for active MANAGER
        mockMvc.perform(post("/api/projects")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Bad Mgr",
                                  "clientId": "%s",
                                  "managerId": "%s",
                                  "startDate": "2026-06-01",
                                  "endDate": "2026-06-30",
                                  "budget": 10000.00
                                }
                                """.formatted(clientId, emp1UserId)))
                .andExpect(status().isConflict());

        String projectId = extractId(mockMvc.perform(post("/api/projects")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Billing Modernization",
                                  "clientId": "%s",
                                  "managerId": "%s",
                                  "startDate": "2026-06-01",
                                  "endDate": "2026-06-30",
                                  "budget": 250000.00
                                }
                                """.formatted(clientId, manager1Id)))
                .andExpect(status().isCreated())
                .andReturn());

        // Manager 2 cannot see Manager 1's client or project
        mockMvc.perform(get("/api/clients")
                        .header("Authorization", "Bearer " + manager2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        mockMvc.perform(get("/api/projects/" + projectId)
                        .header("Authorization", "Bearer " + manager2Token))
                .andExpect(status().isForbidden());

        // Manager 1 sees the client for their managed project
        mockMvc.perform(get("/api/clients")
                        .header("Authorization", "Bearer " + manager1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(clientId));

        // 3. Task 7.5: Project members & MANAGER employee scoping
        mockMvc.perform(post("/api/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + manager1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeId\":\"" + emp1.getId() + "\"}"))
                .andExpect(status().isCreated());

        // Duplicate membership returns 409
        mockMvc.perform(post("/api/projects/" + projectId + "/members")
                        .header("Authorization", "Bearer " + manager1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeId\":\"" + emp1.getId() + "\"}"))
                .andExpect(status().isConflict());

        // Manager 1 sees emp1 (member) and gets 403 for emp2 (non-member)
        mockMvc.perform(get("/api/employees")
                        .header("Authorization", "Bearer " + manager1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(emp1.getId().toString()));

        mockMvc.perform(get("/api/employees/" + emp2.getId())
                        .header("Authorization", "Bearer " + manager1Token))
                .andExpect(status().isForbidden());

        // FR-CL-05: Employee sees clientName only (no clientId or budget)
        mockMvc.perform(get("/api/projects/" + projectId)
                        .header("Authorization", "Bearer " + emp1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clientName").value("Ethio Telecom"))
                .andExpect(jsonPath("$.clientId").doesNotExist())
                .andExpect(jsonPath("$.budget").doesNotExist());

        // 4. Task 7.6: Tasks (BR-02 ADMIN 403, overdue via fixed Clock, BR-08 state machine)
        mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "projectId": "%s",
                                  "title": "Blocked Admin Task",
                                  "deadline": "2026-06-20",
                                  "assigneeEmployeeId": "%s"
                                }
                                """.formatted(projectId, emp1.getId())))
                .andExpect(status().isForbidden());

        // Deadline before FIXED_TODAY (2026-06-15) => overdue = true
        String taskId = extractId(mockMvc.perform(post("/api/tasks")
                        .header("Authorization", "Bearer " + manager1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "projectId": "%s",
                                  "title": "Build Invoice API",
                                  "deadline": "2026-06-10",
                                  "assigneeEmployeeId": "%s"
                                }
                                """.formatted(projectId, emp1.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.overdue").value(true))
                .andReturn());

        // BR-19: Cannot shrink project endDate before existing task deadline (2026-06-10)
        mockMvc.perform(patch("/api/projects/" + projectId + "/dates")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"startDate\":\"2026-06-01\",\"endDate\":\"2026-06-05\"}"))
                .andExpect(status().isConflict());

        // Invalid jump TODO -> IN_REVIEW rejected with 409
        mockMvc.perform(patch("/api/tasks/" + taskId + "/status")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_REVIEW\"}"))
                .andExpect(status().isConflict());

        // Valid transitions: TODO -> IN_PROGRESS -> IN_REVIEW -> RETURN -> IN_REVIEW -> APPROVE
        mockMvc.perform(patch("/api/tasks/" + taskId + "/status")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/tasks/" + taskId + "/status")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_REVIEW\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/tasks/" + taskId + "/return")
                        .header("Authorization", "Bearer " + manager1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feedback\":\"Add validation checks\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.reviewFeedback").value("Add validation checks"));

        mockMvc.perform(patch("/api/tasks/" + taskId + "/status")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_REVIEW\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/tasks/" + taskId + "/approve")
                        .header("Authorization", "Bearer " + manager1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.overdue").value(false));

        // 5. Task 7.7: Timesheets (future date rejected, BR-23 reassignment transfers approval!)
        mockMvc.perform(post("/api/timesheets")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "projectId": "%s",
                                  "taskId": "%s",
                                  "workDate": "%s",
                                  "hours": 4.50,
                                  "description": "Future entry"
                                }
                                """.formatted(projectId, taskId, FIXED_TODAY.plusDays(1))))
                .andExpect(status().isConflict());

        String tsId = extractId(mockMvc.perform(post("/api/timesheets")
                        .header("Authorization", "Bearer " + emp1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "projectId": "%s",
                                  "taskId": "%s",
                                  "workDate": "%s",
                                  "hours": 7.50,
                                  "description": "Completed invoice endpoint"
                                }
                                """.formatted(projectId, taskId, FIXED_TODAY)))
                .andExpect(status().isCreated())
                .andReturn());

        // Reassign project from manager1 to manager2 (BR-23)
        mockMvc.perform(patch("/api/projects/" + projectId + "/manager")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"managerId\":\"" + manager2Id + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managerId").value(manager2Id.toString()));

        // Former manager1 loses approval authority; new manager2 approves
        mockMvc.perform(post("/api/timesheets/" + tsId + "/approve")
                        .header("Authorization", "Bearer " + manager1Token))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/timesheets/" + tsId + "/approve")
                        .header("Authorization", "Bearer " + manager2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        // 6. Internal manager-change reservation blocks assigning manager2 or reopening completed project
        UUID reqId = UUID.randomUUID();
        mockMvc.perform(post("/internal/managers/" + manager2Id + "/change-requests")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, "identity-service")
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, identityInternalKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + reqId + "\",\"ttlSeconds\":300}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeProjects[0].id").value(projectId));

        // Retrying the same manager-change request is idempotent.
        mockMvc.perform(post("/internal/managers/" + manager2Id + "/change-requests")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, "identity-service")
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, identityInternalKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + reqId + "\",\"ttlSeconds\":300}"))
                .andExpect(status().isOk());

        // A manager cannot have two different active change reservations.
        mockMvc.perform(post("/internal/managers/" + manager2Id + "/change-requests")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, "identity-service")
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, identityInternalKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + UUID.randomUUID() + "\",\"ttlSeconds\":300}"))
                .andExpect(status().isConflict());

        // A request ID already owned by manager2 cannot be claimed by manager1.
        mockMvc.perform(post("/internal/managers/" + manager1Id + "/change-requests")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, "identity-service")
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, identityInternalKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"requestId\":\"" + reqId + "\",\"ttlSeconds\":300}"))
                .andExpect(status().isConflict());

        // Complete project, then attempt reopen while reservation active -> 409
        mockMvc.perform(patch("/api/projects/" + projectId + "/complete")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/projects/" + projectId + "/reopen")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        // Release reservation -> reopen succeeds
        mockMvc.perform(delete("/internal/managers/" + manager2Id + "/change-requests/" + reqId)
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, "identity-service")
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, identityInternalKey))
                .andExpect(status().isNoContent());

        mockMvc.perform(patch("/api/projects/" + projectId + "/reopen")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // 7. Task 7.8: Role-scoped dashboards
        mockMvc.perform(get("/api/dashboards/admin")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProjects").value(1))
                .andExpect(jsonPath("$.approvedHours").value(7.5));

        mockMvc.perform(get("/api/dashboards/manager")
                        .header("Authorization", "Bearer " + manager2Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.managedProjects").value(1))
                .andExpect(jsonPath("$.teamMembers").value(1));

        mockMvc.perform(get("/api/dashboards/employee")
                        .header("Authorization", "Bearer " + emp1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedTasks").value(1))
                .andExpect(jsonPath("$.approvedHours").value(7.5));

        // Cross-role dashboard access denied
        mockMvc.perform(get("/api/dashboards/admin")
                        .header("Authorization", "Bearer " + emp1Token))
                .andExpect(status().isForbidden());

        // 8. Audit records written atomically
        assertThat(auditRecordRepository.findAll())
                .extracting(a -> a.getAction())
                .contains(
                        "CLIENT_CREATED",
                        "PROJECT_CREATED",
                        "PROJECT_MEMBER_ADDED",
                        "TASK_CREATED",
                        "TASK_APPROVED",
                        "TIMESHEET_SUBMITTED",
                        "TIMESHEET_APPROVED",
                        "PROJECT_MANAGER_REASSIGNED",
                        "PROJECT_COMPLETED",
                        "PROJECT_REOPENED"
                );
    }

    private Employee createActiveEmployee(UUID userId, String fullName, String email) {
        Employee employee = new Employee(UUID.randomUUID(), fullName, email, "Engineer", null, null);
        employee.setUserId(userId);
        employee.setProvisioningStatus(EmployeeProvisioningStatus.ACTIVE);
        employee.setActive(true);
        return employeeRepository.saveAndFlush(employee);
    }

    private static String extractId(MvcResult result) throws Exception {
        Matcher matcher = ID_PATTERN.matcher(result.getResponse().getContentAsString());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private String mintToken(UUID userId, String role, long tokenVersion) {
        byte[] keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(keyBytes, "HmacSHA256")));
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtIssuer)
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(1800))
                .claim("role", role)
                .claim("tokenVersion", tokenVersion)
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
