package ethiowork.workmanagementservice.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import ethiowork.workmanagementservice.entity.Client;
import ethiowork.workmanagementservice.entity.ClientStatus;

public record ClientResponse(
        UUID id,
        String name,
        String contactName,
        String contactEmail,
        String contactPhone,
        String contactAddress,
        ClientStatus status,
        List<ClientProjectBrief> projects,
        Instant createdAt,
        Instant updatedAt
) {
    public static ClientResponse from(Client client, List<ClientProjectBrief> projects) {
        return new ClientResponse(
                client.getId(),
                client.getName(),
                client.getContactName(),
                client.getContactEmail(),
                client.getContactPhone(),
                client.getContactAddress(),
                client.getStatus(),
                projects,
                client.getCreatedAt(),
                client.getUpdatedAt()
        );
    }
}
