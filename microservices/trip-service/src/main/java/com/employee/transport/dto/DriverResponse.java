package com.employee.transport.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DriverResponse {

    private Long id;
    private String driverCode;
    private String fullName;
    private String phone;
    private String licenseNumber;
    private boolean active;
}
