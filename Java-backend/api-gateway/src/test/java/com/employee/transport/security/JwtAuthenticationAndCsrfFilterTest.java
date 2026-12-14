package com.employee.transport.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtAuthenticationAndCsrfFilterTest {

    private static final String BASE64_SECRET = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    private JwtService jwtService;
    private SecretKey signingKey;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(BASE64_SECRET);
        signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(BASE64_SECRET));
        SecurityContextHolder.clearContext();
    }

    @Test
    @SuppressWarnings("unchecked")
    void explicitFailClosedPolicyReturns503WhenRedisUnavailable() throws Exception {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);

        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtService, provider, RevocationFailurePolicy.FAIL_CLOSED);

        String token = buildToken("EMP-1001", "ADMIN", "jti-1", Date.from(Instant.now()));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/employees");
        req.setCookies(new Cookie(JwtAuthenticationFilter.ACCESS_TOKEN_COOKIE, token));
        MockHttpServletResponse res = new MockHttpServletResponse();

        filter.doFilter(req, res, new MockFilterChain());

        assertEquals(503, res.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    @SuppressWarnings("unchecked")
    void failOpenPolicyUsesL1CacheFallbackForKnownRevokedJtiAndRejectsWhenMatched() throws Exception {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(provider.getIfAvailable()).thenReturn(redis, (StringRedisTemplate) null);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("auth:revoked-jti:jti-revoked")).thenReturn("1");

        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtService, provider, RevocationFailurePolicy.FAIL_OPEN);

        String revokedToken = buildToken("EMP-1001", "ADMIN", "jti-revoked", Date.from(Instant.now()));

        // First call observes revocation in Redis and populates L1 fallback cache
        MockHttpServletRequest req1 = new MockHttpServletRequest("GET", "/api/trips/my");
        req1.addHeader("Authorization", "Bearer " + revokedToken);
        filter.doFilter(req1, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        // Second call has Redis down, yet L1 fallback cache still blocks the revoked token
        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/trips/my");
        req2.addHeader("Authorization", "Bearer " + revokedToken);
        filter.doFilter(req2, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void csrfFilterBlocksCookieAuthMutationWithoutMatchingHeaderButAllowsBearer() throws Exception {
        GatewayCsrfFilter csrfFilter = new GatewayCsrfFilter();

        MockHttpServletRequest missingHeader = new MockHttpServletRequest("POST", "/api/trips");
        missingHeader.setAttribute(JwtAuthenticationFilter.AUTH_VIA_COOKIE_ATTR, Boolean.TRUE);
        missingHeader.setCookies(new Cookie(GatewayCsrfFilter.XSRF_COOKIE, "token-123"));
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        csrfFilter.doFilter(missingHeader, blockedRes, new MockFilterChain());
        assertEquals(403, blockedRes.getStatus());

        MockHttpServletRequest validCookie = new MockHttpServletRequest("POST", "/api/trips");
        validCookie.setAttribute(JwtAuthenticationFilter.AUTH_VIA_COOKIE_ATTR, Boolean.TRUE);
        validCookie.setCookies(new Cookie(GatewayCsrfFilter.XSRF_COOKIE, "token-123"));
        validCookie.addHeader(GatewayCsrfFilter.XSRF_HEADER, "token-123");
        MockHttpServletResponse okRes = new MockHttpServletResponse();
        csrfFilter.doFilter(validCookie, okRes, new MockFilterChain());
        assertEquals(200, okRes.getStatus());

        MockHttpServletRequest bearerReq = new MockHttpServletRequest("POST", "/api/trips");
        MockHttpServletResponse bearerRes = new MockHttpServletResponse();
        csrfFilter.doFilter(bearerReq, bearerRes, new MockFilterChain());
        assertEquals(200, bearerRes.getStatus());
    }

    @Test
    @SuppressWarnings("unchecked")
    void revokedTokenRemainsRejectedAcrossRedisRestartRedisOutageAndDbOutage() throws Exception {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);

        DurableRevocationLookup durableLookup = mock(DurableRevocationLookup.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtService, provider, durableLookup, RevocationFailurePolicy.FAIL_CLOSED);

        String loggedOutToken = buildToken("EMP-2001", "EMPLOYEE", "jti-logout-1", Date.from(Instant.now().minusSeconds(60)));
        String freshToken = buildToken("EMP-2002", "EMPLOYEE", "jti-fresh-2", Date.from(Instant.now()));

        // 1. Redis restarted empty (warmed key missing) -> Gateway calls durable lookup -> rejects revoked token
        when(provider.getIfAvailable()).thenReturn(redis);
        when(valueOps.get("auth:revocation:warmed")).thenReturn(null);
        when(durableLookup.isRevoked(eq("EMP-2001"), eq("jti-logout-1"), anyLong())).thenReturn(true);

        MockHttpServletRequest coldRedisReq = new MockHttpServletRequest("GET", "/api/trips/my");
        coldRedisReq.setCookies(new Cookie(JwtAuthenticationFilter.ACCESS_TOKEN_COOKIE, loggedOutToken));
        MockHttpServletResponse coldRes = new MockHttpServletResponse();
        filter.doFilter(coldRedisReq, coldRes, new MockFilterChain());
        assertEquals(200, coldRes.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        // 2. Redis completely throws (unavailable) -> durable lookup still blocks user-wide cutoff & allows valid tokens
        when(valueOps.get(anyString())).thenThrow(new RuntimeException("Redis connection refused"));
        String oldUserToken = buildToken("EMP-2003", "EMPLOYEE", "jti-pre-reset", Date.from(Instant.now().minusSeconds(120)));
        when(durableLookup.isRevoked(eq("EMP-2003"), eq("jti-pre-reset"), anyLong())).thenReturn(true);
        when(durableLookup.isRevoked(eq("EMP-2002"), eq("jti-fresh-2"), anyLong())).thenReturn(false);

        MockHttpServletRequest redisDownRevoked = new MockHttpServletRequest("GET", "/api/trips/my");
        redisDownRevoked.addHeader("Authorization", "Bearer " + oldUserToken);
        filter.doFilter(redisDownRevoked, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        MockHttpServletRequest redisDownValid = new MockHttpServletRequest("GET", "/api/trips/my");
        redisDownValid.addHeader("Authorization", "Bearer " + freshToken);
        filter.doFilter(redisDownValid, new MockHttpServletResponse(), new MockFilterChain());
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals("EMP-2002", SecurityContextHolder.getContext().getAuthentication().getName());
        SecurityContextHolder.clearContext();

        // 3. Previously revoked logged-out JTI stays blocked even if BOTH Redis AND PostgreSQL fail (L1 + FAIL_CLOSED)
        when(provider.getIfAvailable()).thenReturn(null);
        when(durableLookup.isRevoked(any(), any(), any())).thenThrow(new RuntimeException("Postgres unreachable"));

        MockHttpServletRequest bothDownForRevoked = new MockHttpServletRequest("GET", "/api/trips/my");
        bothDownForRevoked.setCookies(new Cookie(JwtAuthenticationFilter.ACCESS_TOKEN_COOKIE, loggedOutToken));
        filter.doFilter(bothDownForRevoked, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        // 4. Unknown token under both Redis & Postgres outage returns HTTP 503 under FAIL_CLOSED
        MockHttpServletRequest bothDownUnknown = new MockHttpServletRequest("GET", "/api/trips/my");
        bothDownUnknown.addHeader("Authorization", "Bearer " + freshToken);
        MockHttpServletResponse failClosedRes = new MockHttpServletResponse();
        filter.doFilter(bothDownUnknown, failClosedRes, new MockFilterChain());
        assertEquals(503, failClosedRes.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    @SuppressWarnings("unchecked")
    void fallsBackToDurableLookupWhenWarmedSentinelIsInvalidatedAfterRedisWriteFailure() throws Exception {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(provider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(valueOps);

        // Redis is healthy and returns null for the failed revocation write AND null for the invalidated warmed sentinel
        when(valueOps.get("auth:revocation:warmed")).thenReturn(null);

        DurableRevocationLookup durableLookup = mock(DurableRevocationLookup.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtService, provider, durableLookup, RevocationFailurePolicy.FAIL_CLOSED);

        String missedLogoutToken = buildToken("EMP-3001", "EMPLOYEE", "jti-missed-write", Date.from(Instant.now().minusSeconds(30)));
        String postResetValidToken = buildToken("EMP-3002", "EMPLOYEE", "jti-valid-3002", Date.from(Instant.now()));
        when(durableLookup.isRevoked(eq("EMP-3001"), eq("jti-missed-write"), anyLong())).thenReturn(true);
        when(durableLookup.isRevoked(eq("EMP-3002"), eq("jti-valid-3002"), anyLong())).thenReturn(false);

        MockHttpServletRequest revokedReq = new MockHttpServletRequest("GET", "/api/trips/my");
        revokedReq.addHeader("Authorization", "Bearer " + missedLogoutToken);
        filter.doFilter(revokedReq, new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(durableLookup).isRevoked(eq("EMP-3001"), eq("jti-missed-write"), anyLong());

        MockHttpServletRequest validReq = new MockHttpServletRequest("GET", "/api/trips/my");
        validReq.addHeader("Authorization", "Bearer " + postResetValidToken);
        filter.doFilter(validReq, new MockHttpServletResponse(), new MockFilterChain());

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals("EMP-3002", SecurityContextHolder.getContext().getAuthentication().getName());
        verify(durableLookup).isRevoked(eq("EMP-3002"), eq("jti-valid-3002"), anyLong());
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsTokenMissingIssuedAtWhenUserCutoffExistsInRedisOrLocalCache() throws Exception {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(provider.getIfAvailable()).thenReturn(redis, (StringRedisTemplate) null);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("auth:revoked-before:EMP-NOIAT"))
                .thenReturn(String.valueOf(Instant.now().minusSeconds(30).getEpochSecond()));

        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtService, provider, mock(DurableRevocationLookup.class), RevocationFailurePolicy.FAIL_CLOSED);

        String tokenWithoutIssuedAt = Jwts.builder()
                .id("jti-no-iat")
                .subject("EMP-NOIAT")
                .claim("role", "EMPLOYEE")
                .expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(signingKey)
                .compact();

        MockHttpServletRequest req1 = new MockHttpServletRequest("GET", "/api/trips/my");
        req1.addHeader("Authorization", "Bearer " + tokenWithoutIssuedAt);
        filter.doFilter(req1, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());

        // Second check when Redis unavailable hits L1 local cutoff cache and still rejects
        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/trips/my");
        req2.addHeader("Authorization", "Bearer " + tokenWithoutIssuedAt);
        filter.doFilter(req2, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsWarmedPathAndFallsBackToPostgresWhenStartupOverwroteStaleSentinelToInvalidated() throws Exception {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(provider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(valueOps);

        // Auth Service startup DEL failed, so fallback overwrote sentinel to "INVALIDATED"; revoked JTI was not synced
        when(valueOps.get("auth:revocation:warmed")).thenReturn("INVALIDATED");
        when(valueOps.get("auth:revoked-jti:jti-stale-4001")).thenReturn(null);

        DurableRevocationLookup durableLookup = mock(DurableRevocationLookup.class);
        when(durableLookup.isRevoked(eq("EMP-4001"), eq("jti-stale-4001"), anyLong())).thenReturn(true);

        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtService, provider, durableLookup, RevocationFailurePolicy.FAIL_CLOSED);

        String staleRevokedToken = buildToken("EMP-4001", "EMPLOYEE", "jti-stale-4001", Date.from(Instant.now().minusSeconds(45)));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/trips/my");
        req.addHeader("Authorization", "Bearer " + staleRevokedToken);
        filter.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(durableLookup).isRevoked(eq("EMP-4001"), eq("jti-stale-4001"), anyLong());
    }

    @Test
    @SuppressWarnings("unchecked")
    void doesNotTrustOldStaticOneSentinelWhenAuthServiceCannotClearOrOverwriteItWhileGatewayReadsRedis() throws Exception {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(provider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(valueOps);

        // 1 & 3. Redis still serves old warmed sentinel "1" to Gateway (Auth Service could not delete, overwrite, or expire it)
        // and does not contain the revoked JTI because reconciliation failed.
        when(valueOps.get("auth:revocation:warmed")).thenReturn("1");
        when(valueOps.get("auth:revoked-jti:jti-revoked-5001")).thenReturn(null);
        when(valueOps.get("auth:revoked-jti:jti-valid-5002")).thenReturn(null);

        DurableRevocationLookup durableLookup = mock(DurableRevocationLookup.class);
        // 2. Auth Service reports Redis untrusted / no active sync epoch token
        when(durableLookup.fetchSentinelStatus())
                .thenReturn(DurableRevocationLookup.RevocationSentinelStatus.untrusted());
        // PostgreSQL durable fallback still knows EMP-5001's token was revoked
        when(durableLookup.isRevoked(eq("EMP-5001"), eq("jti-revoked-5001"), anyLong())).thenReturn(true);

        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtService, provider, durableLookup, RevocationFailurePolicy.FAIL_CLOSED);

        // 4 & 5. Gateway receives revoked token, refuses to trust stale "1" sentinel, consults PostgreSQL, and rejects it
        String revokedToken = buildToken("EMP-5001", "EMPLOYEE", "jti-revoked-5001", Date.from(Instant.now().minusSeconds(60)));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/trips/my");
        req.addHeader("Authorization", "Bearer " + revokedToken);
        filter.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(durableLookup).fetchSentinelStatus();
        verify(durableLookup).isRevoked(eq("EMP-5001"), eq("jti-revoked-5001"), anyLong());

        // Once scheduled reconciliation on Auth Service writes a new epoch and confirms it, warmed fast-path resumes safely
        when(valueOps.get("auth:revocation:warmed")).thenReturn("sync-epoch-5002");
        when(durableLookup.fetchSentinelStatus())
                .thenReturn(new DurableRevocationLookup.RevocationSentinelStatus(true, "sync-epoch-5002"));

        String validToken = buildToken("EMP-5002", "EMPLOYEE", "jti-valid-5002", Date.from(Instant.now()));
        MockHttpServletRequest recoveredReq = new MockHttpServletRequest("GET", "/api/trips/my");
        recoveredReq.addHeader("Authorization", "Bearer " + validToken);
        filter.doFilter(recoveredReq, new MockHttpServletResponse(), new MockFilterChain());

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
        assertEquals("EMP-5002", SecurityContextHolder.getContext().getAuthentication().getName());
        verify(durableLookup, never()).isRevoked(eq("EMP-5002"), anyString(), any());
    }

    private String buildToken(String sub, String role, String jti, Date issuedAt) {
        return Jwts.builder()
                .id(jti)
                .subject(sub)
                .claim("role", role)
                .issuedAt(issuedAt)
                .expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(signingKey)
                .compact();
    }
}
