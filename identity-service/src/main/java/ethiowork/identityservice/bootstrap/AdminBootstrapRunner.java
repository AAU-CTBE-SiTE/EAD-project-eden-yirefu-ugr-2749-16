package ethiowork.identityservice.bootstrap;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.repository.UserAccountRepository;


@Component
@Profile("dev")
@ConditionalOnProperty(name = "app.bootstrap.admin.enabled", havingValue = "true")
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final String fullName;
    private final String email;
    private final String password;

    public AdminBootstrapRunner(
            UserAccountRepository userAccountRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.bootstrap.admin.full-name:}") String fullName,
            @Value("${app.bootstrap.admin.email:}") String email,
            @Value("${app.bootstrap.admin.password:}") String password
    ) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.fullName = fullName;
        this.email = email;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (fullName.isBlank() || email.isBlank() || password.isBlank()) {
            throw new IllegalStateException(
                    "When ADMIN_BOOTSTRAP_ENABLED=true, ADMIN_BOOTSTRAP_FULL_NAME, ADMIN_BOOTSTRAP_EMAIL, and ADMIN_BOOTSTRAP_PASSWORD must be set."
            );
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userAccountRepository.existsByEmailIgnoreCase(normalizedEmail)
                || userAccountRepository.existsByRole(Role.ADMIN)) {
            log.info("Initial ADMIN bootstrap skipped: an ADMIN account already exists.");
            return;
        }

        UserAccount admin = new UserAccount(
                fullName.trim(),
                normalizedEmail,
                passwordEncoder.encode(password),
                Role.ADMIN,
                true
        );
        userAccountRepository.save(admin);
        log.info("Initial ADMIN account created for email={}", normalizedEmail);
    }
}
