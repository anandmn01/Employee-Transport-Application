package com.employee.transport.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

/**
 * Enforces double-submit CSRF validation (XSRF-TOKEN cookie == X-XSRF-TOKEN header)
 * for state-changing requests authenticated via browser HttpOnly cookies.
 * Explicit Authorization: Bearer requests are unaffected.
 */
@Component
public class GatewayCsrfFilter extends OncePerRequestFilter {

    public static final String XSRF_COOKIE = "XSRF-TOKEN";
    public static final String XSRF_HEADER = "X-XSRF-TOKEN";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String method = request.getMethod();
        if (method != null && SAFE_METHODS.contains(method.toUpperCase())) {
            return true;
        }
        String uri = request.getRequestURI();
        return uri != null
                && (uri.equals("/api/auth/login") || uri.equals("/api/auth/bootstrap-admin"));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        boolean viaCookie = Boolean.TRUE.equals(
                request.getAttribute(JwtAuthenticationFilter.AUTH_VIA_COOKIE_ATTR));

        if (!viaCookie) {
            filterChain.doFilter(request, response);
            return;
        }

        String cookieToken = extractXsrfCookie(request);
        String headerToken = request.getHeader(XSRF_HEADER);

        if (cookieToken == null || cookieToken.isBlank()
                || headerToken == null || headerToken.isBlank()
                || !MessageDigest.isEqual(
                        cookieToken.getBytes(StandardCharsets.UTF_8),
                        headerToken.trim().getBytes(StandardCharsets.UTF_8))) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(
                    "{\"status\":403,\"error\":\"Forbidden\","
                            + "\"message\":\"Missing or invalid CSRF token.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String extractXsrfCookie(HttpServletRequest request) {
        if (request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (XSRF_COOKIE.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
