package ethiowork.workmanagementservice.repository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ethiowork.workmanagementservice.entity.Timesheet;
import ethiowork.workmanagementservice.entity.TimesheetStatus;

public interface TimesheetRepository extends JpaRepository<Timesheet, UUID>, JpaSpecificationExecutor<Timesheet> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT ts FROM Timesheet ts WHERE ts.id = :id")
    Optional<Timesheet> findByIdForUpdate(@Param("id") UUID id);

    long countByStatus(TimesheetStatus status);

    @Query("SELECT COALESCE(SUM(ts.hours), 0) FROM Timesheet ts WHERE ts.status = :status")
    BigDecimal sumHoursByStatus(@Param("status") TimesheetStatus status);

    @Query("SELECT COALESCE(SUM(ts.hours), 0) FROM Timesheet ts WHERE ts.projectId = :projectId AND ts.status = :status")
    BigDecimal sumHoursByProjectIdAndStatus(@Param("projectId") UUID projectId, @Param("status") TimesheetStatus status);

    @Query("""
            SELECT COUNT(ts)
            FROM Timesheet ts
            JOIN Project p ON p.id = ts.projectId
            WHERE p.managerId = :managerId AND ts.status = :status
            """)
    long countByManagerIdAndStatus(@Param("managerId") UUID managerId, @Param("status") TimesheetStatus status);

    @Query("""
            SELECT COALESCE(SUM(ts.hours), 0)
            FROM Timesheet ts
            JOIN Project p ON p.id = ts.projectId
            WHERE p.managerId = :managerId AND ts.status = :status
            """)
    BigDecimal sumHoursByManagerIdAndStatus(@Param("managerId") UUID managerId, @Param("status") TimesheetStatus status);

    long countByEmployeeIdAndStatus(UUID employeeId, TimesheetStatus status);

    @Query("SELECT COALESCE(SUM(ts.hours), 0) FROM Timesheet ts WHERE ts.employeeId = :employeeId AND ts.status = :status")
    BigDecimal sumHoursByEmployeeIdAndStatus(@Param("employeeId") UUID employeeId, @Param("status") TimesheetStatus status);
}
