package ethiowork.workmanagementservice.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ethiowork.workmanagementservice.entity.ProjectMember;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, UUID> {

    boolean existsByProjectIdAndEmployeeId(UUID projectId, UUID employeeId);

    Optional<ProjectMember> findByProjectIdAndEmployeeId(UUID projectId, UUID employeeId);

    List<ProjectMember> findByProjectId(UUID projectId);

    List<ProjectMember> findByEmployeeId(UUID employeeId);

    long countByProjectId(UUID projectId);

    long countByEmployeeId(UUID employeeId);

    @Query("""
            SELECT DISTINCT pm.employeeId
            FROM ProjectMember pm
            JOIN Project p ON p.id = pm.projectId
            WHERE p.managerId = :managerId
            """)
    List<UUID> findDistinctEmployeeIdsManagedBy(@Param("managerId") UUID managerId);

    @Query("""
            SELECT COUNT(pm) > 0
            FROM ProjectMember pm
            JOIN Project p ON p.id = pm.projectId
            WHERE p.managerId = :managerId AND pm.employeeId = :employeeId
            """)
    boolean isEmployeeInProjectManagedBy(@Param("managerId") UUID managerId, @Param("employeeId") UUID employeeId);
}
