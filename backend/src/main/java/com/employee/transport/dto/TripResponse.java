package com.employee.transport.dto;

import java.time.LocalDate;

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

    private Long vehicleId;
    private String vehicleNumber;
    private String vehicleType;
    private Integer vehicleCapacity;

    public TripResponse() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getPickupAreaId() {
        return pickupAreaId;
    }

    public void setPickupAreaId(Long pickupAreaId) {
        this.pickupAreaId = pickupAreaId;
    }

    public String getPickupAreaCode() {
        return pickupAreaCode;
    }

    public void setPickupAreaCode(String pickupAreaCode) {
        this.pickupAreaCode = pickupAreaCode;
    }

    public String getPickupAreaName() {
        return pickupAreaName;
    }

    public void setPickupAreaName(String pickupAreaName) {
        this.pickupAreaName = pickupAreaName;
    }

    public Long getDriverId() {
        return driverId;
    }

    public void setDriverId(Long driverId) {
        this.driverId = driverId;
    }

    public String getDriverCode() {
        return driverCode;
    }

    public void setDriverCode(String driverCode) {
        this.driverCode = driverCode;
    }

    public String getDriverName() {
        return driverName;
    }

    public void setDriverName(String driverName) {
        this.driverName = driverName;
    }

    public Long getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(Long vehicleId) {
        this.vehicleId = vehicleId;
    }

    public String getVehicleNumber() {
        return vehicleNumber;
    }

    public void setVehicleNumber(String vehicleNumber) {
        this.vehicleNumber = vehicleNumber;
    }

    public String getVehicleType() {
        return vehicleType;
    }

    public void setVehicleType(String vehicleType) {
        this.vehicleType = vehicleType;
    }

    public Integer getVehicleCapacity() {
        return vehicleCapacity;
    }

    public void setVehicleCapacity(Integer vehicleCapacity) {
        this.vehicleCapacity = vehicleCapacity;
    }
}