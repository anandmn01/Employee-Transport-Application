package com.employee.transport.security;

/**
 * Durable revocation fallback against PostgreSQL-backed auth-service when Redis
 * is unavailable or restarted empty (unwarmed).
 */
@FunctionalInterface
public interface DurableRevocationLookup {

    boolean isRevoked(String employeeCode, String jti, Long issuedAtEpochSec);
}
