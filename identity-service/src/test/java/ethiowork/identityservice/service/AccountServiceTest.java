package ethiowork.identityservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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

        when(userAccountRepository.countByRoleAndActiveTrue(Role.ADMIN))
                .thenReturn(1L);

        assertThatThrownBy(() ->
                accountService.updateAccountStatus(adminId, false)
        )
                .isInstanceOf(LastActiveAdminException.class)
                .hasMessageContaining("last active ADMIN");
    }
}
