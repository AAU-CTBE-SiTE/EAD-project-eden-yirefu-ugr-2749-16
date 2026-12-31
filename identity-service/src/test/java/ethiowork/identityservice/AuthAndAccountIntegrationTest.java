package ethiowork.identityservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.repository.UserAccountRepository;


@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthAndAccountIntegrationTest {

    private static final Pattern ACCESS_TOKEN_PATTERN = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ID_PATTERN = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");

    private static HttpServer wmStubServer;
    private static int wmStubPort;

    @BeforeAll
    static void startStubServer() throws Exception {
        wmStubServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        wmStubPort = wmStubServer.getAddress().getPort();
        wmStubServer.createContext("/internal/managers/", exchange -> {
            if ("DELETE".equals(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(204, -1);
                exchange.close();
                return;
            }
            String reqBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String path = exchange.getRequestURI().getPath();
            String[] parts = path.split("/");
            String managerId = parts.length > 3 ? parts[3] : "";
            Matcher m = Pattern.compile("\"requestId\"\\s*:\\s*\"([^\"]+)\"").matcher(reqBody);
            String requestId = m.find() ? m.group(1) : java.util.UUID.randomUUID().toString();
            String resp = "{\"requestId\":\"" + requestId + "\",\"managerId\":\"" + managerId + "\",\"activeProjects\":[]}";
            byte[] bytes = resp.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        wmStubServer.start();
    }

    @AfterAll
    static void stopStubServer() {
        if (wmStubServer != null) {
            wmStubServer.stop(0);
        }
    }

    @DynamicPropertySource
    static void registerWmStub(DynamicPropertyRegistry registry) {
        registry.add("app.work-management.base-url", () -> "http://127.0.0.1:" + wmStubPort);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    private UserAccount admin;
    private UserAccount manager;
    private UserAccount employee;

    @BeforeEach
    void resetDatabase() {
        userAccountRepository.deleteAll();
        admin = userAccountRepository.save(new UserAccount(
                "Admin User",
                "admin@ethiowork.test",
                passwordEncoder.encode("AdminPass123!"),
                Role.ADMIN,
                true
        ));
        manager = userAccountRepository.save(new UserAccount(
                "Manager User",
                "manager@ethiowork.test",
                passwordEncoder.encode("ManagerPass123!"),
                Role.MANAGER,
                true
        ));
        employee = userAccountRepository.save(new UserAccount(
                "Employee User",
                "employee@ethiowork.test",
                passwordEncoder.encode("EmpPass123!"),
                Role.EMPLOYEE,
                true
        ));
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andReturn();

        Matcher matcher = ACCESS_TOKEN_PATTERN.matcher(result.getResponse().getContentAsString());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    @Test
    void loginAndMeWorkForValidUser() throws Exception {
        String token = loginAndExtractToken("admin@ethiowork.test", "AdminPass123!");

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@ethiowork.test"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void invalidCredentialsReturn401() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@ethiowork.test\",\"password\":\"WrongPass!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password."));
    }

    @Test
    void unauthenticatedMeReturns401() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wrongIssuerJwtReturns401() throws Exception {
        SecretKeySpec key = new SecretKeySpec(jwtSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("wrong-issuer")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(1800))
                .subject(admin.getId().toString())
                .claim("email", admin.getEmail())
                .claim("role", admin.getRole().name())
                .claim("tokenVersion", admin.getTokenVersion())
                .build();

        String wrongIssuerToken = encoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)
        ).getTokenValue();

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + wrongIssuerToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void actuatorHealthLivenessAndReadinessArePermitted() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/health/readiness"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void adminCanCreateFilterAndDeactivateAccount() throws Exception {
        String adminToken = loginAndExtractToken("admin@ethiowork.test", "AdminPass123!");

        MvcResult createResult = mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Dawit Bekele",
                                  "email": "dawit@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "role": "MANAGER"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("dawit@ethiowork.test"))
                .andExpect(jsonPath("$.role").value("MANAGER"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();

        Matcher idMatcher = ID_PATTERN.matcher(createResult.getResponse().getContentAsString());
        assertThat(idMatcher.find()).isTrue();
        String dawitId = idMatcher.group(1);

        // Filter by role and active status
        mockMvc.perform(get("/api/accounts")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("role", "MANAGER")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.email == 'dawit@ethiowork.test')]").exists());

        // Obtain token before deactivation, then deactivate account
        String dawitToken = loginAndExtractToken("dawit@ethiowork.test", "TempPassword123!");

        mockMvc.perform(patch("/api/accounts/" + dawitId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        // Deactivated account cannot log in again
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"dawit@ethiowork.test\",\"password\":\"TempPassword123!\"}"))
                .andExpect(status().isUnauthorized());

        // /api/auth/me also blocks already-issued token for deactivated user
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + dawitToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void nonAdminCannotCreateAccountOrListAccounts() throws Exception {
        String employeeToken = loginAndExtractToken("employee@ethiowork.test", "EmpPass123!");

        mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + employeeToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Unauthorized User",
                                  "email": "nope@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "role": "EMPLOYEE"
                                }
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/accounts")
                        .header("Authorization", "Bearer " + employeeToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void duplicateEmailReturns409() throws Exception {
        String adminToken = loginAndExtractToken("admin@ethiowork.test", "AdminPass123!");

        mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Duplicate Employee",
                                  "email": "MANAGER@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "role": "MANAGER"
                                }
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidCreateAccountPayloadReturns400() throws Exception {
        String adminToken = loginAndExtractToken("admin@ethiowork.test", "AdminPass123!");

        mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "",
                                  "email": "not-an-email",
                                  "password": "short",
                                  "role": "EMPLOYEE"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    @Test
    void statusChangeRevokesOldTokenEvenAfterAccountIsReactivated() throws Exception {
        String adminToken = loginAndExtractToken("admin@ethiowork.test", "AdminPass123!");
        String oldEmployeeToken = loginAndExtractToken("employee@ethiowork.test", "EmpPass123!");

        String employeeId = employee.getId().toString();

        mockMvc.perform(patch("/api/accounts/" + employeeId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(patch("/api/accounts/" + employeeId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + oldEmployeeToken))
                .andExpect(status().isUnauthorized());

        String newEmployeeToken = loginAndExtractToken(
                "employee@ethiowork.test", "EmpPass123!"
        );

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + newEmployeeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("EMPLOYEE"));
    }

    @Test
    void roleChangeBetweenManagerAndAdminRevokesOldTokenAndUsesUpdatedRole() throws Exception {
        String adminToken = loginAndExtractToken("admin@ethiowork.test", "AdminPass123!");
        String oldManagerToken = loginAndExtractToken("manager@ethiowork.test", "ManagerPass123!");

        String managerId = manager.getId().toString();

        mockMvc.perform(patch("/api/accounts/" + managerId + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + oldManagerToken))
                .andExpect(status().isUnauthorized());

        String promotedToken = loginAndExtractToken(
                "manager@ethiowork.test", "ManagerPass123!"
        );

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + promotedToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        // Demote back to MANAGER (another active ADMIN remains)
        mockMvc.perform(patch("/api/accounts/" + managerId + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"MANAGER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MANAGER"));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + promotedToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void roleConversionsInvolvingEmployeeAreRejectedUnderBr18() throws Exception {
        String adminToken = loginAndExtractToken("admin@ethiowork.test", "AdminPass123!");

        mockMvc.perform(patch("/api/accounts/" + employee.getId() + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"MANAGER\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Role change not permitted"));

        mockMvc.perform(patch("/api/accounts/" + employee.getId() + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Role change not permitted"));

        mockMvc.perform(patch("/api/accounts/" + manager.getId() + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"EMPLOYEE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Role change not permitted"));

        mockMvc.perform(patch("/api/accounts/" + admin.getId() + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"EMPLOYEE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Role change not permitted"));
    }

    @Test
    void publicAccountCreationRejectsEmployeeRole() throws Exception {
        String adminToken = loginAndExtractToken("admin@ethiowork.test", "AdminPass123!");

        mockMvc.perform(post("/api/accounts")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Direct Employee",
                                  "email": "direct-emp@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "role": "EMPLOYEE"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Operation not permitted"));
    }

    @Test
    void publicStatusUpdateRejectsActivatingPendingProfileEmployee() throws Exception {
        String adminToken = loginAndExtractToken("admin@ethiowork.test", "AdminPass123!");
        UserAccount pending = userAccountRepository.save(UserAccount.pendingEmployee(
                "Pending User",
                "pending-emp@ethiowork.test",
                passwordEncoder.encode("EmpPass123!"),
                java.util.UUID.randomUUID()
        ));

        mockMvc.perform(patch("/api/accounts/" + pending.getId() + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Operation not permitted"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"pending-emp@ethiowork.test\",\"password\":\"EmpPass123!\"}"))
                .andExpect(status().isUnauthorized());
    }
}
