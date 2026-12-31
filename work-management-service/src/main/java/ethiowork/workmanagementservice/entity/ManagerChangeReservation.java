package ethiowork.workmanagementservice.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "manager_change_reservations")
public class ManagerChangeReservation {

    @Id
    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @Column(name = "manager_id", nullable = false, updatable = false)
    private UUID managerId;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ManagerChangeReservation() {
        // Required by JPA
    }

    public ManagerChangeReservation(UUID requestId, UUID managerId, Instant expiresAt, Instant createdAt) {
        this.requestId = requestId;
        this.managerId = managerId;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    public UUID getRequestId() { return requestId; }
    public UUID getManagerId() { return managerId; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
}
