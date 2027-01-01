package ethiowork.aiservice.client;

import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WorkManagementDashboardClient {

    private final RestClient restClient;

    public WorkManagementDashboardClient(
            RestClient workManagementRestClient
    ) {
        this.restClient = workManagementRestClient;
    }

    public Map<String, Object> getDashboard(
            String role,
            String bearerToken
    ) {
        if (bearerToken == null || bearerToken.isBlank()) {
            throw new IllegalArgumentException(
                    "An authenticated bearer token is required."
            );
        }

        String endpoint = switch (role) {
            case "ADMIN" -> "/api/dashboards/admin";
            case "MANAGER" -> "/api/dashboards/manager";
            case "EMPLOYEE" -> "/api/dashboards/employee";
            default -> throw new IllegalArgumentException(
                    "Unsupported caller role."
            );
        };

        Map<String, Object> dashboard = restClient.get()
                .uri(endpoint)
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + bearerToken
                )
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(Map.class);

        if (dashboard == null || dashboard.isEmpty()) {
            throw new IllegalStateException(
                    "Work Management returned an empty dashboard."
            );
        }

        return dashboard;
    }
}