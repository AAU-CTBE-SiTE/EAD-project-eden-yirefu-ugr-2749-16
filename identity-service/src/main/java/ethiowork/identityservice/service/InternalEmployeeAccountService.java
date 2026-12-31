package ethiowork.identityservice.service;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import ethiowork.identityservice.dto.CreateEmployeeAccountInternalRequest;
import ethiowork.identityservice.dto.EmployeeAccountInternalResponse;
import ethiowork.identityservice.entity.ProvisioningState;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.exception.AccountNotFoundException;
import ethiowork.identityservice.exception.DuplicateEmailException;
import ethiowork.identityservice.exception.GlobalExceptionHandler;
import ethiowork.identityservice.exception.InvalidAccountOperationException;
import ethiowork.identityservice.repository.UserAccountRepository;

@Service
public class InternalEmployeeAccountService {

    public record ProvisioningResult(EmployeeAccountInternalResponse account, boolean created) {
    }

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final TransactionTemplate writeTxTemplate;
    private final TransactionTemplate readTxTemplate;

    public InternalEmployeeAccountService(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService,
            PlatformTransactionManager transactionManager
    ) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;

        this.writeTxTemplate = new TransactionTemplate(transactionManager);
        this.writeTxTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        this.readTxTemplate = new TransactionTemplate(transactionManager);
        this.readTxTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.readTxTemplate.setReadOnly(true);
    }

    public ProvisioningResult createOrGetEmployeeAccount(CreateEmployeeAccountInternalRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        String trimmedName = request.fullName().trim();
        UUID requestId = request.provisioningRequestId();

        Optional<EmployeeAccountInternalResponse> existing =
                findProvisionedWinner(requestId, normalizedEmail);

        if (existing.isPresent()) {
            return new ProvisioningResult(existing.get(), false);
        }

        String passwordHash = passwordEncoder.encode(request.password());

        try {
            ProvisioningResult created = writeTxTemplate.execute(status -> {
                Optional<UserAccount> insideTx =
                        userAccountRepository.findByProvisioningRequestId(requestId);

                if (insideTx.isPresent()) {
                    return new ProvisioningResult(
                            validateMatchingEmployeeRequest(insideTx.get(), normalizedEmail),
                            false
                    );
                }

                if (userAccountRepository.existsByEmailIgnoreCase(normalizedEmail)) {
                    throw new DuplicateEmailException(
                            "An account with this email already exists."
                    );
                }

                UserAccount account = UserAccount.pendingEmployee(
                        trimmedName,
                        normalizedEmail,
                        passwordHash,
                        requestId
                );

                UserAccount saved = userAccountRepository.saveAndFlush(account);

                auditService.recordInCurrentTransaction(
                        null,
                        "EMPLOYEE_PROVISIONED",
                        "USER_ACCOUNT",
                        saved.getId(),
                        "provisioningRequestId=" + requestId
                );

                return new ProvisioningResult(
                        EmployeeAccountInternalResponse.from(saved),
                        true
                );
            });

            return created;

        } catch (DuplicateEmailException ex) {
            Optional<EmployeeAccountInternalResponse> winner =
                    findProvisionedWinner(requestId, normalizedEmail);

            if (winner.isPresent()) {
                return new ProvisioningResult(winner.get(), false);
            }

            throw ex;

        } catch (DataIntegrityViolationException ex) {
            Optional<EmployeeAccountInternalResponse> winner =
                    findProvisionedWinner(requestId, normalizedEmail);

            if (winner.isPresent()) {
                return new ProvisioningResult(winner.get(), false);
            }

            if (GlobalExceptionHandler.isDuplicateProvisioningRequestConstraintViolation(ex)) {
                throw new InvalidAccountOperationException(
                        "Provisioning request conflict could not be resolved."
                );
            }

            if (GlobalExceptionHandler.isDuplicateEmailConstraintViolation(ex)) {
                throw new DuplicateEmailException(
                        "An account with this email already exists."
                );
            }

            throw ex;
        }
    }

    private Optional<EmployeeAccountInternalResponse> findProvisionedWinner(
            UUID requestId,
            String normalizedEmail
    ) {
        Optional<EmployeeAccountInternalResponse> winner =
                readTxTemplate.execute(status ->
                        userAccountRepository.findByProvisioningRequestId(requestId)
                                .map(account ->
                                        validateMatchingEmployeeRequest(account, normalizedEmail)
                                )
                );

        return winner == null ? Optional.empty() : winner;
    }

    @Transactional(readOnly = true)
    public EmployeeAccountInternalResponse getByProvisioningRequestId(UUID requestId) {
        UserAccount account = userAccountRepository.findByProvisioningRequestId(requestId)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Employee account not found for the given provisioning request."
                ));

        ensureEmployeeRole(account);
        return EmployeeAccountInternalResponse.from(account);
    }

    @Transactional
    public EmployeeAccountInternalResponse completeProvisioning(UUID userId) {
        UserAccount account = findEmployeeForUpdate(userId);

        if (account.getProvisioningState() == ProvisioningState.READY && account.isActive()) {
            return EmployeeAccountInternalResponse.from(account);
        }

        account.setProvisioningState(ProvisioningState.READY);
        account.setActive(true);
        account.incrementTokenVersion();

        UserAccount saved = userAccountRepository.save(account);

        auditService.recordInCurrentTransaction(
                null,
                "EMPLOYEE_ACTIVATED",
                "USER_ACCOUNT",
                saved.getId(),
                "provisioningState=READY"
        );

        return EmployeeAccountInternalResponse.from(saved);
    }

    @Transactional
    public EmployeeAccountInternalResponse updateEmployeeStatus(UUID userId, boolean active) {
        UserAccount account = findEmployeeForUpdate(userId);

        if (active && account.getProvisioningState() != ProvisioningState.READY) {
            throw new InvalidAccountOperationException(
                    "Employee account cannot be activated until profile provisioning is complete."
            );
        }

        if (account.isActive() == active) {
            return EmployeeAccountInternalResponse.from(account);
        }

        account.setActive(active);
        account.incrementTokenVersion();

        UserAccount saved = userAccountRepository.save(account);

        auditService.recordInCurrentTransaction(
                null,
                active ? "ACCOUNT_ACTIVATED" : "ACCOUNT_DEACTIVATED",
                "USER_ACCOUNT",
                saved.getId(),
                "role=EMPLOYEE,active=" + active
        );

        return EmployeeAccountInternalResponse.from(saved);
    }

    @Transactional
    public EmployeeAccountInternalResponse updateEmployeeDetails(UUID userId, String fullName) {
        UserAccount account = findEmployeeForUpdate(userId);
        String trimmedName = fullName.trim();

        if (trimmedName.equals(account.getFullName())) {
            return EmployeeAccountInternalResponse.from(account);
        }

        account.setFullName(trimmedName);

        UserAccount saved = userAccountRepository.save(account);
        return EmployeeAccountInternalResponse.from(saved);
    }

    private UserAccount findEmployeeForUpdate(UUID userId) {
        UserAccount account = userAccountRepository.findByIdForUpdate(userId)
                .orElseThrow(() -> new AccountNotFoundException("Account not found."));

        ensureEmployeeRole(account);
        return account;
    }

    private static EmployeeAccountInternalResponse validateMatchingEmployeeRequest(
            UserAccount account,
            String normalizedEmail
    ) {
        ensureEmployeeRole(account);

        if (!account.getEmail().equalsIgnoreCase(normalizedEmail)) {
            throw new InvalidAccountOperationException(
                    "Provisioning request ID is already associated with a different email."
            );
        }

        return EmployeeAccountInternalResponse.from(account);
    }

    private static void ensureEmployeeRole(UserAccount account) {
        if (account.getRole() != Role.EMPLOYEE) {
            throw new InvalidAccountOperationException(
                    "Internal employee account operations apply only to EMPLOYEE accounts."
            );
        }
    }
}
