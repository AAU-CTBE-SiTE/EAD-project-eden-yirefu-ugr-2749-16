package ethiowork.aiservice.client;

import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WorkManagementTaskClient {

    private static final int PAGE_SIZE = 100;

    private static final Set<String> ALLOWED_STATUSES = Set.of(
            "TODO",
            "IN_PROGRESS",
            "IN_REVIEW",
            "COMPLETED"
    );

    private final RestClient restClient;

    public WorkManagementTaskClient(RestClient workManagementRestClient) {
        this.restClient = workManagementRestClient;
    }

    public Map<String, Object> getOverdueTasks(String bearerToken) {
        return getTasks(null, true, bearerToken);
    }

    public Map<String, Object> getTasksByStatus(
            String status,
            String bearerToken
    ) {
        if (status == null || !ALLOWED_STATUSES.contains(status)) {
            throw new IllegalArgumentException("Unsupported task status.");
        }

        return getTasks(status, false, bearerToken);
    }

    private Map<String, Object> getTasks(
            String status,
            boolean overdueOnly,
            String bearerToken
    ) {
        if (bearerToken == null || bearerToken.isBlank()) {
            throw new IllegalArgumentException(
                    "An authenticated bearer token is required."
            );
        }

        Map<String, Object> response = restClient.get()
                .uri(uriBuilder -> {
                    var builder = uriBuilder
                            .path("/api/tasks")
                            .queryParam("page", 0)
                            .queryParam("size", PAGE_SIZE)
                            .queryParam("sort", "deadline");

                    if (status != null) {
                        builder.queryParam("status", status);
                    }

                    if (overdueOnly) {
                        builder.queryParam("overdueOnly", true);
                    }

                    return builder.build();
                })
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + bearerToken
                )
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(Map.class);

        if (response == null
                || !(response.get("content") instanceof java.util.List<?> content)) {
            throw new IllegalStateException(
                    "Work Management returned an invalid task response."
            );
        }

        Object totalElementsValue = response.get("totalElements");

        if (!(totalElementsValue instanceof Number totalElements)
                || totalElements.longValue() < 0) {
            throw new IllegalStateException(
                    "Work Management returned invalid task pagination metadata."
            );
        }

        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("tasks", content);
        result.put("totalElements", totalElements.longValue());
        result.put("returnedElements", content.size());
        result.put("limit", PAGE_SIZE);
        result.put("partial", totalElements.longValue() > content.size());

        return result;
    }
}
