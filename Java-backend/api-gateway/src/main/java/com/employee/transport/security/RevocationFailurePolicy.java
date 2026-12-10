package com.employee.transport.security;

/**
 * Policy when the distributed Redis revocation store cannot be reached:
 * - FAIL_OPEN: Accept cryptographically valid non-expired JWTs (default for local resilience).
 * - FAIL_CLOSED: Reject requests with HTTP 503 if revocation status cannot be verified (strict security).
 */
public enum RevocationFailurePolicy {
    FAIL_OPEN,
    FAIL_CLOSED
}
