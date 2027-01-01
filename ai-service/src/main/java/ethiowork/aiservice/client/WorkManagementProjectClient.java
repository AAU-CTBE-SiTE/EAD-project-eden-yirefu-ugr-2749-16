package ethiowork.aiservice.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WorkManagementProjectClient {

    private static final int PAGE_SIZE = 100;

    private final RestClient restClient;

    public WorkManagementProjectClient(RestClient workManagementRestClient) {
        this.restClient = workManagementRestClient;
    }

    public Map<String, Object> getProjectProgress(
            String projectName,
            String bearerToken
    ) {
        if (projectName == null || projectName.isBlank()) {
            throw new IllegalArgumentException("A project name is required.");
        }

        if (bearerToken == null || bearerToken.isBlank()) {
            throw new IllegalArgumentException("An authenticated bearer token is required.");
        }

        Map<String, Object> searchResponse = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/projects")
                        .queryParam("search", projectName.trim())
                        .queryParam("page", 0)
                        .queryParam("size", PAGE_SIZE)
                        .queryParam("sort", "name")
                        .build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(Map.class);

        if (searchResponse == null
                || !(searchResponse.get("content") instanceof List<?> projects)
                || !(searchResponse.get("totalElements") instanceof Number totalElementsValue)) {
            throw new IllegalStateException(
                    "Work Management returned an invalid project search response."
            );
        }

        long totalElements = totalElementsValue.longValue();

        if (totalElements < 0 || (totalElements == 0 && !projects.isEmpty())
                || (totalElements > 0 && projects.isEmpty())) {
            throw new IllegalStateException(
                    "Work Management returned an inconsistent project search response."
            );
        }

        if (totalElements == 0) {
            return Map.of(
                    "found", false,
                    "message", "No accessible project matched that name."
            );
        }

        if (totalElements > 1) {
            List<Map<String, Object>> matches = projects.stream()
                    .map(project -> {
                        if (!(project instanceof Map<?, ?> projectMap)) {
                            throw new IllegalStateException(
                                    "Invalid project search result."
                            );
                        }

                        Map<String, Object> match = new LinkedHashMap<>();
                        match.put("id", projectMap.get("id"));
                        match.put("name", projectMap.get("name"));
                        match.put("status", projectMap.get("status"));
                        return match;
                    })
                    .toList();

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("found", false);
            result.put("ambiguous", true);
            result.put("totalMatches", totalElements);
            result.put("matches", matches);

            return result;
        }

        if (projects.size() != 1 || !(projects.get(0) instanceof Map<?, ?> project)) {
            throw new IllegalStateException(
                    "Work Management returned an invalid unique project result."
            );
        }

        Object projectIdValue = project.get("id");

        if (projectIdValue == null) {
            throw new IllegalStateException(
                    "Work Management returned a project without an ID."
            );
        }

        UUID projectId;

        try {
            projectId = UUID.fromString(projectIdValue.toString());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Work Management returned an invalid project ID.",
                    exception
            );
        }

        Map<String, Object> dashboard = restClient.get()
                .uri("/api/projects/{id}/dashboard", projectId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(Map.class);

        if (dashboard == null || dashboard.isEmpty()) {
            throw new IllegalStateException(
                    "Work Management returned an empty project dashboard."
            );
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("found", true);
        result.put("project", dashboard);

        return result;
    }
}