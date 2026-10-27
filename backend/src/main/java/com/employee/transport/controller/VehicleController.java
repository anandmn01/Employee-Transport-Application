
package com.employee.transport.controller;

import com.employee.transport.entity.Vehicle;
import com.employee.transport.service.VehicleService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/vehicles")
public class VehicleController {

    private final VehicleService vehicleService;

    public VehicleController(VehicleService vehicleService) {
        this.vehicleService = vehicleService;
    }

    @GetMapping
    public ResponseEntity<List<Vehicle>> getAllVehicles() {
        return ResponseEntity.ok(vehicleService.getAllVehicles());
    }

    @GetMapping("/active")
    public ResponseEntity<List<Vehicle>> getActiveVehicles() {
        return ResponseEntity.ok(vehicleService.getActiveVehicles());
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getVehicleById(@PathVariable Long id) {
        return vehicleService.getVehicleById(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<Vehicle> createVehicle(
            @jakarta.validation.Valid @RequestBody Vehicle vehicle) {
        return ResponseEntity.ok(vehicleService.saveVehicle(vehicle));
    }

    @PutMapping("/{id}")
    public ResponseEntity<Vehicle> updateVehicle(
            @PathVariable Long id,
            @jakarta.validation.Valid @RequestBody Vehicle vehicle) {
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
