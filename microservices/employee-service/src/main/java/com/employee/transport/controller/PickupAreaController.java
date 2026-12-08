
package com.employee.transport.controller;

import com.employee.transport.entity.PickupArea;
import com.employee.transport.repository.PickupAreaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pickup-areas")
@RequiredArgsConstructor
public class PickupAreaController {

    private final PickupAreaRepository pickupAreaRepository;

    @GetMapping("/active")
    public ResponseEntity<List<PickupArea>> getActivePickupAreas() {

        List<PickupArea> areas = pickupAreaRepository.findAll()
                .stream()
                .filter(PickupArea::isActive)
                .toList();

        return ResponseEntity.ok(areas);
    }
}