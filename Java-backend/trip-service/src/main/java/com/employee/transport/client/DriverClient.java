package com.employee.transport.client;

import com.employee.transport.config.InternalServiceFeignConfig;
import com.employee.transport.dto.DriverResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(
    name = "DRIVER-SERVICE",
    configuration = InternalServiceFeignConfig.class
)
public interface DriverClient {

    @GetMapping("/api/drivers/active")
    List<DriverResponse> getActiveDrivers();

    @GetMapping("/api/drivers/{id}")
    DriverResponse getDriverById(@PathVariable("id") Long id);

    @GetMapping("/api/drivers/by-ids")
    List<DriverResponse> getDriversByIds(@RequestParam("ids") List<Long> ids);
}
