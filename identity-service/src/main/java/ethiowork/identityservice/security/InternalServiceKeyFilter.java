package ethiowork.identityservice.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;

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
    public static final String TOKEN_VERSION_READ_AUTHORITY = "SERVICE_TOKEN_VERSION_READ";

    private static final Logger log = LoggerFactory.getLogger(InternalServiceKeyFilter.class);

    private final Map<String, byte[]> expectedKeysByServiceId;

    public InternalServiceKeyFilter(Map<String, String> keysByServiceId) {
        this.expectedKeysByServiceId = keysByServiceId.entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(
                        Map.Entry::getKey,
                        entry -> entry.getValue().getBytes(StandardCharsets.UTF_8)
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
            log.warn("Rejected internal request to {}: missing service authentication headers", request.getRequestURI());
            writeUnauthorized(response, "Valid internal service credentials are required.");
            return;
        }

        byte[] expectedKeyBytes = expectedKeysByServiceId.get(serviceId.trim());
        if (expectedKeyBytes == null) {
            log.warn("Rejected internal request to {}: unknown service id", request.getRequestURI());
            writeUnauthorized(response, "Invalid internal service credentials.");
            return;
        }

        byte[] providedKeyBytes = providedKey.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(providedKeyBytes, expectedKeyBytes)) {
            log.warn("Rejected internal request to {} for serviceId={}: invalid service key",
                    request.getRequestURI(), serviceId.trim());
            writeUnauthorized(response, "Invalid internal service credentials.");
            return;
        }

        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        serviceId.trim(),
                        null,
                        List.of(new SimpleGrantedAuthority(TOKEN_VERSION_READ_AUTHORITY))
                );
        SecurityContextHolder.getContext().setAuthentication(authentication);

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
