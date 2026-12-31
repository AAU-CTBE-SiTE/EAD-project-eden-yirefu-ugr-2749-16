package ethiowork.identityservice.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ethiowork.identityservice.dto.TokenVersionSnapshotResponse;
import ethiowork.identityservice.service.TokenVersionSnapshotService;

@RestController
@RequestMapping("/internal/security")
public class InternalSecurityController {

    private final TokenVersionSnapshotService snapshotService;

    public InternalSecurityController(TokenVersionSnapshotService snapshotService) {
        this.snapshotService = snapshotService;
    }

    @GetMapping("/token-versions")
    public TokenVersionSnapshotResponse getTokenVersions() {
        return snapshotService.getCurrentSnapshot();
    }
}
