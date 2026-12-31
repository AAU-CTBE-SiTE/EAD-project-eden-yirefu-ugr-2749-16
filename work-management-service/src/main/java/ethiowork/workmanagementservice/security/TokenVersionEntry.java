package ethiowork.workmanagementservice.security;

import java.util.UUID;

public record TokenVersionEntry(
        UUID id,
        Boolean active,
        String role,
        Long tokenVersion
) {
}
