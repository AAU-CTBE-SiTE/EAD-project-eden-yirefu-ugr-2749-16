package ethiowork.workmanagementservice.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record AddProjectMemberRequest(
        @NotNull(message = "employeeId is required.")
        UUID employeeId
) {
}
