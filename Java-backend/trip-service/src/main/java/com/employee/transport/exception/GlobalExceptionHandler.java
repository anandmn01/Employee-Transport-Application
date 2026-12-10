package com.employee.transport.exception;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgumentException(
            IllegalArgumentException exception) {
        String message = exception.getMessage();
        HttpStatus status = message != null && message.contains("not found")
                ? HttpStatus.NOT_FOUND
                : HttpStatus.BAD_REQUEST;
        return buildError(status, message, null);
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalStateException(
            IllegalStateException exception) {
        return buildError(HttpStatus.CONFLICT, exception.getMessage(), null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDeniedException(
            AccessDeniedException exception) {
        return buildError(HttpStatus.FORBIDDEN, exception.getMessage(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationErrors(
            MethodArgumentNotValidException exception) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(fieldError ->
                fieldErrors.putIfAbsent(
                        fieldError.getField(),
                        fieldError.getDefaultMessage()));
        return buildError(
                HttpStatus.BAD_REQUEST,
                "Validation failed. Please check the request fields.",
                fieldErrors);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidBody(
            HttpMessageNotReadableException exception) {
        return buildError(
                HttpStatus.BAD_REQUEST,
                "Invalid JSON request body or date format.",
                null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrityViolation(
            DataIntegrityViolationException exception) {
        Throwable root = exception.getMostSpecificCause();
        String details = root != null && root.getMessage() != null
                ? root.getMessage().toLowerCase()
                : "";
        String message;
        if (details.contains("uk_trips_driver_schedule_active")) {
            message = "Driver is already assigned to another trip "
                    + "with the same date, shift and direction.";
        } else if (details.contains("uk_trips_vehicle_schedule_active")) {
            message = "Vehicle is already assigned to another trip "
                    + "with the same date, shift and direction.";
        } else if (details.contains("uk_employee_trip_schedule_active")) {
            message = "Employee is already assigned to another active trip "
                    + "with the same date, shift and direction.";
        } else {
            message = "This operation conflicts with existing database records. "
                    + "Please check the assignment and try again.";
        }
        return buildError(HttpStatus.CONFLICT, message, null);
    }

    @ExceptionHandler(DownstreamServiceUnavailableException.class)
    public ResponseEntity<Map<String, Object>> handleDownstreamUnavailable(
            DownstreamServiceUnavailableException exception) {
        return buildError(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage(), null);
    }

    @ExceptionHandler(CallNotPermittedException.class)
    public ResponseEntity<Map<String, Object>> handleCircuitBreakerOpen(
            CallNotPermittedException exception) {
        return buildError(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Dependent service circuit breaker is OPEN. Please retry shortly.",
                null);
    }

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<Map<String, Object>> handleFeignException(
            FeignException exception) {
        int rawStatus = exception.status();
        HttpStatus status = switch (rawStatus) {
            case 400 -> HttpStatus.BAD_REQUEST;
            case 404 -> HttpStatus.NOT_FOUND;
            case 409 -> HttpStatus.CONFLICT;
            default -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        String message = status == HttpStatus.NOT_FOUND
                ? "Referenced record was not found in downstream service."
                : status == HttpStatus.SERVICE_UNAVAILABLE
                ? "Dependent service is temporarily unavailable."
                : "Downstream service rejected the request.";
        return buildError(status, message, null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(
            MethodArgumentTypeMismatchException exception) {
        return buildError(
                HttpStatus.BAD_REQUEST,
                "Invalid value for parameter '" + exception.getName() + "'.",
                null);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<Map<String, Object>> handleMissingParam(
            MissingServletRequestParameterException exception) {
        return buildError(
                HttpStatus.BAD_REQUEST,
                "Missing required parameter: " + exception.getParameterName(),
                null);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<Map<String, Object>> handleMissingHeader(
            MissingRequestHeaderException exception) {
        return buildError(
                HttpStatus.BAD_REQUEST,
                "Missing required header: " + exception.getHeaderName(),
                null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException exception) {
        return buildError(
                HttpStatus.METHOD_NOT_ALLOWED,
                "HTTP method '" + exception.getMethod() + "' is not supported for this endpoint.",
                null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNoResourceFound(
            NoResourceFoundException exception) {
        return buildError(HttpStatus.NOT_FOUND, "Endpoint not found.", null);
    }

    private ResponseEntity<Map<String, Object>> buildError(
            HttpStatus status,
            String message,
            Map<String, String> fieldErrors) {
        String safeMessage = message != null ? message : status.getReasonPhrase();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status.value());
        body.put("error", safeMessage);
        body.put("message", safeMessage);
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            body.put("fieldErrors", fieldErrors);
        }
        return ResponseEntity.status(status).body(body);
    }
}
