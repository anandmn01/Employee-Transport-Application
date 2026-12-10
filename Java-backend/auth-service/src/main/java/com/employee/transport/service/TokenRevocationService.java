package com.employee.transport.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Records token revocation markers in Redis:
 * - auth:revoked-before:<employeeCode> for password resets, changes, and deactivation
 * - auth:revoked-jti:<jti> for explicit single-session logout
 */
@Service
public class TokenRevocationService {

    private static final Logger log = LoggerFactory.getLogger(TokenRevocationService.class);
    private static final String REVOKED_BEFORE_PREFIX = "auth:revoked-before:";
    private static final String REVOKED_JTI_PREFIX = "auth:revoked-jti:";
    private static final Duration RETENTION = Duration.ofHours(25);

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    public TokenRevocationService(ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        this.redisTemplateProvider = redisTemplateProvider;
    }

    public void revokeTokensIssuedBeforeNow(String employeeCode) {
        if (employeeCode == null || employeeCode.isBlank()) {
            return;
        }
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            long cutoffEpochSeconds = Instant.now().getEpochSecond();
            redis.opsForValue().set(
                    REVOKED_BEFORE_PREFIX + employeeCode.trim(),
                    String.valueOf(cutoffEpochSeconds),
                    RETENTION
            );
        } catch (Exception ex) {
            log.warn("Unable to write token revocation marker to Redis for {}: {}",
                    employeeCode, ex.getMessage());
        }
    }

    public void revokeTokenId(String jti, Duration ttl) {
        if (jti == null || jti.isBlank()) {
            return;
        }
        StringRedisTemplate redis = redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            Duration effectiveTtl = (ttl == null || ttl.isNegative() || ttl.isZero())
                    ? Duration.ofMinutes(5)
                    : ttl;
            redis.opsForValue().set(REVOKED_JTI_PREFIX + jti.trim(), "1", effectiveTtl);
        } catch (Exception ex) {
            log.warn("Unable to write JTI revocation marker to Redis for jti={}: {}",
                    jti, ex.getMessage());
        }
    }
}
