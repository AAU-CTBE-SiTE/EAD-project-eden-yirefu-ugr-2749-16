package ethiowork.workmanagementservice.dto;

import java.time.Instant;
import java.util.UUID;

import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.ProjectMember;

public record ProjectMemberResponse(
        UUID id,
        UUID projectId,
        UUID employeeId,
        String employeeFullName,
        String employeeEmail,
        String employeePosition,
        boolean employeeActive,
        UUID addedBy,
        Instant createdAt
) {
    public static ProjectMemberResponse from(ProjectMember member, Employee employee) {
        return new ProjectMemberResponse(
                member.getId(),
                member.getProjectId(),
                member.getEmployeeId(),
                employee != null ? employee.getFullName() : null,
                employee != null ? employee.getEmail() : null,
                employee != null ? employee.getPosition() : null,
                employee != null && employee.isActive(),
                member.getAddedBy(),
                member.getCreatedAt()
        );
    }
}
