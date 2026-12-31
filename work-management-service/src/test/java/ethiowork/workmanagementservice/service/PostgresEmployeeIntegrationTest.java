package ethiowork.workmanagementservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import ethiowork.workmanagementservice.dto.CreateEmployeeRequest;
import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.EmployeeProvisioningStatus;
import ethiowork.workmanagementservice.exception.DuplicateEmployeeEmailException;
import ethiowork.workmanagementservice.repository.EmployeeRepository;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class PostgresEmployeeIntegrationTest {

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
    private EmployeeStateService employeeStateService;

    @Autowired
    private EmployeeRepository employeeRepository;

    @BeforeEach
    void setUp() {
        employeeRepository.deleteAll();
    }

    @Test
    void multipleNullUserIdsAllowedWhilePendingAndUniqueUserIdEnforced() {
        Employee first = employeeRepository.saveAndFlush(new Employee(
                UUID.randomUUID(), "First Pending", "first@ethiowork.test", "Engineer", null, null
        ));
        Employee second = employeeRepository.saveAndFlush(new Employee(
                UUID.randomUUID(), "Second Pending", "second@ethiowork.test", "Engineer", null, null
        ));
        assertThat(employeeRepository.count()).isEqualTo(2);

        UUID sharedUserId = UUID.randomUUID();
        first.setUserId(sharedUserId);
        first.setProvisioningStatus(EmployeeProvisioningStatus.ACTIVATION_PENDING);
        employeeRepository.saveAndFlush(first);

        second.setUserId(sharedUserId);
        assertThatThrownBy(() -> employeeRepository.saveAndFlush(second))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void concurrentDuplicateEmailCreationAllowsOnlyOneRow() throws Exception {
        CreateEmployeeRequest request = new CreateEmployeeRequest(
                "Concurrent Emp",
                "concurrent-pg@ethiowork.test",
                "TempPassword123!",
                "Backend Engineer",
                null,
                null
        );

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Boolean> first = executor.submit(() -> attemptCreate(request, ready, start));
            Future<Boolean> second = executor.submit(() -> attemptCreate(request, ready, start));

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Boolean> outcomes = List.of(
                    first.get(30, TimeUnit.SECONDS),
                    second.get(30, TimeUnit.SECONDS)
            );

            assertThat(outcomes).containsExactlyInAnyOrder(true, false);
            assertThat(employeeRepository.count()).isEqualTo(1);
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private boolean attemptCreate(
            CreateEmployeeRequest request,
            CountDownLatch ready,
            CountDownLatch start
    ) throws InterruptedException {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting for concurrent test start.");
        }
        try {
            employeeStateService.createPendingRecord(request);
            return true;
        } catch (DuplicateEmployeeEmailException ex) {
            return false;
        }
    }
}
