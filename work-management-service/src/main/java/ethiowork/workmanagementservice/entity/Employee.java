package ethiowork.workmanagementservice.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "employees",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_employees_user_id", columnNames = "user_id"),
                @UniqueConstraint(name = "uk_employees_provisioning_request_id", columnNames = "provisioning_request_id"),
                @UniqueConstraint(name = "uk_employees_email", columnNames = "email")
        },
        indexes = {
                @Index(name = "idx_employees_active", columnList = "active"),
                @Index(name = "idx_employees_provisioning_status", columnList = "provisioning_status"),
                @Index(name = "idx_employees_full_name", columnList = "full_name")
        }
)
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "provisioning_request_id", nullable = false, updatable = false)
    private UUID provisioningRequestId;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @Column(name = "position", nullable = false, length = 120)
    private String position;

    @Column(name = "contact_phone", length = 40)
    private String contactPhone;

    @Column(name = "contact_address", length = 255)
    private String contactAddress;

    @Column(name = "active", nullable = false)
    private boolean active = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "provisioning_status", nullable = false, length = 32)
    private EmployeeProvisioningStatus provisioningStatus;

    @Column(name = "last_sync_error", length = 255)
    private String lastSyncError;

    @Column(name = "name_sync_pending", nullable = false)
    private boolean nameSyncPending = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Employee() {
        // Required by JPA
    }

    public Employee(
            UUID provisioningRequestId,
            String fullName,
            String email,
            String position,
            String contactPhone,
            String contactAddress
    ) {
        this.provisioningRequestId = provisioningRequestId;
        this.fullName = fullName;
        this.email = email;
        this.position = position;
        this.contactPhone = contactPhone;
        this.contactAddress = contactAddress;
        this.active = false;
        this.provisioningStatus = EmployeeProvisioningStatus.IDENTITY_PENDING;
        this.nameSyncPending = false;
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

    public UUID getId() {
        return id;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public UUID getProvisioningRequestId() {
        return provisioningRequestId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPosition() {
        return position;
    }

    public void setPosition(String position) {
        this.position = position;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public void setContactPhone(String contactPhone) {
        this.contactPhone = contactPhone;
    }

    public String getContactAddress() {
        return contactAddress;
    }

    public void setContactAddress(String contactAddress) {
        this.contactAddress = contactAddress;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public EmployeeProvisioningStatus getProvisioningStatus() {
        return provisioningStatus;
    }

    public void setProvisioningStatus(EmployeeProvisioningStatus provisioningStatus) {
        this.provisioningStatus = provisioningStatus;
    }

    public String getLastSyncError() {
        return lastSyncError;
    }

    public void setLastSyncError(String lastSyncError) {
        this.lastSyncError = lastSyncError;
    }

    public boolean isNameSyncPending() {
        return nameSyncPending;
    }

    public void setNameSyncPending(boolean nameSyncPending) {
        this.nameSyncPending = nameSyncPending;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
