package ethiowork.identityservice.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.exception.LastActiveAdminException;
import ethiowork.identityservice.repository.UserAccountRepository;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class PostgresAdminConcurrencyIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurePostgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add(
                "spring.datasource.driver-class-name",
                () -> "org.postgresql.Driver"
        );
    }

    @Autowired
    private AccountService accountService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private UUID firstAdminId;
    private UUID secondAdminId;

    @BeforeEach
    void setUp() {
        userAccountRepository.deleteAll();

        String passwordHash = passwordEncoder.encode("TestPassword123!");

        UserAccount firstAdmin = userAccountRepository.saveAndFlush(
                new UserAccount(
                        "Concurrency Admin One",
                        "concurrency-one@ethiowork.test",
                        passwordHash,
                        Role.ADMIN,
                        true
                )
        );

        UserAccount secondAdmin = userAccountRepository.saveAndFlush(
                new UserAccount(
                        "Concurrency Admin Two",
                        "concurrency-two@ethiowork.test",
                        passwordHash,
                        Role.ADMIN,
                        true
                )
        );

        firstAdminId = firstAdmin.getId();
        secondAdminId = secondAdmin.getId();

        assertThat(userAccountRepository.countByRoleAndActiveTrue(Role.ADMIN))
                .isEqualTo(2);
    }

    @Test
    void concurrentAdminDeactivationMustPreserveOneActiveAdmin()
            throws Exception {

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Boolean> firstAttempt = executor.submit(() ->
                    attemptDeactivation(firstAdminId, ready, start)
            );

            Future<Boolean> secondAttempt = executor.submit(() ->
                    attemptDeactivation(secondAdminId, ready, start)
            );

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();

            start.countDown();

            List<Boolean> outcomes = List.of(
                    firstAttempt.get(30, TimeUnit.SECONDS),
                    secondAttempt.get(30, TimeUnit.SECONDS)
            );

            assertThat(outcomes)
                    .containsExactlyInAnyOrder(true, false);

            assertThat(userAccountRepository.countByRoleAndActiveTrue(Role.ADMIN))
                    .isEqualTo(1);
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private boolean attemptDeactivation(
            UUID accountId,
            CountDownLatch ready,
            CountDownLatch start
    ) throws InterruptedException {

        ready.countDown();

        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException(
                    "Timed out waiting for concurrent test start."
            );
        }

        try {
            accountService.updateAccountStatus(accountId, false);
            return true;
        } catch (LastActiveAdminException exception) {
            return false;
        }
    }
}
