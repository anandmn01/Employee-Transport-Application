
package com.employee.transport.security;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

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

            .authorizeHttpRequests(auth -> auth

                // Public health checks
                .requestMatchers(
                    HttpMethod.GET,
                    "/actuator/health",
                    "/actuator/info"
                ).permitAll()

                // Admin-only group preview
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/trips/group-preview"
                ).hasRole("ADMIN")

                // Admin-only trip creation and group confirmation
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/trips",
                    "/api/trips/confirm-group"
                ).hasRole("ADMIN")

                // Admin-only employee assignment
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/trips/*/employees/*"
                ).hasRole("ADMIN")

                // Admin-only driver and vehicle assignment
                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/trips/*/assign"
                ).hasRole("ADMIN")

                // Admin-only trip status update
                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/trips/*/status"
                ).hasRole("ADMIN")

                // Other Trip GET operations: Admin or Employee
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/trips",
                    "/api/trips/**"
                ).hasAnyRole("ADMIN", "EMPLOYEE")

                // Reject unlisted endpoints and HTTP methods
                .anyRequest().denyAll()
            )

            .addFilterBefore(
                jwtAuthenticationFilter,
                UsernamePasswordAuthenticationFilter.class
            );

        return http.build();
    }

    // Prevent duplicate servlet-filter registration
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter>
            jwtFilterRegistration(JwtAuthenticationFilter filter) {

        FilterRegistrationBean<JwtAuthenticationFilter> registration =
                new FilterRegistrationBean<>(filter);

        registration.setEnabled(false);

        return registration;
    }
}
