package com.employee.transport.config;

import com.employee.transport.security.JwtAuthenticationFilter;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationFilter jwtAuthenticationFilter)
            throws Exception {

        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session
                    .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .exceptionHandling(exception -> exception
                    .authenticationEntryPoint((request, response, authException) ->
                            writeJsonError(
                                    response,
                                    HttpServletResponse.SC_UNAUTHORIZED,
                                    "Unauthorized",
                                    "Authentication is required or token is invalid or expired."))
                    .accessDeniedHandler((request, response, accessDeniedException) ->
                            writeJsonError(
                                    response,
                                    HttpServletResponse.SC_FORBIDDEN,
                                    "Forbidden",
                                    "You do not have permission to access this resource.")))
            .authorizeHttpRequests(auth -> auth
                    .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                    .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                    .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**", "/actuator/info", "/actuator/prometheus", "/actuator/metrics", "/actuator/metrics/**", "/actuator/circuitbreakers", "/actuator/circuitbreakers/**", "/actuator/retries", "/actuator/retries/**", "/actuator/bulkheads", "/actuator/bulkheads/**").permitAll()

                    .requestMatchers(
                            HttpMethod.GET,
                            "/internal/auth/revocation-status"
                    ).hasRole("SERVICE")

                    .requestMatchers(
                            HttpMethod.POST,
                            "/api/auth/login",
                            "/api/auth/bootstrap-admin"
                    ).permitAll()

                    .requestMatchers(
                            HttpMethod.GET,
                            "/api/auth/me"
                    ).hasAnyRole("ADMIN", "EMPLOYEE")

                    .requestMatchers(
                            HttpMethod.GET,
                            "/internal/auth/revocation-status"
                    ).hasRole("SERVICE")

                    .requestMatchers(
                            HttpMethod.POST,
                            "/api/auth/logout"
                    ).hasAnyRole("ADMIN", "EMPLOYEE")

                    .requestMatchers(
                            HttpMethod.PUT,
                            "/api/auth/change-password"
                    ).hasAnyRole("ADMIN", "EMPLOYEE")

                    .requestMatchers(
                            HttpMethod.GET,
                            "/internal/auth/revocation-status"
                    ).hasRole("SERVICE")

                    .requestMatchers(
                            HttpMethod.POST,
                            "/api/auth/accounts"
                    ).hasRole("ADMIN")

                    .requestMatchers(
                            HttpMethod.PUT,
                            "/api/auth/accounts/*/password"
                    ).hasRole("ADMIN")

                    .anyRequest().denyAll()
            )
            .addFilterBefore(
                    jwtAuthenticationFilter,
                    UsernamePasswordAuthenticationFilter.class)
            .httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable());

        return http.build();
    }

    // Prevent Spring Boot from registering the JWT filter twice.
    @Bean
    public FilterRegistrationBean<JwtAuthenticationFilter>
            jwtFilterRegistration(JwtAuthenticationFilter filter) {

        FilterRegistrationBean<JwtAuthenticationFilter> registration =
                new FilterRegistrationBean<>(filter);

        registration.setEnabled(false);

        return registration;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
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
