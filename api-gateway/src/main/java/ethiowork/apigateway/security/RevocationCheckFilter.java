package ethiowork.apigateway.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

public class RevocationCheckFilter extends OncePerRequestFilter {

    private final TokenVersionCache tokenVersionCache;

    public RevocationCheckFilter(TokenVersionCache tokenVersionCache) {
        this.tokenVersionCache = tokenVersionCache;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();

        if (path == null || path.isBlank()) {
            path = request.getRequestURI();
            String contextPath = request.getContextPath();

            if (contextPath != null && !contextPath.isBlank() && path.startsWith(contextPath)) {
                path = path.substring(contextPath.length());
            }
        }

        String method = request.getMethod();

        if (HttpMethod.OPTIONS.matches(method)) {
            return true;
        }

        if (HttpMethod.POST.matches(method) && path.equals("/api/auth/login")) {
            return true;
        }

        // Let /internal/** hit the explicit denyAll() rule in SecurityConfig regardless of cache state.
        if (path.startsWith("/internal/")) {
            return true;
        }

        return path.equals("/actuator/health")
                || path.equals("/actuator/health/liveness")
                || path.equals("/actuator/health/readiness")
                || path.equals("/actuator/info");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        if (!tokenVersionCache.isFresh()) {
            writeProblem(
                    response,
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Service Unavailable",
                    "Authentication state is temporarily unavailable."
            );
            return;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication instanceof JwtAuthenticationToken jwtAuth) {
            TokenVersionCache.ValidationResult result =
                    tokenVersionCache.validate(jwtAuth.getToken());

            if (result != TokenVersionCache.ValidationResult.VALID) {
                HttpStatus status =
                        result == TokenVersionCache.ValidationResult.STALE_OR_UNINITIALIZED
                                ? HttpStatus.SERVICE_UNAVAILABLE
                                : HttpStatus.UNAUTHORIZED;

                String title = status == HttpStatus.SERVICE_UNAVAILABLE
                        ? "Service Unavailable"
                        : "Unauthorized";

                String detail = switch (result) {
                    case STALE_OR_UNINITIALIZED ->
                            "Authentication state is temporarily unavailable.";
                    case ACCOUNT_DEACTIVATED ->
                            "Account is deactivated.";
                    case TOKEN_REVOKED ->
                            "Token has been revoked.";
                    case ROLE_CHANGED ->
                            "Account role has changed.";
                    default ->
                            "Authentication token is no longer valid.";
                };

                SecurityContextHolder.clearContext();
                writeProblem(response, status, title, detail);
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private static void writeProblem(
            HttpServletResponse response,
            HttpStatus status,
            String title,
            String detail
    ) throws IOException {

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);

        response.getWriter().write(
                "{\"title\":\"" + title
                        + "\",\"status\":" + status.value()
                        + ",\"detail\":\"" + detail + "\"}"
        );
    }
}
