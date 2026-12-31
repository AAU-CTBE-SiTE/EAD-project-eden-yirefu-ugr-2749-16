package ethiowork.workmanagementservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

import ethiowork.workmanagementservice.config.InternalManagerProperties;
import ethiowork.workmanagementservice.config.JwtProperties;
import ethiowork.workmanagementservice.config.RevocationSyncProperties;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({
        JwtProperties.class,
        RevocationSyncProperties.class,
        InternalManagerProperties.class
})
public class WorkManagementServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkManagementServiceApplication.class, args);
    }
}
