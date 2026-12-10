package com.employee.transport.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ScheduleAvailabilityResponse {

    private LocalDate tripDate;
    private String shift;
    private String direction;
    private int availableDriverCount;
    private int availableVehicleCount;
    private List<DriverResponse> availableDrivers;
    private List<VehicleResponse> availableVehicles;
    private boolean degraded;
}
