package ethiowork.workmanagementservice.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import ethiowork.workmanagementservice.client.IdentityAccountClient;
import ethiowork.workmanagementservice.client.IdentityAccountClient.IdentityAccountResponse;
import ethiowork.workmanagementservice.client.IdentityAccountClient.IdentityConflictException;
import ethiowork.workmanagementservice.client.IdentityAccountClient.IdentityUnavailableException;
import ethiowork.workmanagementservice.dto.CreateEmployeeRequest;
import ethiowork.workmanagementservice.dto.EmployeeResponse;
import ethiowork.workmanagementservice.dto.UpdateEmployeeRequest;
import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.EmployeeProvisioningStatus;
import ethiowork.workmanagementservice.exception.BusinessAccessDeniedException;
import ethiowork.workmanagementservice.exception.DuplicateEmployeeEmailException;
import ethiowork.workmanagementservice.exception.IdentitySyncException;
import ethiowork.workmanagementservice.repository.EmployeeRepository;
import ethiowork.workmanagementservice.repository.ProjectMemberRepository;
import ethiowork.workmanagementservice.security.AuthUser;
import ethiowork.workmanagementservice.service.EmployeeStateService.StatusSyncPreparation;

@Service
public class EmployeeService {

    private static final Logger log = LoggerFactory.getLogger(EmployeeService.class);
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_PROPERTIES = Set.of(
            "fullName",
            "email",
            "position",
            "active",
            "provisioningStatus",
            "createdAt",
            "updatedAt"
    );

    private final EmployeeStateService stateService;
    private final EmployeeRepository employeeRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final IdentityAccountClient identityAccountClient;

    public EmployeeService(
            EmployeeStateService stateService,
            EmployeeRepository employeeRepository,
            ProjectMemberRepository projectMemberRepository,
            IdentityAccountClient identityAccountClient
    ) {
        this.stateService = stateService;
        this.employeeRepository = employeeRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.identityAccountClient = identityAccountClient;
    }

    public EmployeeResponse createEmployee(CreateEmployeeRequest request) {
        return createEmployee(request, null);
    }

    public EmployeeResponse createEmployee(CreateEmployeeRequest request, UUID actorId) {
        EmployeeResponse pending = stateService.createPendingRecord(request, actorId);

        IdentityAccountResponse identityAccount;
        try {
            identityAccount = identityAccountClient.createEmployeeAccount(
                    pending.provisioningRequestId(),
                    pending.fullName(),
                    pending.email(),
                    request.password()
            );
        } catch (IdentityConflictException ex) {
            stateService.deletePendingRecordOnDefinitiveConflict(pending.id());
            throw new DuplicateEmployeeEmailException(
                    "An account with this email already exists in Identity Service."
            );
        } catch (IdentityUnavailableException ex) {
            log.warn("Identity account creation failed for employeeId={}: {}", pending.id(), ex.getMessage());
            stateService.recordIdentityUnavailable(pending.id(), "IDENTITY_UNAVAILABLE");
            throw new IdentitySyncException(
                    "Employee profile was saved as IDENTITY_PENDING because Identity Service was unavailable. Retry provisioning to complete setup.",
                    pending.id(),
                    EmployeeProvisioningStatus.IDENTITY_PENDING
            );
        }

        EmployeeResponse linked = stateService.linkUserAndMarkActivationPending(pending.id(), identityAccount.id());
        return completeActivationAndOptionalNameSync(linked, actorId);
    }

    public EmployeeResponse retryEmployee(UUID employeeId, String optionalPassword) {
        return retryEmployee(employeeId, optionalPassword, null);
    }

    public EmployeeResponse retryEmployee(UUID employeeId, String optionalPassword, UUID actorId) {
        EmployeeResponse current = stateService.getEmployeeById(employeeId);

        if (current.provisioningStatus() == EmployeeProvisioningStatus.IDENTITY_PENDING) {
            Optional<IdentityAccountResponse> existing;
            try {
                existing = identityAccountClient.findByProvisioningRequestId(current.provisioningRequestId(), current.email());
            } catch (IdentityUnavailableException ex) {
                stateService.recordIdentityUnavailable(current.id(), "IDENTITY_UNAVAILABLE");
                throw new IdentitySyncException(
                        "Identity Service is currently unavailable. Retry again shortly.",
                        current.id(),
                        EmployeeProvisioningStatus.IDENTITY_PENDING
                );
            }
            IdentityAccountResponse account;
            if (existing.isPresent()) {
                account = existing.get();
            } else {
                if (optionalPassword == null || optionalPassword.isBlank()) {
                    throw new IllegalArgumentException(
                            "Password is required to retry account creation because no linked Identity account exists yet."
                    );
                }
                try {
                    account = identityAccountClient.createEmployeeAccount(
                            current.provisioningRequestId(),
                            current.fullName(),
                            current.email(),
                            optionalPassword
                    );
                } catch (IdentityConflictException ex) {
                    stateService.deletePendingRecordOnDefinitiveConflict(current.id());
                    throw new DuplicateEmployeeEmailException(
                            "An account with this email already exists in Identity Service."
                    );
                } catch (IdentityUnavailableException ex) {
                    stateService.recordIdentityUnavailable(current.id(), "IDENTITY_UNAVAILABLE");
                    throw new IdentitySyncException(
                            "Identity Service is currently unavailable. Retry again shortly.",
                            current.id(),
                            EmployeeProvisioningStatus.IDENTITY_PENDING
                    );
                }
            }
            current = stateService.linkUserAndMarkActivationPending(current.id(), account.id());
        }

        if (current.provisioningStatus() == EmployeeProvisioningStatus.ACTIVATION_PENDING) {
            current = completeActivationAndOptionalNameSync(current, actorId);
        } else if (current.provisioningStatus() == EmployeeProvisioningStatus.DEACTIVATION_SYNC_PENDING) {
            current = executeStatusSync(
                    current.id(),
                    current.userId(),
                    false,
                    EmployeeProvisioningStatus.DEACTIVATION_SYNC_PENDING,
                    "DEACTIVATION_SYNC_UNAVAILABLE",
                    actorId
            );
        } else if (current.provisioningStatus() == EmployeeProvisioningStatus.REACTIVATION_SYNC_PENDING) {
            current = executeStatusSync(
                    current.id(),
                    current.userId(),
                    true,
                    EmployeeProvisioningStatus.REACTIVATION_SYNC_PENDING,
                    "REACTIVATION_SYNC_UNAVAILABLE",
                    actorId
            );
        }

        if (current.nameSyncPending() && current.userId() != null) {
            current = syncNameToIdentity(current);
        }
        return current;
    }

    public EmployeeResponse updateEmployee(UUID employeeId, UpdateEmployeeRequest request) {
        return updateEmployee(employeeId, request, null);
    }

    public EmployeeResponse updateEmployee(UUID employeeId, UpdateEmployeeRequest request, UUID actorId) {
        EmployeeResponse updated = stateService.updateDetailsLocal(employeeId, request, actorId);
        if (updated.nameSyncPending() && updated.userId() != null) {
            return syncNameToIdentity(updated);
        }
        return updated;
    }

    public EmployeeResponse updateEmployeeStatus(UUID employeeId, boolean active) {
        return updateEmployeeStatus(employeeId, active, null);
    }

    public EmployeeResponse updateEmployeeStatus(UUID employeeId, boolean active, UUID actorId) {
        StatusSyncPreparation prep = stateService.prepareStatusSync(employeeId, active);
        if (!prep.changed()) {
            return prep.snapshot();
        }
        String errorCode = active ? "REACTIVATION_SYNC_UNAVAILABLE" : "DEACTIVATION_SYNC_UNAVAILABLE";
        return executeStatusSync(employeeId, prep.userId(), active, prep.pendingStatus(), errorCode, actorId);
    }

    public EmployeeResponse getEmployeeById(UUID employeeId, AuthUser actor) {
        if (!actor.isAdmin() && !actor.isManager()) {
            throw new BusinessAccessDeniedException("Access denied.");
        }
        EmployeeResponse employee = stateService.getEmployeeById(employeeId);
        if (actor.isManager()
                && !projectMemberRepository.isEmployeeInProjectManagedBy(actor.userId(), employeeId)) {
            throw new BusinessAccessDeniedException("You can only view employees assigned to your projects.");
        }
        return employee;
    }

    public EmployeeResponse getOwnProfile(UUID userId) {
        return stateService.getEmployeeByUserId(userId);
    }

    public Page<EmployeeResponse> listEmployees(
            String search,
            Boolean active,
            EmployeeProvisioningStatus provisioningStatus,
            Pageable pageable,
            AuthUser actor
    ) {
        if (!actor.isAdmin() && !actor.isManager()) {
            throw new BusinessAccessDeniedException("Access denied.");
        }
        Pageable safePageable = sanitizePageable(pageable);
        List<UUID> managedEmployeeIds = actor.isManager()
                ? projectMemberRepository.findDistinctEmployeeIdsManagedBy(actor.userId())
                : null;
        if (actor.isManager() && managedEmployeeIds.isEmpty()) {
            return Page.empty(safePageable);
        }
        Specification<Employee> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (managedEmployeeIds != null) {
                predicates.add(root.get("id").in(managedEmployeeIds));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + escapeLike(search.trim().toLowerCase(Locale.ROOT)) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern, '\\'),
                        cb.like(cb.lower(root.get("email")), pattern, '\\'),
                        cb.like(cb.lower(root.get("position")), pattern, '\\')
                ));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (provisioningStatus != null) {
                predicates.add(cb.equal(root.get("provisioningStatus"), provisioningStatus));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return employeeRepository.findAll(spec, safePageable).map(EmployeeResponse::from);
    }

    private EmployeeResponse completeActivationAndOptionalNameSync(EmployeeResponse linked, UUID actorId) {
        try {
            identityAccountClient.completeProvisioning(linked.userId());
        } catch (IdentityUnavailableException | IdentityConflictException ex) {
            log.warn("Identity activation failed for employeeId={}: {}", linked.id(), ex.getMessage());
            stateService.recordActivationUnavailable(linked.id(), "ACTIVATION_UNAVAILABLE");
            throw new IdentitySyncException(
                    "Identity account exists but activation could not be completed. Retry provisioning to activate login.",
                    linked.id(),
                    EmployeeProvisioningStatus.ACTIVATION_PENDING
            );
        }
        EmployeeResponse active = stateService.markActive(linked.id(), actorId);
        if (active.nameSyncPending() && active.userId() != null) {
            return syncNameToIdentity(active);
        }
        return active;
    }

    private EmployeeResponse executeStatusSync(
            UUID employeeId,
            UUID userId,
            boolean targetActive,
            EmployeeProvisioningStatus pendingStatus,
            String errorCode,
            UUID actorId
    ) {
        try {
            identityAccountClient.updateStatus(userId, targetActive);
        } catch (IdentityUnavailableException | IdentityConflictException ex) {
            log.warn("Identity status sync failed for employeeId={} targetActive={}: {}",
                    employeeId, targetActive, ex.getMessage());
            stateService.recordStatusSyncFailure(employeeId, pendingStatus, errorCode);
            throw new IdentitySyncException(
                    "Employee status was recorded locally as " + pendingStatus + " because Identity Service synchronization failed. Retry to synchronize.",
                    employeeId,
                    pendingStatus
            );
        }
        return stateService.markStatusSynced(employeeId, targetActive, pendingStatus, actorId);
    }

    private EmployeeResponse syncNameToIdentity(EmployeeResponse employee) {
        try {
            identityAccountClient.updateDetails(employee.userId(), employee.fullName());
            return stateService.markNameSynced(employee.id(), employee.fullName());
        } catch (IdentityUnavailableException | IdentityConflictException ex) {
            log.warn("Identity name sync failed for employeeId={}: {}", employee.id(), ex.getMessage());
            return stateService.recordNameSyncFailure(employee.id());
        }
    }

    private static Pageable sanitizePageable(Pageable pageable) {
        int page = Math.max(pageable.getPageNumber(), 0);
        int size = Math.min(Math.max(pageable.getPageSize(), 1), MAX_PAGE_SIZE);
        Sort sort = pageable.getSort();
        if (sort.isUnsorted()) {
            sort = Sort.by(Sort.Direction.ASC, "fullName");
        } else {
            for (Sort.Order order : sort) {
                if (!ALLOWED_SORT_PROPERTIES.contains(order.getProperty())) {
                    throw new IllegalArgumentException("Unsupported sort property: " + order.getProperty());
                }
            }
        }
        return PageRequest.of(page, size, sort);
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}

