package ethiowork.identityservice.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    long countByRoleAndActiveTrue(Role role);

    @Query(
        value = "SELECT id FROM admin_invariant_lock WHERE id = 1 FOR UPDATE",
        nativeQuery = true
    )
    Short lockAdminInvariantRow();

    Page<UserAccount> findByRole(Role role, Pageable pageable);

    Page<UserAccount> findByActive(boolean active, Pageable pageable);

    Page<UserAccount> findByRoleAndActive(Role role, boolean active, Pageable pageable);
}
