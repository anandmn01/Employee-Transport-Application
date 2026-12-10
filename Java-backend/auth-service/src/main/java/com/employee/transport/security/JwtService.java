
package com.employee.transport.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(
            @Value("${security.jwt.secret}") String secret,
            @Value("${security.jwt.expiration-ms}") long expirationMs) {

        this.signingKey = Keys.hmacShaKeyFor(
                Decoders.BASE64.decode(secret));

        this.expirationMs = expirationMs;
    }

    public long getExpirationMs() {
        return expirationMs;
    }

    public String generateToken(String employeeCode, String role) {

        Date issuedAt = new Date();
        Date expiration = new Date(
                issuedAt.getTime() + expirationMs);

        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(employeeCode)
                .claim("role", role)
                .issuedAt(issuedAt)
                .expiration(expiration)
                .signWith(signingKey)
                .compact();
    }

    public Claims parseAndValidateClaims(String token) {
        Claims claims = extractClaims(token);

        String employeeCode = claims.getSubject();
        String role = claims.get("role", String.class);
        Date expiration = claims.getExpiration();

        if (employeeCode == null
                || employeeCode.isBlank()
                || (!"ADMIN".equals(role) && !"EMPLOYEE".equals(role))
                || expiration == null
                || !expiration.after(new Date())) {
            throw new JwtException("Invalid or expired JWT claims.");
        }

        return claims;
    }

    public String extractEmployeeCode(String token) {
        return extractClaims(token).getSubject();
    }

    public String extractRole(String token) {
        return extractClaims(token).get("role", String.class);
    }

    public boolean isTokenValid(String token, String employeeCode) {
        if (employeeCode == null || employeeCode.isBlank()) {
            return false;
        }
        try {
            Claims claims = parseAndValidateClaims(token);
            return employeeCode.equals(claims.getSubject());
        } catch (JwtException | IllegalArgumentException exception) {
            return false;
        }
    }

    private Claims extractClaims(String token) {

        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
