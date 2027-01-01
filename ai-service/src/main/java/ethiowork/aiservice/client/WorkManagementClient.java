package ethiowork.aiservice.client;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class WorkManagementClient {

    private final RestClient restClient;

    public WorkManagementClient(RestClient workManagementRestClient) {
        this.restClient = workManagementRestClient;
    }

    public CallerContextResponse getCallerContext(String bearerToken) {
        if (bearerToken == null || bearerToken.isBlank()) {
            throw new IllegalArgumentException(
                    "An authenticated bearer token is required."
            );
        }

        CallerContextResponse response = restClient.get()
                .uri("/api/work-management/me")
                .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + bearerToken
                )
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(CallerContextResponse.class);

        if (response == null
                || response.userId() == null
                || response.userId().isBlank()
                || response.role() == null
                || response.role().isBlank()) {
            throw new IllegalStateException(
                    "Work Management returned an invalid caller context."
            );
        }

        return response;
    }
}