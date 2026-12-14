package com.employee.transport.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Duration;
import java.util.Map;

/**
 * Queries auth-service's internal revocation endpoint (backed by PostgreSQL V5/V7)
 * using X-Internal-Service-Token whenever redis-security is unreachable or cold/unwarmed.
 */
@Component
public class AuthServiceRevocationLookup implements DurableRevocationLookup {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient restClient;
    private final String authServiceUrl;
    private final String internalSecret;

    public AuthServiceRevocationLookup(
            @Value("${app.security.revocation.auth-service-url:http://localhost:8083}") String authServiceUrl,
            @Value("${security.internal.secret:}") String internalSecret) {
        SimpleClientHttpRequestFactory rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(Duration.ofSeconds(2));
        rf.setReadTimeout(Duration.ofSeconds(2));
        this.restClient = RestClient.builder().requestFactory(rf).build();
        this.authServiceUrl = authServiceUrl != null ? authServiceUrl.trim() : "";
        this.internalSecret = internalSecret != null ? internalSecret : "";
    }

    @Override
    public boolean isRevoked(String employeeCode, String jti, Long issuedAtEpochSec) {
        if (authServiceUrl.isBlank() || internalSecret.isBlank()) {
            throw new IllegalStateException(
                    "Durable auth-service revocation lookup is not configured (AUTH_SERVICE_URL / INTERNAL_SERVICE_SECRET)");
        }
        String uri = UriComponentsBuilder.fromUriString(authServiceUrl)
                .path("/internal/auth/revocation-status")
                .queryParam("employeeCode", employeeCode)
                .queryParam("jti", jti)
                .queryParam("issuedAtEpochSec", issuedAtEpochSec)
                .toUriString();

        Map<String, Object> body = restClient.get()
                .uri(uri)
                .header("X-Internal-Service-Token", internalSecret)
                .retrieve()
                .body(MAP_TYPE);

        if (body == null || !(body.get("revoked") instanceof Boolean revoked)) {
            throw new IllegalStateException("Malformed durable revocation response from auth-service");
        }
        return revoked;
    }

    @Override
    public RevocationSentinelStatus fetchSentinelStatus() {
        if (authServiceUrl.isBlank() || internalSecret.isBlank()) {
            throw new IllegalStateException(
                    "Durable auth-service sentinel lookup is not configured (AUTH_SERVICE_URL / INTERNAL_SERVICE_SECRET)");
        }
        String uri = UriComponentsBuilder.fromUriString(authServiceUrl)
                .path("/internal/auth/revocation-sentinel")
                .toUriString();

        Map<String, Object> body = restClient.get()
                .uri(uri)
                .header("X-Internal-Service-Token", internalSecret)
                .retrieve()
                .body(MAP_TYPE);

        if (body == null || !(body.get("redisTrustworthy") instanceof Boolean trustworthy)) {
            throw new IllegalStateException("Malformed durable sentinel status response from auth-service");
        }
        String token = body.get("sentinelToken") instanceof String s ? s : null;
        return new RevocationSentinelStatus(trustworthy, token);
    }
}
