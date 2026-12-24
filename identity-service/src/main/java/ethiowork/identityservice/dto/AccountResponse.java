package ethiowork.identityservice.dto;

import java.time.Instant;
import java.util.UUID;

import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;


public record AccountResponse(
        UUID id,
        String fullName,
        String email,
        Role role,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
    public static AccountResponse from(UserAccount account) {
        return new AccountResponse(
                account.getId(),
                account.getFullName(),
                account.getEmail(),
                account.getRole(),
                account.isActive(),
                account.getCreatedAt(),
                account.getUpdatedAt()
        );
    }
}
