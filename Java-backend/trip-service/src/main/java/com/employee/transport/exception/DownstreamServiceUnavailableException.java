package com.employee.transport.exception;

public class DownstreamServiceUnavailableException extends RuntimeException {

    private final String serviceName;

    public DownstreamServiceUnavailableException(String serviceName, String message) {
        super(message);
        this.serviceName = serviceName;
    }

    public DownstreamServiceUnavailableException(String serviceName, String message, Throwable cause) {
        super(message, cause);
        this.serviceName = serviceName;
    }

    public String getServiceName() {
        return serviceName;
    }
}
