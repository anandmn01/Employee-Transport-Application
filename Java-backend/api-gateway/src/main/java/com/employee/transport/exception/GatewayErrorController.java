package com.employee.transport.exception;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.error.ErrorAttributes;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.ConnectException;
import java.net.UnknownHostException;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("${server.error.path:${error.path:/error}}")
public class GatewayErrorController implements ErrorController {

    private final ErrorAttributes errorAttributes;

    public GatewayErrorController(ErrorAttributes errorAttributes) {
        this.errorAttributes = errorAttributes;
    }

    @RequestMapping
    public ResponseEntity<Map<String, Object>> handleError(HttpServletRequest request) {
        Throwable error = errorAttributes.getError(new ServletWebRequest(request));
        HttpStatus status = resolveStatus(request, error);
        String message = resolveMessage(status);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", status.value());
        body.put("error", message);
        body.put("message", message);
        return ResponseEntity.status(status).body(body);
    }

    private HttpStatus resolveStatus(HttpServletRequest request, Throwable error) {
        Throwable root = unwrapCause(error);
        if (error instanceof NoResourceFoundException) {
            return HttpStatus.NOT_FOUND;
        }
        if (error instanceof HttpRequestMethodNotSupportedException) {
            return HttpStatus.METHOD_NOT_ALLOWED;
        }
        if (root instanceof ConnectException
                || root instanceof UnknownHostException
                || error instanceof ResourceAccessException
                || isServiceDiscoveryMiss(error)) {
            return HttpStatus.SERVICE_UNAVAILABLE;
        }

        Object rawStatus = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (rawStatus instanceof Integer code) {
            HttpStatus resolved = HttpStatus.resolve(code);
            if (resolved != null) {
                return resolved;
            }
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }

    private boolean isServiceDiscoveryMiss(Throwable error) {
        if (error instanceof IllegalStateException && error.getMessage() != null) {
            String msg = error.getMessage();
            return msg.contains("No instances available") || msg.contains("LoadBalancer");
        }
        return false;
    }

    private String resolveMessage(HttpStatus status) {
        return switch (status) {
            case NOT_FOUND -> "Endpoint not found.";
            case METHOD_NOT_ALLOWED -> "HTTP method is not supported for this endpoint.";
            case SERVICE_UNAVAILABLE, BAD_GATEWAY, GATEWAY_TIMEOUT ->
                    "Downstream service is temporarily unavailable.";
            default -> status.is5xxServerError()
                    ? "Unexpected gateway error occurred."
                    : status.getReasonPhrase();
        };
    }

    private Throwable unwrapCause(Throwable throwable) {
        Throwable current = throwable;
        while (current != null && current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }
}
