package ethiowork.identityservice.dto;

import java.util.UUID;

import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;

public record ManagerSummaryInternalResponse(
        UUID id,
        String fullName,
        Role role,
        boolean active
) {
    public static ManagerSummaryInternalResponse from(UserAccount account) {
        return new ManagerSummaryInternalResponse(
                account.getId(),
                account.getFullName(),
                account.getRole(),
                account.isActive()
        );
    }
}
