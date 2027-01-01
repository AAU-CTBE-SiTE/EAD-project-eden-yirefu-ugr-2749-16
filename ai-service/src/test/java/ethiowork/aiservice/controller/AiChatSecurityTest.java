package ethiowork.aiservice.controller;

import java.time.Instant;

import ethiowork.aiservice.client.CallerContextResponse;
import ethiowork.aiservice.config.SecurityConfig;
import ethiowork.aiservice.service.AiChatService;
import ethiowork.aiservice.service.CallerContextService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = AiChatController.class,
        properties = {
                "app.jwt.secret=01234567890123456789012345678901",
                "app.jwt.issuer=ethiowork-identity-service",
                "app.work-management.base-url=http://localhost:8082"
        }
)
@Import({
        SecurityConfig.class,
        AiChatSecurityTest.SecurityTestConfig.class
})
class AiChatSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AiChatService aiChatService;

    @MockitoBean
    private CallerContextService callerContextService;

    @TestConfiguration(proxyBeanMethods = false)
    @EnableWebSecurity
    static class SecurityTestConfig {
    }

    @Test
    void chatWithoutTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/ai/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Show my dashboard"}
                                """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(aiChatService, callerContextService);
    }

    @Test
    void chatWithInvalidBearerTokenReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/ai/chat")
                        .header("Authorization", "Bearer invalid-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Show my dashboard"}
                                """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(aiChatService, callerContextService);
    }

    @Test
    void authenticatedChatRequestReturnsAiResponse() throws Exception {
        Jwt jwtToken = Jwt.withTokenValue("test-access-token")
                .header("alg", "none")
                .subject("test-user-id")
                .claim("role", "ADMIN")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        when(callerContextService.validateCaller(any(Jwt.class)))
                .thenReturn(new CallerContextResponse(
                        "test-user-id",
                        "admin@example.com",
                        "ADMIN"
                ));

        when(aiChatService.chat(
                eq("Show my dashboard"),
                eq("test-access-token"),
                eq("ADMIN")
        )).thenReturn("Your dashboard is ready.");

        mockMvc.perform(post("/api/ai/chat")
                        .with(jwt().jwt(jwtToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Show my dashboard"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response")
                        .value("Your dashboard is ready."));

        verify(callerContextService).validateCaller(any(Jwt.class));

        verify(aiChatService).chat(
                "Show my dashboard",
                "test-access-token",
                "ADMIN"
        );
    }
}