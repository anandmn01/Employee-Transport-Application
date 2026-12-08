
package com.employee.transport.service;

import com.employee.transport.client.EmployeeClient;
import com.employee.transport.client.DriverClient;
import com.employee.transport.client.VehicleClient;
import com.employee.transport.client.PickupAreaClient;

import com.employee.transport.dto.*;
import com.employee.transport.entity.Trip;
import com.employee.transport.entity.TripPassenger;
import com.employee.transport.repository.TripRepository;
import com.employee.transport.repository.TripPassengerRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Locale;

@Service
public class TripService {

    private final TripRepository tripRepository;
    private final TripPassengerRepository tripPassengerRepository;

    private final EmployeeClient employeeClient;
    private final DriverClient driverClient;
    private final VehicleClient vehicleClient;
    private final PickupAreaClient pickupAreaClient;

    public TripService(
            TripRepository tripRepository,
            TripPassengerRepository tripPassengerRepository,
            EmployeeClient employeeClient,
            DriverClient driverClient,
            VehicleClient vehicleClient,
            PickupAreaClient pickupAreaClient) {

        this.tripRepository = tripRepository;
        this.tripPassengerRepository = tripPassengerRepository;
        this.employeeClient = employeeClient;
        this.driverClient = driverClient;
        this.vehicleClient = vehicleClient;
        this.pickupAreaClient = pickupAreaClient;
    }

    @Transactional(readOnly = true)
    public List<TripResponse> getAllTrips() {
        return tripRepository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<TripResponse> getTripById(Long id) {
        return tripRepository.findById(id)
                .map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public List<TripResponse> getTripsByDate(LocalDate tripDate) {
        return tripRepository.findByTripDate(tripDate)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TripResponse> getTripsByStatus(String status) {
        return tripRepository.findByStatus(status)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TripResponse> getTripsByDateAndShift(
            LocalDate tripDate, String shift) {

        return tripRepository
                .findByTripDateAndShift(tripDate, shift)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Transactional
    public TripResponse createTrip(TripCreateRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Trip creation request is required.");
        }

        if (request.getTripDate() == null) {
            throw new IllegalArgumentException(
                    "Trip date is required.");
        }

        validateShiftAndDirection(
                request.getShift(), request.getDirection());

        PickupAreaResponse pickupArea = getActivePickupArea(
                request.getPickupAreaId());

        Trip trip = new Trip();
        trip.setTripDate(request.getTripDate());
        trip.setShift(request.getShift().trim().toUpperCase(Locale.ROOT));
        trip.setDirection(request.getDirection().trim().toUpperCase(Locale.ROOT));
        trip.setPickupAreaId(pickupArea.getId());
        trip.setStatus("PLANNING");

        return mapToResponse(tripRepository.save(trip));
    }

    

@Transactional
public TripResponse assignDriverAndVehicle(
        Long tripId,
        Long driverId,
        Long vehicleId) {

    if (tripId == null || driverId == null || vehicleId == null) {
        throw new IllegalArgumentException(
                "Trip ID, driver ID and vehicle ID are required.");
    }

    Trip trip = tripRepository.findByIdForUpdate(tripId)
            .orElseThrow(() ->
                    new IllegalArgumentException(
                            "Trip not found with ID: " + tripId));

    if (!"PLANNING".equals(trip.getStatus())) {
        throw new IllegalStateException(
                "Driver and vehicle can only be assigned to a PLANNING trip.");
    }

    DriverResponse driver = driverClient.getDriverById(driverId);
    VehicleResponse vehicle = vehicleClient.getVehicleById(vehicleId);

    if (driver == null || !driver.isActive()) {
        throw new IllegalArgumentException(
                "Driver does not exist or is inactive.");
    }

    if (vehicle == null || !vehicle.isActive()) {
        throw new IllegalArgumentException(
                "Vehicle does not exist or is inactive.");
    }

    if (vehicle.getCapacity() == null || vehicle.getCapacity() <= 0) {
        throw new IllegalArgumentException(
                "Vehicle capacity must be greater than zero.");
    }

    long currentPassengers =
            tripPassengerRepository.countByTripId(tripId);

    if (currentPassengers > vehicle.getCapacity()) {
        throw new IllegalArgumentException(
                "Vehicle capacity is insufficient. Passengers: "
                        + currentPassengers
                        + ", Capacity: " + vehicle.getCapacity());
    }

    boolean driverAlreadyAssigned =
            tripRepository
                    .existsByDriverIdAndTripDateAndShiftAndDirectionAndStatusNotAndIdNot(
                            driverId,
                            trip.getTripDate(),
                            trip.getShift(),
                            trip.getDirection(),
                            "CANCELLED",
                            tripId
                    );

    if (driverAlreadyAssigned) {
        throw new IllegalStateException(
                "Driver is already assigned to another trip "
                        + "with the same date, shift and direction.");
    }

    boolean vehicleAlreadyAssigned =
            tripRepository
                    .existsByVehicleIdAndTripDateAndShiftAndDirectionAndStatusNotAndIdNot(
                            vehicleId,
                            trip.getTripDate(),
                            trip.getShift(),
                            trip.getDirection(),
                            "CANCELLED",
                            tripId
                    );

    if (vehicleAlreadyAssigned) {
        throw new IllegalStateException(
                "Vehicle is already assigned to another trip "
                        + "with the same date, shift and direction.");
    }

    trip.setDriverId(driverId);
    trip.setVehicleId(vehicleId);

    return mapToResponse(tripRepository.save(trip));
}




@Transactional
public TripResponse assignEmployeeToTrip(
        Long tripId, Long employeeId) {

    if (tripId == null || employeeId == null) {
        throw new IllegalArgumentException(
                "Trip ID and employee ID are required.");
    }

    // Lock the trip row to prevent concurrent passenger assignments.
    Trip trip = tripRepository.findByIdForUpdate(tripId)
            .orElseThrow(() ->
                    new IllegalArgumentException(
                            "Trip not found with ID: " + tripId));

    // Employees can only be added while the trip is being planned.
    if (!"PLANNING".equals(trip.getStatus())) {
        throw new IllegalStateException(
                "Employees can only be assigned to PLANNING trips.");
    }

    EmployeeResponse employee =
            employeeClient.getEmployeeById(employeeId);

    if (employee == null || !employee.isActive()) {
        throw new IllegalArgumentException(
                "Employee does not exist or is inactive.");
    }

    if (!trip.getPickupAreaId().equals(employee.getPickupAreaId())) {
        throw new IllegalArgumentException(
                "Employee pickup area does not match the trip pickup area.");
    }

    // Prevent duplicate assignment to this trip.
    if (tripPassengerRepository.existsByTripIdAndEmployeeId(
            tripId, employeeId)) {

        throw new IllegalArgumentException(
                "Employee is already assigned to this trip.");
    }

    // Prevent booking the employee on another non-cancelled trip
    // with the same date, shift and direction.
    boolean alreadyBooked =
            tripPassengerRepository.existsActiveScheduleForEmployee(
                    employeeId,
                    trip.getTripDate(),
                    trip.getShift(),
                    trip.getDirection()
            );

    if (alreadyBooked) {
        throw new IllegalArgumentException(
                "Employee is already assigned to another trip "
                        + "with the same date, shift and direction.");
    }

    // Validate vehicle capacity when a vehicle is assigned.
    if (trip.getVehicleId() != null) {

        VehicleResponse vehicle =
                vehicleClient.getVehicleById(trip.getVehicleId());

        if (vehicle == null || !vehicle.isActive()) {
            throw new IllegalArgumentException(
                    "Assigned vehicle does not exist or is inactive.");
        }

        if (vehicle.getCapacity() == null
                || vehicle.getCapacity() <= 0) {

            throw new IllegalArgumentException(
                    "Vehicle capacity must be greater than zero.");
        }

        long currentPassengers =
                tripPassengerRepository.countByTripId(tripId);

        if (currentPassengers >= vehicle.getCapacity()) {
            throw new IllegalArgumentException(
                    "Vehicle capacity exceeded for this trip.");
        }
    }

    TripPassenger passenger = new TripPassenger();
    passenger.setTrip(trip);
    passenger.setEmployeeId(employeeId);

    tripPassengerRepository.save(passenger);

    return mapToResponse(trip);
}


    @Transactional(readOnly = true)
    public List<Long> getEmployeeIdsForTrip(Long tripId) {

        if (tripId == null || tripId <= 0 || !tripRepository.existsById(tripId)) {
            throw new IllegalArgumentException(
                    "Trip not found with ID: " + tripId);
        }

       return tripPassengerRepository.findByTripIdAndIsActiveTrue(tripId)
        .stream()
        .map(TripPassenger::getEmployeeId)
        .toList();
    }

    private TripResponse mapToResponse(Trip trip) {

        TripResponse response = new TripResponse();

        response.setId(trip.getId());
        response.setTripDate(trip.getTripDate());
        response.setShift(trip.getShift());
        response.setDirection(trip.getDirection());
        response.setStatus(trip.getStatus());

        if (trip.getPickupAreaId() != null) {
            PickupAreaResponse area = getActivePickupArea(
                    trip.getPickupAreaId());

            response.setPickupAreaId(area.getId());
            response.setPickupAreaCode(area.getAreaCode());
            response.setPickupAreaName(area.getAreaName());
        }

        if (trip.getDriverId() != null) {
            DriverResponse driver =
                    driverClient.getDriverById(trip.getDriverId());

            response.setDriverId(driver.getId());
            response.setDriverCode(driver.getDriverCode());
            response.setDriverName(driver.getFullName());
        }

        if (trip.getVehicleId() != null) {
            VehicleResponse vehicle =
                    vehicleClient.getVehicleById(trip.getVehicleId());

            response.setVehicleId(vehicle.getId());
            response.setVehicleNumber(vehicle.getVehicleNumber());
            response.setVehicleType(vehicle.getVehicleType());
            response.setVehicleCapacity(vehicle.getCapacity());
        }

        return response;
    }

    @Transactional(readOnly = true)
    public List<TripGroupPreview> previewEmployeeGroups(
            LocalDate tripDate, String shift, String direction) {

        if (tripDate == null) {
            throw new IllegalArgumentException("Trip date is required.");
        }

        validateShiftAndDirection(shift, direction);

        String normalizedShift = shift.trim().toUpperCase(Locale.ROOT);
        String normalizedDirection = direction.trim().toUpperCase(Locale.ROOT);

        List<TripGroupPreview> groups = new ArrayList<>();
        List<PickupAreaResponse> pickupAreas =
                pickupAreaClient.getActivePickupAreas();

        for (PickupAreaResponse area : pickupAreas) {

            List<Long> employeeIds =
                    employeeClient.getActiveEmployeesByPickupArea(area.getId())
                            .stream()
                            .map(EmployeeResponse::getId)
                            .filter(employeeId ->
                                    !tripPassengerRepository
                                            .existsActiveScheduleForEmployee(
                                                    employeeId,
                                                    tripDate,
                                                    normalizedShift,
                                                    normalizedDirection))
                            .toList();

            if (employeeIds.isEmpty()) {
                continue;
            }

            TripGroupPreview group = new TripGroupPreview();
            group.setTripDate(tripDate);
            group.setShift(normalizedShift);
            group.setDirection(normalizedDirection);
            group.setPickupAreaId(area.getId());
            group.setEmployeeIds(employeeIds);
            group.setRequiresAdminReview(employeeIds.size() <= 2);
            groups.add(group);
        }

        return groups;
    }


@Transactional
public TripResponse confirmEmployeeGroup(
        TripGroupConfirmRequest request) {

    if (request == null) {
        throw new IllegalArgumentException(
                "Group confirmation request is required.");
    }

    if (request.getEmployeeIds() == null
            || request.getEmployeeIds().isEmpty()) {
        throw new IllegalArgumentException(
                "At least one employee must be selected.");
    }

    validateShiftAndDirection(
            request.getShift(),
            request.getDirection());

    if (request.getTripDate() == null) {
        throw new IllegalArgumentException(
                "Trip date is required.");
    }

    PickupAreaResponse pickupArea = getActivePickupArea(
            request.getPickupAreaId());

    if (request.getEmployeeIds().stream().anyMatch(
            employeeId -> employeeId == null || employeeId <= 0)) {
        throw new IllegalArgumentException(
                "Employee IDs must be valid positive numbers.");
    }

    if (request.getEmployeeIds().stream().distinct().count()
            != request.getEmployeeIds().size()) {
        throw new IllegalArgumentException(
                "Duplicate employee IDs are not allowed.");
    }

    // Validate every employee before creating the trip.
    for (Long employeeId : request.getEmployeeIds()) {

        EmployeeResponse employee =
                employeeClient.getEmployeeById(employeeId);

        if (employee == null || !employee.isActive()) {
            throw new IllegalArgumentException(
                    "Employee " + employeeId
                            + " does not exist or is inactive.");
        }

        if (!pickupArea.getId().equals(employee.getPickupAreaId())) {
            throw new IllegalArgumentException(
                    "Employee " + employeeId
                            + " pickup area does not match the group.");
        }

        // Exclude employees booked only on non-cancelled trips.
        boolean alreadyBooked =
                tripPassengerRepository.existsActiveScheduleForEmployee(
                        employeeId,
                        request.getTripDate(),
                        request.getShift().trim().toUpperCase(Locale.ROOT),
                        request.getDirection().trim().toUpperCase(Locale.ROOT)
                );

        if (alreadyBooked) {
            throw new IllegalArgumentException(
                    "Employee " + employeeId
                            + " is already assigned to another active trip "
                            + "with the same date, shift and direction.");
        }
    }

    // Create the trip only after all employees pass validation.
    Trip trip = new Trip();

    trip.setTripDate(request.getTripDate());
    trip.setShift(request.getShift().trim().toUpperCase(Locale.ROOT));
    trip.setDirection(request.getDirection().trim().toUpperCase(Locale.ROOT));
    trip.setPickupAreaId(pickupArea.getId());
    trip.setStatus("PLANNING");

    Trip savedTrip = tripRepository.save(trip);

    // Add all validated employees to the newly created trip.
    for (Long employeeId : request.getEmployeeIds()) {

        TripPassenger passenger = new TripPassenger();

        passenger.setTrip(savedTrip);
        passenger.setEmployeeId(employeeId);

        tripPassengerRepository.save(passenger);
    }

    return mapToResponse(savedTrip);
}



    @Transactional
    public TripResponse updateTripStatus(
            Long tripId, String requestedStatus) {

        if (tripId == null) {
            throw new IllegalArgumentException("Trip ID is required.");
        }

        if (requestedStatus == null || requestedStatus.isBlank()) {
            throw new IllegalArgumentException("Trip status is required.");
        }

        // Lock the trip row so concurrent status changes for this trip serialize.
        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Trip not found with ID: " + tripId));

        String newStatus = requestedStatus.trim().toUpperCase(Locale.ROOT);
        String currentStatus = trip.getStatus();

        switch (newStatus) {

            case "ASSIGNED":
                if (!"PLANNING".equals(currentStatus)) {
                    throw new IllegalStateException(
                            "Only PLANNING trips can be marked ASSIGNED.");
                }

                if (trip.getDriverId() == null || trip.getVehicleId() == null) {
                    throw new IllegalStateException(
                            "Driver and vehicle must be assigned first.");
                }

                DriverResponse driver =
                        driverClient.getDriverById(trip.getDriverId());
                if (driver == null || !driver.isActive()) {
                    throw new IllegalStateException(
                            "Assigned driver does not exist or is inactive.");
                }

                VehicleResponse vehicle =
                        vehicleClient.getVehicleById(trip.getVehicleId());
                if (vehicle == null || !vehicle.isActive()) {
                    throw new IllegalStateException(
                            "Assigned vehicle does not exist or is inactive.");
                }

                if (vehicle.getCapacity() == null || vehicle.getCapacity() <= 0) {
                    throw new IllegalStateException(
                            "Vehicle capacity must be greater than zero.");
                }

                long passengerCount =
                        tripPassengerRepository.countByTripId(tripId);
                if (passengerCount > vehicle.getCapacity()) {
                    throw new IllegalStateException(
                            "Vehicle capacity is insufficient. Passengers: "
                                    + passengerCount + ", Capacity: "
                                    + vehicle.getCapacity());
                }

                boolean driverConflict =
                        tripRepository
                                .existsByDriverIdAndTripDateAndShiftAndDirectionAndStatusNotAndIdNot(
                                        trip.getDriverId(),
                                        trip.getTripDate(),
                                        trip.getShift(),
                                        trip.getDirection(),
                                        "CANCELLED",
                                        tripId);
                if (driverConflict) {
                    throw new IllegalStateException(
                            "Driver is already assigned to another trip "
                                    + "with the same date, shift and direction.");
                }

                boolean vehicleConflict =
                        tripRepository
                                .existsByVehicleIdAndTripDateAndShiftAndDirectionAndStatusNotAndIdNot(
                                        trip.getVehicleId(),
                                        trip.getTripDate(),
                                        trip.getShift(),
                                        trip.getDirection(),
                                        "CANCELLED",
                                        tripId);
                if (vehicleConflict) {
                    throw new IllegalStateException(
                            "Vehicle is already assigned to another trip "
                                    + "with the same date, shift and direction.");
                }
                break;

            case "IN_PROGRESS":
                if (!"ASSIGNED".equals(currentStatus)) {
                    throw new IllegalStateException(
                            "Only ASSIGNED trips can be started.");
                }
                break;

            case "COMPLETED":
                if (!"IN_PROGRESS".equals(currentStatus)) {
                    throw new IllegalStateException(
                            "Only IN_PROGRESS trips can be completed.");
                }
                break;

            case "CANCELLED":
                if (!"PLANNING".equals(currentStatus)
                        && !"ASSIGNED".equals(currentStatus)) {
                    throw new IllegalStateException(
                            "Only PLANNING or ASSIGNED trips can be cancelled.");
                }
                break;

            default:
                throw new IllegalArgumentException(
                        "Invalid trip status: " + newStatus);
        }

      trip.setStatus(newStatus);

// Preserve passenger history but release their active bookings.
if ("CANCELLED".equals(newStatus)) {

    List<TripPassenger> passengers =
            tripPassengerRepository.findByTripIdAndIsActiveTrue(tripId);

    for (TripPassenger passenger : passengers) {
        passenger.setActive(false);
    }

    tripPassengerRepository.saveAll(passengers);
}

return mapToResponse(tripRepository.save(trip));
    }


    private PickupAreaResponse getActivePickupArea(Long pickupAreaId) {

        if (pickupAreaId == null || pickupAreaId <= 0) {
            throw new IllegalArgumentException(
                    "A valid pickup area ID is required.");
        }

        return pickupAreaClient.getActivePickupAreas()
                .stream()
                .filter(area -> area != null
                        && pickupAreaId.equals(area.getId()))
                .findFirst()
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Pickup area not found or inactive with ID: "
                                        + pickupAreaId));
    }

    private void validateShiftAndDirection(
            String shift, String direction) {

        String normalizedShift = shift == null
                ? "" : shift.trim().toUpperCase(Locale.ROOT);
        String normalizedDirection = direction == null
                ? "" : direction.trim().toUpperCase(Locale.ROOT);

        if (!"S1".equals(normalizedShift)
                && !"S2".equals(normalizedShift)) {
            throw new IllegalArgumentException(
                    "Shift must be either S1 or S2.");
        }

        if (!"TO_OFFICE".equals(normalizedDirection)
                && !"FROM_OFFICE".equals(normalizedDirection)) {
            throw new IllegalArgumentException(
                    "Direction must be TO_OFFICE or FROM_OFFICE.");
        }
    }
}
