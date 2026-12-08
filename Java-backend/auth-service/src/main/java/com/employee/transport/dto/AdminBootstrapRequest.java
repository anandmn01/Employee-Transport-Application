
package com.employee.transport.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminBootstrapRequest {

    @NotBlank(message = "Password is required")
    @Size(
        min = 12,
        max = 72,
        message = "Admin password must be between 12 and 72 characters"
    )
    private String password;
}
