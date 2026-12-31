package ethiowork.workmanagementservice.dto;

import java.time.Instant;
import java.util.UUID;

import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.EmployeeProvisioningStatus;

public record EmployeeResponse(
        UUID id,
        UUID userId,
        UUID provisioningRequestId,
        String fullName,
        String email,
        String position,
        String contactPhone,
        String contactAddress,
        boolean active,
        EmployeeProvisioningStatus provisioningStatus,
        String lastSyncError,
        boolean nameSyncPending,
        Instant createdAt,
        Instant updatedAt
) {
    public static EmployeeResponse from(Employee employee) {
        return new EmployeeResponse(
                employee.getId(),
                employee.getUserId(),
                employee.getProvisioningRequestId(),
                employee.getFullName(),
                employee.getEmail(),
                employee.getPosition(),
                employee.getContactPhone(),
                employee.getContactAddress(),
                employee.isActive(),
                employee.getProvisioningStatus(),
                employee.getLastSyncError(),
                employee.isNameSyncPending(),
                employee.getCreatedAt(),
                employee.getUpdatedAt()
        );
    }
}
