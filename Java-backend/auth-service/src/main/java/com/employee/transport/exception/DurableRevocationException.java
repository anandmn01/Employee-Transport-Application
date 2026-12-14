package com.employee.transport.exception;

/**
 * Raised when durable token revocation cannot be recorded or verified against PostgreSQL.
 * Mapped to HTTP 503 Service Unavailable so callers never receive a false success on logout or revocation.
 */
public class DurableRevocationException extends RuntimeException {

    public DurableRevocationException(String message, Throwable cause) {
        super(message, cause);
    }

    public DurableRevocationException(String message) {
        super(message);
    }
}
