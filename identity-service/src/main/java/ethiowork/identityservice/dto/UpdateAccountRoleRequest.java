package ethiowork.identityservice.dto;

import jakarta.validation.constraints.NotNull;

import ethiowork.identityservice.entity.Role;

public record UpdateAccountRoleRequest(
        @NotNull(message = "Role is required")
        Role role
) {
}
