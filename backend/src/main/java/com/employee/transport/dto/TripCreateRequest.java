
package com.employee.transport.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class TripCreateRequest {

    @NotNull(message = "Trip date is required")
    private LocalDate tripDate;

    @NotBlank(message = "Shift is required")
    private String shift;

    @NotBlank(message = "Direction is required")
    private String direction;

    @NotNull(message = "Pickup area ID is required")
    private Long pickupAreaId;

    public TripCreateRequest() {
    }

    public LocalDate getTripDate() {
        return tripDate;
    }

    public void setTripDate(LocalDate tripDate) {
        this.tripDate = tripDate;
    }

    public String getShift() {
        return shift;
    }

    public void setShift(String shift) {
        this.shift = shift;
    }

    public String getDirection() {
        return direction;
    }

    public void setDirection(String direction) {
        this.direction = direction;
    }

    public Long getPickupAreaId() {
        return pickupAreaId;
    }

    public void setPickupAreaId(Long pickupAreaId) {
        this.pickupAreaId = pickupAreaId;
    }
}
