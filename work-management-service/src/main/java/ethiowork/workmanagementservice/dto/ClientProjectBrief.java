package ethiowork.workmanagementservice.dto;

import java.util.UUID;

import ethiowork.workmanagementservice.entity.Project;

public record ClientProjectBrief(UUID id, String name, String status, UUID managerId) {

    public static ClientProjectBrief from(Project project) {
        return new ClientProjectBrief(
                project.getId(),
                project.getName(),
                project.getStatus().name(),
                project.getManagerId()
        );
    }
}