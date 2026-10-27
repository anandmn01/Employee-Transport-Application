
package com.employee.transport.dto;

import java.time.LocalDate;
import java.util.List;

public class TripGroupPreview {

    private LocalDate tripDate;
    private String shift;
    private String direction;
    private Long pickupAreaId;
    private List<Long> employeeIds;
    private boolean requiresAdminReview;

    public TripGroupPreview() {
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

    public List<Long> getEmployeeIds() {
        return employeeIds;
    }

    public void setEmployeeIds(List<Long> employeeIds) {
        this.employeeIds = employeeIds;
    }

    public boolean isRequiresAdminReview() {
        return requiresAdminReview;
    }

    public void setRequiresAdminReview(boolean requiresAdminReview) {
        this.requiresAdminReview = requiresAdminReview;
    }
}
