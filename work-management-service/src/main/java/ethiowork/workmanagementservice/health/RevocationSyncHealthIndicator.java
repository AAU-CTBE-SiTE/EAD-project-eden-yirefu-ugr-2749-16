package ethiowork.workmanagementservice.health;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

import ethiowork.workmanagementservice.security.TokenVersionCache;

@Component("revocationSync")
public class RevocationSyncHealthIndicator implements HealthIndicator {

    private final TokenVersionCache tokenVersionCache;

    public RevocationSyncHealthIndicator(TokenVersionCache tokenVersionCache) {
        this.tokenVersionCache = tokenVersionCache;
    }

    @Override
    public Health health() {
        TokenVersionCache.Snapshot snapshot = tokenVersionCache.getSnapshot();
        if (snapshot == null) {
            return Health.down()
                    .withDetail("reason", "Initial token-version synchronization has not completed.")
                    .build();
        }
        if (!tokenVersionCache.isFresh()) {
            return Health.down()
                    .withDetail("reason", "Token-version snapshot is stale.")
                    .withDetail("lastGeneratedAt", snapshot.generatedAt().toString())
                    .build();
        }
        return Health.up()
                .withDetail("accountCount", snapshot.entries().size())
                .withDetail("lastGeneratedAt", snapshot.generatedAt().toString())
                .build();
    }
}
