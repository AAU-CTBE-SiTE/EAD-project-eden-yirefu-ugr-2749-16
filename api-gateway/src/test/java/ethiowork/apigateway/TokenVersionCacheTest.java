package ethiowork.apigateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import ethiowork.apigateway.security.TokenVersionCache;
import ethiowork.apigateway.security.TokenVersionEntry;
import ethiowork.apigateway.security.TokenVersionSnapshotResponse;

class TokenVersionCacheTest {

    private static Jwt jwtFor(UUID id, String role, long tokenVersion) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("test.token.value")
                .header("alg", "HS256")
                .subject(id.toString())
                .claim("role", role)
                .claim("tokenVersion", tokenVersion)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(1800))
                .build();
    }

    @Test
    void rejectsRequestsWhenUninitializedOrStale() {
        AtomicLong clock = new AtomicLong(1_000_000L);
        TokenVersionCache cache = new TokenVersionCache(Duration.ofSeconds(25), clock::get);
        UUID userId = UUID.randomUUID();

        assertThat(cache.isFresh()).isFalse();
        assertThat(cache.validate(jwtFor(userId, "EMPLOYEE", 0L)))
                .isEqualTo(TokenVersionCache.ValidationResult.STALE_OR_UNINITIALIZED);

        cache.publishSnapshot(new TokenVersionSnapshotResponse(
                Instant.now(),
                1,
                List.of(new TokenVersionEntry(userId, true, "EMPLOYEE", 0L))
        ), clock.get());

        assertThat(cache.isFresh()).isTrue();
        assertThat(cache.validate(jwtFor(userId, "EMPLOYEE", 0L)))
                .isEqualTo(TokenVersionCache.ValidationResult.VALID);

        clock.addAndGet(Duration.ofSeconds(25).toNanos());
        assertThat(cache.isFresh()).isFalse();
        assertThat(cache.validate(jwtFor(userId, "EMPLOYEE", 0L)))
                .isEqualTo(TokenVersionCache.ValidationResult.STALE_OR_UNINITIALIZED);
    }

    @Test
    void invalidResponsePreservesLastValidSnapshotAndOriginalTimestamps() {
        AtomicLong clock = new AtomicLong(5_000_000_000L);
        TokenVersionCache cache = new TokenVersionCache(Duration.ofSeconds(25), clock::get);
        UUID userId = UUID.randomUUID();
        Instant initialGeneratedAt = Instant.parse("2026-12-29T10:00:00Z");

        cache.publishSnapshot(new TokenVersionSnapshotResponse(
                initialGeneratedAt,
                1,
                List.of(new TokenVersionEntry(userId, true, "ADMIN", 1L))
        ), clock.get());

        long originalFetchStart = cache.getSnapshot().fetchStartedNanos();
        clock.addAndGet(Duration.ofSeconds(15).toNanos());

        assertThatThrownBy(() -> cache.publishSnapshot(new TokenVersionSnapshotResponse(
                Instant.now(), 2, List.of(new TokenVersionEntry(userId, true, "ADMIN", 2L))
        ), clock.get())).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> cache.publishSnapshot(new TokenVersionSnapshotResponse(
                Instant.now(), 2, List.of(
                        new TokenVersionEntry(userId, true, "ADMIN", 2L),
                        new TokenVersionEntry(userId, true, "ADMIN", 3L)
                )
        ), clock.get())).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> cache.publishSnapshot(new TokenVersionSnapshotResponse(
                Instant.now(), 1, Arrays.asList((TokenVersionEntry) null)
        ), clock.get())).isInstanceOf(IllegalArgumentException.class);

        assertThat(cache.getSnapshot().fetchStartedNanos()).isEqualTo(originalFetchStart);
        assertThat(cache.getSnapshot().generatedAt()).isEqualTo(initialGeneratedAt);
        assertThat(cache.validate(jwtFor(userId, "ADMIN", 1L)))
                .isEqualTo(TokenVersionCache.ValidationResult.VALID);
    }
}
