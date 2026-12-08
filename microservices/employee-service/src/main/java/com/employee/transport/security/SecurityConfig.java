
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

                // 1. Auth Service: employee lookup before login
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/employees/code/**"
                ).hasRole("SERVICE")

                // 2. Trip Service and Admin: pickup-area employee reads
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/employees/active/pickup-area/**",
                    "/api/pickup-areas/active"
                ).hasAnyRole("ADMIN", "SERVICE")

                // 3. Admin-only employee listing
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/employees",
                    "/api/employees/page",
                    "/api/employees/active"
                ).hasRole("ADMIN")

                // 4. Employee details by ID: Admin or Trip Service
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/employees/*"
                ).hasAnyRole("ADMIN", "SERVICE")

                // 5. Create employee: Admin only
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/employees",
                    "/api/employees/**"
                ).hasRole("ADMIN")

                // 6. Update employee: Admin only
                .requestMatchers(
                    HttpMethod.PUT,
                    "/api/employees",
                    "/api/employees/**"
                ).hasRole("ADMIN")

                // 7. Deactivate/reactivate employee: Admin only
                .requestMatchers(
                    HttpMethod.PATCH,
                    "/api/employees/**"
                ).hasRole("ADMIN")

                // 8. Reject every unlisted endpoint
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
