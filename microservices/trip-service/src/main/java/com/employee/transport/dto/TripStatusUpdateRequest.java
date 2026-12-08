
package com.employee.transport.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TripStatusUpdateRequest {

    @NotBlank(message = "Trip status is required")
    private String status;
}
