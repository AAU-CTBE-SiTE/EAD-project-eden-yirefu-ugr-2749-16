package ethiowork.workmanagementservice.dto;

import java.util.List;
import java.util.UUID;

public record ManagerChangeCheckResponse(
        UUID requestId,
        UUID managerId,
        List<ActiveProjectSummary> activeProjects
) {
    public record ActiveProjectSummary(UUID id, String name) {
    }
}
