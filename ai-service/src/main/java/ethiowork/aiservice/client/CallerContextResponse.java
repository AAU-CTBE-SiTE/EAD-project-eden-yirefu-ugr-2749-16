package ethiowork.aiservice.client;

public record CallerContextResponse(
        String userId,
        String email,
        String role
) {
}