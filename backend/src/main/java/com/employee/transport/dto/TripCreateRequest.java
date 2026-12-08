package com.employee.transport.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TripCreateRequest {

    @NotNull(message = "Trip date is required")
    private LocalDate tripDate;

    @NotBlank(message = "Shift is required")
    private String shift;

    @NotBlank(message = "Direction is required")
    private String direction;

    @NotNull(message = "Pickup area ID is required")
    private Long pickupAreaId;
}
