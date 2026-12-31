package ethiowork.identityservice.client;

import java.net.http.HttpClient;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import ethiowork.identityservice.config.WorkManagementClientProperties;
import ethiowork.identityservice.exception.WorkManagementUnavailableException;
import ethiowork.identityservice.security.InternalServiceKeyFilter;
import ethiowork.identityservice.security.TraceIdFilter;

@Component
public class WorkManagementManagerClient {

    private static final Logger log = LoggerFactory.getLogger(WorkManagementManagerClient.class);

    private final WorkManagementClientProperties properties;
    private final RestClient restClient;

    public WorkManagementManagerClient(WorkManagementClientProperties properties) {
        this.properties = properties;
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.requestTimeout());

        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    public record ReserveChangeRequest(UUID requestId, long ttlSeconds) {
    }

    public record ActiveProjectSummary(UUID id, String name) {
    }

    public record ReserveChangeResponse(
            UUID requestId,
            UUID managerId,
            List<ActiveProjectSummary> activeProjects
    ) {
    }

    public ReserveChangeResponse reserveAndCheckActiveProjects(UUID managerId, UUID requestId) {
        try {
            ReserveChangeResponse response = restClient.post()
                    .uri("/internal/managers/{managerId}/change-requests", managerId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, WorkManagementClientProperties.IDENTITY_SERVICE_ID)
                    .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, properties.serviceKey())
                    .header(TraceIdFilter.TRACE_ID_HEADER, TraceIdFilter.currentTraceId())
                    .body(new ReserveChangeRequest(requestId, properties.reservationTtlSeconds()))
                    .retrieve()
                    .body(ReserveChangeResponse.class);
            if (response == null) {
                throw new WorkManagementUnavailableException(
                        "Work Management returned an empty reservation response.", null
                );
            }
            if (response.requestId() == null || !requestId.equals(response.requestId())) {
                throw new WorkManagementUnavailableException(
                        "Work Management returned a mismatched reservation request ID.", null
                );
            }
            if (response.managerId() == null || !managerId.equals(response.managerId())) {
                throw new WorkManagementUnavailableException(
                        "Work Management returned a mismatched reservation manager ID.", null
                );
            }
            if (response.activeProjects() == null) {
                throw new WorkManagementUnavailableException(
                        "Work Management returned a reservation response without active projects.", null
                );
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw new WorkManagementUnavailableException(
                    "Work Management rejected manager-change reservation (HTTP " + ex.getStatusCode().value() + ").",
                    ex
            );
        } catch (ResourceAccessException ex) {
            throw new WorkManagementUnavailableException("Work Management service is unreachable.", ex);
        }
    }

    public void releaseReservation(UUID managerId, UUID requestId) {
        try {
            restClient.delete()
                    .uri("/internal/managers/{managerId}/change-requests/{requestId}", managerId, requestId)
                    .header(InternalServiceKeyFilter.SERVICE_ID_HEADER, WorkManagementClientProperties.IDENTITY_SERVICE_ID)
                    .header(InternalServiceKeyFilter.SERVICE_KEY_HEADER, properties.serviceKey())
                    .header(TraceIdFilter.TRACE_ID_HEADER, TraceIdFilter.currentTraceId())
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            // Best-effort release: reservation TTL in Work Management guarantees automatic expiration.
            log.warn("SECURITY_EVENT event=manager_reservation_release_failed traceId={} managerId={} requestId={} cause={}",
                    TraceIdFilter.currentTraceId(), managerId, requestId, ex.getClass().getSimpleName());
        }
    }
}
