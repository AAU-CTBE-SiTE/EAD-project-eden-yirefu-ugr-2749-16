package ethiowork.identityservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import ethiowork.identityservice.config.JwtProperties;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.repository.UserAccountRepository;
import ethiowork.identityservice.security.InternalServiceKeyFilter;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class InternalSecurityIntegrationTest {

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

    @BeforeEach
    void resetDatabase() {
        userAccountRepository.deleteAll();
        userAccountRepository.save(new UserAccount(
                "Admin User",
                "admin@ethiowork.test",
                passwordEncoder.encode("AdminPass123!"),
                Role.ADMIN,
                true
        ));
        userAccountRepository.save(new UserAccount(
                "Employee User",
                "employee@ethiowork.test",
                passwordEncoder.encode("EmpPass123!"),
                Role.EMPLOYEE,
                false
        ));
    }

    @Test
    void gatewayKeyReturnsMinimalTokenVersionSnapshot() throws Exception {
        mockMvc.perform(get("/internal/security/token-versions")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.GATEWAY_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, gatewayKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedAt").exists())
                .andExpect(jsonPath("$.totalCount").value(2))
                .andExpect(jsonPath("$.accounts.length()").value(2))
                .andExpect(jsonPath("$.accounts[0].id").exists())
                .andExpect(jsonPath("$.accounts[0].active").exists())
                .andExpect(jsonPath("$.accounts[0].role").exists())
                .andExpect(jsonPath("$.accounts[0].tokenVersion").exists())
                .andExpect(jsonPath("$.accounts[0].email").doesNotExist())
                .andExpect(jsonPath("$.accounts[0].fullName").doesNotExist())
                .andExpect(jsonPath("$.accounts[0].passwordHash").doesNotExist());
    }

    @Test
    void workManagementKeyReturnsSnapshot() throws Exception {
        mockMvc.perform(get("/internal/security/token-versions")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(2));
    }

    @Test
    void rejectsMissingWrongOrCrossConsumerServiceKeys() throws Exception {
        mockMvc.perform(get("/internal/security/token-versions"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/security/token-versions")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.GATEWAY_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, "wrong-key-value-that-does-not-match"))
                .andExpect(status().isUnauthorized());

        // Cross-consumer key must be rejected
        mockMvc.perform(get("/internal/security/token-versions")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.GATEWAY_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, workManagementKey))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/security/token-versions")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID)
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, gatewayKey))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsUnknownServiceIdAndBearerJwtOnly() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@ethiowork.test\",\"password\":\"AdminPass123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Matcher matcher = ACCESS_TOKEN_PATTERN.matcher(loginResult.getResponse().getContentAsString());
        assertThat(matcher.find()).isTrue();
        String jwt = matcher.group(1);

        mockMvc.perform(get("/internal/security/token-versions")
                        .header("Authorization", "Bearer " + jwt))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/internal/security/token-versions")
                        .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, "unknown-service")
                        .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, gatewayKey))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsWeakReusedOrDuplicateInternalServiceKeysAtStartupValidation() {
        JwtProperties jwt = new JwtProperties(
                "jwt-secret-key-with-at-least-32-bytes-here",
                "ethiowork-test",
                1800
        );

        InternalSecurityProperties shortKey = new InternalSecurityProperties(
                "short",
                "work-management-key-with-at-least-32-bytes!"
        );
        assertThatThrownBy(() -> shortKey.validateAgainst(jwt))
                .isInstanceOf(IllegalStateException.class);

        InternalSecurityProperties reusesJwtSecret = new InternalSecurityProperties(
                jwt.secret(),
                "work-management-key-with-at-least-32-bytes!"
        );
        assertThatThrownBy(() -> reusesJwtSecret.validateAgainst(jwt))
                .isInstanceOf(IllegalStateException.class);

        InternalSecurityProperties duplicateConsumerKeys = new InternalSecurityProperties(
                "identical-internal-service-key-at-least-32-bytes",
                "identical-internal-service-key-at-least-32-bytes"
        );
        assertThatThrownBy(() -> duplicateConsumerKeys.validateAgainst(jwt))
                .isInstanceOf(IllegalStateException.class);
    }
}
