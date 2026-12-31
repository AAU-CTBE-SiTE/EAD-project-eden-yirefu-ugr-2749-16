package ethiowork.workmanagementservice.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ethiowork.workmanagementservice.entity.TaskEntity;
import ethiowork.workmanagementservice.entity.TaskStatus;

public interface TaskRepository extends JpaRepository<TaskEntity, UUID>, JpaSpecificationExecutor<TaskEntity> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TaskEntity t WHERE t.id = :id")
    Optional<TaskEntity> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByProjectIdAndDeadlineBefore(UUID projectId, LocalDate startDate);

    boolean existsByProjectIdAndDeadlineAfter(UUID projectId, LocalDate endDate);

    List<TaskEntity> findByProjectId(UUID projectId);

    long countByProjectId(UUID projectId);

    long countByProjectIdAndStatus(UUID projectId, TaskStatus status);

    @Query("""
            SELECT COUNT(t)
            FROM TaskEntity t
            WHERE t.projectId = :projectId
              AND t.status <> ethiowork.workmanagementservice.entity.TaskStatus.COMPLETED
              AND t.deadline < :today
            """)
    long countOverdueByProjectId(@Param("projectId") UUID projectId, @Param("today") LocalDate today);

    long countByStatus(TaskStatus status);

    @Query("""
            SELECT COUNT(t)
            FROM TaskEntity t
            WHERE t.status <> ethiowork.workmanagementservice.entity.TaskStatus.COMPLETED
              AND t.deadline < :today
            """)
    long countOverdueAll(@Param("today") LocalDate today);

    @Query("""
            SELECT COUNT(t)
            FROM TaskEntity t
            JOIN Project p ON p.id = t.projectId
            WHERE p.managerId = :managerId
            """)
    long countByManagerId(@Param("managerId") UUID managerId);

    @Query("""
            SELECT COUNT(t)
            FROM TaskEntity t
            JOIN Project p ON p.id = t.projectId
            WHERE p.managerId = :managerId AND t.status = :status
            """)
    long countByManagerIdAndStatus(@Param("managerId") UUID managerId, @Param("status") TaskStatus status);

    @Query("""
            SELECT COUNT(t)
            FROM TaskEntity t
            JOIN Project p ON p.id = t.projectId
            WHERE p.managerId = :managerId
              AND t.status <> ethiowork.workmanagementservice.entity.TaskStatus.COMPLETED
              AND t.deadline < :today
            """)
    long countOverdueByManagerId(@Param("managerId") UUID managerId, @Param("today") LocalDate today);

    long countByAssigneeEmployeeId(UUID employeeId);

    long countByAssigneeEmployeeIdAndStatus(UUID employeeId, TaskStatus status);

    @Query("""
            SELECT COUNT(t)
            FROM TaskEntity t
            WHERE t.assigneeEmployeeId = :employeeId
              AND t.status <> ethiowork.workmanagementservice.entity.TaskStatus.COMPLETED
              AND t.deadline < :today
            """)
    long countOverdueByAssigneeEmployeeId(@Param("employeeId") UUID employeeId, @Param("today") LocalDate today);
}
