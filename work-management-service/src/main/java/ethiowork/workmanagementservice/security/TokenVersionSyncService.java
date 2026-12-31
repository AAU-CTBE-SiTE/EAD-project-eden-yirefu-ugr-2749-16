package ethiowork.workmanagementservice.security;

import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.client.RestClient;

import ethiowork.workmanagementservice.config.RevocationSyncProperties;

public class TokenVersionSyncService {

    private static final String SERVICE_ID_HEADER = "X-Service-Id";
    private static final String SERVICE_KEY_HEADER = "X-Service-Key";
    private static final String SNAPSHOT_PATH = "/internal/security/token-versions";

    private static final Logger log = LoggerFactory.getLogger(TokenVersionSyncService.class);

    private final TokenVersionCache cache;
    private final RevocationSyncProperties properties;
    private final RestClient restClient;
    private final AtomicBoolean syncInFlight = new AtomicBoolean(false);

    public TokenVersionSyncService(TokenVersionCache cache, RevocationSyncProperties properties) {
        this.cache = cache;
        this.properties = properties;

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        int timeoutMillis = Math.toIntExact(properties.requestTimeout().toMillis());
        requestFactory.setConnectTimeout(timeoutMillis);
        requestFactory.setReadTimeout(timeoutMillis);

        this.restClient = RestClient.builder()
                .baseUrl(properties.identityBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        syncNow();
    }

    @Scheduled(fixedDelayString = "${app.security.revocation.poll-interval:10s}")
    public void scheduledSync() {
        syncNow();
    }

    public boolean syncNow() {
        if (!properties.enabled()) {
            return false;
        }
        if (!syncInFlight.compareAndSet(false, true)) {
            return false;
        }

        long fetchStartedNanos = System.nanoTime();
        try {
            TokenVersionSnapshotResponse response = restClient.get()
                    .uri(SNAPSHOT_PATH)
                    .header(SERVICE_ID_HEADER, properties.serviceId())
                    .header(SERVICE_KEY_HEADER, properties.serviceKey())
                    .retrieve()
                    .body(TokenVersionSnapshotResponse.class);

            cache.publishSnapshot(response, fetchStartedNanos);
            return true;
        } catch (Exception ex) {
            // Preserve last valid snapshot and its original fetch-start timestamp & generatedAt.
            log.warn("Token-version revocation sync failed ({}); retaining previous snapshot if any.",
                    ex.getClass().getSimpleName());
            return false;
        } finally {
            syncInFlight.set(false);
        }
    }
}
