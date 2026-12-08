
package com.employee.transport.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class LoginResponse {

    private String employeeCode;
    private String fullName;
    private String role;
    private String accessToken;
    private String tokenType;
    private String message;
}
