package ethiowork.identityservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import ethiowork.identityservice.client.WorkManagementManagerClient;
import ethiowork.identityservice.client.WorkManagementManagerClient.ActiveProjectSummary;
import ethiowork.identityservice.client.WorkManagementManagerClient.ReserveChangeResponse;
import ethiowork.identityservice.dto.AccountResponse;
import ethiowork.identityservice.dto.CreateAccountRequest;
import ethiowork.identityservice.entity.ManagerChangeRequest;
import ethiowork.identityservice.entity.ProvisioningState;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.exception.DuplicateEmailException;
import ethiowork.identityservice.exception.InvalidAccountOperationException;
import ethiowork.identityservice.exception.InvalidRoleTransitionException;
import ethiowork.identityservice.exception.LastActiveAdminException;
import ethiowork.identityservice.exception.ManagerChangeBlockedException;
import ethiowork.identityservice.exception.WorkManagementUnavailableException;
import ethiowork.identityservice.repository.ManagerChangeRequestRepository;
import ethiowork.identityservice.repository.UserAccountRepository;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private AuditService auditService;

    @Mock
    private ManagerChangeRequestRepository managerChangeRequestRepository;

    @Mock
    private WorkManagementManagerClient workManagementManagerClient;

    @Mock
    private PlatformTransactionManager transactionManager;

    private PasswordEncoder passwordEncoder;
    private AccountService accountService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();

        lenient().when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenAnswer(inv -> new SimpleTransactionStatus());

        lenient().when(managerChangeRequestRepository.saveAndFlush(any(ManagerChangeRequest.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        lenient().when(managerChangeRequestRepository.save(any(ManagerChangeRequest.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        accountService = new AccountService(
                userAccountRepository,
                passwordEncoder,
                auditService,
                managerChangeRequestRepository,
                workManagementManagerClient,
                transactionManager
        );
    }

    @Test
    void createAccountHashesPasswordWithBCryptAndNormalizesEmail() {
        CreateAccountRequest request = new CreateAccountRequest(
                "Abebe Kebede",
                "Abebe@EthioWork.Test",
                "PlainPass123!",
                Role.MANAGER
        );

        when(userAccountRepository.existsByEmailIgnoreCase("abebe@ethiowork.test"))
                .thenReturn(false);

        when(userAccountRepository.save(any(UserAccount.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        AccountResponse response = accountService.createAccount(request);

        ArgumentCaptor<UserAccount> savedCaptor = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountRepository).save(savedCaptor.capture());

        UserAccount saved = savedCaptor.getValue();

        assertThat(saved.getEmail()).isEqualTo("abebe@ethiowork.test");
        assertThat(saved.getPasswordHash()).isNotEqualTo("PlainPass123!");
        assertThat(passwordEncoder.matches("PlainPass123!", saved.getPasswordHash())).isTrue();
        assertThat(saved.isActive()).isTrue();
        assertThat(saved.getTokenVersion()).isZero();
        assertThat(response.role()).isEqualTo(Role.MANAGER);

        verify(auditService).recordInCurrentTransaction(
                any(),
                eq("ACCOUNT_CREATED"),
                eq("USER_ACCOUNT"),
                any(),
                any()
        );
    }

    @Test
    void createAccountRejectsDuplicateEmail() {
        CreateAccountRequest request = new CreateAccountRequest(
                "Abebe Kebede",
                "abebe@ethiowork.test",
                "PlainPass123!",
                Role.MANAGER
        );

        when(userAccountRepository.existsByEmailIgnoreCase("abebe@ethiowork.test"))
                .thenReturn(true);

        assertThatThrownBy(() -> accountService.createAccount(request))
                .isInstanceOf(DuplicateEmailException.class);

        verify(userAccountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void createAccountRejectsEmployeeRole() {
        CreateAccountRequest request = new CreateAccountRequest(
                "Abebe Kebede",
                "employee@ethiowork.test",
                "PlainPass123!",
                Role.EMPLOYEE
        );

        assertThatThrownBy(() -> accountService.createAccount(request))
                .isInstanceOf(InvalidAccountOperationException.class);

        verify(userAccountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void updateStatusDeactivatesEmployeeAndIncrementsTokenVersion() {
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

        when(userAccountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        when(userAccountRepository.save(any(UserAccount.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        AccountResponse response = accountService.updateAccountStatus(accountId, false);

        assertThat(account.isActive()).isFalse();
        assertThat(account.getTokenVersion()).isEqualTo(1L);
        assertThat(response.active()).isFalse();

        verify(auditService).recordInCurrentTransaction(
                any(),
                eq("ACCOUNT_DEACTIVATED"),
                eq("USER_ACCOUNT"),
                any(),
                any()
        );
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

        when(userAccountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        AccountResponse response = accountService.updateAccountStatus(accountId, true);

        assertThat(account.getTokenVersion()).isZero();
        assertThat(response.active()).isTrue();

        verify(userAccountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void updateStatusRejectsActivatingPendingProfileAccount() {
        UUID accountId = UUID.randomUUID();

        UserAccount pending = UserAccount.pendingEmployee(
                "Pending Employee",
                "pending@ethiowork.test",
                passwordEncoder.encode("TempPass123!"),
                UUID.randomUUID()
        );

        assertThat(pending.getProvisioningState()).isEqualTo(ProvisioningState.PENDING_PROFILE);

        when(userAccountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(pending));

        assertThatThrownBy(() -> accountService.updateAccountStatus(accountId, true))
                .isInstanceOf(InvalidAccountOperationException.class);

        assertThat(pending.isActive()).isFalse();
        assertThat(pending.getTokenVersion()).isZero();

        verify(userAccountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void updateRolePromotesManagerToAdminWhenNoActiveProjectsAssigned() {
        UUID accountId = UUID.randomUUID();

        UserAccount account = new UserAccount(
                "Manager",
                "manager@ethiowork.test",
                passwordEncoder.encode("ManagerPass123!"),
                Role.MANAGER,
                true
        );

        AtomicReference<ManagerChangeRequest> persistedRequest = new AtomicReference<>();

        when(userAccountRepository.findById(accountId))
                .thenReturn(Optional.of(account));

        when(userAccountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        when(userAccountRepository.save(any(UserAccount.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        when(workManagementManagerClient.reserveAndCheckActiveProjects(
                eq(accountId),
                any(UUID.class)
        )).thenAnswer(inv -> new ReserveChangeResponse(
                inv.getArgument(1),
                accountId,
                List.of()
        ));

        when(managerChangeRequestRepository.saveAndFlush(any(ManagerChangeRequest.class)))
                .thenAnswer(inv -> {
                    ManagerChangeRequest request = inv.getArgument(0);
                    System.out.println("SAVE_AND_FLUSH CALLED: " + request.getId());
                    persistedRequest.set(request);
                    return request;
                });

        when(managerChangeRequestRepository.findById(any(UUID.class)))
                .thenAnswer(inv -> {
                    UUID requestedId = inv.getArgument(0);
                    ManagerChangeRequest request = persistedRequest.get();

                    System.out.println("FIND_BY_ID REQUESTED: " + requestedId);
                    System.out.println("PERSISTED REQUEST: "
                            + (request == null ? "NULL" : request.getId()));

                    return Optional.ofNullable(request);
                });

        AccountResponse response = accountService.updateAccountRole(accountId, Role.ADMIN);

        assertThat(account.getRole()).isEqualTo(Role.ADMIN);
        assertThat(account.getTokenVersion()).isEqualTo(1L);
        assertThat(response.role()).isEqualTo(Role.ADMIN);

        assertThat(persistedRequest.get()).isNotNull();
        assertThat(persistedRequest.get().getStatus().name()).isEqualTo("COMPLETED");

        verify(workManagementManagerClient)
                .releaseReservation(eq(accountId), any(UUID.class));
    }

    @Test
    void updateRoleBlocksManagerPromotionWhenActiveProjectsExist() {
        UUID accountId = UUID.randomUUID();
        UUID projectId = UUID.randomUUID();

        UserAccount manager = new UserAccount(
                "Manager",
                "manager@ethiowork.test",
                passwordEncoder.encode("ManagerPass123!"),
                Role.MANAGER,
                true
        );

        when(userAccountRepository.findById(accountId))
                .thenReturn(Optional.of(manager));

        when(workManagementManagerClient.reserveAndCheckActiveProjects(
                eq(accountId),
                any(UUID.class)
        )).thenAnswer(inv -> new ReserveChangeResponse(
                inv.getArgument(1),
                accountId,
                List.of(new ActiveProjectSummary(projectId, "Alpha Portal"))
        ));

        assertThatThrownBy(() -> accountService.updateAccountRole(accountId, Role.ADMIN))
                .isInstanceOf(ManagerChangeBlockedException.class);

        assertThat(manager.getRole()).isEqualTo(Role.MANAGER);
        assertThat(manager.getTokenVersion()).isZero();

        verify(workManagementManagerClient)
                .releaseReservation(eq(accountId), any(UUID.class));
    }

    @Test
    void updateRoleCancelsSafelyWhenWorkManagementUnavailable() {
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

        when(workManagementManagerClient.reserveAndCheckActiveProjects(
                eq(accountId),
                any(UUID.class)
        )).thenThrow(new WorkManagementUnavailableException("Work Management down", null));

        assertThatThrownBy(() -> accountService.updateAccountRole(accountId, Role.ADMIN))
                .isInstanceOf(WorkManagementUnavailableException.class);

        assertThat(manager.getRole()).isEqualTo(Role.MANAGER);
        assertThat(manager.getTokenVersion()).isZero();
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

        assertThatThrownBy(() -> accountService.updateAccountRole(accountId, Role.MANAGER))
                .isInstanceOf(InvalidRoleTransitionException.class);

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

        assertThatThrownBy(() -> accountService.updateAccountRole(accountId, Role.EMPLOYEE))
                .isInstanceOf(InvalidRoleTransitionException.class);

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

        AccountResponse response = accountService.updateAccountRole(accountId, Role.EMPLOYEE);

        assertThat(account.getTokenVersion()).isZero();
        assertThat(response.role()).isEqualTo(Role.EMPLOYEE);

        verify(userAccountRepository, never()).save(any(UserAccount.class));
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

        when(userAccountRepository.findByIdForUpdate(adminId))
                .thenReturn(Optional.of(lastAdmin));

        when(userAccountRepository.lockAdminInvariantRow())
                .thenReturn((short) 1);

        when(userAccountRepository.countByRoleAndActiveTrue(Role.ADMIN))
                .thenReturn(1L);

        assertThatThrownBy(() -> accountService.updateAccountRole(adminId, Role.MANAGER))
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

        when(userAccountRepository.findByIdForUpdate(adminId))
                .thenReturn(Optional.of(admin));

        when(userAccountRepository.lockAdminInvariantRow())
                .thenReturn((short) 1);

        when(userAccountRepository.countByRoleAndActiveTrue(Role.ADMIN))
                .thenReturn(2L);

        when(userAccountRepository.save(any(UserAccount.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        AccountResponse response = accountService.updateAccountRole(adminId, Role.MANAGER);

        assertThat(admin.getRole()).isEqualTo(Role.MANAGER);
        assertThat(admin.getTokenVersion()).isEqualTo(1L);
        assertThat(response.role()).isEqualTo(Role.MANAGER);
    }
}
