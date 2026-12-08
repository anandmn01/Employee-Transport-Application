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

    private final JwtService jwtService = new JwtService(BASE64_SECRET, 60_000L);
    private final SecretKey key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(BASE64_SECRET));

    @Test
    void parseAndValidateClaimsAcceptsValidToken() {
        String token = jwtService.generateToken("EMP-101", "EMPLOYEE");

        Claims claims = jwtService.parseAndValidateClaims(token);

        assertEquals("EMP-101", claims.getSubject());
        assertEquals("EMPLOYEE", claims.get("role", String.class));
        assertTrue(jwtService.isTokenValid(token, "EMP-101"));
    }

    @Test
    void isTokenValidRejectsTokenMissingExpirationWithoutNpe() {
        String tokenWithoutExp = Jwts.builder()
                .subject("EMP-101")
                .claim("role", "EMPLOYEE")
                .signWith(key)
                .compact();

        assertThrows(JwtException.class, () -> jwtService.parseAndValidateClaims(tokenWithoutExp));
        assertFalse(jwtService.isTokenValid(tokenWithoutExp, "EMP-101"));
        assertFalse(jwtService.isTokenValid(tokenWithoutExp, null));
    }

    @Test
    void parseAndValidateClaimsRejectsUnsupportedRole() {
        String badRoleToken = Jwts.builder()
                .subject("EMP-101")
                .claim("role", "GUEST")
                .expiration(new Date(System.currentTimeMillis() + 60_000L))
                .signWith(key)
                .compact();

        assertThrows(JwtException.class, () -> jwtService.parseAndValidateClaims(badRoleToken));
    }
}
