package ethiowork.workmanagementservice.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import ethiowork.workmanagementservice.entity.Client;
import ethiowork.workmanagementservice.entity.ClientStatus;

public interface ClientRepository extends JpaRepository<Client, UUID>, JpaSpecificationExecutor<Client> {
    boolean existsByNameIgnoreCase(String name);
    Optional<Client> findByNameIgnoreCase(String name);
    long countByStatus(ClientStatus status);
}
