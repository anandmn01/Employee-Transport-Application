package com.employee.transport.controller;

import com.employee.transport.dto.DriverCreateRequest;
import com.employee.transport.entity.Driver;
import com.employee.transport.service.DriverService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/drivers")
@RequiredArgsConstructor
public class DriverController {

    private final DriverService driverService;

    @GetMapping
    public ResponseEntity<List<Driver>> getAllDrivers() {
        return ResponseEntity.ok(driverService.getAllDrivers());
    }

    @GetMapping("/page")
    public ResponseEntity<Page<Driver>> getDriversPage(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "5") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String direction) {
        return ResponseEntity.ok(
                driverService.getDriversPage(page, size, sortBy, direction));
    }

    @GetMapping("/active")
    public ResponseEntity<List<Driver>> getActiveDrivers() {
        return ResponseEntity.ok(driverService.getActiveDrivers());
    }

    @GetMapping("/by-ids")
    public ResponseEntity<List<Driver>> getDriversByIds(
            @RequestParam List<Long> ids) {
        return ResponseEntity.ok(driverService.getDriversByIds(ids));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Driver> getDriverById(@PathVariable Long id) {
        Driver driver = driverService.getDriverById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Driver not found with ID: " + id));
        return ResponseEntity.ok(driver);
    }

    @PostMapping
    public ResponseEntity<Driver> createDriver(
            @Valid @RequestBody DriverCreateRequest request) {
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
            @Valid @RequestBody DriverCreateRequest request) {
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
