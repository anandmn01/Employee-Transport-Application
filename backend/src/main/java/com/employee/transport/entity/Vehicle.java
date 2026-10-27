
package com.employee.transport.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "vehicles")
public class Vehicle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vehicle_number", nullable = false, unique = true)
@jakarta.validation.constraints.NotBlank(
    message = "Vehicle number is required"
)
@jakarta.validation.constraints.Size(
    max = 20,
    message = "Vehicle number must not exceed 20 characters"
)
private String vehicleNumber;

    @Column(name = "vehicle_type", nullable = false)
@jakarta.validation.constraints.NotBlank(
    message = "Vehicle type is required"
)
@jakarta.validation.constraints.Size(
    max = 50,
    message = "Vehicle type must not exceed 50 characters"
)
private String vehicleType;

    @Column(name = "capacity", nullable = false)
@jakarta.validation.constraints.Min(
    value = 1,
    message = "Vehicle capacity must be at least 1"
)
private Integer capacity;

    @Column(nullable = false)
    private boolean active = true;

    public Vehicle() {
    }

    public Long getId() {
        return id;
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

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
