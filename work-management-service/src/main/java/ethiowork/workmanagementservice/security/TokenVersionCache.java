package ethiowork.workmanagementservice.security;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.LongSupplier;

import org.springframework.security.oauth2.jwt.Jwt;

public class TokenVersionCache {

    private static final Set<String> ALLOWED_ROLES = Set.of("ADMIN", "MANAGER", "EMPLOYEE");

    private final long maxSnapshotAgeNanos;
    private final LongSupplier nanoTimeSource;
    private final AtomicReference<Snapshot> currentSnapshot = new AtomicReference<>();

    public TokenVersionCache(Duration maxSnapshotAge) {
        this(maxSnapshotAge, System::nanoTime);
    }

    public TokenVersionCache(Duration maxSnapshotAge, LongSupplier nanoTimeSource) {
        this.maxSnapshotAgeNanos = maxSnapshotAge.toNanos();
        this.nanoTimeSource = nanoTimeSource;
    }

    /**
     * Validates and atomically publishes a complete snapshot using the monotonic fetch-start timestamp.
     * Throws IllegalArgumentException if incomplete, malformed, or inconsistent, leaving the previous
     * valid snapshot and its original fetch-start timestamp untouched.
     */
    public void publishSnapshot(TokenVersionSnapshotResponse response, long fetchStartedNanos) {
        if (response == null) {
            throw new IllegalArgumentException("Snapshot response must not be null.");
        }
        if (response.generatedAt() == null) {
            throw new IllegalArgumentException("Snapshot generatedAt must not be null.");
        }
        if (response.totalCount() == null || response.totalCount() < 0) {
            throw new IllegalArgumentException("Snapshot totalCount must be non-negative.");
        }
        if (response.accounts() == null) {
            throw new IllegalArgumentException("Snapshot accounts list must not be null.");
        }
        if (response.accounts().size() != response.totalCount()) {
            throw new IllegalArgumentException(
                    "Snapshot count mismatch: expected " + response.totalCount()
                            + " but received " + response.accounts().size()
            );
        }

        Map<UUID, TokenVersionEntry> entries = new HashMap<>(response.accounts().size());
        for (TokenVersionEntry entry : response.accounts()) {
            if (entry == null
                    || entry.id() == null
                    || entry.active() == null
                    || entry.role() == null
                    || entry.tokenVersion() == null) {
                throw new IllegalArgumentException("Snapshot contains null account entry or field.");
            }
            if (!ALLOWED_ROLES.contains(entry.role())) {
                throw new IllegalArgumentException("Snapshot contains unrecognized role: " + entry.role());
            }
            if (entry.tokenVersion() < 0) {
                throw new IllegalArgumentException("Snapshot contains negative tokenVersion.");
            }
            if (entries.putIfAbsent(entry.id(), entry) != null) {
                throw new IllegalArgumentException("Snapshot contains duplicate account id: " + entry.id());
            }
        }

        currentSnapshot.set(new Snapshot(
                Map.copyOf(entries),
                fetchStartedNanos,
                response.generatedAt()
        ));
    }

    public boolean isFresh() {
        Snapshot snapshot = currentSnapshot.get();
        if (snapshot == null) {
            return false;
        }
        long elapsedNanos = nanoTimeSource.getAsLong() - snapshot.fetchStartedNanos();
        return elapsedNanos >= 0 && elapsedNanos < maxSnapshotAgeNanos;
    }

    public Snapshot getSnapshot() {
        return currentSnapshot.get();
    }

    public ValidationResult validate(Jwt jwt) {
        Snapshot snapshot = currentSnapshot.get();
        if (snapshot == null) {
            return ValidationResult.STALE_OR_UNINITIALIZED;
        }
        long elapsedNanos = nanoTimeSource.getAsLong() - snapshot.fetchStartedNanos();
        if (elapsedNanos < 0 || elapsedNanos >= maxSnapshotAgeNanos) {
            return ValidationResult.STALE_OR_UNINITIALIZED;
        }

        UUID userId;
        try {
            userId = UUID.fromString(jwt.getSubject());
        } catch (IllegalArgumentException ex) {
            return ValidationResult.INVALID_ACCOUNT;
        }

        TokenVersionEntry entry = snapshot.entries().get(userId);
        if (entry == null) {
            return ValidationResult.ACCOUNT_NOT_FOUND;
        }
        if (!Boolean.TRUE.equals(entry.active())) {
            return ValidationResult.ACCOUNT_DEACTIVATED;
        }

        Number tokenVersionClaim = jwt.getClaim("tokenVersion");
        if (tokenVersionClaim == null || tokenVersionClaim.longValue() != entry.tokenVersion()) {
            return ValidationResult.TOKEN_REVOKED;
        }

        String roleClaim = jwt.getClaimAsString("role");
        if (roleClaim == null || !roleClaim.equals(entry.role())) {
            return ValidationResult.ROLE_CHANGED;
        }

        return ValidationResult.VALID;
    }

    public record Snapshot(
            Map<UUID, TokenVersionEntry> entries,
            long fetchStartedNanos,
            Instant generatedAt
    ) {
    }

    public enum ValidationResult {
        VALID,
        STALE_OR_UNINITIALIZED,
        INVALID_ACCOUNT,
        ACCOUNT_NOT_FOUND,
        ACCOUNT_DEACTIVATED,
        TOKEN_REVOKED,
        ROLE_CHANGED
    }
}
