package ethiowork.workmanagementservice.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ethiowork.workmanagementservice.dto.ManagerChangeCheckRequest;
import ethiowork.workmanagementservice.dto.ManagerChangeCheckResponse;
import ethiowork.workmanagementservice.dto.ManagerChangeCheckResponse.ActiveProjectSummary;
import ethiowork.workmanagementservice.entity.ManagerChangeReservation;
import ethiowork.workmanagementservice.entity.ProjectStatus;
import ethiowork.workmanagementservice.exception.ResourceConflictException;
import ethiowork.workmanagementservice.repository.ManagerChangeCoordinationLockRepository;
import ethiowork.workmanagementservice.repository.ManagerChangeReservationRepository;
import ethiowork.workmanagementservice.repository.ProjectRepository;

@Service
public class ManagerChangeReservationService {

    private static final short COORDINATION_LOCK_ID = 1;

    private final ManagerChangeReservationRepository reservationRepository;
    private final ManagerChangeCoordinationLockRepository coordinationLockRepository;
    private final ProjectRepository projectRepository;
    private final Clock clock;

    public ManagerChangeReservationService(
            ManagerChangeReservationRepository reservationRepository,
            ManagerChangeCoordinationLockRepository coordinationLockRepository,
            ProjectRepository projectRepository,
            Clock clock
    ) {
        this.reservationRepository = reservationRepository;
        this.coordinationLockRepository = coordinationLockRepository;
        this.projectRepository = projectRepository;
        this.clock = clock;
    }

    @Transactional
    public ManagerChangeCheckResponse reserveAndCheckActiveProjects(
            UUID managerId,
            ManagerChangeCheckRequest request
    ) {
        acquireCoordinationLock();

        Instant now = clock.instant();
        reservationRepository.deleteByExpiresAtBefore(now);

        ManagerChangeReservation reservation = reservationRepository.findById(request.requestId())
                .orElse(null);

        if (reservation != null && !reservation.getManagerId().equals(managerId)) {
            throw new ResourceConflictException(
                    "Reservation request ID is already owned by a different manager."
            );
        }

        if (reservation == null) {
            if (reservationRepository.existsByManagerIdAndExpiresAtAfter(managerId, now)) {
                throw new ResourceConflictException(
                        "Manager already has an active change reservation."
                );
            }

            Instant expiresAt = now.plusSeconds(request.ttlSeconds());
            reservation = reservationRepository.saveAndFlush(
                    new ManagerChangeReservation(request.requestId(), managerId, expiresAt, now)
            );
        }

        List<ActiveProjectSummary> activeProjects = projectRepository
                .findByManagerIdAndStatus(managerId, ProjectStatus.ACTIVE).stream()
                .map(project -> new ActiveProjectSummary(project.getId(), project.getName()))
                .toList();

        return new ManagerChangeCheckResponse(
                reservation.getRequestId(),
                reservation.getManagerId(),
                activeProjects
        );
    }

    @Transactional
    public void releaseReservation(UUID managerId, UUID requestId) {
        acquireCoordinationLock();
        reservationRepository.deleteByRequestIdAndManagerId(requestId, managerId);
    }

    @Transactional(readOnly = true)
    public boolean hasActiveReservation(UUID managerId) {
        return reservationRepository.existsByManagerIdAndExpiresAtAfter(managerId, clock.instant());
    }

    private void acquireCoordinationLock() {
        coordinationLockRepository.findByIdForUpdate(COORDINATION_LOCK_ID)
                .orElseThrow(() -> new IllegalStateException(
                        "Manager-change coordination lock row is missing."
                ));
    }
}