package ethiowork.aiservice.service;

import ethiowork.aiservice.client.CallerContextResponse;
import ethiowork.aiservice.client.WorkManagementClient;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CallerContextServiceTest {

    private final WorkManagementClient client =
            mock(WorkManagementClient.class);

    private final CallerContextService service =
            new CallerContextService(client);

    private Jwt createJwt(String userId, String role) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject(userId)
                .claim("role", role)
                .build();
    }

    @Test
    void shouldAcceptMatchingCallerContext() {
        Jwt jwt = createJwt("user-123", "EMPLOYEE");

        when(client.getCallerContext("test-token"))
                .thenReturn(new CallerContextResponse(
                        "user-123",
                        "employee@example.com",
                        "EMPLOYEE"
                ));

        CallerContextResponse result = service.validateCaller(jwt);

        assertEquals("user-123", result.userId());
        assertEquals("EMPLOYEE", result.role());
    }

    @Test
    void shouldRejectMissingJwt() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.validateCaller(null)
        );
    }

    @Test
    void shouldRejectMismatchedUserId() {
        Jwt jwt = createJwt("user-123", "EMPLOYEE");

        when(client.getCallerContext("test-token"))
                .thenReturn(new CallerContextResponse(
                        "different-user",
                        "employee@example.com",
                        "EMPLOYEE"
                ));

        assertThrows(
                IllegalStateException.class,
                () -> service.validateCaller(jwt)
        );
    }

    @Test
    void shouldRejectMismatchedRole() {
        Jwt jwt = createJwt("user-123", "EMPLOYEE");

        when(client.getCallerContext("test-token"))
                .thenReturn(new CallerContextResponse(
                        "user-123",
                        "employee@example.com",
                        "MANAGER"
                ));

        assertThrows(
                IllegalStateException.class,
                () -> service.validateCaller(jwt)
        );
    }
}