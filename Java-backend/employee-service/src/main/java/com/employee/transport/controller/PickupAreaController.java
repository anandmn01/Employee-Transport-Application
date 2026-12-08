package com.employee.transport.controller;

import com.employee.transport.dto.PickupAreaCreateRequest;
import com.employee.transport.entity.PickupArea;
import com.employee.transport.repository.PickupAreaRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pickup-areas")
@RequiredArgsConstructor
public class PickupAreaController {

    private final PickupAreaRepository pickupAreaRepository;

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<List<PickupArea>> getAllPickupAreas() {
        return ResponseEntity.ok(pickupAreaRepository.findAll());
    }

    @GetMapping("/active")
    @Transactional(readOnly = true)
    public ResponseEntity<List<PickupArea>> getActivePickupAreas() {
        return ResponseEntity.ok(pickupAreaRepository.findByActiveTrue());
    }

    @GetMapping("/by-ids")
    @Transactional(readOnly = true)
    public ResponseEntity<List<PickupArea>> getPickupAreasByIds(
            @RequestParam List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return ResponseEntity.ok(List.of());
        }
        return ResponseEntity.ok(pickupAreaRepository.findAllById(ids));
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<PickupArea> getPickupAreaById(@PathVariable Long id) {
        PickupArea area = pickupAreaRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Pickup area not found with ID: " + id));
        return ResponseEntity.ok(area);
    }

    @PostMapping
    @Transactional
    public ResponseEntity<PickupArea> createPickupArea(
            @Valid @RequestBody PickupAreaCreateRequest request) {
        PickupArea area = new PickupArea();
        area.setAreaCode(request.getAreaCode());
        area.setAreaName(request.getAreaName());
        area.setDescription(request.getDescription());
        area.setActive(true);
        return ResponseEntity.ok(pickupAreaRepository.save(area));
    }

    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<PickupArea> updatePickupArea(
            @PathVariable Long id,
            @Valid @RequestBody PickupAreaCreateRequest request) {
        PickupArea area = pickupAreaRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Pickup area not found with ID: " + id));
        area.setAreaCode(request.getAreaCode());
        area.setAreaName(request.getAreaName());
        area.setDescription(request.getDescription());
        return ResponseEntity.ok(pickupAreaRepository.save(area));
    }

    @PatchMapping("/{id}/deactivate")
    @Transactional
    public ResponseEntity<PickupArea> deactivatePickupArea(@PathVariable Long id) {
        return ResponseEntity.ok(setAreaActive(id, false));
    }

    @PatchMapping("/{id}/reactivate")
    @Transactional
    public ResponseEntity<PickupArea> reactivatePickupArea(@PathVariable Long id) {
        return ResponseEntity.ok(setAreaActive(id, true));
    }

    private PickupArea setAreaActive(Long id, boolean active) {
        PickupArea area = pickupAreaRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Pickup area not found with ID: " + id));
        area.setActive(active);
        return pickupAreaRepository.save(area);
    }
}
