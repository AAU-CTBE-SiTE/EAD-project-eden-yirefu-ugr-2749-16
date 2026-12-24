package ethiowork.identityservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import ethiowork.identityservice.dto.LoginRequest;
import ethiowork.identityservice.dto.LoginResponse;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.exception.InvalidCredentialsException;
import ethiowork.identityservice.repository.UserAccountRepository;
import ethiowork.identityservice.security.JwtService;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private JwtService jwtService;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        authService = new AuthService(userAccountRepository, passwordEncoder, jwtService);
    }

    @Test
    void loginSucceedsWithValidCredentials() {
        UserAccount user = new UserAccount(
                "Selam Tesfaye",
                "selam@ethiowork.test",
                passwordEncoder.encode("StrongPass123!"),
                Role.EMPLOYEE,
                true
        );
        UUID userId = UUID.randomUUID();
        ReflectionTestUtils.setField(user, "id", userId);
        Instant expiresAt = Instant.now().plusSeconds(1800);

        when(userAccountRepository.findByEmailIgnoreCase("selam@ethiowork.test"))
                .thenReturn(Optional.of(user));
        when(jwtService.generateToken(user))
                .thenReturn(new JwtService.IssuedToken("signed.jwt.token", expiresAt));

        LoginResponse response = authService.login(new LoginRequest("Selam@EthioWork.Test", "StrongPass123!"));

        assertThat(response.accessToken()).isEqualTo("signed.jwt.token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresAt()).isEqualTo(expiresAt);
        assertThat(response.user().id()).isEqualTo(userId);
        assertThat(response.user().email()).isEqualTo("selam@ethiowork.test");
        assertThat(response.user().role()).isEqualTo(Role.EMPLOYEE);
        verify(jwtService).generateToken(user);
    }

    @Test
    void loginRejectsWrongPassword() {
        UserAccount user = new UserAccount(
                "Selam Tesfaye",
                "selam@ethiowork.test",
                passwordEncoder.encode("StrongPass123!"),
                Role.EMPLOYEE,
                true
        );
        when(userAccountRepository.findByEmailIgnoreCase("selam@ethiowork.test"))
                .thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("selam@ethiowork.test", "WrongPass!")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password.");
    }

    @Test
    void loginRejectsUnknownEmailWithGenericMessage() {
        when(userAccountRepository.findByEmailIgnoreCase("missing@ethiowork.test"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("missing@ethiowork.test", "StrongPass123!")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password.");
    }

    @Test
    void loginRejectsDeactivatedAccount() {
        UserAccount user = new UserAccount(
                "Inactive User",
                "inactive@ethiowork.test",
                passwordEncoder.encode("StrongPass123!"),
                Role.MANAGER,
                false
        );
        when(userAccountRepository.findByEmailIgnoreCase("inactive@ethiowork.test"))
                .thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login(new LoginRequest("inactive@ethiowork.test", "StrongPass123!")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password.");
    }

    @Test
    void getCurrentAccountRejectsDeactivatedUser() {
        UUID userId = UUID.randomUUID();
        UserAccount user = new UserAccount(
                "Inactive User",
                "inactive@ethiowork.test",
                passwordEncoder.encode("StrongPass123!"),
                Role.EMPLOYEE,
                false
        );
        when(userAccountRepository.findById(userId)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.getCurrentAccount(userId))
                .isInstanceOf(InvalidCredentialsException.class);
    }
}
