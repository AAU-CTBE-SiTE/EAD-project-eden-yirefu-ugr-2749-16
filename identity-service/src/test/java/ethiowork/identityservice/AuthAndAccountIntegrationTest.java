package ethiowork.identityservice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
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

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UserAccount admin;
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
                .andExpect(jsonPath("$.content[0].email").value("dawit@ethiowork.test"));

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
                                  "email": "EMPLOYEE@ethiowork.test",
                                  "password": "TempPassword123!",
                                  "role": "EMPLOYEE"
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
    void roleChangeRevokesOldTokenAndNewTokenUsesUpdatedRole() throws Exception {
        String adminToken = loginAndExtractToken("admin@ethiowork.test", "AdminPass123!");
        String oldEmployeeToken = loginAndExtractToken("employee@ethiowork.test", "EmpPass123!");

        String employeeId = employee.getId().toString();

        mockMvc.perform(patch("/api/accounts/" + employeeId + "/role")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"MANAGER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MANAGER"));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + oldEmployeeToken))
                .andExpect(status().isUnauthorized());

        String newEmployeeToken = loginAndExtractToken(
                "employee@ethiowork.test", "EmpPass123!"
        );

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + newEmployeeToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MANAGER"));
    }
}
