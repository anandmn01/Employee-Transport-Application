package com.employee.transport.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static final String BASE64_SECRET = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    private final JwtService jwtService = new JwtService(BASE64_SECRET);
    private final SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(BASE64_SECRET));

    @Test
    void parseAndValidateClaimsAcceptsAdminToken() {
        String token = Jwts.builder()
                .subject("EMP-1001")
                .claim("role", "ADMIN")
                .expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(key)
                .compact();

        Claims claims = jwtService.parseAndValidateClaims(token);

        assertEquals("EMP-1001", claims.getSubject());
        assertTrue(jwtService.isTokenValid(token));
    }

    @Test
    void parseAndValidateClaimsRejectsExpiredToken() {
        String expiredToken = Jwts.builder()
                .subject("EMP-1001")
                .claim("role", "ADMIN")
                .expiration(new Date(System.currentTimeMillis() - 10_000L))
                .signWith(key)
                .compact();

        assertThrows(JwtException.class, () -> jwtService.parseAndValidateClaims(expiredToken));
        assertFalse(jwtService.isTokenValid(expiredToken));
    }
}
