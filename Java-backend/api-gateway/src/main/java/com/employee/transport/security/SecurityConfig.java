package com.employee.transport.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final GatewayRateLimitFilter gatewayRateLimitFilter;
    private final GatewayCsrfFilter gatewayCsrfFilter;
    private final List<String> allowedOriginPatterns;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter,
            GatewayRateLimitFilter gatewayRateLimitFilter,
            GatewayCsrfFilter gatewayCsrfFilter,
            @Value("${app.cors.allowed-origin-patterns:http://localhost:*,http://127.0.0.1:*}")
            List<String> allowedOriginPatterns) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.gatewayRateLimitFilter = gatewayRateLimitFilter;
        this.gatewayCsrfFilter = gatewayCsrfFilter;
        this.allowedOriginPatterns = allowedOriginPatterns;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http) throws Exception {

        http
            .cors(cors -> {})
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .exceptionHandling(exception -> exception
                .authenticationEntryPoint((request, response, authException) ->
                    writeJsonError(
                        response,
                        HttpServletResponse.SC_UNAUTHORIZED,
                        "Unauthorized",
                        "Authentication is required or token is invalid or expired."
                    )
                )
                .accessDeniedHandler((request, response, accessDeniedException) ->
                    writeJsonError(
                        response,
                        HttpServletResponse.SC_FORBIDDEN,
                        "Forbidden",
                        "You do not have permission to access this resource."
                    )
                )
            )
            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                // Public health, telemetry & auth entrypoints
                .requestMatchers(
                    HttpMethod.GET,
                    "/actuator/health",
                    "/actuator/health/**",
                    "/actuator/info",
                    "/actuator/prometheus",
                    "/actuator/metrics",
                    "/actuator/metrics/**",
                    "/actuator/circuitbreakers",
                    "/actuator/circuitbreakers/**",
                    "/actuator/ratelimiters",
                    "/actuator/ratelimiters/**"
                ).permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/bootstrap-admin").permitAll()

                // Authenticated user self-service endpoints
                .requestMatchers(HttpMethod.GET, "/api/auth/me", "/api/employees/me", "/api/trips/my", "/api/trips/my/page").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/auth/logout").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/auth/change-password").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/pickup-areas/active").authenticated()

                // Admin-only auth account management
                .requestMatchers(HttpMethod.POST, "/api/auth/accounts").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/auth/accounts/*/password").hasRole("ADMIN")

                // Employee & pickup-area management
                .requestMatchers("/api/employees/**").hasRole("ADMIN")
                .requestMatchers("/api/pickup-areas/**").hasRole("ADMIN")

                // Driver & vehicle management: ADMIN only
                .requestMatchers("/api/drivers/**").hasRole("ADMIN")
                .requestMatchers("/api/vehicles/**").hasRole("ADMIN")

                // Trip management
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/trips/group-preview",
                    "/api/trips/page",
                    "/api/trips/stats",
                    "/api/trips/availability",
                    "/api/trips/outbox"
                ).hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/trips", "/api/trips/date/**", "/api/trips/status/**", "/api/trips/*/employees").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/trips/*", "/api/trips/*/passengers").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/trips", "/api/trips/confirm-group", "/api/trips/*/employees/*").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/trips/*/assign", "/api/trips/*/status").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/trips/*/employees/*").hasRole("ADMIN")

                .anyRequest().authenticated()
            )
            .addFilterBefore(
                gatewayRateLimitFilter,
                UsernamePasswordAuthenticationFilter.class
            )
            .addFilterBefore(
                jwtAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
            )
            .addFilterAfter(
                gatewayCsrfFilter,
                JwtAuthenticationFilter.class
            );

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOriginPatterns(allowedOriginPatterns);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("*"));
        configuration.setExposedHeaders(List.of("Authorization"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public FilterRegistrationBean<GatewayCsrfFilter> csrfFilterRegistration(
            GatewayCsrfFilter filter) {
        FilterRegistrationBean<GatewayCsrfFilter> registration =
            new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<GatewayRateLimitFilter> rateLimitFilterRegistration(
            GatewayRateLimitFilter filter) {
        FilterRegistrationBean<GatewayRateLimitFilter> registration =
            new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    // Prevent JWT filter from being registered twice as a servlet filter
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(
            JwtAuthenticationFilter filter) {
        FilterRegistrationBean<JwtAuthenticationFilter> registration =
            new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    private static void writeJsonError(
            HttpServletResponse response,
            int status,
            String error,
            String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        String json = "{\"status\":" + status
                + ",\"error\":\"" + escapeJson(error)
                + "\",\"message\":\"" + escapeJson(message) + "\"}";
        response.getWriter().write(json);
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
