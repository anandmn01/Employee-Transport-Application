package com.employee.transport.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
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

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(
            JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http)
            throws Exception {

        http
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
                .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info", "/actuator/prometheus", "/actuator/metrics", "/actuator/metrics/**").permitAll()

                // Self-service profile for logged-in user
                .requestMatchers(HttpMethod.GET, "/api/employees/me").hasAnyRole("ADMIN", "EMPLOYEE")

                // Internal service lookups
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/employees/code/**",
                    "/api/employees/by-ids",
                    "/api/employees/active/pickup-area/**"
                ).hasAnyRole("ADMIN", "SERVICE")

                // Pickup area endpoints
                .requestMatchers(HttpMethod.GET, "/api/pickup-areas/active").hasAnyRole("ADMIN", "EMPLOYEE", "SERVICE")
                .requestMatchers(HttpMethod.GET, "/api/pickup-areas", "/api/pickup-areas/by-ids", "/api/pickup-areas/*").hasAnyRole("ADMIN", "SERVICE")
                .requestMatchers(HttpMethod.POST, "/api/pickup-areas").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/pickup-areas/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/pickup-areas/**").hasRole("ADMIN")

                // Admin employee listing & management
                .requestMatchers(HttpMethod.GET, "/api/employees", "/api/employees/page", "/api/employees/active").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/employees/*").hasAnyRole("ADMIN", "SERVICE")
                .requestMatchers(HttpMethod.POST, "/api/employees", "/api/employees/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/employees", "/api/employees/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PATCH, "/api/employees/**").hasRole("ADMIN")

                .anyRequest().denyAll()
            )
            .addFilterBefore(
                jwtAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }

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
