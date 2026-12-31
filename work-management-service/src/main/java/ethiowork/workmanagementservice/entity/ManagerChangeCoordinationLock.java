package ethiowork.workmanagementservice.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "manager_change_coordination_lock")
public class ManagerChangeCoordinationLock {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private Short id;

    protected ManagerChangeCoordinationLock() {
    }

    public Short getId() {
        return id;
    }
}
