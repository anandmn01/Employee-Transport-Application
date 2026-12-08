
package com.employee.transport.client;

import com.employee.transport.config.InternalServiceFeignConfig;
import com.employee.transport.dto.PickupAreaResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@FeignClient(
        name = "EMPLOYEE-SERVICE",
        contextId = "pickupAreaClient",
        configuration = InternalServiceFeignConfig.class
)
public interface PickupAreaClient {

    @GetMapping("/api/pickup-areas/active")
    List<PickupAreaResponse> getActivePickupAreas();
}
