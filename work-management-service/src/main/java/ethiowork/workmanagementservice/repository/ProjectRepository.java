package ethiowork.workmanagementservice.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ethiowork.workmanagementservice.entity.Project;
import ethiowork.workmanagementservice.entity.ProjectStatus;

public interface ProjectRepository extends JpaRepository<Project, UUID>, JpaSpecificationExecutor<Project> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Project p WHERE p.id = :id")
    Optional<Project> findByIdForUpdate(@Param("id") UUID id);

    List<Project> findByManagerId(UUID managerId);

    List<Project> findByManagerIdAndStatus(UUID managerId, ProjectStatus status);

    List<Project> findByClientId(UUID clientId);

    List<Project> findByClientIdAndManagerId(UUID clientId, UUID managerId);

    boolean existsByClientIdAndManagerId(UUID clientId, UUID managerId);

    @Query("SELECT DISTINCT p.clientId FROM Project p WHERE p.managerId = :managerId")
    List<UUID> findDistinctClientIdsByManagerId(@Param("managerId") UUID managerId);

    List<Project> findByClientIdIn(Collection<UUID> clientIds);

    List<Project> findByClientIdInAndManagerId(Collection<UUID> clientIds, UUID managerId);

    long countByStatus(ProjectStatus status);

    long countByManagerId(UUID managerId);

    long countByManagerIdAndStatus(UUID managerId, ProjectStatus status);
}
