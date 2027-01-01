package ethiowork.aiservice.controller;

import ethiowork.aiservice.dto.ChatRequest;
import ethiowork.aiservice.dto.ChatResponse;
import ethiowork.aiservice.service.AiChatService;
import ethiowork.aiservice.service.CallerContextService;
import ethiowork.aiservice.client.CallerContextResponse;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
public class AiChatController {

    private final AiChatService aiChatService;
    private final CallerContextService callerContextService;

    public AiChatController(
            AiChatService aiChatService,
            CallerContextService callerContextService
    ) {
        this.aiChatService = aiChatService;
        this.callerContextService = callerContextService;
    }

    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(
            @Valid @RequestBody ChatRequest request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        CallerContextResponse caller =
                callerContextService.validateCaller(jwt);

        String response = aiChatService.chat(
                request.message(),
                jwt.getTokenValue(),
                caller.role()
        );

        return ResponseEntity.ok(new ChatResponse(response));
    }
}