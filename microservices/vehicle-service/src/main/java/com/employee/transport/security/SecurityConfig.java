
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
            .csrf(csrf -> csrf.disable())

            .sessionManagement(session -> session
                .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )

            .authorizeHttpRequests(auth -> auth

                // Public health endpoints
                .requestMatchers(
                    HttpMethod.GET,
                    "/actuator/health",
                    "/actuator/info"
                ).permitAll()

                // Active vehicles: Admin and internal services
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/vehicles/active"
                ).hasAnyRole("ADMIN", "SERVICE")

                // Individual vehicle lookup: Admin and internal services
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/vehicles/*"
                ).hasAnyRole("ADMIN", "SERVICE")

                // All vehicles: Admin only
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/vehicles"
                ).hasRole("ADMIN")

                // Create vehicle: Admin only
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/vehicles"
                ).hasRole("ADMIN")

                // Update vehicle: Admin only
                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/vehicles/**"
                ).hasRole("ADMIN")

                // Other PATCH operations: Admin only
                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/vehicles/**"
                ).hasRole("ADMIN")

                // Deny everything else
                .anyRequest().denyAll()
            )

            .addFilterBefore(
                jwtAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }

    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter>
    jwtFilterRegistration(JwtAuthenticationFilter filter) {

        FilterRegistrationBean<JwtAuthenticationFilter> registration =
                new FilterRegistrationBean<>(filter);

        registration.setEnabled(false);

        return registration;
    }
}
