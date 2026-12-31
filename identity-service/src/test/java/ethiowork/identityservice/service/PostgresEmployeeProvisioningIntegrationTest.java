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

import ethiowork.identityservice.dto.CreateEmployeeAccountInternalRequest;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.repository.UserAccountRepository;
import ethiowork.identityservice.service.InternalEmployeeAccountService.ProvisioningResult;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class PostgresEmployeeProvisioningIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configurePostgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired
    private InternalEmployeeAccountService internalEmployeeAccountService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        userAccountRepository.deleteAll();
    }

    @Test
    void multipleNullProvisioningRequestIdsAreAllowedInPostgres() {
        String hash = passwordEncoder.encode("TestPassword123!");
        userAccountRepository.saveAndFlush(new UserAccount("Admin", "pg-admin@ethiowork.test", hash, Role.ADMIN, true));
        userAccountRepository.saveAndFlush(new UserAccount("Manager", "pg-mgr@ethiowork.test", hash, Role.MANAGER, true));

        assertThat(userAccountRepository.count()).isEqualTo(2);
    }

    @Test
    void concurrentEmployeeProvisioningWithSameRequestIdCreatesSingleRow() throws Exception {
        UUID requestId = UUID.randomUUID();
        CreateEmployeeAccountInternalRequest request = new CreateEmployeeAccountInternalRequest(
                requestId,
                "Concurrent Employee",
                "concurrent-emp@ethiowork.test",
                "TempPassword123!"
        );

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<ProvisioningResult> first = executor.submit(() -> invoke(request, ready, start));
            Future<ProvisioningResult> second = executor.submit(() -> invoke(request, ready, start));

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            ProvisioningResult r1 = first.get(30, TimeUnit.SECONDS);
            ProvisioningResult r2 = second.get(30, TimeUnit.SECONDS);

            assertThat(r1.account().id()).isEqualTo(r2.account().id());
            assertThat(List.of(r1.created(), r2.created())).containsExactlyInAnyOrder(true, false);
            assertThat(userAccountRepository.findAll()).hasSize(1);
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private ProvisioningResult invoke(
            CreateEmployeeAccountInternalRequest request,
            CountDownLatch ready,
            CountDownLatch start
    ) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting for concurrent test start.");
        }
        return internalEmployeeAccountService.createOrGetEmployeeAccount(request);
    }
}
