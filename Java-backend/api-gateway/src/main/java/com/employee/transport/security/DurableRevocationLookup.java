package com.employee.transport.security;

/**
 * Durable revocation fallback against PostgreSQL-backed auth-service when Redis
 * is unavailable or restarted empty (unwarmed).
 */
@FunctionalInterface
public interface DurableRevocationLookup {

    boolean isRevoked(String employeeCode, String jti, Long issuedAtEpochSec);

    default RevocationSentinelStatus fetchSentinelStatus() {
        return RevocationSentinelStatus.untrusted();
    }

    record RevocationSentinelStatus(boolean redisTrustworthy, String sentinelToken) {
        public static RevocationSentinelStatus untrusted() {
            return new RevocationSentinelStatus(false, null);
        }

        public boolean matches(String redisValue) {
            return redisTrustworthy
                    && sentinelToken != null
                    && !sentinelToken.isBlank()
                    && sentinelToken.equals(redisValue);
        }
    }
}
