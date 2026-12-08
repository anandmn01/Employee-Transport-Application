
package com.employee.transport.security;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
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
            // Disable CSRF because this is a stateless REST API
            .csrf(csrf -> csrf.disable())

            // No HTTP session; authentication is token-based
            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )

            // Endpoint authorization
            .authorizeHttpRequests(auth -> auth

                // Public health endpoints
                .requestMatchers(
                    HttpMethod.GET,
                    "/actuator/health",
                    "/actuator/info"
                ).permitAll()

                // Active drivers: Admin and internal services
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/drivers/active"
                ).hasAnyRole("ADMIN", "SERVICE")

                // Individual driver lookup: Admin and internal services
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/drivers/*"
                ).hasAnyRole("ADMIN", "SERVICE")

                // All drivers: Admin only
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/drivers"
                ).hasRole("ADMIN")

                // Create driver: Admin only
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/drivers"
                ).hasRole("ADMIN")

                // Update driver: Admin only
                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/drivers/**"
                ).hasRole("ADMIN")

                // Deactivate/reactivate driver: Admin only
                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/drivers/**"
                ).hasRole("ADMIN")

                // Deny every other endpoint by default
                .anyRequest().denyAll()
            )

            // Register JWT/internal authentication filter
            .addFilterBefore(
                jwtAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }

    // Prevent the filter from running twice:
    // Spring Security manages its execution in the security chain.
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter>
    jwtFilterRegistration(JwtAuthenticationFilter filter) {

        FilterRegistrationBean<JwtAuthenticationFilter> registration =
                new FilterRegistrationBean<>(filter);

        registration.setEnabled(false);

        return registration;
    }
}
