package ethiowork.workmanagementservice.config;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import ethiowork.workmanagementservice.security.InternalServiceKeyFilter;
import ethiowork.workmanagementservice.security.InternalServiceKeyFilter.ServiceClientConfig;
import ethiowork.workmanagementservice.security.RevocationCheckFilter;
import ethiowork.workmanagementservice.security.TokenVersionCache;
import ethiowork.workmanagementservice.security.TokenVersionSyncService;
import ethiowork.workmanagementservice.security.TraceIdFilter;

@Configuration
public class SecurityConfig {

    private static final Logger log =
            LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    public FilterRegistrationBean<TraceIdFilter> traceIdFilterRegistration() {
        FilterRegistrationBean<TraceIdFilter> registration =
                new FilterRegistrationBean<>();

        registration.setFilter(new TraceIdFilter());
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);

        return registration;
    }

    @Bean
    public TokenVersionCache tokenVersionCache(
            RevocationSyncProperties properties) {

        return new TokenVersionCache(properties.maxSnapshotAge());
    }

    @Bean
    public TokenVersionSyncService tokenVersionSyncService(
            TokenVersionCache cache,
            RevocationSyncProperties properties,
            JwtProperties jwtProperties,
            InternalManagerProperties internalManagerProperties) {

        jwtProperties.validate();
        properties.validateAgainst(jwtProperties);
        internalManagerProperties.validateAgainst(
                jwtProperties,
                properties
        );

        return new TokenVersionSyncService(cache, properties);
    }

    @Bean
    public JwtDecoder jwtDecoder(JwtProperties jwtProperties) {

        jwtProperties.validate();

        byte[] keyBytes =
                jwtProperties.secret().getBytes(StandardCharsets.UTF_8);

        SecretKeySpec secretKey =
                new SecretKeySpec(keyBytes, "HmacSHA256");

        NimbusJwtDecoder decoder =
                NimbusJwtDecoder.withSecretKey(secretKey)
                        .macAlgorithm(MacAlgorithm.HS256)
                        .build();

        decoder.setJwtValidator(
                JwtValidators.createDefaultWithIssuer(
                        jwtProperties.issuer()
                )
        );

        return decoder;
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {

        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(jwt -> {

            String role = jwt.getClaimAsString("role");

            if (role == null || role.isBlank()) {
                throw new InvalidBearerTokenException(
                        "Missing role claim."
                );
            }

            return List.of(
                    new SimpleGrantedAuthority("ROLE_" + role)
            );
        });

        return converter;
    }

    @Bean
    @Order(1)
    public SecurityFilterChain internalSecurityFilterChain(
            HttpSecurity http,
            InternalManagerProperties internalManagerProperties)
            throws Exception {

        InternalServiceKeyFilter serviceKeyFilter =
                new InternalServiceKeyFilter(
                        Map.of(
                                InternalManagerProperties.IDENTITY_SERVICE_ID,
                                new ServiceClientConfig(
                                        internalManagerProperties.identityServiceKey(),
                                        Set.of(
                                                InternalServiceKeyFilter.MANAGER_CHANGE_MANAGE_AUTHORITY
                                        )
                                )
                        )
                );

        http
                .securityMatcher("/internal/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(
                                (request, response, authException) -> {
                                    response.setStatus(
                                            HttpStatus.UNAUTHORIZED.value()
                                    );
                                    response.setContentType(
                                            MediaType.APPLICATION_PROBLEM_JSON_VALUE
                                    );
                                    response.getWriter().write(
                                            "{\"title\":\"Unauthorized\",\"status\":401,\"detail\":\"Internal service authentication is required.\"}"
                                    );
                                }
                        )
                        .accessDeniedHandler(
                                (request, response, accessDeniedException) -> {
                                    log.warn(
                                            "SECURITY_EVENT event=internal_access_denied traceId={} uri={}",
                                            TraceIdFilter.currentTraceId(),
                                            request.getRequestURI()
                                    );

                                    response.setStatus(
                                            HttpStatus.FORBIDDEN.value()
                                    );
                                    response.setContentType(
                                            MediaType.APPLICATION_PROBLEM_JSON_VALUE
                                    );
                                    response.getWriter().write(
                                            "{\"title\":\"Forbidden\",\"status\":403,\"detail\":\"Access denied.\"}"
                                    );
                                }
                        )
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/internal/managers/**")
                        .hasAuthority(
                                InternalServiceKeyFilter.MANAGER_CHANGE_MANAGE_AUTHORITY
                        )
                        .anyRequest().denyAll()
                )
                .addFilterBefore(
                        serviceKeyFilter,
                        UsernamePasswordAuthenticationFilter.class
                );

        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            TokenVersionCache tokenVersionCache)
            throws Exception {

        RevocationCheckFilter revocationCheckFilter =
                new RevocationCheckFilter(tokenVersionCache);

        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(
                                (request, response, authException) -> {
                                    response.setStatus(
                                            HttpStatus.UNAUTHORIZED.value()
                                    );
                                    response.setContentType(
                                            MediaType.APPLICATION_PROBLEM_JSON_VALUE
                                    );
                                    response.getWriter().write(
                                            "{\"title\":\"Unauthorized\",\"status\":401,\"detail\":\"Authentication is required.\"}"
                                    );
                                }
                        )
                        .accessDeniedHandler(
                                (request, response, accessDeniedException) -> {
                                    log.warn(
                                            "SECURITY_EVENT event=access_denied traceId={} uri={}",
                                            TraceIdFilter.currentTraceId(),
                                            request.getRequestURI()
                                    );

                                    response.setStatus(
                                            HttpStatus.FORBIDDEN.value()
                                    );
                                    response.setContentType(
                                            MediaType.APPLICATION_PROBLEM_JSON_VALUE
                                    );
                                    response.getWriter().write(
                                            "{\"title\":\"Forbidden\",\"status\":403,\"detail\":\"Access denied.\"}"
                                    );
                                }
                        )
                )
                .authorizeHttpRequests(auth -> auth

                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness",
                                "/actuator/info"
                        ).permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/employees/me"
                        ).hasRole("EMPLOYEE")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/employees",
                                "/api/employees/*"
                        ).hasAnyRole("ADMIN", "MANAGER")

                        .requestMatchers(
                                "/api/employees/**"
                        ).hasRole("ADMIN")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/clients",
                                "/api/clients/*"
                        ).hasAnyRole("ADMIN", "MANAGER")

                        .requestMatchers(
                                "/api/clients/**"
                        ).hasRole("ADMIN")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/dashboards/admin"
                        ).hasRole("ADMIN")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/dashboards/manager"
                        ).hasRole("MANAGER")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/api/dashboards/employee"
                        ).hasRole("EMPLOYEE")

                        .requestMatchers(
                                "/api/projects/**",
                                "/api/tasks/**",
                                "/api/timesheets/**",
                                "/api/work-management/me"
                        ).authenticated()

                        .anyRequest().denyAll()
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(
                                jwtAuthenticationConverter
                        ))
                )
                .addFilterAfter(
                        revocationCheckFilter,
                        BearerTokenAuthenticationFilter.class
                );

        return http.build();
    }
}
