package ethiowork.aiservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class WorkManagementClientConfig {

    @Bean
    public RestClient workManagementRestClient(
            WorkManagementProperties properties
    ) {
        return RestClient.builder()
                .baseUrl(properties.baseUrl())
                .build();
    }
}