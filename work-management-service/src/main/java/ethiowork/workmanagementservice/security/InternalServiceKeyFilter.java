package ethiowork.workmanagementservice.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

public class InternalServiceKeyFilter extends OncePerRequestFilter {

    public static final String SERVICE_ID_HEADER = "X-Service-Id";
    public static final String SERVICE_KEY_HEADER = "X-Service-Key";
    public static final String MANAGER_CHANGE_MANAGE_AUTHORITY = "SERVICE_MANAGER_CHANGE_MANAGE";

    private static final Logger log = LoggerFactory.getLogger(InternalServiceKeyFilter.class);

    public record ServiceClientConfig(String serviceKey, Set<String> authorities) {
    }

    private record RegisteredClient(byte[] keyBytes, List<SimpleGrantedAuthority> authorities) {
    }

    private final Map<String, RegisteredClient> clientsByServiceId;

    public InternalServiceKeyFilter(Map<String, ServiceClientConfig> configsByServiceId) {
        this.clientsByServiceId = configsByServiceId.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(
                        Map.Entry::getKey,
                        entry -> new RegisteredClient(
                                entry.getValue().serviceKey().getBytes(StandardCharsets.UTF_8),
                                entry.getValue().authorities().stream()
                                        .sorted()
                                        .map(SimpleGrantedAuthority::new)
                                        .toList()
                        )
                ));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String serviceId = request.getHeader(SERVICE_ID_HEADER);
        String providedKey = request.getHeader(SERVICE_KEY_HEADER);

        if (serviceId == null || serviceId.isBlank() || providedKey == null || providedKey.isBlank()) {
            log.warn("SECURITY_EVENT event=internal_auth_missing traceId={} uri={}",
                    TraceIdFilter.currentTraceId(), request.getRequestURI());
            writeUnauthorized(response, "Valid internal service credentials are required.");
            return;
        }

        String normalizedId = serviceId.trim();
        RegisteredClient client = clientsByServiceId.get(normalizedId);
        if (client == null || !MessageDigest.isEqual(providedKey.getBytes(StandardCharsets.UTF_8), client.keyBytes())) {
            log.warn("SECURITY_EVENT event=internal_auth_failed traceId={} serviceId={} uri={}",
                    TraceIdFilter.currentTraceId(), normalizedId, request.getRequestURI());
            writeUnauthorized(response, "Invalid internal service credentials.");
            return;
        }

        UsernamePasswordAuthenticationToken auth = UsernamePasswordAuthenticationToken.authenticated(
                normalizedId, null, client.authorities()
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
        try {
            filterChain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private static void writeUnauthorized(HttpServletResponse response, String detail) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write(
                "{\"title\":\"Unauthorized\",\"status\":401,\"detail\":\"" + detail + "\"}"
        );
    }
}
