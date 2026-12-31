package ethiowork.identityservice.service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import ethiowork.identityservice.client.WorkManagementManagerClient;
import ethiowork.identityservice.client.WorkManagementManagerClient.ActiveProjectSummary;
import ethiowork.identityservice.client.WorkManagementManagerClient.ReserveChangeResponse;
import ethiowork.identityservice.dto.AccountResponse;
import ethiowork.identityservice.dto.CreateAccountRequest;
import ethiowork.identityservice.entity.ManagerChangeRequest;
import ethiowork.identityservice.entity.ManagerChangeType;
import ethiowork.identityservice.entity.ProvisioningState;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.exception.AccountNotFoundException;
import ethiowork.identityservice.exception.DuplicateEmailException;
import ethiowork.identityservice.exception.InvalidAccountOperationException;
import ethiowork.identityservice.exception.InvalidRoleTransitionException;
import ethiowork.identityservice.exception.LastActiveAdminException;
import ethiowork.identityservice.exception.ManagerChangeBlockedException;
import ethiowork.identityservice.exception.WorkManagementUnavailableException;
import ethiowork.identityservice.repository.ManagerChangeRequestRepository;
import ethiowork.identityservice.repository.UserAccountRepository;
import ethiowork.identityservice.security.TraceIdFilter;

@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final ManagerChangeRequestRepository managerChangeRequestRepository;
    private final WorkManagementManagerClient workManagementManagerClient;
    private final TransactionTemplate txTemplate;

    public AccountService(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            ManagerChangeRequestRepository managerChangeRequestRepository,
            WorkManagementManagerClient workManagementManagerClient,
            PlatformTransactionManager transactionManager
    ) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.managerChangeRequestRepository = managerChangeRequestRepository;
        this.workManagementManagerClient = workManagementManagerClient;
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public AccountResponse createAccount(CreateAccountRequest request) {
        return createAccount(request, null);
    }

    @Transactional
    public AccountResponse createAccount(CreateAccountRequest request, UUID actorId) {
        if (request.role() == Role.EMPLOYEE) {
            log.warn("SECURITY_EVENT event=blocked_public_employee_create traceId={} actorId={}",
                    TraceIdFilter.currentTraceId(), actorId);
            throw new InvalidAccountOperationException(
                    "EMPLOYEE accounts must be created through the Work Management employee onboarding workflow."
            );
        }

        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        if (userAccountRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateEmailException("An account with this email already exists.");
        }

        String passwordHash = passwordEncoder.encode(request.password());
        UserAccount account = new UserAccount(
                request.fullName().trim(),
                normalizedEmail,
                passwordHash,
                request.role(),
                true
        );

        UserAccount saved = userAccountRepository.save(account);
        auditService.recordInCurrentTransaction(
                actorId,
                "ACCOUNT_CREATED",
                "USER_ACCOUNT",
                saved.getId(),
                "role=" + saved.getRole().name()
        );
        return AccountResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccountById(UUID id) {
        UserAccount account = userAccountRepository.findById(id)
                .orElseThrow(() -> new AccountNotFoundException("Account not found."));
        return AccountResponse.from(account);
    }

    @Transactional(readOnly = true)
    public Page<AccountResponse> listAccounts(Role role, Boolean active, Pageable pageable) {
        Page<UserAccount> page;
        if (role != null && active != null) {
            page = userAccountRepository.findByRoleAndActive(role, active, pageable);
        } else if (role != null) {
            page = userAccountRepository.findByRole(role, pageable);
        } else if (active != null) {
            page = userAccountRepository.findByActive(active, pageable);
        } else {
            page = userAccountRepository.findAll(pageable);
        }
        return page.map(AccountResponse::from);
    }

    public AccountResponse updateAccountStatus(UUID id, boolean active) {
        return updateAccountStatus(id, active, null);
    }

    public AccountResponse updateAccountStatus(UUID id, boolean active, UUID actorId) {
        // Check if this triggers the recoverable FR-AU-09 manager deactivation workflow (NO DB tx across HTTP).
        if (!active) {
            UserAccount snapshot = userAccountRepository.findById(id)
                    .orElseThrow(() -> new AccountNotFoundException("Account not found."));
            if (!snapshot.isActive()) {
                return AccountResponse.from(snapshot);
            }
            if (snapshot.getRole() == Role.MANAGER) {
                return executeManagerChangeWorkflow(id, ManagerChangeType.DEACTIVATE, actorId);
            }
        }

        return txTemplate.execute(status -> applyNonManagerOrActivationStatus(id, active, actorId));
    }

    public AccountResponse updateAccountRole(UUID id, Role role) {
        return updateAccountRole(id, role, null);
    }

    public AccountResponse updateAccountRole(UUID id, Role role, UUID actorId) {
        UserAccount snapshot = userAccountRepository.findById(id)
                .orElseThrow(() -> new AccountNotFoundException("Account not found."));
        Role currentRole = snapshot.getRole();

        if (currentRole == role) {
            return AccountResponse.from(snapshot);
        }

        // BR-18: role changes are permitted only between ADMIN and MANAGER in version 1.
        if (currentRole == Role.EMPLOYEE || role == Role.EMPLOYEE) {
            log.warn("SECURITY_EVENT event=blocked_role_transition traceId={} actorId={} accountId={} from={} to={}",
                    TraceIdFilter.currentTraceId(), actorId, id, currentRole, role);
            throw new InvalidRoleTransitionException(
                    "Role changes are permitted only between ADMIN and MANAGER."
            );
        }

        // FR-AU-09 / BR-20: changing a MANAGER to ADMIN runs the recoverable manager-change workflow.
        if (currentRole == Role.MANAGER && role == Role.ADMIN) {
            return executeManagerChangeWorkflow(id, ManagerChangeType.PROMOTE_TO_ADMIN, actorId);
        }

        return txTemplate.execute(status -> applyAdminToManagerDemotion(id, actorId));
    }

    private AccountResponse applyNonManagerOrActivationStatus(UUID id, boolean active, UUID actorId) {
        UserAccount account = userAccountRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new AccountNotFoundException("Account not found."));

        if (active && account.getProvisioningState() != ProvisioningState.READY) {
            throw new InvalidAccountOperationException(
                    "Account cannot be activated until employee profile provisioning is complete."
            );
        }

        if (account.isActive() == active) {
            return AccountResponse.from(account);
        }

        if (!active && account.getRole() == Role.ADMIN) {
            ensureAnotherActiveAdminRemains();
        }

        account.setActive(active);
        account.incrementTokenVersion();
        UserAccount updated = userAccountRepository.save(account);
        auditService.recordInCurrentTransaction(
                actorId,
                active ? "ACCOUNT_ACTIVATED" : "ACCOUNT_DEACTIVATED",
                "USER_ACCOUNT",
                updated.getId(),
                "role=" + updated.getRole().name() + ",active=" + updated.isActive()
        );
        return AccountResponse.from(updated);
    }

    private AccountResponse applyAdminToManagerDemotion(UUID id, UUID actorId) {
        UserAccount account = userAccountRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new AccountNotFoundException("Account not found."));
        Role currentRole = account.getRole();
        if (currentRole == Role.MANAGER) {
            return AccountResponse.from(account);
        }
        if (currentRole == Role.EMPLOYEE) {
            throw new InvalidRoleTransitionException(
                    "Role changes are permitted only between ADMIN and MANAGER."
            );
        }
        if (account.isActive()) {
            ensureAnotherActiveAdminRemains();
        }
        account.setRole(Role.MANAGER);
        account.incrementTokenVersion();
        UserAccount updated = userAccountRepository.save(account);
        auditService.recordInCurrentTransaction(
                actorId,
                "ACCOUNT_ROLE_CHANGED",
                "USER_ACCOUNT",
                updated.getId(),
                "from=ADMIN,to=MANAGER"
        );
        return AccountResponse.from(updated);
    }

    /**
     * Recoverable FR-AU-09 / FR-AU-10 / FR-AU-11 manager-change workflow.
     * Step 1: persist PENDING request.
     * Step 2: reserve manager in Work Management and check ACTIVE projects (outside DB tx).
     * Step 3: if unreachable or blocked by ACTIVE projects, cancel safely and release reservation.
     * Step 4: apply change, increment tokenVersion, write audit record, mark COMPLETED in one DB tx.
     * Step 5: release reservation (TTL acts as final safety net).
     */
    private AccountResponse executeManagerChangeWorkflow(
            UUID managerId,
            ManagerChangeType changeType,
            UUID actorId
    ) {
        UUID requestId = UUID.randomUUID();
        String traceId = TraceIdFilter.currentTraceId();

        txTemplate.executeWithoutResult(status -> {
            ManagerChangeRequest req = new ManagerChangeRequest(requestId, managerId, actorId, changeType, traceId);
            managerChangeRequestRepository.saveAndFlush(req);
        });

        ReserveChangeResponse reserveResponse;
        try {
            reserveResponse = workManagementManagerClient.reserveAndCheckActiveProjects(managerId, requestId);
        } catch (WorkManagementUnavailableException ex) {
            markRequestCancelled(requestId, "WORK_MANAGEMENT_UNAVAILABLE", null);
            log.warn("SECURITY_EVENT event=manager_change_cancelled traceId={} actorId={} managerId={} changeType={} reason=work_management_unavailable",
                    traceId, actorId, managerId, changeType);
            throw ex;
        }

        List<ActiveProjectSummary> activeProjects = reserveResponse.activeProjects() == null
                ? List.of()
                : reserveResponse.activeProjects();

        if (!activeProjects.isEmpty()) {
            workManagementManagerClient.releaseReservation(managerId, requestId);
            List<String> labels = activeProjects.stream()
                    .map(p -> p.id() + " (" + p.name() + ")")
                    .toList();
            String joined = String.join(", ", labels);
            if (joined.length() > 1000) {
                joined = joined.substring(0, 1000);
            }
            markRequestCancelled(requestId, "ACTIVE_PROJECTS_ASSIGNED", joined);
            log.warn("SECURITY_EVENT event=manager_change_blocked traceId={} actorId={} managerId={} changeType={} activeProjectCount={}",
                    traceId, actorId, managerId, changeType, activeProjects.size());
            throw new ManagerChangeBlockedException(
                    "Cannot complete change while MANAGER is assigned to ACTIVE project(s). Reassign them first.",
                    labels
            );
        }

        try {
            return txTemplate.execute(status -> {
                UserAccount account = userAccountRepository.findByIdForUpdate(managerId)
                        .orElseThrow(() -> new AccountNotFoundException("Account not found."));
                if (account.getRole() != Role.MANAGER) {
                    throw new InvalidAccountOperationException("Account role changed during manager workflow.");
                }
                if (changeType == ManagerChangeType.DEACTIVATE) {
                    account.setActive(false);
                } else {
                    account.setRole(Role.ADMIN);
                }
                account.incrementTokenVersion();
                UserAccount saved = userAccountRepository.save(account);

                ManagerChangeRequest req = managerChangeRequestRepository.findById(requestId).orElseThrow();
                req.markCompleted();
                managerChangeRequestRepository.save(req);

                String action = changeType == ManagerChangeType.DEACTIVATE
                        ? "ACCOUNT_DEACTIVATED"
                        : "ACCOUNT_ROLE_CHANGED";
                String details = changeType == ManagerChangeType.DEACTIVATE
                        ? "role=MANAGER,active=false,requestId=" + requestId
                        : "from=MANAGER,to=ADMIN,requestId=" + requestId;
                auditService.recordInCurrentTransaction(actorId, action, "USER_ACCOUNT", managerId, details);
                auditService.recordInCurrentTransaction(
                        actorId,
                        "MANAGER_CHANGE_COMPLETED",
                        "MANAGER_CHANGE_REQUEST",
                        requestId,
                        "managerId=" + managerId + ",changeType=" + changeType
                );
                return AccountResponse.from(saved);
            });
        } catch (RuntimeException ex) {
            markRequestCancelled(requestId, "APPLY_FAILED", null);
            throw ex;
        } finally {
            workManagementManagerClient.releaseReservation(managerId, requestId);
        }
    }

    private void markRequestCancelled(UUID requestId, String reason, String blockingProjects) {
        txTemplate.executeWithoutResult(status ->
                managerChangeRequestRepository.findById(requestId).ifPresent(req -> {
                    req.markCancelled(reason, blockingProjects);
                    managerChangeRequestRepository.save(req);
                })
        );
    }

    private void ensureAnotherActiveAdminRemains() {
        Short lockId = userAccountRepository.lockAdminInvariantRow();
        if (lockId == null || lockId != 1) {
            throw new IllegalStateException("Could not acquire the administrator protection lock.");
        }
        long activeAdmins = userAccountRepository.countByRoleAndActiveTrue(Role.ADMIN);
        if (activeAdmins <= 1) {
            throw new LastActiveAdminException("Cannot remove the last active ADMIN account.");
        }
    }
}
