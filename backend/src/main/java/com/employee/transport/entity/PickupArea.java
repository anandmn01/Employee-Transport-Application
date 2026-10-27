
package com.employee.transport.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "pickup_areas")
public class PickupArea {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "area_code", nullable = false, unique = true)
    private String areaCode;

    @Column(name = "area_name", nullable = false)
    private String areaName;

    private String description;

    @Column(nullable = false)
    private boolean active = true;

    public PickupArea() {
    }

    public Long getId() {
        return id;
    }

    public String getAreaCode() {
        return areaCode;
    }

    public void setAreaCode(String areaCode) {
        this.areaCode = areaCode;
    }

    public String getAreaName() {
        return areaName;
    }

    public void setAreaName(String areaName) {
        this.areaName = areaName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
