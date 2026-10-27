
package com.employee.transport;
import com.employee.transport.dto.TripGroupPreview;
import java.util.List;

import com.employee.transport.dto.TripCreateRequest;
import com.employee.transport.entity.PickupArea;
import com.employee.transport.entity.Trip;
import com.employee.transport.repository.PickupAreaRepository;
import com.employee.transport.repository.TripRepository;
import com.employee.transport.service.TripService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.employee.transport.dto.TripResponse;
import com.employee.transport.entity.Driver;
import com.employee.transport.entity.Vehicle;
import com.employee.transport.entity.Employee;
import com.employee.transport.entity.TripPassenger;

import com.employee.transport.repository.DriverRepository;
import com.employee.transport.repository.VehicleRepository;
import com.employee.transport.repository.EmployeeRepository;
import com.employee.transport.repository.TripPassengerRepository;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TripServiceTest {

    @Mock
    private TripRepository tripRepository;

    @Mock
    private PickupAreaRepository pickupAreaRepository;
    @Mock
private DriverRepository driverRepository;

@Mock
private VehicleRepository vehicleRepository;

@Mock
private EmployeeRepository employeeRepository;

@Mock
private TripPassengerRepository tripPassengerRepository;

    @InjectMocks
    private TripService tripService;

    private PickupArea pickupArea;

    @BeforeEach
void setUp() {
    pickupArea = new PickupArea();
    org.springframework.test.util.ReflectionTestUtils.setField(
            pickupArea, "id", 1L);
}

    @Test
    void createTripWithValidRequestReturnsSavedTrip() {
        TripCreateRequest request = new TripCreateRequest();
        request.setTripDate(LocalDate.of(2026, 10, 28));
        request.setShift("S1");
        request.setDirection("TO_OFFICE");
        request.setPickupAreaId(1L);

        when(pickupAreaRepository.findById(1L))
                .thenReturn(Optional.of(pickupArea));

        when(tripRepository.save(any(Trip.class)))
                .thenAnswer(invocation -> {
                    Trip trip = invocation.getArgument(0);
                    org.springframework.test.util.ReflectionTestUtils.setField(trip, "id", 10L);
                    return trip;
                });

        TripResponse result = tripService.createTrip(request);

        assertEquals(10L, result.getId());
        assertEquals(LocalDate.of(2026, 10, 28), result.getTripDate());
        assertEquals("S1", result.getShift());
        assertEquals("TO_OFFICE", result.getDirection());
        assertEquals("PLANNING", result.getStatus());
       assertEquals(1L, result.getPickupAreaId());
       assertEquals(pickupArea.getAreaCode(), result.getPickupAreaCode());
       assertEquals(pickupArea.getAreaName(), result.getPickupAreaName());

        verify(tripRepository).save(any(Trip.class));
    }

    @Test
    void createTripWithUnknownPickupAreaThrowsException() {
        TripCreateRequest request = new TripCreateRequest();
        request.setTripDate(LocalDate.of(2026, 10, 28));
        request.setShift("S1");
        request.setDirection("TO_OFFICE");
        request.setPickupAreaId(9999L);

        when(pickupAreaRepository.findById(9999L))
                .thenReturn(Optional.empty());

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> tripService.createTrip(request)
        );

        assertEquals(
                "Pickup area not found with ID: 9999",
                exception.getMessage()
        );

        verify(tripRepository, never()).save(any(Trip.class));
    }

    @Test
void createTripWithInvalidShiftThrowsException() {
    TripCreateRequest request = new TripCreateRequest();
    request.setTripDate(LocalDate.of(2026, 10, 28));
    request.setShift("S3");
    request.setDirection("TO_OFFICE");
    request.setPickupAreaId(1L);

    when(pickupAreaRepository.findById(1L))
            .thenReturn(Optional.of(pickupArea));

    IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> tripService.createTrip(request)
    );

    assertEquals(
            "Shift must be either S1 or S2.",
            exception.getMessage()
    );

    verify(tripRepository, never()).save(any(Trip.class));
}

@Test
void assignEmployeeToTripWithValidEmployeeSavesPassenger() {
    Trip trip = new Trip();
    org.springframework.test.util.ReflectionTestUtils.setField(
            trip, "id", 10L);
    trip.setPickupArea(pickupArea);

    Employee employee = new Employee();
    org.springframework.test.util.ReflectionTestUtils.setField(
            employee, "id", 20L);
    employee.setActive(true);
    employee.setPickupArea(pickupArea);

    when(tripRepository.findById(10L))
            .thenReturn(Optional.of(trip));
    when(employeeRepository.findById(20L))
            .thenReturn(Optional.of(employee));
    when(tripPassengerRepository
            .existsByTripIdAndEmployeeId(10L, 20L))
            .thenReturn(false);

    TripResponse response =
            tripService.assignEmployeeToTrip(10L, 20L);

    assertEquals(10L, response.getId());

    verify(tripPassengerRepository).save(
            argThat(passenger ->
                    passenger.getTrip() == trip
                    && passenger.getEmployee() == employee)
    );
}

@Test
void assignEmployeeToTripWhenAlreadyAssignedThrowsException() {
    Trip trip = new Trip();
    org.springframework.test.util.ReflectionTestUtils.setField(
            trip, "id", 10L);
    trip.setPickupArea(pickupArea);

    Employee employee = new Employee();
    org.springframework.test.util.ReflectionTestUtils.setField(
            employee, "id", 20L);
    employee.setActive(true);
    employee.setPickupArea(pickupArea);

    when(tripRepository.findById(10L))
            .thenReturn(Optional.of(trip));
    when(employeeRepository.findById(20L))
            .thenReturn(Optional.of(employee));
    when(tripPassengerRepository
            .existsByTripIdAndEmployeeId(10L, 20L))
            .thenReturn(true);

    IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> tripService.assignEmployeeToTrip(10L, 20L)
    );

    assertEquals(
            "Employee is already assigned to this trip.",
            exception.getMessage()
    );

    verify(tripPassengerRepository, never()).save(any());
}

@Test
void previewEmployeeGroupsExcludesEmployeesAlreadyAssignedToMatchingTrip() {
    LocalDate tripDate = LocalDate.of(2026, 10, 30);

    Employee employee1 = new Employee();
    org.springframework.test.util.ReflectionTestUtils.setField(
            employee1, "id", 1L);

    Employee employee2 = new Employee();
    org.springframework.test.util.ReflectionTestUtils.setField(
            employee2, "id", 2L);

    when(pickupAreaRepository.findAll())
            .thenReturn(java.util.List.of(pickupArea));

    when(employeeRepository.findByActiveTrueAndPickupAreaId(1L))
            .thenReturn(java.util.List.of(employee1, employee2));

    when(tripPassengerRepository
            .existsByEmployeeIdAndTripTripDateAndTripShiftAndTripDirection(
                    1L, tripDate, "S1", "TO_OFFICE"))
            .thenReturn(true);

    when(tripPassengerRepository
            .existsByEmployeeIdAndTripTripDateAndTripShiftAndTripDirection(
                    2L, tripDate, "S1", "TO_OFFICE"))
            .thenReturn(false);

    List<TripGroupPreview> groups =
            tripService.previewEmployeeGroups(
                    tripDate, "S1", "TO_OFFICE");

    assertEquals(1, groups.size());
    assertEquals(java.util.List.of(2L), groups.get(0).getEmployeeIds());
    assertTrue(groups.get(0).isRequiresAdminReview());
}


}
