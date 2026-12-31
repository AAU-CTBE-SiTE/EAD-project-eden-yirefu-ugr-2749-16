package ethiowork.workmanagementservice.exception;

import java.util.UUID;

import ethiowork.workmanagementservice.entity.EmployeeProvisioningStatus;

public class IdentitySyncException extends RuntimeException {

    private final UUID employeeId;
    private final EmployeeProvisioningStatus provisioningStatus;

    public IdentitySyncException(
            String message,
            UUID employeeId,
            EmployeeProvisioningStatus provisioningStatus
    ) {
        super(message);
        this.employeeId = employeeId;
        this.provisioningStatus = provisioningStatus;
    }

    public UUID getEmployeeId() {
        return employeeId;
    }

    public EmployeeProvisioningStatus getProvisioningStatus() {
        return provisioningStatus;
    }
}
