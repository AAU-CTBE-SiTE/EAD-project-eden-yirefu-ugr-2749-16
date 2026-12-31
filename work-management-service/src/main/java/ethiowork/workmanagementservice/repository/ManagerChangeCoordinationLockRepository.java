package ethiowork.workmanagementservice.repository;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ethiowork.workmanagementservice.entity.ManagerChangeCoordinationLock;

public interface ManagerChangeCoordinationLockRepository
        extends JpaRepository<ManagerChangeCoordinationLock, Short> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM ManagerChangeCoordinationLock l WHERE l.id = :id")
    Optional<ManagerChangeCoordinationLock> findByIdForUpdate(@Param("id") Short id);
}
