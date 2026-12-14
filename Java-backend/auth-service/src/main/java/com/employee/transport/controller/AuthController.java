package com.employee.transport.controller;

import com.employee.transport.dto.AdminBootstrapRequest;
import com.employee.transport.dto.ChangePasswordRequest;
import com.employee.transport.dto.CreateAccountRequest;
import com.employee.transport.dto.LoginRequest;
import com.employee.transport.dto.LoginResponse;
import com.employee.transport.dto.PasswordResetRequest;
import com.employee.transport.security.JwtService;
import com.employee.transport.service.AdminBootstrapService;
import com.employee.transport.service.AuthService;
import io.jsonwebtoken.Claims;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public static final String ACCESS_TOKEN_COOKIE = "ETMS_ACCESS_TOKEN";
    public static final String XSRF_TOKEN_COOKIE = "XSRF-TOKEN";

    private final AuthService authService;
    private final AdminBootstrapService adminBootstrapService;
    private final JwtService jwtService;
    private final boolean cookieSecure;
    private final String cookieSameSite;

    public AuthController(
            AuthService authService,
            AdminBootstrapService adminBootstrapService,
            JwtService jwtService,
            @Value("${security.cookie.secure:false}") boolean cookieSecure,
            @Value("${security.cookie.same-site:Strict}") String cookieSameSite) {
        this.authService = authService;
        this.adminBootstrapService = adminBootstrapService;
        this.jwtService = jwtService;
        this.cookieSecure = cookieSecure;
        this.cookieSameSite = cookieSameSite;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request) {

        LoginResponse response = authService.login(request);
        Duration maxAge = Duration.ofMillis(jwtService.getExpirationMs());

        ResponseCookie authCookie = ResponseCookie.from(ACCESS_TOKEN_COOKIE, response.getAccessToken())
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite(cookieSameSite)
                .path("/")
                .maxAge(maxAge)
                .build();

        ResponseCookie xsrfCookie = ResponseCookie.from(XSRF_TOKEN_COOKIE, UUID.randomUUID().toString())
                .httpOnly(false)
                .secure(cookieSecure)
                .sameSite(cookieSameSite)
                .path("/")
                .maxAge(maxAge)
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, authCookie.toString())
                .header(HttpHeaders.SET_COOKIE, xsrfCookie.toString())
                .body(response);
    }

    @GetMapping("/me")
    public ResponseEntity<LoginResponse> getCurrentUser(
            Authentication authentication,
            HttpServletRequest request) {

        String token = resolveToken(request);
        java.util.Date issuedAt = null;
        String jti = null;
        if (token != null && !token.isBlank()) {
            final Claims claims;
            try {
                claims = jwtService.parseAndValidateClaims(token);
            } catch (Exception ex) {
                throw new BadCredentialsException("Invalid or expired session token.");
            }
            issuedAt = claims.getIssuedAt();
            jti = claims.getId();
            if (jti == null || jti.isBlank() || issuedAt == null) {
                throw new BadCredentialsException(
                        "Session token is missing required verification claims.");
            }
        }
        LoginResponse me = authService.getCurrentUserVerified(
                authentication.getName(), issuedAt, jti);
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok();
        if (!hasCookie(request, XSRF_TOKEN_COOKIE)) {
            ResponseCookie xsrfCookie = ResponseCookie.from(XSRF_TOKEN_COOKIE, UUID.randomUUID().toString())
                    .httpOnly(false)
                    .secure(cookieSecure)
                    .sameSite(cookieSameSite)
                    .path("/")
                    .maxAge(Duration.ofMillis(jwtService.getExpirationMs()))
                    .build();
            builder.header(HttpHeaders.SET_COOKIE, xsrfCookie.toString());
        }
        return builder.body(me);
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest request) {
        String token = resolveToken(request);
        authService.revokeToken(token);

        ResponseCookie clearAuth = ResponseCookie.from(ACCESS_TOKEN_COOKIE, "")
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite(cookieSameSite)
                .path("/")
                .maxAge(0)
                .build();

        ResponseCookie clearXsrf = ResponseCookie.from(XSRF_TOKEN_COOKIE, "")
                .httpOnly(false)
                .secure(cookieSecure)
                .sameSite(cookieSameSite)
                .path("/")
                .maxAge(0)
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearAuth.toString())
                .header(HttpHeaders.SET_COOKIE, clearXsrf.toString())
                .body(Map.of("message", "Logged out successfully"));
    }

    private boolean hasCookie(HttpServletRequest request, String name) {
        if (request.getCookies() == null) {
            return false;
        }
        for (Cookie cookie : request.getCookies()) {
            if (name.equals(cookie.getName()) && cookie.getValue() != null && !cookie.getValue().isBlank()) {
                return true;
            }
        }
        return false;
    }

    private String resolveToken(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7).trim();
        }
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (ACCESS_TOKEN_COOKIE.equals(cookie.getName())) {
                    return cookie.getValue();
                }
            }
        }
        return null;
    }

    @PostMapping("/bootstrap-admin")
    public ResponseEntity<Map<String, String>> bootstrapAdmin(
            @RequestHeader(
                value = "X-Admin-Bootstrap-Secret",
                required = false
            ) String bootstrapSecret,
            @Valid @RequestBody AdminBootstrapRequest request) {

        String message = adminBootstrapService.bootstrapAdmin(
                bootstrapSecret, request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(Map.of("message", message));
    }

    @PostMapping("/accounts")
    public ResponseEntity<LoginResponse> createAccount(
            @Valid @RequestBody CreateAccountRequest request) {

        return ResponseEntity.ok(authService.createAccount(request));
    }

    @PutMapping("/accounts/{employeeCode}/password")
    public ResponseEntity<Map<String, String>> resetEmployeePassword(
            @PathVariable String employeeCode,
            @Valid @RequestBody PasswordResetRequest request) {

        authService.resetEmployeePassword(
                employeeCode,
                request.getNewPassword());

        return ResponseEntity.ok(
                Map.of("message", "Employee password reset successfully")
        );
    }

    @PutMapping("/change-password")
    public ResponseEntity<Map<String, String>> changePassword(
            Authentication authentication,
            @Valid @RequestBody ChangePasswordRequest request) {

        authService.changePassword(
                authentication.getName(),
                request.getCurrentPassword(),
                request.getNewPassword());

        return ResponseEntity.ok(
                Map.of("message", "Password changed successfully")
        );
    }
}
