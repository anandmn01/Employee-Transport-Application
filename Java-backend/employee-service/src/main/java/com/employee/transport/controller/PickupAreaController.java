package com.employee.transport.controller;

import com.employee.transport.dto.PickupAreaCreateRequest;
import com.employee.transport.entity.PickupArea;
import com.employee.transport.service.PickupAreaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pickup-areas")
@RequiredArgsConstructor
public class PickupAreaController {

    private final PickupAreaService pickupAreaService;

    @GetMapping
    public ResponseEntity<List<PickupArea>> getAllPickupAreas() {
        return ResponseEntity.ok(pickupAreaService.getAllPickupAreas());
    }

    @GetMapping("/active")
    public ResponseEntity<List<PickupArea>> getActivePickupAreas() {
        return ResponseEntity.ok(pickupAreaService.getActivePickupAreas());
    }

    @GetMapping("/by-ids")
    public ResponseEntity<List<PickupArea>> getPickupAreasByIds(
            @RequestParam List<Long> ids) {
        return ResponseEntity.ok(pickupAreaService.getPickupAreasByIds(ids));
    }

    @GetMapping("/{id}")
    public ResponseEntity<PickupArea> getPickupAreaById(@PathVariable Long id) {
        return ResponseEntity.ok(pickupAreaService.getPickupAreaById(id));
    }

    @PostMapping
    public ResponseEntity<PickupArea> createPickupArea(
            @Valid @RequestBody PickupAreaCreateRequest request) {
        return ResponseEntity.ok(pickupAreaService.createPickupArea(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<PickupArea> updatePickupArea(
            @PathVariable Long id,
            @Valid @RequestBody PickupAreaCreateRequest request) {
        return ResponseEntity.ok(pickupAreaService.updatePickupArea(id, request));
    }

    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<PickupArea> deactivatePickupArea(@PathVariable Long id) {
        return ResponseEntity.ok(pickupAreaService.setAreaActive(id, false));
    }

    @PatchMapping("/{id}/reactivate")
    public ResponseEntity<PickupArea> reactivatePickupArea(@PathVariable Long id) {
        return ResponseEntity.ok(pickupAreaService.setAreaActive(id, true));
    }
}
