package ethiowork.identityservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

import ethiowork.identityservice.config.InternalSecurityProperties;
import ethiowork.identityservice.config.JwtProperties;
import ethiowork.identityservice.config.WorkManagementClientProperties;

@SpringBootApplication
@EnableConfigurationProperties({
        JwtProperties.class,
        InternalSecurityProperties.class,
        WorkManagementClientProperties.class
})
public class IdentityServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(IdentityServiceApplication.class, args);
    }
}
