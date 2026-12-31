package ethiowork.workmanagementservice.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import ethiowork.workmanagementservice.entity.Project;
import ethiowork.workmanagementservice.entity.ProjectStatus;

public record ProjectResponse(
        UUID id,
        String name,
        String description,
        UUID clientId,
        String clientName,
        UUID managerId,
        ProjectStatus status,
        LocalDate startDate,
        LocalDate endDate,
        BigDecimal budget,
        UUID createdBy,
        Instant completedAt,
        Instant createdAt,
        Instant updatedAt
) {
    /**
     * Full projection for ADMIN and assigned MANAGER.
     */
    public static ProjectResponse fromFull(Project project, String clientName) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                project.getClientId(),
                clientName,
                project.getManagerId(),
                project.getStatus(),
                project.getStartDate(),
                project.getEndDate(),
                project.getBudget(),
                project.getCreatedBy(),
                project.getCompletedAt(),
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }

    /**
     * Reduced projection for EMPLOYEE (FR-CL-05): clientName only, no clientId or budget details.
     */
    public static ProjectResponse fromEmployeeView(Project project, String clientName) {
        return new ProjectResponse(
                project.getId(),
                project.getName(),
                project.getDescription(),
                null,
                clientName,
                project.getManagerId(),
                project.getStatus(),
                project.getStartDate(),
                project.getEndDate(),
                null,
                null,
                project.getCompletedAt(),
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }
}
