
package com.employee.transport.client;

import com.employee.transport.config.DriverServiceFeignConfig;
import com.employee.transport.dto.DriverResponse;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(
    name = "DRIVER-SERVICE",
    configuration = DriverServiceFeignConfig.class
)
public interface DriverClient {

    @GetMapping("/api/drivers/{id}")
    DriverResponse getDriverById(@PathVariable("id") Long id);
}
