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
