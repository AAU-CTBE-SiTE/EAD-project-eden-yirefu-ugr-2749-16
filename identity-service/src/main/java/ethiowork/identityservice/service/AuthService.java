package ethiowork.identityservice.service;

import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ethiowork.identityservice.dto.AccountResponse;
import ethiowork.identityservice.dto.LoginRequest;
import ethiowork.identityservice.dto.LoginResponse;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.exception.InvalidCredentialsException;
import ethiowork.identityservice.repository.UserAccountRepository;
import ethiowork.identityservice.security.JwtService;
import ethiowork.identityservice.security.TraceIdFilter;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String INVALID_LOGIN_MESSAGE = "Invalid email or password.";

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService
    ) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);

        UserAccount user = userAccountRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> {
                    log.warn("SECURITY_EVENT event=login_failed traceId={} reason=invalid_credentials", TraceIdFilter.currentTraceId());
                    return new InvalidCredentialsException(INVALID_LOGIN_MESSAGE);
                });

        if (!user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.warn("SECURITY_EVENT event=login_failed traceId={} reason=invalid_credentials", TraceIdFilter.currentTraceId());
            throw new InvalidCredentialsException(INVALID_LOGIN_MESSAGE);
        }

        JwtService.IssuedToken issuedToken = jwtService.generateToken(user);
        return new LoginResponse(
                issuedToken.tokenValue(),
                "Bearer",
                issuedToken.expiresAt(),
                AccountResponse.from(user)
        );
    }

    @Transactional(readOnly = true)
    public AccountResponse getCurrentAccount(UUID userId) {
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new InvalidCredentialsException("Account is no longer available."));

        if (!user.isActive()) {
            throw new InvalidCredentialsException("Account is deactivated.");
        }

        return AccountResponse.from(user);
    }
}
