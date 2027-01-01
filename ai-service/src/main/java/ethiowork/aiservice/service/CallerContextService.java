package ethiowork.aiservice.service;

import ethiowork.aiservice.client.CallerContextResponse;
import ethiowork.aiservice.client.WorkManagementClient;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;

@Service
public class CallerContextService {

    private final WorkManagementClient workManagementClient;

    public CallerContextService(
            WorkManagementClient workManagementClient
    ) {
        this.workManagementClient = workManagementClient;
    }

    public CallerContextResponse validateCaller(Jwt jwt) {
        if (jwt == null) {
            throw new IllegalArgumentException(
                    "An authenticated JWT is required."
            );
        }

        CallerContextResponse caller =
                workManagementClient.getCallerContext(jwt.getTokenValue());

        String jwtRole = jwt.getClaimAsString("role");

        if (!jwt.getSubject().equals(caller.userId())
                || jwtRole == null
                || !jwtRole.equals(caller.role())) {
            throw new IllegalStateException(
                    "Caller context does not match the authenticated token."
            );
        }

        return caller;
    }
}