package com.employee.transport.dto;

public record EmployeeDetails(
        Long id,
        String employeeCode,
        String fullName,
        boolean active
) {
}
