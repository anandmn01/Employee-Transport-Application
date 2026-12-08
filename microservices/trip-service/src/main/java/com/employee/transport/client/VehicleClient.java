
package com.employee.transport.client;

import com.employee.transport.config.VehicleServiceFeignConfig;
import com.employee.transport.dto.VehicleResponse;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(
        name = "VEHICLE-SERVICE",
        configuration = VehicleServiceFeignConfig.class
)
public interface VehicleClient {

    @GetMapping("/api/vehicles/{id}")
    VehicleResponse getVehicleById(@PathVariable("id") Long id);
}
