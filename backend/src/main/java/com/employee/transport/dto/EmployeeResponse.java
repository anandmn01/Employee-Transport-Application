
package com.employee.transport.dto;

import java.time.LocalDate;

public class EmployeeResponse {

    private Long id;
    private String employeeCode;
    private String fullName;
    private String email;
    private String phone;
    private Long pickupAreaId;
    private String pickupAreaCode;
    private String pickupAreaName;
    private boolean active;
    private LocalDate joiningDate;

    public EmployeeResponse(
            Long id,
            String employeeCode,
            String fullName,
            String email,
            String phone,
            Long pickupAreaId,
            String pickupAreaCode,
            String pickupAreaName,
            boolean active,
            LocalDate joiningDate) {

        this.id = id;
        this.employeeCode = employeeCode;
        this.fullName = fullName;
        this.email = email;
        this.phone = phone;
        this.pickupAreaId = pickupAreaId;
        this.pickupAreaCode = pickupAreaCode;
        this.pickupAreaName = pickupAreaName;
        this.active = active;
        this.joiningDate = joiningDate;
    }

    public Long getId() {
        return id;
    }

    public String getEmployeeCode() {
        return employeeCode;
    }

    public String getFullName() {
        return fullName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public Long getPickupAreaId() {
        return pickupAreaId;
    }

    public String getPickupAreaCode() {
        return pickupAreaCode;
    }

    public String getPickupAreaName() {
        return pickupAreaName;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDate getJoiningDate() {
        return joiningDate;
    }
}
