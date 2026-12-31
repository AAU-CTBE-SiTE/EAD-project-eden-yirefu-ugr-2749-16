package ethiowork.identityservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import ethiowork.identityservice.dto.AccountResponse;
import ethiowork.identityservice.dto.CreateAccountRequest;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.exception.DuplicateEmailException;
import ethiowork.identityservice.exception.InvalidRoleTransitionException;
import ethiowork.identityservice.exception.LastActiveAdminException;
import ethiowork.identityservice.repository.UserAccountRepository;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private UserAccountRepository userAccountRepository;

    private PasswordEncoder passwordEncoder;
    private AccountService accountService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        accountService = new AccountService(
                userAccountRepository,
                passwordEncoder
        );
    }

    @Test
    void createAccountHashesPasswordWithBCryptAndNormalizesEmail() {

        CreateAccountRequest request = new CreateAccountRequest(
                "Abebe Kebede",
                "Abebe@EthioWork.Test",
                "PlainPass123!",
                Role.EMPLOYEE
        );

        when(userAccountRepository.existsByEmailIgnoreCase(
                "abebe@ethiowork.test"
        )).thenReturn(false);

        when(userAccountRepository.save(any(UserAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AccountResponse response = accountService.createAccount(request);

        ArgumentCaptor<UserAccount> savedCaptor =
                ArgumentCaptor.forClass(UserAccount.class);

        verify(userAccountRepository).save(savedCaptor.capture());

        UserAccount saved = savedCaptor.getValue();

        assertThat(saved.getEmail())
                .isEqualTo("abebe@ethiowork.test");

        assertThat(saved.getPasswordHash())
                .isNotEqualTo("PlainPass123!");

        assertThat(passwordEncoder.matches(
                "PlainPass123!",
                saved.getPasswordHash()
        )).isTrue();

        assertThat(saved.isActive()).isTrue();
        assertThat(saved.getTokenVersion()).isZero();
        assertThat(response.role()).isEqualTo(Role.EMPLOYEE);
    }

    @Test
    void createAccountRejectsDuplicateEmail() {

        CreateAccountRequest request = new CreateAccountRequest(
                "Duplicate User",
                "dup@ethiowork.test",
                "PlainPass123!",
                Role.MANAGER
        );

        when(userAccountRepository.existsByEmailIgnoreCase(
                "dup@ethiowork.test"
        )).thenReturn(true);

        assertThatThrownBy(() ->
                accountService.createAccount(request)
        ).isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void updateStatusPreventsDeactivatingLastActiveAdmin() {

        UUID adminId = UUID.randomUUID();

        UserAccount lastAdmin = new UserAccount(
                "Root Admin",
                "admin@ethiowork.test",
                passwordEncoder.encode("AdminPass123!"),
                Role.ADMIN,
                true
        );

        when(userAccountRepository.findById(adminId))
                .thenReturn(Optional.of(lastAdmin));

        when(userAccountRepository.lockAdminInvariantRow()).thenReturn((short) 1);
        when(userAccountRepository.countByRoleAndActiveTrue(Role.ADMIN))
                .thenReturn(1L);

        assertThatThrownBy(() ->
                accountService.updateAccountStatus(adminId, false)
        )
                .isInstanceOf(LastActiveAdminException.class)
                .hasMessageContaining("last active ADMIN");
    }

    @Test
    void updateStatusIncrementsTokenVersionWhenStatusChanges() {

        UUID accountId = UUID.randomUUID();

        UserAccount account = new UserAccount(
                "Employee",
                "employee@ethiowork.test",
                passwordEncoder.encode("EmployeePass123!"),
                Role.EMPLOYEE,
                true
        );

        when(userAccountRepository.findById(accountId))
                .thenReturn(Optional.of(account));

        when(userAccountRepository.save(any(UserAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AccountResponse response =
                accountService.updateAccountStatus(accountId, false);

        assertThat(account.isActive()).isFalse();
        assertThat(account.getTokenVersion()).isEqualTo(1L);
        assertThat(response.active()).isFalse();
    }

    @Test
    void updateStatusDoesNotIncrementVersionWhenStatusIsUnchanged() {

        UUID accountId = UUID.randomUUID();

        UserAccount account = new UserAccount(
                "Employee",
                "employee@ethiowork.test",
                passwordEncoder.encode("EmployeePass123!"),
                Role.EMPLOYEE,
                true
        );

        when(userAccountRepository.findById(accountId))
                .thenReturn(Optional.of(account));

        AccountResponse response =
                accountService.updateAccountStatus(accountId, true);

        assertThat(account.getTokenVersion()).isZero();
        assertThat(response.active()).isTrue();

        verify(userAccountRepository, never())
                .save(any(UserAccount.class));
    }

    @Test
    void updateRolePromotesManagerToAdminAndIncrementsTokenVersion() {

        UUID accountId = UUID.randomUUID();

        UserAccount account = new UserAccount(
                "Manager",
                "manager@ethiowork.test",
                passwordEncoder.encode("ManagerPass123!"),
                Role.MANAGER,
                true
        );

        when(userAccountRepository.findById(accountId))
                .thenReturn(Optional.of(account));

        when(userAccountRepository.save(any(UserAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AccountResponse response =
                accountService.updateAccountRole(accountId, Role.ADMIN);

        assertThat(account.getRole()).isEqualTo(Role.ADMIN);
        assertThat(account.getTokenVersion()).isEqualTo(1L);
        assertThat(response.role()).isEqualTo(Role.ADMIN);
    }

    @Test
    void updateRoleRejectsEmployeeToManagerUnderBr18() {
        UUID accountId = UUID.randomUUID();
        UserAccount employee = new UserAccount(
                "Employee",
                "employee@ethiowork.test",
                passwordEncoder.encode("EmployeePass123!"),
                Role.EMPLOYEE,
                true
        );

        when(userAccountRepository.findById(accountId))
                .thenReturn(Optional.of(employee));

        assertThatThrownBy(() ->
                accountService.updateAccountRole(accountId, Role.MANAGER)
        ).isInstanceOf(InvalidRoleTransitionException.class);

        assertThat(employee.getRole()).isEqualTo(Role.EMPLOYEE);
        assertThat(employee.getTokenVersion()).isZero();
        verify(userAccountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void updateRoleRejectsManagerToEmployeeUnderBr18() {
        UUID accountId = UUID.randomUUID();
        UserAccount manager = new UserAccount(
                "Manager",
                "manager@ethiowork.test",
                passwordEncoder.encode("ManagerPass123!"),
                Role.MANAGER,
                true
        );

        when(userAccountRepository.findById(accountId))
                .thenReturn(Optional.of(manager));

        assertThatThrownBy(() ->
                accountService.updateAccountRole(accountId, Role.EMPLOYEE)
        ).isInstanceOf(InvalidRoleTransitionException.class);

        assertThat(manager.getRole()).isEqualTo(Role.MANAGER);
        assertThat(manager.getTokenVersion()).isZero();
        verify(userAccountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void updateRoleDoesNotIncrementVersionWhenRoleIsUnchanged() {

        UUID accountId = UUID.randomUUID();

        UserAccount account = new UserAccount(
                "Employee",
                "employee@ethiowork.test",
                passwordEncoder.encode("EmployeePass123!"),
                Role.EMPLOYEE,
                true
        );

        when(userAccountRepository.findById(accountId))
                .thenReturn(Optional.of(account));

        AccountResponse response =
                accountService.updateAccountRole(accountId, Role.EMPLOYEE);

        assertThat(account.getTokenVersion()).isZero();
        assertThat(response.role()).isEqualTo(Role.EMPLOYEE);

        verify(userAccountRepository, never())
                .save(any(UserAccount.class));
    }

    @Test
    void updateRolePreventsDemotingLastActiveAdmin() {

        UUID adminId = UUID.randomUUID();

        UserAccount lastAdmin = new UserAccount(
                "Root Admin",
                "admin@ethiowork.test",
                passwordEncoder.encode("AdminPass123!"),
                Role.ADMIN,
                true
        );

        when(userAccountRepository.findById(adminId))
                .thenReturn(Optional.of(lastAdmin));

        when(userAccountRepository.lockAdminInvariantRow()).thenReturn((short) 1);
        when(userAccountRepository.countByRoleAndActiveTrue(Role.ADMIN))
                .thenReturn(1L);

        assertThatThrownBy(() ->
                accountService.updateAccountRole(adminId, Role.MANAGER)
        )
                .isInstanceOf(LastActiveAdminException.class)
                .hasMessageContaining("last active ADMIN");

        assertThat(lastAdmin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(lastAdmin.getTokenVersion()).isZero();
    }

    @Test
    void updateRoleAllowsDemotingAdminWhenAnotherActiveAdminRemains() {

        UUID adminId = UUID.randomUUID();

        UserAccount admin = new UserAccount(
                "Secondary Admin",
                "secondary@ethiowork.test",
                passwordEncoder.encode("AdminPass123!"),
                Role.ADMIN,
                true
        );

        when(userAccountRepository.findById(adminId))
                .thenReturn(Optional.of(admin));

        when(userAccountRepository.lockAdminInvariantRow()).thenReturn((short) 1);
        when(userAccountRepository.countByRoleAndActiveTrue(Role.ADMIN))
                .thenReturn(2L);

        when(userAccountRepository.save(any(UserAccount.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AccountResponse response =
                accountService.updateAccountRole(adminId, Role.MANAGER);

        assertThat(admin.getRole()).isEqualTo(Role.MANAGER);
        assertThat(admin.getTokenVersion()).isEqualTo(1L);
        assertThat(response.role()).isEqualTo(Role.MANAGER);
    }
}
