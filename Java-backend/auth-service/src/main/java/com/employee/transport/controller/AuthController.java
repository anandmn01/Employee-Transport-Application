package com.employee.transport.controller;

import com.employee.transport.dto.AdminBootstrapRequest;
import com.employee.transport.dto.ChangePasswordRequest;
import com.employee.transport.dto.CreateAccountRequest;
import com.employee.transport.dto.LoginRequest;
import com.employee.transport.dto.LoginResponse;
import com.employee.transport.dto.PasswordResetRequest;
import com.employee.transport.service.AdminBootstrapService;
import com.employee.transport.service.AuthService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final AdminBootstrapService adminBootstrapService;

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request) {

        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/me")
    public ResponseEntity<LoginResponse> getCurrentUser(
            Authentication authentication) {

        return ResponseEntity.ok(
                authService.getCurrentUser(authentication.getName())
        );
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
