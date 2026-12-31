package ethiowork.workmanagementservice.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record ReassignProjectManagerRequest(
        @NotNull(message = "managerId is required.")
        UUID managerId
) {
}
