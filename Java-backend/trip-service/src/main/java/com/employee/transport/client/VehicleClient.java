package com.employee.transport.client;

import com.employee.transport.config.InternalServiceFeignConfig;
import com.employee.transport.dto.VehicleResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(
    name = "VEHICLE-SERVICE",
    configuration = InternalServiceFeignConfig.class
)
public interface VehicleClient {

    @GetMapping("/api/vehicles/active")
    List<VehicleResponse> getActiveVehicles();

    @GetMapping("/api/vehicles/{id}")
    VehicleResponse getVehicleById(@PathVariable("id") Long id);

    @GetMapping("/api/vehicles/by-ids")
    List<VehicleResponse> getVehiclesByIds(@RequestParam("ids") List<Long> ids);
}
