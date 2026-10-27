
package com.employee.transport.service;
import com.employee.transport.dto.TripGroupPreview;
import java.util.ArrayList;

import com.employee.transport.entity.Trip;
import com.employee.transport.repository.TripRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.employee.transport.entity.PickupArea;
import com.employee.transport.repository.PickupAreaRepository;
import com.employee.transport.dto.TripCreateRequest;
import com.employee.transport.dto.TripResponse;
import com.employee.transport.repository.DriverRepository;
import com.employee.transport.repository.VehicleRepository;
import com.employee.transport.entity.Employee;
import com.employee.transport.entity.TripPassenger;
import com.employee.transport.repository.EmployeeRepository;
import com.employee.transport.repository.TripPassengerRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import com.employee.transport.dto.TripGroupConfirmRequest;

@Service
public class TripService {

    private final TripRepository tripRepository;
    private final PickupAreaRepository pickupAreaRepository;
    private final DriverRepository driverRepository;
private final VehicleRepository vehicleRepository;
private final EmployeeRepository employeeRepository;
private final TripPassengerRepository tripPassengerRepository;

    public TripService(
        TripRepository tripRepository,
        PickupAreaRepository pickupAreaRepository,
        DriverRepository driverRepository,
        VehicleRepository vehicleRepository,
        EmployeeRepository employeeRepository,
        TripPassengerRepository tripPassengerRepository) {
    this.tripRepository = tripRepository;
    this.pickupAreaRepository = pickupAreaRepository;
    this.driverRepository = driverRepository;
    this.vehicleRepository = vehicleRepository;
    this.employeeRepository=employeeRepository;
    this.tripPassengerRepository=tripPassengerRepository;
}

   @Transactional(readOnly = true)
public List<TripResponse> getAllTrips() {
    return tripRepository.findAllWithDetails()
            .stream()
            .map(this::mapToResponse)
            .toList();
}

    @Transactional(readOnly = true)
public Optional<TripResponse> getTripById(Long id) {
    return tripRepository.findByIdWithDetails(id)
            .map(this::mapToResponse);
}

    @Transactional(readOnly = true)
public List<TripResponse> getTripsByDate(LocalDate tripDate) {
    return tripRepository.findByTripDateWithDetails(tripDate)
            .stream()
            .map(this::mapToResponse)
            .toList();
}

    @Transactional(readOnly = true)
public List<TripResponse> getTripsByStatus(String status) {
    return tripRepository.findByStatusWithDetails(status)
            .stream()
            .map(this::mapToResponse)
            .toList();
}

    @Transactional(readOnly = true)
public List<TripResponse> getTripsByDateAndShift(
        LocalDate tripDate, String shift) {
    return tripRepository
            .findByTripDateAndShiftWithDetails(tripDate, shift)
            .stream()
            .map(this::mapToResponse)
            .toList();
}

    public TripResponse createTrip(TripCreateRequest request) {

    PickupArea pickupArea = pickupAreaRepository.findById(
            request.getPickupAreaId()
    ).orElseThrow(() ->
        new IllegalArgumentException(
                "Pickup area not found with ID: "
                        + request.getPickupAreaId()
        )
);

     if (!pickupArea.isActive()) {
        throw new IllegalArgumentException(
                "Cannot create a trip for an inactive pickup area."
        );
    }
    if (!"S1".equals(request.getShift())
        && !"S2".equals(request.getShift())) {
    throw new IllegalArgumentException(
            "Shift must be either S1 or S2."
    );
}

if (!"TO_OFFICE".equals(request.getDirection())
        && !"FROM_OFFICE".equals(request.getDirection())) {
    throw new IllegalArgumentException(
            "Direction must be TO_OFFICE or FROM_OFFICE."
    );
}
        Trip trip = new Trip();
    trip.setTripDate(request.getTripDate());
    trip.setShift(request.getShift());
    trip.setDirection(request.getDirection());
    trip.setPickupArea(pickupArea);
    trip.setStatus("PLANNING");

    return mapToResponse(tripRepository.save(trip));
}




@Transactional
public TripResponse assignDriverAndVehicle(
        Long tripId,
        Long driverId,
        Long vehicleId) {

    Trip trip = tripRepository.findById(tripId)
            .orElseThrow(() ->
                    new IllegalArgumentException(
                            "Trip not found with ID: " + tripId));

    var driver = driverRepository.findById(driverId)
            .orElseThrow(() ->
                    new IllegalArgumentException(
                            "Driver not found with ID: " + driverId));

    var vehicle = vehicleRepository.findById(vehicleId)
            .orElseThrow(() ->
                    new IllegalArgumentException(
                            "Vehicle not found with ID: " + vehicleId));

    if (!driver.isActive()) {
        throw new IllegalArgumentException(
                "Cannot assign an inactive driver.");
    }

    if (!vehicle.isActive()) {
        throw new IllegalArgumentException(
                "Cannot assign an inactive vehicle.");
    }

    trip.setDriver(driver);
    trip.setVehicle(vehicle);

    return mapToResponse(tripRepository.save(trip));
}

@Transactional
public TripResponse assignEmployeeToTrip(
        Long tripId,
        Long employeeId) {

    Trip trip = tripRepository.findById(tripId)
            .orElseThrow(() ->
                    new IllegalArgumentException(
                            "Trip not found with ID: " + tripId));

    Employee employee = employeeRepository.findById(employeeId)
            .orElseThrow(() ->
                    new IllegalArgumentException(
                            "Employee not found with ID: " + employeeId));

    if (!employee.isActive()) {
        throw new IllegalArgumentException(
                "Cannot assign an inactive employee.");
    }

    if (!trip.getPickupArea().getId()
            .equals(employee.getPickupArea().getId())) {
        throw new IllegalArgumentException(
                "Employee pickup area does not match the trip pickup area.");
    }

    if (tripPassengerRepository.existsByTripIdAndEmployeeId(
            tripId, employeeId)) {
        throw new IllegalArgumentException(
                "Employee is already assigned to this trip.");
    }

    if (trip.getVehicle() != null) {
        long currentPassengers =
                tripPassengerRepository.countByTripId(tripId);

        if (currentPassengers >= trip.getVehicle().getCapacity()) {
            throw new IllegalArgumentException(
                    "Vehicle capacity exceeded for this trip.");
        }
    }

    TripPassenger passenger = new TripPassenger();
    passenger.setTrip(trip);
    passenger.setEmployee(employee);
    tripPassengerRepository.save(passenger);

    return mapToResponse(trip);
}


@Transactional(readOnly = true)
public List<Long> getEmployeeIdsForTrip(Long tripId) {
    if (!tripRepository.existsById(tripId)) {
        throw new IllegalArgumentException(
                "Trip not found with ID: " + tripId);
    }

    return tripPassengerRepository.findByTripId(tripId)
            .stream()
            .map(passenger -> passenger.getEmployee().getId())
            .toList();
}


private TripResponse mapToResponse(Trip trip) {
    TripResponse response = new TripResponse();

    response.setId(trip.getId());
    response.setTripDate(trip.getTripDate());
    response.setShift(trip.getShift());
    response.setDirection(trip.getDirection());
    response.setStatus(trip.getStatus());

    if (trip.getPickupArea() != null) {
        response.setPickupAreaId(trip.getPickupArea().getId());
        response.setPickupAreaCode(trip.getPickupArea().getAreaCode());
        response.setPickupAreaName(trip.getPickupArea().getAreaName());
    }

    if (trip.getDriver() != null) {
        response.setDriverId(trip.getDriver().getId());
        response.setDriverCode(trip.getDriver().getDriverCode());
        response.setDriverName(trip.getDriver().getFullName());
    }

    if (trip.getVehicle() != null) {
        response.setVehicleId(trip.getVehicle().getId());
        response.setVehicleNumber(trip.getVehicle().getVehicleNumber());
        response.setVehicleType(trip.getVehicle().getVehicleType());
        response.setVehicleCapacity(trip.getVehicle().getCapacity());
    }

    return response;
}
@Transactional(readOnly = true)
public List<TripGroupPreview> previewEmployeeGroups(
        LocalDate tripDate,
        String shift,
        String direction) {

    if (!"S1".equals(shift) && !"S2".equals(shift)) {
        throw new IllegalArgumentException(
                "Shift must be either S1 or S2.");
    }

    if (!"TO_OFFICE".equals(direction)
            && !"FROM_OFFICE".equals(direction)) {
        throw new IllegalArgumentException(
                "Direction must be TO_OFFICE or FROM_OFFICE.");
    }

    List<TripGroupPreview> groups = new ArrayList<>();

    List<PickupArea> pickupAreas =
            pickupAreaRepository.findAll()
                    .stream()
                    .filter(PickupArea::isActive)
                    .toList();

    for (PickupArea area : pickupAreas) {
        
List<Long> employeeIds =
        employeeRepository
                .findByActiveTrueAndPickupAreaId(area.getId())
                .stream()
                .map(Employee::getId)
                .filter(employeeId ->
                        !tripPassengerRepository
                                .existsByEmployeeIdAndTripTripDateAndTripShiftAndTripDirection(
                                        employeeId,
                                        tripDate,
                                        shift,
                                        direction))
                .toList();

        if (employeeIds.isEmpty()) {
            continue;
        }

        TripGroupPreview group = new TripGroupPreview();
        group.setTripDate(tripDate);
        group.setShift(shift);
        group.setDirection(direction);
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

    if (!"S1".equals(request.getShift())
            && !"S2".equals(request.getShift())) {
        throw new IllegalArgumentException(
                "Shift must be either S1 or S2.");
    }

    if (!"TO_OFFICE".equals(request.getDirection())
            && !"FROM_OFFICE".equals(request.getDirection())) {
        throw new IllegalArgumentException(
                "Direction must be TO_OFFICE or FROM_OFFICE.");
    }

    PickupArea pickupArea = pickupAreaRepository
            .findById(request.getPickupAreaId())
            .orElseThrow(() -> new IllegalArgumentException(
                    "Pickup area not found with ID: "
                            + request.getPickupAreaId()));

    if (!pickupArea.isActive()) {
        throw new IllegalArgumentException(
                "Cannot confirm a group for an inactive pickup area.");
    }

    if (request.getEmployeeIds().stream().distinct().count()
            != request.getEmployeeIds().size()) {
        throw new IllegalArgumentException(
                "Duplicate employee IDs are not allowed.");
    }

    Trip trip = new Trip();
    trip.setTripDate(request.getTripDate());
    trip.setShift(request.getShift());
    trip.setDirection(request.getDirection());
    trip.setPickupArea(pickupArea);
    trip.setStatus("PLANNING");

    for (Long employeeId : request.getEmployeeIds()) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Employee not found with ID: " + employeeId));

        if (!employee.isActive()) {
            throw new IllegalArgumentException(
                    "Cannot assign an inactive employee.");
        }

        if (!employee.getPickupArea().getId()
                .equals(pickupArea.getId())) {
            throw new IllegalArgumentException(
                    "Employee pickup area does not match the group.");
        }

        if (tripPassengerRepository
                .existsByEmployeeIdAndTripTripDateAndTripShiftAndTripDirection(
                        employeeId,
                        request.getTripDate(),
                        request.getShift(),
                        request.getDirection())) {
            throw new IllegalArgumentException(
                    "Employee " + employeeId
                            + " is already assigned to a matching trip.");
        }
    }

    Trip savedTrip = tripRepository.save(trip);

    for (Long employeeId : request.getEmployeeIds()) {
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Employee not found with ID: " + employeeId));

        TripPassenger passenger = new TripPassenger();
        passenger.setTrip(savedTrip);
        passenger.setEmployee(employee);
        tripPassengerRepository.save(passenger);
    }

    return mapToResponse(savedTrip);
}

}
