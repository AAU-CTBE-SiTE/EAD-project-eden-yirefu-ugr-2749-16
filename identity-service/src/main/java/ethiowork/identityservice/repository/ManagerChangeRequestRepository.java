package ethiowork.identityservice.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import ethiowork.identityservice.entity.ManagerChangeRequest;

public interface ManagerChangeRequestRepository extends JpaRepository<ManagerChangeRequest, UUID> {
    List<ManagerChangeRequest> findByManagerIdOrderByCreatedAtDesc(UUID managerId);
}
