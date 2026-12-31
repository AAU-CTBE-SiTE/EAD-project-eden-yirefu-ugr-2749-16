package ethiowork.identityservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import ethiowork.identityservice.config.InternalSecurityProperties;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.repository.UserAccountRepository;
import ethiowork.identityservice.security.InternalServiceKeyFilter;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InternalEmployeeAccountIntegrationTest {

    private static final Pattern ID_PATTERN = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-fA-F\\-]+)\"");
    private static final Pattern ACCESS_TOKEN_PATTERN = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Value("${app.internal.gateway-service-key}")
    private String gatewayKey;

    @Value("${app.internal.work-management-service-key}")
    private String workManagementKey;

    private UserAccount admin;
    private UserAccount manager;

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
    }

    @Test
    void apiGatewayKeyIsForbiddenFromEmployeeProvisioningEndpoints() throws Exception {
        UUID requestId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        mockMvc.perform(post("/internal/accounts/employees")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.GATEWAY_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, gatewayKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provisioningRequestId": "%s",
                                  "fullName": "Test Employee",
                                  "email": "gw-denied@ethiowork.test",
                                  "password": "TempPassword123!"
                                }
                                """.formatted(requestId)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/internal/accounts/employees/by-request/" + requestId)
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.GATEWAY_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, gatewayKey))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/internal/accounts/employees/" + userId + "/complete-provisioning")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.GATEWAY_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, gatewayKey))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/internal/accounts/employees/" + userId + "/status")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.GATEWAY_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, gatewayKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/internal/accounts/employees/" + userId + "/details")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.GATEWAY_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, gatewayKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Updated Name\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void bearerJwtOnlyIsRejectedOnEmployeeProvisioningEndpoints() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@ethiowork.test\",\"password\":\"AdminPass123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Matcher matcher = ACCESS_TOKEN_PATTERN.matcher(loginResult.getResponse().getContentAsString());
        assertThat(matcher.find()).isTrue();
        String jwt = matcher.group(1);

        mockMvc.perform(post("/internal/accounts/employees")
                        .header("Authorization", "Bearer " + jwt)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provisioningRequestId": "%s",
                                  "fullName": "JWT Denied",
                                  "email": "jwt-denied@ethiowork.test",
                                  "password": "TempPassword123!"
                                }
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void provisionsIdempotentlyBlocksLoginUntilCompletedAndSyncsUpdatesAndDeactivation() throws Exception {
        UUID requestId = UUID.randomUUID();
        String payload = """
                {
                  "provisioningRequestId": "%s",
                  "fullName": "Selam Tadesse",
                  "email": "Selam@EthioWork.Test",
                  "password": "TempPassword123!"
                }
                """.formatted(requestId);

        // First call -> 201 Created, inactive PENDING_PROFILE
        MvcResult createResult = mockMvc.perform(post("/internal/accounts/employees")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("selam@ethiowork.test"))
                .andExpect(jsonPath("$.role").value("EMPLOYEE"))
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.provisioningState").value("PENDING_PROFILE"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();

        Matcher idMatcher = ID_PATTERN.matcher(createResult.getResponse().getContentAsString());
        assertThat(idMatcher.find()).isTrue();
        String employeeUserId = idMatcher.group(1);

        // Cannot log in while PENDING_PROFILE
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"selam@ethiowork.test\",\"password\":\"TempPassword123!\"}"))
                .andExpect(status().isUnauthorized());

        // Idempotent retry returns 200 OK with same ID
        mockMvc.perform(post("/internal/accounts/employees")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(employeeUserId));

        // Same requestId with different email -> 409
        mockMvc.perform(post("/internal/accounts/employees")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provisioningRequestId": "%s",
                                  "fullName": "Mismatch",
                                  "email": "mismatch@ethiowork.test",
                                  "password": "TempPassword123!"
                                }
                                """.formatted(requestId)))
                .andExpect(status().isConflict());

        // Duplicate email with new requestId -> 409
        mockMvc.perform(post("/internal/accounts/employees")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "provisioningRequestId": "%s",
                                  "fullName": "Duplicate",
                                  "email": "selam@ethiowork.test",
                                  "password": "TempPassword123!"
                                }
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isConflict());

        // Lookup by requestId -> 200; unknown -> 404
        mockMvc.perform(get("/internal/accounts/employees/by-request/" + requestId)
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(employeeUserId));

        mockMvc.perform(get("/internal/accounts/employees/by-request/" + UUID.randomUUID())
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey))
                .andExpect(status().isNotFound());

        // Cannot activate via status endpoint before complete-provisioning
        mockMvc.perform(patch("/internal/accounts/employees/" + employeeUserId + "/status")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isConflict());

        // Complete provisioning -> active = true, READY
        mockMvc.perform(patch("/internal/accounts/employees/" + employeeUserId + "/complete-provisioning")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.provisioningState").value("READY"));

        // Now employee can log in
        MvcResult empLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"selam@ethiowork.test\",\"password\":\"TempPassword123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Matcher empTokenMatcher = ACCESS_TOKEN_PATTERN.matcher(empLogin.getResponse().getContentAsString());
        assertThat(empTokenMatcher.find()).isTrue();
        String empToken = empTokenMatcher.group(1);

        // Update details updates fullName
        mockMvc.perform(patch("/internal/accounts/employees/" + employeeUserId + "/details")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Selam Bekele\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Selam Bekele"));

        // Deactivate revokes old token and blocks new login
        mockMvc.perform(patch("/internal/accounts/employees/" + employeeUserId + "/status")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"selam@ethiowork.test\",\"password\":\"TempPassword123!\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsNonEmployeeAccountsOnInternalEndpoints() throws Exception {
        mockMvc.perform(patch("/internal/accounts/employees/" + admin.getId() + "/status")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isConflict());

        mockMvc.perform(patch("/internal/accounts/employees/" + manager.getId() + "/details")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Blocked\"}"))
                .andExpect(status().isConflict());
    }
}
