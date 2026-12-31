package ethiowork.apigateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.cloud.config.enabled=false",
                "eureka.client.enabled=false",
                "app.jwt.secret=test-only-signing-key-not-used-in-production-32bytes",
                "app.jwt.issuer=ethiowork-identity-service-test",
                "app.security.revocation.enabled=false",
                "app.security.revocation.identity-base-url=http://127.0.0.1:8081",
                "app.security.revocation.service-id=api-gateway",
                "app.security.revocation.service-key=test-only-gateway-internal-service-key-32bytes-min"
        }
)
class ApiGatewayTest {

    @Value("${local.server.port}")
    int port;

    @Test
    void respondsOverHttp() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/actuator/health/liveness"))
                .header("Accept", "application/json")
                .build();

        HttpResponse<String> response =
                HttpClient.newHttpClient().send(
                        request,
                        HttpResponse.BodyHandlers.ofString()
                );

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).contains("UP");
    }
}
