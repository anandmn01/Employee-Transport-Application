
package com.employee.transport.dto;

public class LoginResponse {

    private String employeeCode;
    private String fullName;
    private String role;
    private String message;

    public LoginResponse() {
    }

    public LoginResponse(
            String employeeCode,
            String fullName,
            String role,
            String message) {
        this.employeeCode = employeeCode;
        this.fullName = fullName;
        this.role = role;
        this.message = message;
    }

    public String getEmployeeCode() {
        return employeeCode;
    }

    public String getFullName() {
        return fullName;
    }

    public String getRole() {
        return role;
    }

    public String getMessage() {
        return message;
    }
}
