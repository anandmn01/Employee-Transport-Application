package com.employee.transport.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ACCESS_TOKEN_COOKIE = "ETMS_ACCESS_TOKEN";
    public static final String AUTH_VIA_COOKIE_ATTR = "etms.auth.viaCookie";
    static final String REVOKED_BEFORE_PREFIX = "auth:revoked-before:";
    static final String REVOKED_JTI_PREFIX = "auth:revoked-jti:";
    static final String WARMED_SENTINEL_KEY = "auth:revocation:warmed";
    static final String SENTINEL_INVALIDATED_VALUE = "INVALIDATED";

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final int MAX_LOCAL_CACHE_ENTRIES = 10_000;
    private static final long DEFAULT_SENTINEL_CACHE_TTL_MS = 5_000L;
    private static final long UNTRUSTED_SENTINEL_CACHE_TTL_MS = 2_000L;

    private final JwtService jwtService;
    private final RevocationRedisClient revocationRedisClient;
    private final DurableRevocationLookup durableRevocationLookup;
    private final RevocationFailurePolicy failurePolicy;
    private final long sentinelCacheTtlMs;

    // L1 fallback cache retaining recently observed revocations during brief outages
    private final Map<String, Long> localUserCutoffCache = new ConcurrentHashMap<>();
    private final Map<String, Long> localJtiRevokedCache = new ConcurrentHashMap<>();
    private volatile CachedSentinelStatus cachedSentinelStatus;

    @Autowired
    public JwtAuthenticationFilter(
            JwtService jwtService,
            RevocationRedisClient revocationRedisClient,
            DurableRevocationLookup durableRevocationLookup,
            @Value("${app.security.revocation.failure-policy:FAIL_OPEN}")
            RevocationFailurePolicy failurePolicy,
            @Value("${app.security.revocation.sentinel-cache-ms:5000}")
            long sentinelCacheTtlMs) {
        this.jwtService = jwtService;
        this.revocationRedisClient = revocationRedisClient;
        this.durableRevocationLookup = durableRevocationLookup;
        this.failurePolicy = failurePolicy != null ? failurePolicy : RevocationFailurePolicy.FAIL_OPEN;
        this.sentinelCacheTtlMs = Math.max(0L, sentinelCacheTtlMs);
    }

    JwtAuthenticationFilter(
            JwtService jwtService,
            RevocationRedisClient revocationRedisClient,
            DurableRevocationLookup durableRevocationLookup,
            RevocationFailurePolicy failurePolicy) {
        this(jwtService, revocationRedisClient, durableRevocationLookup, failurePolicy, DEFAULT_SENTINEL_CACHE_TTL_MS);
    }

    JwtAuthenticationFilter(
            JwtService jwtService,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            RevocationFailurePolicy failurePolicy) {
        this(jwtService, new RevocationRedisClient(redisTemplateProvider), null, failurePolicy, DEFAULT_SENTINEL_CACHE_TTL_MS);
    }

    JwtAuthenticationFilter(
            JwtService jwtService,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            DurableRevocationLookup durableRevocationLookup,
            RevocationFailurePolicy failurePolicy) {
        this(jwtService, new RevocationRedisClient(redisTemplateProvider), durableRevocationLookup,
                failurePolicy, DEFAULT_SENTINEL_CACHE_TTL_MS);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        ExtractedToken extracted = extractToken(request);
        if (extracted == null) {
            filterChain.doFilter(request, response);
            return;
        }
        if (extracted.token().isEmpty()) {
            SecurityContextHolder.clearContext();
            filterChain.doFilter(request, response);
            return;
        }

        try {
            Claims claims = jwtService.parseAndValidateClaims(extracted.token());
            String employeeCode = claims.getSubject();
            String role = claims.get("role", String.class);

            RevocationDecision decision = checkRevocation(
                    employeeCode, claims.getId(), claims.getIssuedAt(), claims.getExpiration());

            if (decision == RevocationDecision.STORE_UNAVAILABLE_FAIL_CLOSED) {
                SecurityContextHolder.clearContext();
                writeServiceUnavailable(response);
                return;
            }
            if (decision == RevocationDecision.REVOKED) {
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }

            if (extracted.viaCookie()) {
                request.setAttribute(AUTH_VIA_COOKIE_ATTR, Boolean.TRUE);
            }

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            employeeCode,
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + role))
                    );

            authentication.setDetails(
                    new WebAuthenticationDetailsSource().buildDetails(request)
            );

            SecurityContextHolder.getContext().setAuthentication(authentication);

        } catch (JwtException | IllegalArgumentException exception) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }

    private ExtractedToken extractToken(HttpServletRequest request) {
        String authorizationHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
            return new ExtractedToken(authorizationHeader.substring(7).trim(), false);
        }
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (ACCESS_TOKEN_COOKIE.equals(cookie.getName())) {
                    String val = cookie.getValue() != null ? cookie.getValue().trim() : "";
                    return new ExtractedToken(val, true);
                }
            }
        }
        return null;
    }

    private RevocationDecision checkRevocation(
            String employeeCode,
            String jti,
            Date issuedAt,
            Date expiration) {

        long nowEpochSec = System.currentTimeMillis() / 1000L;
        if (isRevokedInLocalCache(employeeCode, jti, issuedAt, nowEpochSec)) {
            return RevocationDecision.REVOKED;
        }

        StringRedisTemplate redis = revocationRedisClient.getTemplate();
        if (redis == null) {
            return verifyDurableFallback(employeeCode, jti, issuedAt, expiration, "Redis template unavailable");
        }

        try {
            if (jti != null && !jti.isBlank()) {
                String revokedJti = redis.opsForValue().get(REVOKED_JTI_PREFIX + jti);
                if (revokedJti != null) {
                    long expEpochSec = expiration != null
                            ? expiration.toInstant().getEpochSecond()
                            : nowEpochSec + 3600L;
                    rememberLocalJti(jti, expEpochSec);
                    return RevocationDecision.REVOKED;
                }
            }

            if (employeeCode != null) {
                String cutoffRaw = redis.opsForValue().get(REVOKED_BEFORE_PREFIX + employeeCode);
                if (cutoffRaw != null && !cutoffRaw.isBlank()) {
                    long cutoffEpochSec = Long.parseLong(cutoffRaw.trim());
                    rememberLocalCutoff(employeeCode, cutoffEpochSec);
                    if (issuedAt == null || issuedAt.toInstant().getEpochSecond() < cutoffEpochSec) {
                        return RevocationDecision.REVOKED;
                    }
                }
            }

            if (durableRevocationLookup != null) {
                String warmed = redis.opsForValue().get(WARMED_SENTINEL_KEY);
                if (!isSentinelConfirmedByAuthService(warmed)) {
                    // Cold, restarted, overwritten, or stale sentinel: confirm durably via PostgreSQL-backed auth-service
                    return verifyDurableFallback(employeeCode, jti, issuedAt, expiration,
                            "Redis revocation sentinel is cold, invalidated, or stale");
                }
            }
            return RevocationDecision.ALLOWED;
        } catch (Exception ex) {
            return verifyDurableFallback(employeeCode, jti, issuedAt, expiration, ex.getMessage());
        }
    }

    private boolean isSentinelConfirmedByAuthService(String warmed) {
        if (warmed == null || warmed.isBlank() || SENTINEL_INVALIDATED_VALUE.equals(warmed)) {
            return false;
        }
        long nowMs = System.currentTimeMillis();
        CachedSentinelStatus cached = this.cachedSentinelStatus;
        if (cached != null) {
            long effectiveTtl = cached.status().redisTrustworthy()
                    ? sentinelCacheTtlMs
                    : Math.min(sentinelCacheTtlMs, UNTRUSTED_SENTINEL_CACHE_TTL_MS);
            boolean fresh = (nowMs - cached.fetchedAtMs()) < effectiveTtl;
            boolean newEpochAppeared = warmed.startsWith("sync-") && !warmed.equals(cached.status().sentinelToken());
            if (fresh && !newEpochAppeared) {
                return cached.status().matches(warmed);
            }
        }
        DurableRevocationLookup.RevocationSentinelStatus live = durableRevocationLookup.fetchSentinelStatus();
        if (live == null) {
            live = DurableRevocationLookup.RevocationSentinelStatus.untrusted();
        }
        this.cachedSentinelStatus = new CachedSentinelStatus(live, nowMs);
        return live.matches(warmed);
    }

    private RevocationDecision verifyDurableFallback(
            String employeeCode,
            String jti,
            Date issuedAt,
            Date expiration,
            String redisReason) {
        if (durableRevocationLookup == null) {
            return handleStoreUnavailable(employeeCode, redisReason);
        }
        try {
            Long issuedAtSec = issuedAt != null ? issuedAt.toInstant().getEpochSecond() : null;
            boolean revoked = durableRevocationLookup.isRevoked(employeeCode, jti, issuedAtSec);
            if (revoked) {
                long nowEpochSec = System.currentTimeMillis() / 1000L;
                if (jti != null && !jti.isBlank()) {
                    long expEpochSec = expiration != null
                            ? expiration.toInstant().getEpochSecond()
                            : nowEpochSec + 3600L;
                    rememberLocalJti(jti, expEpochSec);
                } else if (employeeCode != null && issuedAtSec != null) {
                    rememberLocalCutoff(employeeCode, issuedAtSec + 1L);
                }
                return RevocationDecision.REVOKED;
            }
            return RevocationDecision.ALLOWED;
        } catch (Exception durableEx) {
            return handleStoreUnavailable(employeeCode,
                    redisReason + "; durable fallback error: " + durableEx.getMessage());
        }
    }

    private RevocationDecision handleStoreUnavailable(String employeeCode, String reason) {
        if (failurePolicy == RevocationFailurePolicy.FAIL_CLOSED) {
            log.error("Rejecting request for {} under FAIL_CLOSED revocation policy ({})",
                    employeeCode, reason);
            return RevocationDecision.STORE_UNAVAILABLE_FAIL_CLOSED;
        }
        log.warn("Token revocation check bypassed for {} under FAIL_OPEN policy ({})",
                employeeCode, reason);
        return RevocationDecision.ALLOWED;
    }

    private boolean isRevokedInLocalCache(
            String employeeCode, String jti, Date issuedAt, long nowEpochSec) {
        if (jti != null) {
            Long expEpochSec = localJtiRevokedCache.get(jti);
            if (expEpochSec != null) {
                if (expEpochSec >= nowEpochSec) {
                    return true;
                }
                localJtiRevokedCache.remove(jti);
            }
        }
        if (employeeCode != null) {
            Long cutoffEpochSec = localUserCutoffCache.get(employeeCode);
            if (cutoffEpochSec != null
                    && (issuedAt == null || issuedAt.toInstant().getEpochSecond() < cutoffEpochSec)) {
                return true;
            }
        }
        return false;
    }

    private void rememberLocalCutoff(String employeeCode, long cutoffEpochSec) {
        if (localUserCutoffCache.size() >= MAX_LOCAL_CACHE_ENTRIES) {
            localUserCutoffCache.clear();
        }
        localUserCutoffCache.put(employeeCode, cutoffEpochSec);
    }

    private void rememberLocalJti(String jti, long expEpochSec) {
        if (localJtiRevokedCache.size() >= MAX_LOCAL_CACHE_ENTRIES) {
            localJtiRevokedCache.clear();
        }
        localJtiRevokedCache.put(jti, expEpochSec);
    }

    private void writeServiceUnavailable(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(
                "{\"status\":503,\"error\":\"Service Unavailable\","
                        + "\"message\":\"Token revocation store is temporarily unavailable.\"}");
    }

    private record ExtractedToken(String token, boolean viaCookie) {}

    private record CachedSentinelStatus(
            DurableRevocationLookup.RevocationSentinelStatus status,
            long fetchedAtMs) {}

    private enum RevocationDecision {
        ALLOWED,
        REVOKED,
        STORE_UNAVAILABLE_FAIL_CLOSED
    }
}
