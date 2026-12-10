package com.employee.transport.controller;

import com.employee.transport.dto.EmployeeResponse;
import com.employee.transport.dto.ScheduleAvailabilityResponse;
import com.employee.transport.dto.TripCreateRequest;
import com.employee.transport.dto.TripGroupConfirmRequest;
import com.employee.transport.dto.TripGroupPreview;
import com.employee.transport.dto.TripResponse;
import com.employee.transport.dto.TripStatsResponse;
import com.employee.transport.dto.TripStatusUpdateRequest;
import com.employee.transport.service.TripService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/trips")
@RequiredArgsConstructor
public class TripController {

    private final TripService tripService;

    @GetMapping
    public ResponseEntity<List<TripResponse>> getAllTrips(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate tripDate,
            @RequestParam(required = false) String shift,
            @RequestParam(required = false) String status) {
        return ResponseEntity.ok(
                tripService.getTripsFiltered(tripDate, shift, status));
    }

    @GetMapping("/page")
    public ResponseEntity<Page<TripResponse>> getTripsPage(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate tripDate,
            @RequestParam(required = false) String shift,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "tripDate") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        return ResponseEntity.ok(
                tripService.getTripsPage(tripDate, shift, status, page, size, sortBy, direction));
    }

    @GetMapping("/stats")
    public ResponseEntity<TripStatsResponse> getTripStats() {
        return ResponseEntity.ok(tripService.getTripStats());
    }

    @GetMapping("/availability")
    public ResponseEntity<ScheduleAvailabilityResponse> getScheduleAvailability(
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate tripDate,
            @RequestParam String shift,
            @RequestParam String direction) {
        return ResponseEntity.ok(
                tripService.getScheduleAvailability(tripDate, shift, direction));
    }

    @GetMapping("/outbox")
    public ResponseEntity<Map<String, Object>> getOutboxAndAudit() {
        return ResponseEntity.ok(tripService.getRecentOutboxAndAudit());
    }

    @GetMapping("/my")
    public ResponseEntity<List<TripResponse>> getMyTrips(
            Authentication authentication) {
        return ResponseEntity.ok(
                tripService.getMyTrips(authentication.getName()));
    }

    @GetMapping("/my/page")
    public ResponseEntity<Page<TripResponse>> getMyTripsPage(
            Authentication authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(
                tripService.getMyTripsPage(authentication.getName(), page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<TripResponse> getTripById(
            @PathVariable Long id,
            Authentication authentication) {
        boolean isAdmin = hasAdminRole(authentication);
        return ResponseEntity.ok(
                tripService.getTripByIdForCaller(
                        id, authentication.getName(), isAdmin));
    }

    @GetMapping("/date/{tripDate}")
    public ResponseEntity<List<TripResponse>> getTripsByDate(
            @PathVariable
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate tripDate) {
        return ResponseEntity.ok(tripService.getTripsByDate(tripDate));
    }

    @GetMapping("/status/{status}")
    public ResponseEntity<List<TripResponse>> getTripsByStatus(
            @PathVariable String status) {
        return ResponseEntity.ok(tripService.getTripsByStatus(status));
    }

    @GetMapping("/date/{tripDate}/shift/{shift}")
    public ResponseEntity<List<TripResponse>> getTripsByDateAndShift(
            @PathVariable
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate tripDate,
            @PathVariable String shift) {
        return ResponseEntity.ok(
                tripService.getTripsByDateAndShift(tripDate, shift));
    }

    @PostMapping
    public ResponseEntity<TripResponse> createTrip(
            @Valid @RequestBody TripCreateRequest request) {
        return ResponseEntity.ok(tripService.createTrip(request));
    }

    @PutMapping("/{tripId}/assign")
    public ResponseEntity<TripResponse> assignDriverAndVehicle(
            @PathVariable Long tripId,
            @RequestParam Long driverId,
            @RequestParam Long vehicleId) {
        return ResponseEntity.ok(
                tripService.assignDriverAndVehicle(tripId, driverId, vehicleId));
    }

    @PostMapping("/{tripId}/employees/{employeeId}")
    public ResponseEntity<TripResponse> assignEmployeeToTrip(
            @PathVariable Long tripId,
            @PathVariable Long employeeId) {
        return ResponseEntity.ok(
                tripService.assignEmployeeToTrip(tripId, employeeId));
    }

    @DeleteMapping("/{tripId}/employees/{employeeId}")
    public ResponseEntity<TripResponse> removeEmployeeFromTrip(
            @PathVariable Long tripId,
            @PathVariable Long employeeId) {
        return ResponseEntity.ok(
                tripService.removeEmployeeFromTrip(tripId, employeeId));
    }

    @GetMapping("/{tripId}/employees")
    public ResponseEntity<List<Long>> getEmployeesForTrip(
            @PathVariable Long tripId) {
        return ResponseEntity.ok(tripService.getEmployeeIdsForTrip(tripId));
    }

    @GetMapping("/{tripId}/passengers")
    public ResponseEntity<List<EmployeeResponse>> getPassengersForTrip(
            @PathVariable Long tripId,
            Authentication authentication) {
        boolean isAdmin = hasAdminRole(authentication);
        return ResponseEntity.ok(
                tripService.getPassengersForTrip(
                        tripId, authentication.getName(), isAdmin));
    }

    @GetMapping("/group-preview")
    public ResponseEntity<List<TripGroupPreview>> previewEmployeeGroups(
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate tripDate,
            @RequestParam String shift,
            @RequestParam String direction,
            @RequestParam(required = false) Integer maxCapacity) {
        return ResponseEntity.ok(
                tripService.previewEmployeeGroups(
                        tripDate, shift, direction, maxCapacity));
    }

    @PostMapping("/confirm-group")
    public ResponseEntity<TripResponse> confirmEmployeeGroup(
            @Valid @RequestBody TripGroupConfirmRequest request) {
        return ResponseEntity.ok(tripService.confirmEmployeeGroup(request));
    }

    @PutMapping("/{tripId}/status")
    public ResponseEntity<TripResponse> updateTripStatus(
            @PathVariable Long tripId,
            @Valid @RequestBody TripStatusUpdateRequest request) {
        return ResponseEntity.ok(
                tripService.updateTripStatus(tripId, request.getStatus()));
    }

    private boolean hasAdminRole(Authentication authentication) {
        return authentication != null
                && authentication.getAuthorities().stream()
                        .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
