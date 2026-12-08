package com.employee.transport.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TripResponse {

    private Long id;
    private LocalDate tripDate;
    private String shift;
    private String direction;
    private String status;

    private Long pickupAreaId;
    private String pickupAreaCode;
    private String pickupAreaName;

    private Long driverId;
    private String driverCode;
    private String driverName;
    private String driverPhone;

    private Long vehicleId;
    private String vehicleNumber;
    private String vehicleType;
    private Integer vehicleCapacity;

    private long passengerCount;
}
