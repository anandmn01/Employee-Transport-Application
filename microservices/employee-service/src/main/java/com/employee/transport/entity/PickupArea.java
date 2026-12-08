package com.employee.transport.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pickup_areas")
@Getter
@Setter
@NoArgsConstructor
public class PickupArea {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @Column(name = "area_code", nullable = false, unique = true)
    private String areaCode;

    @Column(name = "area_name", nullable = false)
    private String areaName;

    private String description;

    @Column(nullable = false)
    private boolean active = true;
}
