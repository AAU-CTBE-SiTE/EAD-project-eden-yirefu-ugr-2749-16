package ethiowork.workmanagementservice.service;

import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ethiowork.workmanagementservice.dto.CreateEmployeeRequest;
import ethiowork.workmanagementservice.dto.EmployeeResponse;
import ethiowork.workmanagementservice.dto.UpdateEmployeeRequest;
import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.EmployeeProvisioningStatus;
import ethiowork.workmanagementservice.exception.DuplicateEmployeeEmailException;
import ethiowork.workmanagementservice.exception.EmployeeNotFoundException;
import ethiowork.workmanagementservice.exception.EmployeeOperationConflictException;
import ethiowork.workmanagementservice.exception.GlobalExceptionHandler;
import ethiowork.workmanagementservice.repository.EmployeeRepository;

@Service
public class EmployeeStateService {

    public record StatusSyncPreparation(
            boolean changed,
            UUID userId,
            EmployeeProvisioningStatus pendingStatus,
            EmployeeResponse snapshot
    ) {
    }

    private final EmployeeRepository employeeRepository;
    private final AuditService auditService;

    public EmployeeStateService(EmployeeRepository employeeRepository, AuditService auditService) {
        this.employeeRepository = employeeRepository;
        this.auditService = auditService;
    }

    @Transactional
    public EmployeeResponse createPendingRecord(CreateEmployeeRequest request) {
        return createPendingRecord(request, null);
    }

    @Transactional
    public EmployeeResponse createPendingRecord(CreateEmployeeRequest request, UUID actorId) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (employeeRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateEmployeeEmailException("An employee with this email already exists.");
        }
        Employee employee = new Employee(
                UUID.randomUUID(),
                request.fullName().trim(),
                normalizedEmail,
                request.position().trim(),
                normalizeOptional(request.contactPhone()),
                normalizeOptional(request.contactAddress())
        );
        try {
            Employee saved = employeeRepository.saveAndFlush(employee);
            auditService.recordInCurrentTransaction(
                    actorId,
                    "EMPLOYEE_PROVISIONING_STARTED",
                    "EMPLOYEE",
                    saved.getId(),
                    "status=IDENTITY_PENDING"
            );
            return EmployeeResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            if (GlobalExceptionHandler.isDuplicateEmailConstraintViolation(ex)) {
                throw new DuplicateEmployeeEmailException("An employee with this email already exists.");
            }
            throw ex;
        }
    }

    @Transactional
    public void deletePendingRecordOnDefinitiveConflict(UUID employeeId) {
        employeeRepository.findByIdForUpdate(employeeId).ifPresent(employee -> {
            if (employee.getProvisioningStatus() == EmployeeProvisioningStatus.IDENTITY_PENDING
                    && employee.getUserId() == null) {
                employeeRepository.delete(employee);
            }
        });
    }

    @Transactional
    public void recordIdentityUnavailable(UUID employeeId, String errorCode) {
        employeeRepository.findByIdForUpdate(employeeId).ifPresent(employee -> {
            if (employee.getProvisioningStatus() == EmployeeProvisioningStatus.IDENTITY_PENDING) {
                employee.setLastSyncError(errorCode);
                employeeRepository.save(employee);
            }
        });
    }

    @Transactional
    public EmployeeResponse linkUserAndMarkActivationPending(UUID employeeId, UUID userId) {
        Employee employee = findForUpdate(employeeId);
        if (employee.getProvisioningStatus() == EmployeeProvisioningStatus.IDENTITY_PENDING) {
            employee.setUserId(userId);
            employee.setProvisioningStatus(EmployeeProvisioningStatus.ACTIVATION_PENDING);
            employee.setActive(false);
            employee.setLastSyncError(null);
            return EmployeeResponse.from(employeeRepository.saveAndFlush(employee));
        }
        return EmployeeResponse.from(employee);
    }

    @Transactional
    public void recordActivationUnavailable(UUID employeeId, String errorCode) {
        employeeRepository.findByIdForUpdate(employeeId).ifPresent(employee -> {
            if (employee.getProvisioningStatus() == EmployeeProvisioningStatus.ACTIVATION_PENDING) {
                employee.setLastSyncError(errorCode);
                employeeRepository.save(employee);
            }
        });
    }

    @Transactional
    public EmployeeResponse markActive(UUID employeeId) {
        return markActive(employeeId, null);
    }

    @Transactional
    public EmployeeResponse markActive(UUID employeeId, UUID actorId) {
        Employee employee = findForUpdate(employeeId);
        if (employee.getProvisioningStatus() == EmployeeProvisioningStatus.ACTIVATION_PENDING) {
            employee.setProvisioningStatus(EmployeeProvisioningStatus.ACTIVE);
            employee.setActive(true);
            employee.setLastSyncError(null);
            Employee saved = employeeRepository.saveAndFlush(employee);
            auditService.recordInCurrentTransaction(
                    actorId,
                    "EMPLOYEE_ACTIVATED",
                    "EMPLOYEE",
                    saved.getId(),
                    "userId=" + saved.getUserId()
            );
            return EmployeeResponse.from(saved);
        }
        return EmployeeResponse.from(employee);
    }

    @Transactional
    public StatusSyncPreparation prepareStatusSync(UUID employeeId, boolean targetActive) {
        Employee employee = findForUpdate(employeeId);
        EmployeeProvisioningStatus status = employee.getProvisioningStatus();
        if (status == EmployeeProvisioningStatus.IDENTITY_PENDING
                || status == EmployeeProvisioningStatus.ACTIVATION_PENDING
                || employee.getUserId() == null) {
            throw new EmployeeOperationConflictException(
                    "Cannot change active status until employee account provisioning is complete."
            );
        }
        if (status == EmployeeProvisioningStatus.DEACTIVATION_SYNC_PENDING
                || status == EmployeeProvisioningStatus.REACTIVATION_SYNC_PENDING) {
            throw new EmployeeOperationConflictException(
                    "An employee status synchronization is already pending. Retry the existing operation before requesting another status change."
            );
        }
        if (targetActive && status == EmployeeProvisioningStatus.ACTIVE) {
            return new StatusSyncPreparation(false, employee.getUserId(), null, EmployeeResponse.from(employee));
        }
        if (!targetActive && status == EmployeeProvisioningStatus.DEACTIVATED) {
            return new StatusSyncPreparation(false, employee.getUserId(), null, EmployeeResponse.from(employee));
        }
        EmployeeProvisioningStatus pendingStatus = targetActive
                ? EmployeeProvisioningStatus.REACTIVATION_SYNC_PENDING
                : EmployeeProvisioningStatus.DEACTIVATION_SYNC_PENDING;
        employee.setActive(targetActive);
        employee.setProvisioningStatus(pendingStatus);
        employee.setLastSyncError(null);
        Employee saved = employeeRepository.saveAndFlush(employee);
        return new StatusSyncPreparation(true, saved.getUserId(), pendingStatus, EmployeeResponse.from(saved));
    }

    @Transactional
    public EmployeeResponse markStatusSynced(
            UUID employeeId,
            boolean targetActive,
            EmployeeProvisioningStatus expectedPendingStatus
    ) {
        return markStatusSynced(employeeId, targetActive, expectedPendingStatus, null);
    }

    @Transactional
    public EmployeeResponse markStatusSynced(
            UUID employeeId,
            boolean targetActive,
            EmployeeProvisioningStatus expectedPendingStatus,
            UUID actorId
    ) {
        Employee employee = findForUpdate(employeeId);
        if (employee.getProvisioningStatus() == expectedPendingStatus) {
            employee.setActive(targetActive);
            employee.setProvisioningStatus(
                    targetActive ? EmployeeProvisioningStatus.ACTIVE : EmployeeProvisioningStatus.DEACTIVATED
            );
            employee.setLastSyncError(null);
            Employee saved = employeeRepository.saveAndFlush(employee);
            // Note: OI-10 remains open; task/membership cleanup on deactivation is intentionally NOT performed.
            auditService.recordInCurrentTransaction(
                    actorId,
                    targetActive ? "EMPLOYEE_REACTIVATED" : "EMPLOYEE_DEACTIVATED",
                    "EMPLOYEE",
                    saved.getId(),
                    "active=" + targetActive
            );
            return EmployeeResponse.from(saved);
        }
        return EmployeeResponse.from(employee);
    }

    @Transactional
    public void recordStatusSyncFailure(
            UUID employeeId,
            EmployeeProvisioningStatus expectedPendingStatus,
            String errorCode
    ) {
        employeeRepository.findByIdForUpdate(employeeId).ifPresent(employee -> {
            if (employee.getProvisioningStatus() == expectedPendingStatus) {
                employee.setLastSyncError(errorCode);
                employeeRepository.save(employee);
            }
        });
    }

    @Transactional
    public EmployeeResponse updateDetailsLocal(UUID employeeId, UpdateEmployeeRequest request) {
        return updateDetailsLocal(employeeId, request, null);
    }

    @Transactional
    public EmployeeResponse updateDetailsLocal(UUID employeeId, UpdateEmployeeRequest request, UUID actorId) {
        Employee employee = findForUpdate(employeeId);
        String trimmedName = request.fullName().trim();
        boolean nameChanged = !trimmedName.equals(employee.getFullName());
        employee.setFullName(trimmedName);
        employee.setPosition(request.position().trim());
        employee.setContactPhone(normalizeOptional(request.contactPhone()));
        employee.setContactAddress(normalizeOptional(request.contactAddress()));
        if (nameChanged && employee.getUserId() != null) {
            employee.setNameSyncPending(true);
        }
        Employee saved = employeeRepository.saveAndFlush(employee);
        auditService.recordInCurrentTransaction(
                actorId,
                "EMPLOYEE_UPDATED",
                "EMPLOYEE",
                saved.getId(),
                "nameChanged=" + nameChanged
        );
        return EmployeeResponse.from(saved);
    }

    @Transactional
    public EmployeeResponse markNameSynced(UUID employeeId, String syncedFullName) {
        Employee employee = findForUpdate(employeeId);
        if (employee.getFullName().equals(syncedFullName)) {
            employee.setNameSyncPending(false);
            if ("NAME_SYNC_UNAVAILABLE".equals(employee.getLastSyncError())) {
                employee.setLastSyncError(null);
            }
            return EmployeeResponse.from(employeeRepository.saveAndFlush(employee));
        }
        return EmployeeResponse.from(employee);
    }

    @Transactional
    public EmployeeResponse recordNameSyncFailure(UUID employeeId) {
        Employee employee = findForUpdate(employeeId);
        employee.setNameSyncPending(true);
        if (employee.getProvisioningStatus() == EmployeeProvisioningStatus.ACTIVE
                || employee.getProvisioningStatus() == EmployeeProvisioningStatus.DEACTIVATED) {
            employee.setLastSyncError("NAME_SYNC_UNAVAILABLE");
        }
        return EmployeeResponse.from(employeeRepository.saveAndFlush(employee));
    }

    @Transactional(readOnly = true)
    public EmployeeResponse getEmployeeById(UUID employeeId) {
        return EmployeeResponse.from(findEmployee(employeeId));
    }

    @Transactional(readOnly = true)
    public EmployeeResponse getEmployeeByUserId(UUID userId) {
        Employee employee = employeeRepository.findByUserId(userId)
                .orElseThrow(() -> new EmployeeNotFoundException("Employee profile not found."));
        return EmployeeResponse.from(employee);
    }

    private Employee findEmployee(UUID employeeId) {
        return employeeRepository.findById(employeeId)
                .orElseThrow(() -> new EmployeeNotFoundException("Employee not found."));
    }

    private Employee findForUpdate(UUID employeeId) {
        return employeeRepository.findByIdForUpdate(employeeId)
                .orElseThrow(() -> new EmployeeNotFoundException("Employee not found."));
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
