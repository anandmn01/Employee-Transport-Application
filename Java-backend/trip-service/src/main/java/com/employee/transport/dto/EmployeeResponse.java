
package com.employee.transport.dto;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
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
}
