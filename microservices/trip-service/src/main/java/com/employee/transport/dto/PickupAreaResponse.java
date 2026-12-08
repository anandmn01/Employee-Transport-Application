package com.employee.transport.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PickupAreaResponse {

    private Long id;
    private String areaCode;
    private String areaName;
    private String description;
    private boolean active;
}
