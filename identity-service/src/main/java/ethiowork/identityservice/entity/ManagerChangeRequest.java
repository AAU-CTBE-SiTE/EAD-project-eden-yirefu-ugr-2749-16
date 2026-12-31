package ethiowork.identityservice.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "manager_change_requests")
public class ManagerChangeRequest {

    @Id
    private UUID id;

    @Column(name = "manager_id", nullable = false)
    private UUID managerId;

    @Column(name = "requested_by")
    private UUID requestedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "change_type", nullable = false, length = 32)
    private ManagerChangeType changeType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private ManagerChangeStatus status;

    @Column(name = "blocking_projects", length = 1000)
    private String blockingProjects;

    @Column(name = "reason", length = 255)
    private String reason;

    @Column(name = "trace_id", nullable = false, length = 64)
    private String traceId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected ManagerChangeRequest() {
        // Required by JPA
    }

    public ManagerChangeRequest(
            UUID id,
            UUID managerId,
            UUID requestedBy,
            ManagerChangeType changeType,
            String traceId
    ) {
        this.id = id;
        this.managerId = managerId;
        this.requestedBy = requestedBy;
        this.changeType = changeType;
        this.status = ManagerChangeStatus.PENDING;
        this.traceId = traceId;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getManagerId() { return managerId; }
    public UUID getRequestedBy() { return requestedBy; }
    public ManagerChangeType getChangeType() { return changeType; }
    public ManagerChangeStatus getStatus() { return status; }
    public String getBlockingProjects() { return blockingProjects; }
    public String getReason() { return reason; }
    public String getTraceId() { return traceId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }

    public void markCompleted() {
        this.status = ManagerChangeStatus.COMPLETED;
        this.completedAt = Instant.now();
    }

    public void markCancelled(String reason, String blockingProjects) {
        this.status = ManagerChangeStatus.CANCELLED;
        this.reason = reason;
        this.blockingProjects = blockingProjects;
        this.completedAt = Instant.now();
    }
}
