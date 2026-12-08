package com.employee.transport.client;

import com.employee.transport.config.InternalServiceFeignConfig;
import com.employee.transport.dto.PickupAreaResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(
        name = "EMPLOYEE-SERVICE",
        contextId = "pickupAreaClient",
        configuration = InternalServiceFeignConfig.class
)
public interface PickupAreaClient {

    @GetMapping("/api/pickup-areas/active")
    List<PickupAreaResponse> getActivePickupAreas();

    @GetMapping("/api/pickup-areas/{id}")
    PickupAreaResponse getPickupAreaById(@PathVariable("id") Long id);

    @GetMapping("/api/pickup-areas/by-ids")
    List<PickupAreaResponse> getPickupAreasByIds(@RequestParam("ids") List<Long> ids);
}
