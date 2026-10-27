
package com.employee.transport.controller;

import com.employee.transport.entity.Driver;
import com.employee.transport.service.DriverService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/drivers")
public class DriverController {

    private final DriverService driverService;

    public DriverController(DriverService driverService) {
        this.driverService = driverService;
    }

    @GetMapping
    public ResponseEntity<List<Driver>> getAllDrivers() {
        return ResponseEntity.ok(driverService.getAllDrivers());
    }

    @GetMapping("/active")
    public ResponseEntity<List<Driver>> getActiveDrivers() {
        return ResponseEntity.ok(driverService.getActiveDrivers());
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getDriverById(@PathVariable Long id) {
        return driverService.getDriverById(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
public ResponseEntity<Driver> createDriver(
        @jakarta.validation.Valid
        @RequestBody com.employee.transport.dto.DriverCreateRequest request) {

    Driver driver = new Driver();
    driver.setDriverCode(request.getDriverCode());
    driver.setFullName(request.getFullName());
    driver.setPhone(request.getPhone());
    driver.setLicenseNumber(request.getLicenseNumber());

    return ResponseEntity.ok(driverService.saveDriver(driver));
}

   
@PutMapping("/{id}")
public ResponseEntity<Driver> updateDriver(
        @PathVariable Long id,
        @jakarta.validation.Valid
        @RequestBody com.employee.transport.dto.DriverCreateRequest request) {

    Driver driver = new Driver();
    driver.setDriverCode(request.getDriverCode());
    driver.setFullName(request.getFullName());
    driver.setPhone(request.getPhone());
    driver.setLicenseNumber(request.getLicenseNumber());

    return ResponseEntity.ok(driverService.updateDriver(id, driver));
}


    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<Driver> deactivateDriver(@PathVariable Long id) {
        return ResponseEntity.ok(driverService.deactivateDriver(id));
    }

    @PatchMapping("/{id}/reactivate")
    public ResponseEntity<Driver> reactivateDriver(@PathVariable Long id) {
        return ResponseEntity.ok(driverService.reactivateDriver(id));
    }
}
