package com.employee.transport.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class PickupAreaCreateRequest {

    @NotBlank(message = "Area code is required")
    @Size(max = 50, message = "Area code must be at most 50 characters")
    private String areaCode;

    @NotBlank(message = "Area name is required")
    @Size(max = 100, message = "Area name must be at most 100 characters")
    private String areaName;

    @Size(max = 255, message = "Description must be at most 255 characters")
    private String description;
}
