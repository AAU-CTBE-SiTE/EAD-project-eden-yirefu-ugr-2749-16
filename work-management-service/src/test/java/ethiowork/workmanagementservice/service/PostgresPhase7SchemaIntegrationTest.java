package ethiowork.workmanagementservice.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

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

import ethiowork.workmanagementservice.entity.Client;
import ethiowork.workmanagementservice.entity.ClientStatus;
import ethiowork.workmanagementservice.entity.Employee;
import ethiowork.workmanagementservice.entity.EmployeeProvisioningStatus;
import ethiowork.workmanagementservice.entity.Project;
import ethiowork.workmanagementservice.entity.ProjectMember;
import ethiowork.workmanagementservice.entity.Timesheet;
import ethiowork.workmanagementservice.repository.ClientRepository;
import ethiowork.workmanagementservice.repository.EmployeeRepository;
import ethiowork.workmanagementservice.repository.ProjectMemberRepository;
import ethiowork.workmanagementservice.repository.ProjectRepository;
import ethiowork.workmanagementservice.repository.TimesheetRepository;

/**
 * Verifies Flyway V1-V7 migrations + Hibernate ddl-auto: validate + unique/check constraints on real PostgreSQL 16.
 */
@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class PostgresPhase7SchemaIntegrationTest {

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

    @Autowired private ClientRepository clientRepository;
    @Autowired private ProjectRepository projectRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private ProjectMemberRepository projectMemberRepository;
    @Autowired private TimesheetRepository timesheetRepository;

    @Test
    void enforcesPhase7UniqueAndCheckConstraintsOnPostgres16() {
        Client client = clientRepository.saveAndFlush(
                new Client("Unique Corp", "Contact", "c@corp.test", null, null, ClientStatus.ACTIVE)
        );
        assertThat(client.getId()).isNotNull();

        assertThatThrownBy(() -> clientRepository.saveAndFlush(
                new Client("Unique Corp", null, null, null, null, ClientStatus.ACTIVE)
        )).isInstanceOf(DataIntegrityViolationException.class);

        UUID managerId = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();

        // chk_projects_dates violation
        assertThatThrownBy(() -> projectRepository.saveAndFlush(new Project(
                "Invalid Dates", null, client.getId(), managerId,
                LocalDate.of(2026, 7, 10), LocalDate.of(2026, 7, 1),
                new BigDecimal("100.00"), adminId
        ))).isInstanceOf(DataIntegrityViolationException.class);

        Project project = projectRepository.saveAndFlush(new Project(
                "Valid Project", null, client.getId(), managerId,
                LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 31),
                new BigDecimal("50000.00"), adminId
        ));

        Employee emp = new Employee(UUID.randomUUID(), "PG Emp", "pgemp@ethiowork.test", "Dev", null, null);
        emp.setUserId(UUID.randomUUID());
        emp.setProvisioningStatus(EmployeeProvisioningStatus.ACTIVE);
        emp.setActive(true);
        emp = employeeRepository.saveAndFlush(emp);

        projectMemberRepository.saveAndFlush(new ProjectMember(project.getId(), emp.getId(), managerId));
        UUID empId = emp.getId();
        UUID projectId = project.getId();
        assertThatThrownBy(() -> projectMemberRepository.saveAndFlush(
                new ProjectMember(projectId, empId, managerId)
        )).isInstanceOf(DataIntegrityViolationException.class);

        // chk_ts_hours violation (> 24)
        assertThatThrownBy(() -> timesheetRepository.saveAndFlush(new Timesheet(
                empId, projectId, null, LocalDate.of(2026, 7, 2),
                new BigDecimal("25.00"), "Too many hours"
        ))).isInstanceOf(DataIntegrityViolationException.class);
    }
}
