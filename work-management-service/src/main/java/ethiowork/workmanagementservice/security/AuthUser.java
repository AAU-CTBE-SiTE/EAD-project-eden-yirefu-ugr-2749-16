package ethiowork.workmanagementservice.security;

import java.util.UUID;

import org.springframework.security.oauth2.jwt.Jwt;

public record AuthUser(UUID userId, String role) {

    public static AuthUser from(Jwt jwt) {
        return new AuthUser(UUID.fromString(jwt.getSubject()), jwt.getClaimAsString("role"));
    }

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }

    public boolean isManager() {
        return "MANAGER".equals(role);
    }

    public boolean isEmployee() {
        return "EMPLOYEE".equals(role);
    }
}
