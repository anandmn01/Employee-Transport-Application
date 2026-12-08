package com.employee.transport.client;

import com.employee.transport.config.InternalServiceFeignConfig;
import com.employee.transport.dto.EmployeeResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(
        name = "EMPLOYEE-SERVICE",
        configuration = InternalServiceFeignConfig.class
)
public interface EmployeeClient {

    @GetMapping("/api/employees/{id}")
    EmployeeResponse getEmployeeById(@PathVariable("id") Long id);

    @GetMapping("/api/employees/code/{employeeCode}")
    EmployeeResponse getEmployeeByCode(@PathVariable("employeeCode") String employeeCode);

    @GetMapping("/api/employees/by-ids")
    List<EmployeeResponse> getEmployeesByIds(@RequestParam("ids") List<Long> ids);

    @GetMapping("/api/employees/active/pickup-area/{pickupAreaId}")
    List<EmployeeResponse> getActiveEmployeesByPickupArea(
            @PathVariable("pickupAreaId") Long pickupAreaId
    );
}
