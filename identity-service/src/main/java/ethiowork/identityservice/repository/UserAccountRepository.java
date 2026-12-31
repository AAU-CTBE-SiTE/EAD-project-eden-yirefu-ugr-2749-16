package ethiowork.identityservice.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import ethiowork.identityservice.dto.TokenVersionEntry;
import ethiowork.identityservice.entity.Role;
import ethiowork.identityservice.entity.UserAccount;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByEmailIgnoreCase(String email);

    Optional<UserAccount> findByProvisioningRequestId(UUID provisioningRequestId);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    long countByRoleAndActiveTrue(Role role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM UserAccount u WHERE u.id = :id")
    Optional<UserAccount> findByIdForUpdate(@Param("id") UUID id);

    @Query(
        value = "SELECT id FROM admin_invariant_lock WHERE id = 1 FOR UPDATE",
        nativeQuery = true
    )
    Short lockAdminInvariantRow();

    @Query("""
        SELECT new ethiowork.identityservice.dto.TokenVersionEntry(
            u.id, u.active, u.role, u.tokenVersion
        )
        FROM UserAccount u
        ORDER BY u.id ASC
        """)
    List<TokenVersionEntry> findAllTokenVersionEntries();

    Page<UserAccount> findByRole(Role role, Pageable pageable);

    Page<UserAccount> findByActive(boolean active, Pageable pageable);

    Page<UserAccount> findByRoleAndActive(Role role, boolean active, Pageable pageable);
}
