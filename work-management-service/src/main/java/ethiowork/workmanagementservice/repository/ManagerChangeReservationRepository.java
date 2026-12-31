package ethiowork.workmanagementservice.repository;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ethiowork.workmanagementservice.entity.ManagerChangeReservation;

public interface ManagerChangeReservationRepository extends JpaRepository<ManagerChangeReservation, UUID> {

    boolean existsByManagerIdAndExpiresAtAfter(UUID managerId, Instant now);

    long deleteByExpiresAtBefore(Instant now);

    long deleteByRequestIdAndManagerId(UUID requestId, UUID managerId);
}
