package com.employee.transport.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Redis-backed fixed-window rate limiter enforced at the API Gateway.
 * Fails open gracefully if Redis is unavailable so core API traffic is not blocked.
 */
@Component
public class GatewayRateLimitFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(GatewayRateLimitFilter.class);

    private static final DefaultRedisScript<Long> INCREMENT_WINDOW_SCRIPT = new DefaultRedisScript<>(
            """
            local current = redis.call('INCR', KEYS[1])
            if current == 1 then
                redis.call('EXPIRE', KEYS[1], tonumber(ARGV[1]))
            end
            return current
            """,
            Long.class
    );

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final boolean enabled;
    private final long authRequestsPerMinute;
    private final long apiRequestsPerMinute;

    public GatewayRateLimitFilter(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            @Value("${app.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.rate-limit.auth-per-minute:30}") long authRequestsPerMinute,
            @Value("${app.rate-limit.api-per-minute:300}") long apiRequestsPerMinute) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.enabled = enabled;
        this.authRequestsPerMinute = authRequestsPerMinute;
        this.apiRequestsPerMinute = apiRequestsPerMinute;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return "OPTIONS".equalsIgnoreCase(request.getMethod())
                || (uri != null && uri.startsWith("/actuator"));
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String uri = request.getRequestURI();
        boolean isAuthEndpoint = uri != null
                && (uri.startsWith("/api/auth/login") || uri.startsWith("/api/auth/bootstrap-admin"));
        long limit = isAuthEndpoint ? authRequestsPerMinute : apiRequestsPerMinute;
        String bucket = isAuthEndpoint ? "auth" : "api";
        String clientIp = extractClientIp(request);
        String key = "rl:" + bucket + ":" + clientIp;

        try {
            Long current = redis.execute(INCREMENT_WINDOW_SCRIPT, List.of(key), "60");
            if (current != null) {
                long remaining = Math.max(0, limit - current);
                response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
                response.setHeader("X-RateLimit-Remaining", String.valueOf(remaining));
                if (current > limit) {
                    response.setHeader("Retry-After", "60");
                    response.setStatus(429);
                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    String msg = "Rate limit exceeded. Please wait before retrying.";
                    response.getWriter().write(
                            "{\"status\":429,\"error\":\"Too Many Requests\",\"message\":\"" + msg + "\"}");
                    return;
                }
            }
        } catch (Exception ex) {
            log.warn("Rate limiter bypassed due to Redis unavailability: {}", ex.getMessage());
        }

        filterChain.doFilter(request, response);
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int commaIdx = forwarded.indexOf(',');
            return (commaIdx >= 0 ? forwarded.substring(0, commaIdx) : forwarded).trim();
        }
        String remote = request.getRemoteAddr();
        return remote != null && !remote.isBlank() ? remote : "unknown";
    }
}
