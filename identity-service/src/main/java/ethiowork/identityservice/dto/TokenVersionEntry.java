package ethiowork.identityservice.dto;

import java.util.UUID;

import ethiowork.identityservice.entity.Role;

public record TokenVersionEntry(
        UUID id,
        boolean active,
        Role role,
        long tokenVersion
) {
}
