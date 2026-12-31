package ethiowork.identityservice.dto;

import java.time.Instant;
import java.util.UUID;

import ethiowork.identityservice.entity.ProvisioningState;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;

public record EmployeeAccountInternalResponse(
        UUID id,
        UUID provisioningRequestId,
        String fullName,
        String email,
        Role role,
        boolean active,
        ProvisioningState provisioningState,
        Instant createdAt,
        Instant updatedAt
) {
    public static EmployeeAccountInternalResponse from(UserAccount account) {
        return new EmployeeAccountInternalResponse(
                account.getId(),
                account.getProvisioningRequestId(),
                account.getFullName(),
                account.getEmail(),
                account.getRole(),
                account.isActive(),
                account.getProvisioningState(),
                account.getCreatedAt(),
                account.getUpdatedAt()
        );
    }
}
