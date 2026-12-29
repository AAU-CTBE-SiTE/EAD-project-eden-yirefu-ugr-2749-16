package ethiowork.workmanagementservice.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/work-management")
public class WorkManagementStatusController {

    @GetMapping("/me")
    public CallerContextResponse me(@AuthenticationPrincipal Jwt jwt) {
        return new CallerContextResponse(
                jwt.getSubject(),
                jwt.getClaimAsString("email"),
                jwt.getClaimAsString("role")
        );
    }

    public record CallerContextResponse(String userId, String email, String role) {
    }
}
