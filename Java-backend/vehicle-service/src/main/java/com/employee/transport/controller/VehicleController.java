package com.employee.transport.controller;

import com.employee.transport.dto.VehicleCreateRequest;
import com.employee.transport.entity.Vehicle;
import com.employee.transport.service.VehicleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/vehicles")
@RequiredArgsConstructor
public class VehicleController {

    private final VehicleService vehicleService;

    @GetMapping
    public ResponseEntity<List<Vehicle>> getAllVehicles() {
        return ResponseEntity.ok(vehicleService.getAllVehicles());
    }

    @GetMapping("/page")
    public ResponseEntity<Page<Vehicle>> getVehiclesPage(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "5") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String direction) {
        return ResponseEntity.ok(
                vehicleService.getVehiclesPage(page, size, sortBy, direction));
    }

    @GetMapping("/active")
    public ResponseEntity<List<Vehicle>> getActiveVehicles() {
        return ResponseEntity.ok(vehicleService.getActiveVehicles());
    }

    @GetMapping("/by-ids")
    public ResponseEntity<List<Vehicle>> getVehiclesByIds(
            @RequestParam List<Long> ids) {
        return ResponseEntity.ok(vehicleService.getVehiclesByIds(ids));
    }

    @GetMapping("/{id}")
    public ResponseEntity<Vehicle> getVehicleById(@PathVariable Long id) {
        Vehicle vehicle = vehicleService.getVehicleById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Vehicle not found with ID: " + id));
        return ResponseEntity.ok(vehicle);
    }

    @PostMapping
    public ResponseEntity<Vehicle> createVehicle(
            @Valid @RequestBody VehicleCreateRequest request) {
        Vehicle vehicle = new Vehicle();
        vehicle.setVehicleNumber(request.getVehicleNumber());
        vehicle.setVehicleType(request.getVehicleType());
        vehicle.setCapacity(request.getCapacity());
        return ResponseEntity.ok(vehicleService.saveVehicle(vehicle));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Vehicle> updateVehicle(
            @PathVariable Long id,
            @Valid @RequestBody VehicleCreateRequest request) {
        Vehicle vehicle = new Vehicle();
        vehicle.setVehicleNumber(request.getVehicleNumber());
        vehicle.setVehicleType(request.getVehicleType());
        vehicle.setCapacity(request.getCapacity());
        return ResponseEntity.ok(
                vehicleService.updateVehicle(id, vehicle));
    }

    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<Vehicle> deactivateVehicle(
            @PathVariable Long id) {
        return ResponseEntity.ok(
                vehicleService.deactivateVehicle(id));
    }

    @PatchMapping("/{id}/reactivate")
    public ResponseEntity<Vehicle> reactivateVehicle(
            @PathVariable Long id) {
        return ResponseEntity.ok(
                vehicleService.reactivateVehicle(id));
    }
}
