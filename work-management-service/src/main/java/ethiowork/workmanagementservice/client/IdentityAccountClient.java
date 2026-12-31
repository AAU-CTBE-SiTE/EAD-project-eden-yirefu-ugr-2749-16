package ethiowork.workmanagementservice.client;

import java.net.http.HttpClient;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import ethiowork.workmanagementservice.config.RevocationSyncProperties;
import ethiowork.workmanagementservice.security.TraceIdFilter;

@Component
public class IdentityAccountClient {

    private static final String SERVICE_ID_HEADER = "X-Service-Id";
    private static final String SERVICE_KEY_HEADER = "X-Service-Key";
    private static final String BASE_PATH = "/internal/accounts/employees";
    private static final String MANAGERS_BASE_PATH = "/internal/accounts/managers";

    private final RevocationSyncProperties properties;
    private final RestClient restClient;

    public IdentityAccountClient(RevocationSyncProperties properties) {
        this.properties = properties;
        // JdkClientHttpRequestFactory supports HTTP PATCH natively in Java 21 (unlike HttpURLConnection).
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.requestTimeout())
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.requestTimeout());
        this.restClient = RestClient.builder()
                .baseUrl(properties.identityBaseUrl())
                .requestFactory(requestFactory)
                .build();
    }

    public record IdentityAccountResponse(
            UUID id,
            UUID provisioningRequestId,
            String fullName,
            String email,
            String role,
            boolean active,
            String provisioningState,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record AccountSummaryResponse(
            UUID id,
            String fullName,
            String role,
            boolean active
    ) {
    }

    private record CreateRequest(
            UUID provisioningRequestId,
            String fullName,
            String email,
            String password
    ) {
    }

    private record StatusRequest(boolean active) {
    }

    private record DetailsRequest(String fullName) {
    }

    public static class IdentityConflictException extends RuntimeException {
        public IdentityConflictException(String message) {
            super(message);
        }
    }

    public static class IdentityUnavailableException extends RuntimeException {
        public IdentityUnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public IdentityAccountResponse createEmployeeAccount(
            UUID provisioningRequestId,
            String fullName,
            String email,
            String password
    ) {
        try {
            IdentityAccountResponse response = restClient.post()
                    .uri(BASE_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(SERVICE_ID_HEADER, properties.serviceId())
                    .header(SERVICE_KEY_HEADER, properties.serviceKey())
                    .header(TraceIdFilter.TRACE_ID_HEADER, TraceIdFilter.currentTraceId())
                    .body(new CreateRequest(provisioningRequestId, fullName, email, password))
                    .retrieve()
                    .body(IdentityAccountResponse.class);
            validateProvisionedEmployeeResponse(response, provisioningRequestId, email);
            return response;
        } catch (RestClientResponseException ex) {
            throw translateHttpError("create employee account", ex);
        } catch (ResourceAccessException ex) {
            throw new IdentityUnavailableException("Identity service is unreachable.", ex);
        }
    }

    public Optional<IdentityAccountResponse> findByProvisioningRequestId(UUID provisioningRequestId, String expectedEmail) {
        try {
            IdentityAccountResponse response = restClient.get()
                    .uri(BASE_PATH + "/by-request/{requestId}", provisioningRequestId)
                    .header(SERVICE_ID_HEADER, properties.serviceId())
                    .header(SERVICE_KEY_HEADER, properties.serviceKey())
                    .header(TraceIdFilter.TRACE_ID_HEADER, TraceIdFilter.currentTraceId())
                    .retrieve()
                    .body(IdentityAccountResponse.class);
            validateProvisionedEmployeeResponse(response, provisioningRequestId, expectedEmail);
            return Optional.of(response);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return Optional.empty();
            }
            throw translateHttpError("look up employee account", ex);
        } catch (ResourceAccessException ex) {
            throw new IdentityUnavailableException("Identity service is unreachable.", ex);
        }
    }

    private static void validateProvisionedEmployeeResponse(
            IdentityAccountResponse response,
            UUID expectedRequestId,
            String expectedEmail
    ) {
        if (response == null
                || response.id() == null
                || !expectedRequestId.equals(response.provisioningRequestId())
                || response.email() == null
                || expectedEmail == null
                || !response.email().trim().equalsIgnoreCase(expectedEmail.trim())
                || !"EMPLOYEE".equals(response.role())) {
            throw new IdentityUnavailableException(
                    "Identity service returned an account that does not match the employee provisioning request.",
                    null
            );
        }
    }
    public Optional<AccountSummaryResponse> getAccountSummary(UUID userId) {
        try {
            AccountSummaryResponse response = restClient.get()
                    .uri(MANAGERS_BASE_PATH + "/{userId}", userId)
                    .header(SERVICE_ID_HEADER, properties.serviceId())
                    .header(SERVICE_KEY_HEADER, properties.serviceKey())
                    .header(TraceIdFilter.TRACE_ID_HEADER, TraceIdFilter.currentTraceId())
                    .retrieve()
                    .body(AccountSummaryResponse.class);
            if (response == null || response.id() == null) {
                throw new IdentityUnavailableException("Identity service returned an empty manager summary.", null);
            }
            return Optional.of(response);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return Optional.empty();
            }
            throw translateHttpError("look up manager account", ex);
        } catch (ResourceAccessException ex) {
            throw new IdentityUnavailableException("Identity service is unreachable.", ex);
        }
    }

    public IdentityAccountResponse completeProvisioning(UUID userId) {
        try {
            IdentityAccountResponse response = restClient.patch()
                    .uri(BASE_PATH + "/{userId}/complete-provisioning", userId)
                    .header(SERVICE_ID_HEADER, properties.serviceId())
                    .header(SERVICE_KEY_HEADER, properties.serviceKey())
                    .header(TraceIdFilter.TRACE_ID_HEADER, TraceIdFilter.currentTraceId())
                    .retrieve()
                    .body(IdentityAccountResponse.class);
            if (response == null || response.id() == null) {
                throw new IdentityUnavailableException("Identity service returned an empty activation response.", null);
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw translateHttpError("complete employee provisioning", ex);
        } catch (ResourceAccessException ex) {
            throw new IdentityUnavailableException("Identity service is unreachable.", ex);
        }
    }

    public IdentityAccountResponse updateStatus(UUID userId, boolean active) {
        try {
            IdentityAccountResponse response = restClient.patch()
                    .uri(BASE_PATH + "/{userId}/status", userId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(SERVICE_ID_HEADER, properties.serviceId())
                    .header(SERVICE_KEY_HEADER, properties.serviceKey())
                    .header(TraceIdFilter.TRACE_ID_HEADER, TraceIdFilter.currentTraceId())
                    .body(new StatusRequest(active))
                    .retrieve()
                    .body(IdentityAccountResponse.class);
            if (response == null || response.id() == null) {
                throw new IdentityUnavailableException("Identity service returned an empty status response.", null);
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw translateHttpError("update employee status", ex);
        } catch (ResourceAccessException ex) {
            throw new IdentityUnavailableException("Identity service is unreachable.", ex);
        }
    }

    public IdentityAccountResponse updateDetails(UUID userId, String fullName) {
        try {
            IdentityAccountResponse response = restClient.patch()
                    .uri(BASE_PATH + "/{userId}/details", userId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(SERVICE_ID_HEADER, properties.serviceId())
                    .header(SERVICE_KEY_HEADER, properties.serviceKey())
                    .header(TraceIdFilter.TRACE_ID_HEADER, TraceIdFilter.currentTraceId())
                    .body(new DetailsRequest(fullName))
                    .retrieve()
                    .body(IdentityAccountResponse.class);
            if (response == null || response.id() == null) {
                throw new IdentityUnavailableException("Identity service returned an empty details response.", null);
            }
            return response;
        } catch (RestClientResponseException ex) {
            throw translateHttpError("update employee details", ex);
        } catch (ResourceAccessException ex) {
            throw new IdentityUnavailableException("Identity service is unreachable.", ex);
        }
    }

    private static RuntimeException translateHttpError(String action, RestClientResponseException ex) {
        int status = ex.getStatusCode().value();
        if (status == 409) {
            return new IdentityConflictException("Identity service rejected the request as a conflict.");
        }
        return new IdentityUnavailableException(
                "Identity service failed to " + action + " (HTTP " + status + ").",
                ex
        );
    }
}

