package ethiowork.identityservice.config;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

import ethiowork.identityservice.entity.UserAccount;
import ethiowork.identityservice.repository.UserAccountRepository;
import ethiowork.identityservice.security.InternalServiceKeyFilter;
import ethiowork.identityservice.security.InternalServiceKeyFilter.ServiceClientConfig;
import ethiowork.identityservice.security.TraceIdFilter;

@Configuration
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    public FilterRegistrationBean<TraceIdFilter> traceIdFilterRegistration() {
        FilterRegistrationBean<TraceIdFilter> registration = new FilterRegistrationBean<>(new TraceIdFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public JwtEncoder jwtEncoder(JwtProperties jwtProperties) {
        byte[] keyBytes = jwtProperties.secret().getBytes(StandardCharsets.UTF_8);
        SecretKeySpec secretKey = new SecretKeySpec(keyBytes, "HmacSHA256");
        return new NimbusJwtEncoder(new ImmutableSecret<>(secretKey));
    }

    @Bean
    public JwtDecoder jwtDecoder(JwtProperties jwtProperties) {
        byte[] keyBytes = jwtProperties.secret().getBytes(StandardCharsets.UTF_8);
        SecretKeySpec secretKey = new SecretKeySpec(keyBytes, "HmacSHA256");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(jwtProperties.issuer()));
        return decoder;
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter(
            UserAccountRepository userAccountRepository
    ) {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(jwt -> {

            UUID userId;

            try {
                userId = UUID.fromString(jwt.getSubject());
            } catch (IllegalArgumentException exception) {
                throw new InvalidBearerTokenException(
                        "Invalid account identifier."
                );
            }

            UserAccount account = userAccountRepository.findById(userId)
                    .orElseThrow(() ->
                            new InvalidBearerTokenException(
                                    "Account no longer exists."
                            )
                    );

            if (!account.isActive()) {
                log.warn("SECURITY_EVENT event=revoked_token_rejected traceId={} userId={} reason=deactivated", TraceIdFilter.currentTraceId(), userId);
                throw new InvalidBearerTokenException(
                        "Account is deactivated."
                );
            }

            Number tokenVersion = jwt.getClaim("tokenVersion");

            if (tokenVersion == null ||
                    tokenVersion.longValue() != account.getTokenVersion()) {
                log.warn("SECURITY_EVENT event=revoked_token_rejected traceId={} userId={} reason=token_version_mismatch", TraceIdFilter.currentTraceId(), userId);
                throw new InvalidBearerTokenException(
                        "Token has been revoked."
                );
            }

            String tokenRole = jwt.getClaimAsString("role");

            if (tokenRole == null ||
                    !tokenRole.equals(account.getRole().name())) {
                log.warn("SECURITY_EVENT event=revoked_token_rejected traceId={} userId={} reason=role_changed", TraceIdFilter.currentTraceId(), userId);
                throw new InvalidBearerTokenException(
                        "Account role has changed."
                );
            }

            return List.of(
                    new SimpleGrantedAuthority(
                            "ROLE_" + account.getRole().name()
                    )
            );
        });

        return converter;
    }

    @Bean
    @Order(1)
    public SecurityFilterChain internalSecurityFilterChain(
            HttpSecurity http,
            JwtProperties jwtProperties,
            InternalSecurityProperties internalSecurityProperties,
            WorkManagementClientProperties workManagementClientProperties
    ) throws Exception {
        internalSecurityProperties.validateAgainst(jwtProperties);
        workManagementClientProperties.validateAgainst(jwtProperties, internalSecurityProperties);

        InternalServiceKeyFilter serviceKeyFilter = new InternalServiceKeyFilter(Map.of(
                InternalSecurityProperties.GATEWAY_SERVICE_ID,
                new ServiceClientConfig(
                        internalSecurityProperties.gatewayServiceKey(),
                        Set.of(InternalServiceKeyFilter.TOKEN_VERSION_READ_AUTHORITY)
                ),
                InternalSecurityProperties.WORK_MANAGEMENT_SERVICE_ID,
                new ServiceClientConfig(
                        internalSecurityProperties.workManagementServiceKey(),
                        Set.of(
                                InternalServiceKeyFilter.TOKEN_VERSION_READ_AUTHORITY,
                                InternalServiceKeyFilter.EMPLOYEE_ACCOUNT_MANAGE_AUTHORITY,
                                InternalServiceKeyFilter.MANAGER_ACCOUNT_READ_AUTHORITY
                        )
                )
        ));

        http
                .securityMatcher("/internal/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                            response.getWriter().write(
                                    "{\"title\":\"Unauthorized\",\"status\":401,\"detail\":\"Valid internal service credentials are required.\"}"
                            );
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                            response.getWriter().write(
                                    "{\"title\":\"Forbidden\",\"status\":403,\"detail\":\"Access denied.\"}"
                            );
                        })
                )
                .addFilterBefore(serviceKeyFilter, AuthorizationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/internal/security/token-versions")
                        .hasAuthority(InternalServiceKeyFilter.TOKEN_VERSION_READ_AUTHORITY)
                        .requestMatchers(HttpMethod.POST, "/internal/accounts/employees")
                        .hasAuthority(InternalServiceKeyFilter.EMPLOYEE_ACCOUNT_MANAGE_AUTHORITY)
                        .requestMatchers(HttpMethod.GET, "/internal/accounts/employees/by-request/*")
                        .hasAuthority(InternalServiceKeyFilter.EMPLOYEE_ACCOUNT_MANAGE_AUTHORITY)
                        .requestMatchers(HttpMethod.PATCH, "/internal/accounts/employees/*/complete-provisioning")
                        .hasAuthority(InternalServiceKeyFilter.EMPLOYEE_ACCOUNT_MANAGE_AUTHORITY)
                        .requestMatchers(HttpMethod.PATCH, "/internal/accounts/employees/*/status")
                        .hasAuthority(InternalServiceKeyFilter.EMPLOYEE_ACCOUNT_MANAGE_AUTHORITY)
                        .requestMatchers(HttpMethod.PATCH, "/internal/accounts/employees/*/details")
                        .hasAuthority(InternalServiceKeyFilter.EMPLOYEE_ACCOUNT_MANAGE_AUTHORITY)
                        .requestMatchers(HttpMethod.GET, "/internal/accounts/managers/*")
                        .hasAuthority(InternalServiceKeyFilter.MANAGER_ACCOUNT_READ_AUTHORITY)
                        .anyRequest().denyAll()
                );

        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter
    ) throws Exception {

        http
                .csrf(AbstractHttpConfigurer::disable)

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType(
                                    MediaType.APPLICATION_PROBLEM_JSON_VALUE
                            );
                            response.getWriter().write(
                                    "{\"title\":\"Unauthorized\",\"status\":401,\"detail\":\"Authentication is required.\"}"
                            );
                        })

                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            log.warn("SECURITY_EVENT event=access_denied traceId={} method={} uri={}", TraceIdFilter.currentTraceId(), request.getMethod(), request.getRequestURI());
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType(
                                    MediaType.APPLICATION_PROBLEM_JSON_VALUE
                            );
                            response.getWriter().write(
                                    "{\"title\":\"Forbidden\",\"status\":403,\"detail\":\"Access denied.\"}"
                            );
                        })
                )

                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/auth/login"
                        ).permitAll()

                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness",
                                "/actuator/info"
                        ).permitAll()

                        .requestMatchers(
                                "/api/accounts/**"
                        ).hasRole("ADMIN")

                        .requestMatchers(
                                "/api/auth/me"
                        ).authenticated()

                        .anyRequest().denyAll()
                )

                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt ->
                                jwt.jwtAuthenticationConverter(
                                        jwtAuthenticationConverter
                                )
                        )
                );

        return http.build();
    }
}
