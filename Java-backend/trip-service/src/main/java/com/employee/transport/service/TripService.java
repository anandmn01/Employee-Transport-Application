package com.employee.transport.service;

import com.employee.transport.client.DriverClient;
import com.employee.transport.client.EmployeeClient;
import com.employee.transport.client.PickupAreaClient;
import com.employee.transport.client.VehicleClient;
import com.employee.transport.dto.*;
import com.employee.transport.entity.Trip;
import com.employee.transport.entity.TripPassenger;
import com.employee.transport.repository.TripPassengerRepository;
import com.employee.transport.repository.TripRepository;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TripService {

    private final TripRepository tripRepository;
    private final TripPassengerRepository tripPassengerRepository;

    private final EmployeeClient employeeClient;
    private final DriverClient driverClient;
    private final VehicleClient vehicleClient;
    private final PickupAreaClient pickupAreaClient;

    @Transactional(readOnly = true)
    public List<TripResponse> getAllTrips() {
        return mapToResponses(tripRepository.findAll());
    }

    @Transactional(readOnly = true)
    public List<TripResponse> getTripsFiltered(
            LocalDate tripDate, String shift, String status) {

        String normalizedShift = shift != null && !shift.isBlank()
                ? shift.trim().toUpperCase(Locale.ROOT)
                : null;
        String normalizedStatus = status != null && !status.isBlank()
                ? status.trim().toUpperCase(Locale.ROOT)
                : null;

        List<Trip> trips;
        if (tripDate != null && normalizedShift != null && normalizedStatus != null) {
            trips = tripRepository.findByTripDateAndShiftAndStatus(
                    tripDate, normalizedShift, normalizedStatus);
        } else if (tripDate != null && normalizedShift != null) {
            trips = tripRepository.findByTripDateAndShift(tripDate, normalizedShift);
        } else if (tripDate != null && normalizedStatus != null) {
            trips = tripRepository.findByTripDateAndStatus(tripDate, normalizedStatus);
        } else if (normalizedShift != null && normalizedStatus != null) {
            trips = tripRepository.findByShiftAndStatus(normalizedShift, normalizedStatus);
        } else if (tripDate != null) {
            trips = tripRepository.findByTripDate(tripDate);
        } else if (normalizedShift != null) {
            trips = tripRepository.findByShift(normalizedShift);
        } else if (normalizedStatus != null) {
            trips = tripRepository.findByStatus(normalizedStatus);
        } else {
            trips = tripRepository.findAll();
        }

        return mapToResponses(trips);
    }

    @Transactional(readOnly = true)
    public List<TripResponse> getMyTrips(String employeeCode) {
        EmployeeResponse employee = requireActiveEmployeeByCode(employeeCode);

        List<Trip> trips = tripPassengerRepository
                .findActiveTripsByEmployeeId(employee.getId());
        return mapToResponses(trips);
    }

    @Transactional(readOnly = true)
    public Optional<TripResponse> getTripById(Long id) {
        return tripRepository.findById(id)
                .map(this::mapToResponse);
    }

    @Transactional(readOnly = true)
    public TripResponse getTripByIdForCaller(
            Long id, String callerCode, boolean isAdmin) {
        Trip trip = tripRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Trip not found with ID: " + id));

        if (!isAdmin) {
            EmployeeResponse employee = requireActiveEmployeeByCode(callerCode);
            boolean hasAccess = tripPassengerRepository
                    .existsByTripIdAndEmployeeIdAndIsActiveTrue(id, employee.getId())
                    || ("CANCELLED".equals(trip.getStatus())
                    && tripPassengerRepository.existsByTripIdAndEmployeeId(id, employee.getId()));
            if (!hasAccess) {
                throw new AccessDeniedException(
                        "You do not have permission to view this trip.");
            }
        }

        return mapToResponse(trip);
    }

    @Transactional(readOnly = true)
    public List<TripResponse> getTripsByDate(LocalDate tripDate) {
        return mapToResponses(tripRepository.findByTripDate(tripDate));
    }

    @Transactional(readOnly = true)
    public List<TripResponse> getTripsByStatus(String status) {
        String normalizedStatus = status != null
                ? status.trim().toUpperCase(Locale.ROOT)
                : "";
        return mapToResponses(tripRepository.findByStatus(normalizedStatus));
    }

    @Transactional(readOnly = true)
    public List<TripResponse> getTripsByDateAndShift(
            LocalDate tripDate, String shift) {
        String normalizedShift = shift != null
                ? shift.trim().toUpperCase(Locale.ROOT)
                : "";
        return mapToResponses(
                tripRepository.findByTripDateAndShift(tripDate, normalizedShift));
    }

    @Transactional
    public TripResponse createTrip(TripCreateRequest request) {

        if (request == null) {
            throw new IllegalArgumentException(
                    "Trip creation request is required.");
        }

        if (request.getTripDate() == null) {
            throw new IllegalArgumentException("Trip date is required.");
        }

        validateShiftAndDirection(request.getShift(), request.getDirection());

        PickupAreaResponse pickupArea =
                getActivePickupArea(request.getPickupAreaId());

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

        validateDriverAndVehicleForAssignment(trip, driverId, vehicleId);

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

        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Trip not found with ID: " + tripId));

        if (!"PLANNING".equals(trip.getStatus())) {
            throw new IllegalStateException(
                    "Employees can only be assigned to PLANNING trips.");
        }

        EmployeeResponse employee = employeeClient.getEmployeeById(employeeId);

        if (employee == null || !employee.isActive()) {
            throw new IllegalArgumentException(
                    "Employee does not exist or is inactive.");
        }

        if (!trip.getPickupAreaId().equals(employee.getPickupAreaId())) {
            throw new IllegalArgumentException(
                    "Employee pickup area does not match the trip pickup area.");
        }

        if (tripPassengerRepository.existsByTripIdAndEmployeeId(
                tripId, employeeId)) {
            throw new IllegalArgumentException(
                    "Employee is already assigned to this trip.");
        }

        tripRepository.acquireScheduleLock(
                "EMPLOYEE",
                buildScheduleKey(
                        employeeId,
                        trip.getTripDate(),
                        trip.getShift(),
                        trip.getDirection()
                ));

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

        if (trip.getVehicleId() != null) {
            VehicleResponse vehicle =
                    vehicleClient.getVehicleById(trip.getVehicleId());

            if (vehicle == null || !vehicle.isActive()) {
                throw new IllegalArgumentException(
                        "Assigned vehicle does not exist or is inactive.");
            }

            if (vehicle.getCapacity() == null || vehicle.getCapacity() <= 0) {
                throw new IllegalArgumentException(
                        "Vehicle capacity must be greater than zero.");
            }

            long currentPassengers = tripPassengerRepository.countByTripId(tripId);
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

    @Transactional
    public TripResponse removeEmployeeFromTrip(
            Long tripId, Long employeeId) {

        if (tripId == null || employeeId == null) {
            throw new IllegalArgumentException(
                    "Trip ID and employee ID are required.");
        }

        Trip trip = tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Trip not found with ID: " + tripId));

        if (!"PLANNING".equals(trip.getStatus())) {
            throw new IllegalStateException(
                    "Employees can only be removed from PLANNING trips.");
        }

        TripPassenger passenger = tripPassengerRepository
                .findByTripIdAndEmployeeId(tripId, employeeId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Passenger assignment not found for trip "
                                        + tripId + " and employee " + employeeId));

        tripPassengerRepository.delete(passenger);
        tripPassengerRepository.flush();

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

    @Transactional(readOnly = true)
    public List<EmployeeResponse> getPassengersForTrip(
            Long tripId, String callerCode, boolean isAdmin) {
        if (tripId == null || tripId <= 0 || !tripRepository.existsById(tripId)) {
            throw new IllegalArgumentException(
                    "Trip not found with ID: " + tripId);
        }

        List<Long> employeeIds = tripPassengerRepository
                .findByTripIdAndIsActiveTrue(tripId)
                .stream()
                .map(TripPassenger::getEmployeeId)
                .toList();

        if (!isAdmin) {
            EmployeeResponse caller = requireActiveEmployeeByCode(callerCode);
            if (!employeeIds.contains(caller.getId())) {
                throw new AccessDeniedException(
                        "You do not have permission to view passengers for this trip.");
            }
        }

        if (employeeIds.isEmpty()) {
            return List.of();
        }

        return employeeClient.getEmployeesByIds(employeeIds);
    }

    @Transactional(readOnly = true)
    public List<TripGroupPreview> previewEmployeeGroups(
            LocalDate tripDate, String shift, String direction) {
        return previewEmployeeGroups(tripDate, shift, direction, null);
    }

    @Transactional(readOnly = true)
    public List<TripGroupPreview> previewEmployeeGroups(
            LocalDate tripDate,
            String shift,
            String direction,
            Integer requestedCapacity) {

        if (tripDate == null) {
            throw new IllegalArgumentException("Trip date is required.");
        }

        if (requestedCapacity != null && requestedCapacity <= 0) {
            throw new IllegalArgumentException(
                    "Max capacity must be greater than zero.");
        }

        validateShiftAndDirection(shift, direction);

        String normalizedShift = shift.trim().toUpperCase(Locale.ROOT);
        String normalizedDirection = direction.trim().toUpperCase(Locale.ROOT);

        Set<Long> bookedEmployeeIds = new HashSet<>(
                tripPassengerRepository.findBookedEmployeeIdsForSchedule(
                        tripDate,
                        normalizedShift,
                        normalizedDirection
                ));

        List<VehicleResponse> activeVehicles = Optional
                .ofNullable(vehicleClient.getActiveVehicles())
                .orElse(List.of())
                .stream()
                .filter(v -> v != null
                        && v.isActive()
                        && v.getCapacity() != null
                        && v.getCapacity() > 0)
                .toList();

        Integer maxFleetCapacity = activeVehicles.stream()
                .map(VehicleResponse::getCapacity)
                .max(Integer::compareTo)
                .orElse(null);

        Set<Long> assignedVehicleIds = new HashSet<>(
                tripRepository.findAssignedVehicleIdsForSchedule(
                        tripDate,
                        normalizedShift,
                        normalizedDirection
                ));

        List<VehicleResponse> availableVehicles = activeVehicles.stream()
                .filter(v -> v.getId() != null && !assignedVehicleIds.contains(v.getId()))
                .sorted(Comparator
                        .comparing(VehicleResponse::getCapacity, Comparator.reverseOrder())
                        .thenComparing(VehicleResponse::getId))
                .collect(Collectors.toCollection(ArrayList::new));

        List<TripGroupPreview> groups = new ArrayList<>();
        List<PickupAreaResponse> pickupAreas =
                pickupAreaClient.getActivePickupAreas();

        for (PickupAreaResponse area : pickupAreas) {
            List<Long> employeeIds =
                    employeeClient.getActiveEmployeesByPickupArea(area.getId())
                            .stream()
                            .map(EmployeeResponse::getId)
                            .filter(employeeId -> !bookedEmployeeIds.contains(employeeId))
                            .toList();

            if (employeeIds.isEmpty()) {
                continue;
            }

            groups.addAll(splitAreaIntoBatches(
                    tripDate,
                    normalizedShift,
                    normalizedDirection,
                    area.getId(),
                    employeeIds,
                    requestedCapacity,
                    availableVehicles,
                    maxFleetCapacity
            ));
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

        validateShiftAndDirection(request.getShift(), request.getDirection());

        if (request.getTripDate() == null) {
            throw new IllegalArgumentException("Trip date is required.");
        }

        PickupAreaResponse pickupArea =
                getActivePickupArea(request.getPickupAreaId());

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

        String normalizedShift = request.getShift().trim().toUpperCase(Locale.ROOT);
        String normalizedDirection =
                request.getDirection().trim().toUpperCase(Locale.ROOT);

        List<EmployeeResponse> employees =
                employeeClient.getEmployeesByIds(request.getEmployeeIds());
        Map<Long, EmployeeResponse> employeeMap = employees.stream()
                .collect(Collectors.toMap(
                        EmployeeResponse::getId,
                        Function.identity(),
                        (a, b) -> a));

        request.getEmployeeIds().stream()
                .sorted()
                .forEach(employeeId -> tripRepository.acquireScheduleLock(
                        "EMPLOYEE",
                        buildScheduleKey(
                                employeeId,
                                request.getTripDate(),
                                normalizedShift,
                                normalizedDirection
                        )));

        for (Long employeeId : request.getEmployeeIds()) {
            EmployeeResponse employee = employeeMap.get(employeeId);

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

            boolean alreadyBooked =
                    tripPassengerRepository.existsActiveScheduleForEmployee(
                            employeeId,
                            request.getTripDate(),
                            normalizedShift,
                            normalizedDirection
                    );

            if (alreadyBooked) {
                throw new IllegalArgumentException(
                        "Employee " + employeeId
                                + " is already assigned to another active trip "
                                + "with the same date, shift and direction.");
            }
        }

        Trip trip = new Trip();
        trip.setTripDate(request.getTripDate());
        trip.setShift(normalizedShift);
        trip.setDirection(normalizedDirection);
        trip.setPickupAreaId(pickupArea.getId());
        trip.setStatus("PLANNING");

        Trip savedTrip = tripRepository.save(trip);

        List<TripPassenger> passengers = new ArrayList<>();
        for (Long employeeId : request.getEmployeeIds()) {
            TripPassenger passenger = new TripPassenger();
            passenger.setTrip(savedTrip);
            passenger.setEmployeeId(employeeId);
            passengers.add(passenger);
        }
        tripPassengerRepository.saveAll(passengers);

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
                validateDriverAndVehicleForAssignment(
                        trip, trip.getDriverId(), trip.getVehicleId());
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

    private void validateDriverAndVehicleForAssignment(
            Trip trip, Long driverId, Long vehicleId) {

        DriverResponse driver = driverClient.getDriverById(driverId);
        VehicleResponse vehicle = vehicleClient.getVehicleById(vehicleId);

        if (driver == null || !driver.isActive()) {
            throw new IllegalStateException(
                    "Driver does not exist or is inactive.");
        }

        if (vehicle == null || !vehicle.isActive()) {
            throw new IllegalStateException(
                    "Vehicle does not exist or is inactive.");
        }

        if (vehicle.getCapacity() == null || vehicle.getCapacity() <= 0) {
            throw new IllegalStateException(
                    "Vehicle capacity must be greater than zero.");
        }

        long currentPassengers = tripPassengerRepository.countByTripId(trip.getId());
        if (currentPassengers > vehicle.getCapacity()) {
            throw new IllegalStateException(
                    "Vehicle capacity is insufficient. Passengers: "
                            + currentPassengers
                            + ", Capacity: " + vehicle.getCapacity());
        }

        tripRepository.acquireScheduleLock(
                "DRIVER",
                buildScheduleKey(
                        driverId,
                        trip.getTripDate(),
                        trip.getShift(),
                        trip.getDirection()
                ));
        tripRepository.acquireScheduleLock(
                "VEHICLE",
                buildScheduleKey(
                        vehicleId,
                        trip.getTripDate(),
                        trip.getShift(),
                        trip.getDirection()
                ));

        boolean driverAlreadyAssigned =
                tripRepository
                        .existsByDriverIdAndTripDateAndShiftAndDirectionAndStatusNotAndIdNot(
                                driverId,
                                trip.getTripDate(),
                                trip.getShift(),
                                trip.getDirection(),
                                "CANCELLED",
                                trip.getId());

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
                                trip.getId());

        if (vehicleAlreadyAssigned) {
            throw new IllegalStateException(
                    "Vehicle is already assigned to another trip "
                            + "with the same date, shift and direction.");
        }
    }

    private List<TripResponse> mapToResponses(List<Trip> trips) {
        if (trips == null || trips.isEmpty()) {
            return List.of();
        }

        List<Long> tripIds = trips.stream()
                .map(Trip::getId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        List<Long> areaIds = trips.stream()
                .map(Trip::getPickupAreaId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        List<Long> driverIds = trips.stream()
                .map(Trip::getDriverId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        List<Long> vehicleIds = trips.stream()
                .map(Trip::getVehicleId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();

        Map<Long, PickupAreaResponse> areaMap = areaIds.isEmpty()
                ? Map.of()
                : pickupAreaClient.getPickupAreasByIds(areaIds).stream()
                        .collect(Collectors.toMap(
                                PickupAreaResponse::getId,
                                Function.identity(),
                                (a, b) -> a));

        Map<Long, DriverResponse> driverMap = driverIds.isEmpty()
                ? Map.of()
                : driverClient.getDriversByIds(driverIds).stream()
                        .collect(Collectors.toMap(
                                DriverResponse::getId,
                                Function.identity(),
                                (a, b) -> a));

        Map<Long, VehicleResponse> vehicleMap = vehicleIds.isEmpty()
                ? Map.of()
                : vehicleClient.getVehiclesByIds(vehicleIds).stream()
                        .collect(Collectors.toMap(
                                VehicleResponse::getId,
                                Function.identity(),
                                (a, b) -> a));

        Map<Long, Long> passengerCountMap = new HashMap<>();
        if (!tripIds.isEmpty()) {
            for (Object[] row : tripPassengerRepository.countActiveByTripIds(tripIds)) {
                passengerCountMap.put((Long) row[0], (Long) row[1]);
            }
        }

        return trips.stream()
                .map(trip -> toTripResponse(
                        trip,
                        areaMap.get(trip.getPickupAreaId()),
                        trip.getDriverId() != null ? driverMap.get(trip.getDriverId()) : null,
                        trip.getVehicleId() != null ? vehicleMap.get(trip.getVehicleId()) : null,
                        passengerCountMap.getOrDefault(trip.getId(), 0L)))
                .toList();
    }

    private TripResponse mapToResponse(Trip trip) {
        PickupAreaResponse area = null;
        if (trip.getPickupAreaId() != null) {
            try {
                area = pickupAreaClient.getPickupAreaById(trip.getPickupAreaId());
            } catch (FeignException.NotFound ignored) {
                area = null;
            }
        }

        DriverResponse driver = null;
        if (trip.getDriverId() != null) {
            try {
                driver = driverClient.getDriverById(trip.getDriverId());
            } catch (FeignException.NotFound ignored) {
                driver = null;
            }
        }

        VehicleResponse vehicle = null;
        if (trip.getVehicleId() != null) {
            try {
                vehicle = vehicleClient.getVehicleById(trip.getVehicleId());
            } catch (FeignException.NotFound ignored) {
                vehicle = null;
            }
        }

        long passengerCount = trip.getId() != null
                ? tripPassengerRepository.countByTripId(trip.getId())
                : 0L;

        return toTripResponse(trip, area, driver, vehicle, passengerCount);
    }

    private TripResponse toTripResponse(
            Trip trip,
            PickupAreaResponse area,
            DriverResponse driver,
            VehicleResponse vehicle,
            long passengerCount) {

        TripResponse response = new TripResponse();
        response.setId(trip.getId());
        response.setTripDate(trip.getTripDate());
        response.setShift(trip.getShift());
        response.setDirection(trip.getDirection());
        response.setStatus(trip.getStatus());
        response.setPickupAreaId(trip.getPickupAreaId());
        response.setDriverId(trip.getDriverId());
        response.setVehicleId(trip.getVehicleId());
        response.setPassengerCount(passengerCount);

        if (area != null) {
            response.setPickupAreaCode(area.getAreaCode());
            response.setPickupAreaName(area.getAreaName());
        }

        if (driver != null) {
            response.setDriverCode(driver.getDriverCode());
            response.setDriverName(driver.getFullName());
            response.setDriverPhone(driver.getPhone());
        }

        if (vehicle != null) {
            response.setVehicleNumber(vehicle.getVehicleNumber());
            response.setVehicleType(vehicle.getVehicleType());
            response.setVehicleCapacity(vehicle.getCapacity());
        }

        return response;
    }

    private List<TripGroupPreview> splitAreaIntoBatches(
            LocalDate tripDate,
            String shift,
            String direction,
            Long pickupAreaId,
            List<Long> employeeIds,
            Integer requestedCapacity,
            List<VehicleResponse> availableVehicles,
            Integer maxFleetCapacity) {

        record BatchSlice(List<Long> memberIds, VehicleResponse vehicle, Integer capHint) {}
        List<BatchSlice> slices = new ArrayList<>();

        if (requestedCapacity != null) {
            for (int offset = 0; offset < employeeIds.size(); offset += requestedCapacity) {
                int end = Math.min(offset + requestedCapacity, employeeIds.size());
                List<Long> chunk = employeeIds.subList(offset, end);
                VehicleResponse bestFit = popBestFitVehicle(
                        availableVehicles, chunk.size(), requestedCapacity);
                slices.add(new BatchSlice(
                        List.copyOf(chunk),
                        bestFit,
                        bestFit != null ? bestFit.getCapacity() : requestedCapacity));
            }
        } else if (!availableVehicles.isEmpty() || maxFleetCapacity != null) {
            int offset = 0;
            while (offset < employeeIds.size()) {
                int remaining = employeeIds.size() - offset;
                VehicleResponse chosen = popVehicleForRemaining(availableVehicles, remaining);
                int batchLimit = chosen != null ? chosen.getCapacity() : maxFleetCapacity;
                int end = Math.min(offset + batchLimit, employeeIds.size());
                List<Long> chunk = employeeIds.subList(offset, end);
                slices.add(new BatchSlice(
                        List.copyOf(chunk),
                        chosen,
                        chosen != null ? chosen.getCapacity() : maxFleetCapacity));
                offset = end;
            }
        } else {
            slices.add(new BatchSlice(List.copyOf(employeeIds), null, null));
        }

        int totalBatches = slices.size();
        List<TripGroupPreview> previews = new ArrayList<>(totalBatches);
        for (int i = 0; i < totalBatches; i++) {
            BatchSlice slice = slices.get(i);
            TripGroupPreview group = new TripGroupPreview();
            group.setTripDate(tripDate);
            group.setShift(shift);
            group.setDirection(direction);
            group.setPickupAreaId(pickupAreaId);
            group.setEmployeeIds(slice.memberIds());
            group.setRequiresAdminReview(
                    slice.memberIds().size() <= 2 || slice.vehicle() == null
            );
            group.setBatchNumber(i + 1);
            group.setTotalBatches(totalBatches);
            if (slice.vehicle() != null) {
                group.setSuggestedVehicleId(slice.vehicle().getId());
                group.setSuggestedVehicleNumber(slice.vehicle().getVehicleNumber());
                group.setSuggestedVehicleCapacity(slice.vehicle().getCapacity());
            } else {
                group.setSuggestedVehicleCapacity(slice.capHint());
            }
            previews.add(group);
        }
        return previews;
    }

    private VehicleResponse popBestFitVehicle(
            List<VehicleResponse> availableVehicles,
            int minCapacity,
            int maxCapacity) {
        VehicleResponse best = null;
        int bestIndex = -1;
        for (int i = 0; i < availableVehicles.size(); i++) {
            VehicleResponse candidate = availableVehicles.get(i);
            int cap = candidate.getCapacity();
            if (cap >= minCapacity && cap <= maxCapacity) {
                if (best == null || cap < best.getCapacity()) {
                    best = candidate;
                    bestIndex = i;
                }
            }
        }
        if (bestIndex >= 0) {
            availableVehicles.remove(bestIndex);
        }
        return best;
    }

    private VehicleResponse popVehicleForRemaining(
            List<VehicleResponse> availableVehicles,
            int remaining) {
        if (availableVehicles.isEmpty()) {
            return null;
        }
        VehicleResponse bestFit = null;
        int bestFitIdx = -1;
        for (int i = 0; i < availableVehicles.size(); i++) {
            VehicleResponse candidate = availableVehicles.get(i);
            if (candidate.getCapacity() >= remaining) {
                if (bestFit == null || candidate.getCapacity() < bestFit.getCapacity()) {
                    bestFit = candidate;
                    bestFitIdx = i;
                }
            }
        }
        if (bestFitIdx >= 0) {
            availableVehicles.remove(bestFitIdx);
            return bestFit;
        }
        // Sorted descending by capacity, so index 0 maximizes passenger grouping per vehicle
        return availableVehicles.remove(0);
    }

    private String buildScheduleKey(
            Long resourceId, LocalDate tripDate, String shift, String direction) {
        return resourceId + ":" + tripDate + ":" + shift + ":" + direction;
    }

    private EmployeeResponse requireActiveEmployeeByCode(String employeeCode) {
        EmployeeResponse employee = employeeClient.getEmployeeByCode(employeeCode);
        if (employee == null) {
            throw new IllegalArgumentException(
                    "Employee not found with code: " + employeeCode);
        }
        if (!employee.isActive()) {
            throw new AccessDeniedException("Employee account is inactive.");
        }
        return employee;
    }

    private PickupAreaResponse getActivePickupArea(Long pickupAreaId) {
        if (pickupAreaId == null || pickupAreaId <= 0) {
            throw new IllegalArgumentException(
                    "A valid pickup area ID is required.");
        }

        try {
            PickupAreaResponse area = pickupAreaClient.getPickupAreaById(pickupAreaId);
            if (area == null || !area.isActive()) {
                throw new IllegalArgumentException(
                        "Pickup area not found or inactive with ID: " + pickupAreaId);
            }
            return area;
        } catch (FeignException.NotFound exception) {
            throw new IllegalArgumentException(
                    "Pickup area not found or inactive with ID: " + pickupAreaId);
        }
    }

    private void validateShiftAndDirection(String shift, String direction) {
        String normalizedShift = shift == null
                ? "" : shift.trim().toUpperCase(Locale.ROOT);
        String normalizedDirection = direction == null
                ? "" : direction.trim().toUpperCase(Locale.ROOT);

        if (!"S1".equals(normalizedShift)
                && !"S2".equals(normalizedShift)) {
            throw new IllegalArgumentException("Shift must be either S1 or S2.");
        }

        if (!"TO_OFFICE".equals(normalizedDirection)
                && !"FROM_OFFICE".equals(normalizedDirection)) {
            throw new IllegalArgumentException(
                    "Direction must be TO_OFFICE or FROM_OFFICE.");
        }
    }
}
