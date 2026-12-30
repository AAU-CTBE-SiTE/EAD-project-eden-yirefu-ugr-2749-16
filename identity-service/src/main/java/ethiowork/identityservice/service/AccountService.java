package ethiowork.identityservice.service;

import java.util.Locale;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ethiowork.identityservice.dto.AccountResponse;
import ethiowork.identityservice.dto.CreateAccountRequest;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.exception.AccountNotFoundException;
import ethiowork.identityservice.exception.DuplicateEmailException;
import ethiowork.identityservice.exception.InvalidRoleTransitionException;
import ethiowork.identityservice.exception.LastActiveAdminException;
import ethiowork.identityservice.repository.UserAccountRepository;

@Service
public class AccountService {

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;

    public AccountService(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AccountResponse createAccount(CreateAccountRequest request) {

        String normalizedEmail = request.email()
                .trim()
                .toLowerCase(Locale.ROOT);

        if (userAccountRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new DuplicateEmailException(
                    "An account with this email already exists."
            );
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

        return AccountResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccountById(UUID id) {

        UserAccount account = userAccountRepository.findById(id)
                .orElseThrow(() ->
                        new AccountNotFoundException("Account not found.")
                );

        return AccountResponse.from(account);
    }

    @Transactional(readOnly = true)
    public Page<AccountResponse> listAccounts(
            Role role,
            Boolean active,
            Pageable pageable
    ) {

        Page<UserAccount> page;

        if (role != null && active != null) {
            page = userAccountRepository.findByRoleAndActive(
                    role, active, pageable
            );
        } else if (role != null) {
            page = userAccountRepository.findByRole(role, pageable);
        } else if (active != null) {
            page = userAccountRepository.findByActive(active, pageable);
        } else {
            page = userAccountRepository.findAll(pageable);
        }

        return page.map(AccountResponse::from);
    }

    @Transactional
    public AccountResponse updateAccountStatus(UUID id, boolean active) {

        UserAccount account = findAccount(id);

        if (account.isActive() == active) {
            return AccountResponse.from(account);
        }

        if (!active && account.getRole() == Role.ADMIN) {
            ensureAnotherActiveAdminRemains();
        }

        account.setActive(active);
        account.incrementTokenVersion();

        UserAccount updated = userAccountRepository.save(account);

        return AccountResponse.from(updated);
    }

    @Transactional
    public AccountResponse updateAccountRole(UUID id, Role role) {

        UserAccount account = findAccount(id);
        Role currentRole = account.getRole();

        if (currentRole == role) {
            return AccountResponse.from(account);
        }

        // BR-18: role changes are permitted only between ADMIN and MANAGER in version 1.
        if (currentRole == Role.EMPLOYEE || role == Role.EMPLOYEE) {
            throw new InvalidRoleTransitionException(
                    "Role changes are permitted only between ADMIN and MANAGER."
            );
        }

        if (account.isActive()
                && currentRole == Role.ADMIN
                && role == Role.MANAGER) {
            ensureAnotherActiveAdminRemains();
        }

        account.setRole(role);
        account.incrementTokenVersion();

        UserAccount updated = userAccountRepository.save(account);

        return AccountResponse.from(updated);
    }

    private UserAccount findAccount(UUID id) {
        return userAccountRepository.findById(id)
                .orElseThrow(() ->
                        new AccountNotFoundException("Account not found.")
                );
    }

    private void ensureAnotherActiveAdminRemains() {

        Short lockId = userAccountRepository.lockAdminInvariantRow();

        if (lockId == null || lockId != 1) {
            throw new IllegalStateException(
                    "Could not acquire the administrator protection lock."
            );
        }

        long activeAdmins =
                userAccountRepository.countByRoleAndActiveTrue(Role.ADMIN);

        if (activeAdmins <= 1) {
            throw new LastActiveAdminException(
                    "Cannot remove the last active ADMIN account."
            );
        }
    }
}
