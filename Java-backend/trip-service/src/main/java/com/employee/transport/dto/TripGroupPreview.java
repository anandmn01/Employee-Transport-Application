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
public class TripGroupPreview {

    private LocalDate tripDate;
    private String shift;
    private String direction;
    private Long pickupAreaId;
    private List<Long> employeeIds;
    private boolean requiresAdminReview;
    private int batchNumber = 1;
    private int totalBatches = 1;
    private Long suggestedVehicleId;
    private String suggestedVehicleNumber;
    private Integer suggestedVehicleCapacity;
}
