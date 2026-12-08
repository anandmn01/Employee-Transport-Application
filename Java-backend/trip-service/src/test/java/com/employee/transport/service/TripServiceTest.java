package com.employee.transport.service;

import com.employee.transport.client.DriverClient;
import com.employee.transport.client.EmployeeClient;
import com.employee.transport.client.PickupAreaClient;
import com.employee.transport.client.VehicleClient;
import com.employee.transport.dto.DriverResponse;
import com.employee.transport.dto.EmployeeResponse;
import com.employee.transport.dto.PickupAreaResponse;
import com.employee.transport.dto.TripGroupPreview;
import com.employee.transport.dto.TripResponse;
import com.employee.transport.dto.VehicleResponse;
import com.employee.transport.entity.Trip;
import com.employee.transport.entity.TripPassenger;
import com.employee.transport.repository.TripPassengerRepository;
import com.employee.transport.repository.TripRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TripServiceTest {

    @Mock
    private TripRepository tripRepository;

    @Mock
    private TripPassengerRepository tripPassengerRepository;

    @Mock
    private EmployeeClient employeeClient;

    @Mock
    private DriverClient driverClient;

    @Mock
    private VehicleClient vehicleClient;

    @Mock
    private PickupAreaClient pickupAreaClient;

    @InjectMocks
    private TripService tripService;

    @Test
    void getAllTripsBatchesLookupsAndIncludesDriverPhoneAndPassengerCount() {
        Trip trip1 = buildTrip(1L, 10L, 20L, 30L, "ASSIGNED");
        Trip trip2 = buildTrip(2L, 10L, 20L, 30L, "PLANNING");

        when(tripRepository.findAll()).thenReturn(List.of(trip1, trip2));
        when(pickupAreaClient.getPickupAreasByIds(List.of(10L))).thenReturn(List.of(
                new PickupAreaResponse(10L, "AREA-1", "Sector 24", "Desc", false)
        ));
        when(driverClient.getDriversByIds(List.of(20L))).thenReturn(List.of(
                new DriverResponse(20L, "DRV-1", "Rahul", "9876543210", "DL123", true)
        ));
        when(vehicleClient.getVehiclesByIds(List.of(30L))).thenReturn(List.of(
                new VehicleResponse(30L, "HR26AB1234", "SUV", 4, true)
        ));
        when(tripPassengerRepository.countActiveByTripIds(List.of(1L, 2L)))
                .thenReturn(List.of(new Object[]{1L, 3L}, new Object[]{2L, 1L}));

        List<TripResponse> result = tripService.getAllTrips();

        assertEquals(2, result.size());
        assertEquals("9876543210", result.get(0).getDriverPhone());
        assertEquals(3L, result.get(0).getPassengerCount());
        assertEquals("Sector 24", result.get(0).getPickupAreaName());
        assertEquals(1L, result.get(1).getPassengerCount());

        verify(pickupAreaClient, times(1)).getPickupAreasByIds(List.of(10L));
        verify(driverClient, times(1)).getDriversByIds(List.of(20L));
        verify(vehicleClient, times(1)).getVehiclesByIds(List.of(30L));
        verify(pickupAreaClient, never()).getActivePickupAreas();
    }

    @Test
    void getTripByIdForCallerDeniesUnassignedEmployee() {
        Trip trip = buildTrip(5L, 10L, null, null, "PLANNING");
        EmployeeResponse employee = new EmployeeResponse(
                99L, "EMP-99", "Ananya", "a@corp.com", "9999999999",
                10L, "AREA-1", "Sector 24", true, LocalDate.now()
        );

        when(tripRepository.findById(5L)).thenReturn(Optional.of(trip));
        when(employeeClient.getEmployeeByCode("EMP-99")).thenReturn(employee);
        when(tripPassengerRepository.existsByTripIdAndEmployeeIdAndIsActiveTrue(5L, 99L))
                .thenReturn(false);

        assertThrows(AccessDeniedException.class,
                () -> tripService.getTripByIdForCaller(5L, "EMP-99", false));
    }

    @Test
    void getMyTripsReturnsTripsForAuthenticatedEmployee() {
        Trip trip = buildTrip(7L, 10L, 20L, 30L, "ASSIGNED");
        EmployeeResponse employee = new EmployeeResponse(
                99L, "EMP-99", "Ananya", "a@corp.com", "9999999999",
                10L, "AREA-1", "Sector 24", true, LocalDate.now()
        );

        when(employeeClient.getEmployeeByCode("EMP-99")).thenReturn(employee);
        when(tripPassengerRepository.findActiveTripsByEmployeeId(99L))
                .thenReturn(List.of(trip));
        when(pickupAreaClient.getPickupAreasByIds(List.of(10L))).thenReturn(List.of(
                new PickupAreaResponse(10L, "AREA-1", "Sector 24", "Desc", true)
        ));
        when(driverClient.getDriversByIds(List.of(20L))).thenReturn(List.of(
                new DriverResponse(20L, "DRV-1", "Rahul", "9876543210", "DL123", true)
        ));
        when(vehicleClient.getVehiclesByIds(List.of(30L))).thenReturn(List.of(
                new VehicleResponse(30L, "HR26AB1234", "SUV", 4, true)
        ));
        when(tripPassengerRepository.countActiveByTripIds(List.of(7L)))
                .thenReturn(List.<Object[]>of(new Object[]{7L, 2L}));

        List<TripResponse> result = tripService.getMyTrips("EMP-99");

        assertEquals(1, result.size());
        assertEquals(7L, result.get(0).getId());
        assertEquals(2L, result.get(0).getPassengerCount());
    }

    @Test
    void getMyTripsRejectsInactiveEmployee() {
        EmployeeResponse inactiveEmployee = new EmployeeResponse(
                99L, "EMP-99", "Ananya", "a@corp.com", "9999999999",
                10L, "AREA-1", "Sector 24", false, LocalDate.now()
        );
        when(employeeClient.getEmployeeByCode("EMP-99")).thenReturn(inactiveEmployee);

        assertThrows(AccessDeniedException.class,
                () -> tripService.getMyTrips("EMP-99"));
        verify(tripPassengerRepository, never()).findActiveTripsByEmployeeId(any());
    }

    @Test
    void removeEmployeeFromTripDeletesPassengerOnPlanningTrip() {
        Trip trip = buildTrip(5L, 10L, null, null, "PLANNING");
        TripPassenger passenger = new TripPassenger();
        passenger.setTrip(trip);
        passenger.setEmployeeId(99L);

        when(tripRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(trip));
        when(tripPassengerRepository.findByTripIdAndEmployeeId(5L, 99L))
                .thenReturn(Optional.of(passenger));
        when(pickupAreaClient.getPickupAreaById(10L)).thenReturn(
                new PickupAreaResponse(10L, "AREA-1", "Sector 24", "Desc", true)
        );
        when(tripPassengerRepository.countByTripId(5L)).thenReturn(0L);

        TripResponse result = tripService.removeEmployeeFromTrip(5L, 99L);

        assertEquals(5L, result.getId());
        assertEquals(0L, result.getPassengerCount());
        verify(tripPassengerRepository).delete(passenger);
        verify(tripPassengerRepository).flush();
    }

    @Test
    void removeEmployeeFromTripRejectsNonPlanningTrip() {
        Trip trip = buildTrip(5L, 10L, 20L, 30L, "ASSIGNED");
        when(tripRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(trip));

        assertThrows(IllegalStateException.class,
                () -> tripService.removeEmployeeFromTrip(5L, 99L));
        verify(tripPassengerRepository, never()).delete(any());
    }

    @Test
    void previewEmployeeGroupsUsesBatchedBookedLookup() {
        LocalDate tripDate = LocalDate.of(2026, 12, 10);
        when(tripPassengerRepository.findBookedEmployeeIdsForSchedule(tripDate, "S1", "TO_OFFICE"))
                .thenReturn(List.of(101L));
        when(pickupAreaClient.getActivePickupAreas()).thenReturn(List.of(
                new PickupAreaResponse(10L, "AREA-1", "Sector 24", "Desc", true)
        ));
        when(employeeClient.getActiveEmployeesByPickupArea(10L)).thenReturn(List.of(
                new EmployeeResponse(101L, "EMP-1", "A", "a@corp.com", "1111111111", 10L, "AREA-1", "Sector 24", true, tripDate),
                new EmployeeResponse(102L, "EMP-2", "B", "b@corp.com", "2222222222", 10L, "AREA-1", "Sector 24", true, tripDate)
        ));

        List<TripGroupPreview> previews =
                tripService.previewEmployeeGroups(tripDate, "s1", "to_office");

        assertEquals(1, previews.size());
        assertEquals(List.of(102L), previews.get(0).getEmployeeIds());
        assertTrue(previews.get(0).isRequiresAdminReview());
        verify(tripPassengerRepository, times(1))
                .findBookedEmployeeIdsForSchedule(tripDate, "S1", "TO_OFFICE");
        verify(tripPassengerRepository, never())
                .existsActiveScheduleForEmployee(any(), any(), any(), any());
    }

    private Trip buildTrip(
            Long id, Long areaId, Long driverId, Long vehicleId, String status) {
        Trip trip = new Trip();
        ReflectionTestUtils.setField(trip, "id", id);
        trip.setTripDate(LocalDate.of(2026, 12, 10));
        trip.setShift("S1");
        trip.setDirection("TO_OFFICE");
        trip.setPickupAreaId(areaId);
        trip.setDriverId(driverId);
        trip.setVehicleId(vehicleId);
        trip.setStatus(status);
        return trip;
    }
}
