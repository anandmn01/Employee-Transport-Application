package com.employee.transport.controller;

import com.employee.transport.service.TokenRevocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/internal/auth")
@RequiredArgsConstructor
public class InternalRevocationController {

    private final TokenRevocationService tokenRevocationService;

    @GetMapping("/revocation-status")
    public ResponseEntity<Map<String, Object>> checkRevocationStatus(
            @RequestParam(required = false) String employeeCode,
            @RequestParam(required = false) String jti,
            @RequestParam(required = false) Long issuedAtEpochSec) {

        boolean revoked = tokenRevocationService.isTokenRevokedDurably(
                employeeCode, jti, issuedAtEpochSec);

        return ResponseEntity.ok(Map.of("revoked", revoked));
    }

    @GetMapping("/revocation-sentinel")
    public ResponseEntity<Map<String, Object>> getSentinelState() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("redisTrustworthy", tokenRevocationService.isRedisSecurityStateTrustworthy());
        body.put("sentinelToken", tokenRevocationService.getActiveSentinelToken());
        return ResponseEntity.ok(body);
    }
}
