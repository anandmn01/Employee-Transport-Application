package com.employee.transport.service;

import com.employee.transport.client.DriverClient;
import com.employee.transport.client.EmployeeClient;
import com.employee.transport.client.PickupAreaClient;
import com.employee.transport.client.ResilientDownstreamClient;
import com.employee.transport.client.VehicleClient;
import com.employee.transport.dto.DriverResponse;
import com.employee.transport.dto.EmployeeResponse;
import com.employee.transport.dto.PickupAreaResponse;
import com.employee.transport.dto.ScheduleAvailabilityResponse;
import com.employee.transport.dto.TripGroupConfirmRequest;
import com.employee.transport.dto.TripGroupPreview;
import com.employee.transport.dto.TripResponse;
import com.employee.transport.dto.TripStatsResponse;
import com.employee.transport.dto.VehicleResponse;
import com.employee.transport.entity.Trip;
import com.employee.transport.entity.TripPassenger;
import com.employee.transport.messaging.OutboxPublisher;
import com.employee.transport.repository.OutboxEventRepository;
import com.employee.transport.repository.TripAuditLogRepository;
import com.employee.transport.repository.TripPassengerRepository;
import com.employee.transport.repository.TripRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.CacheManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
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

    @Mock
    private OutboxPublisher outboxPublisher;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private TripAuditLogRepository tripAuditLogRepository;

    @Mock
    private ObjectProvider<CacheManager> cacheManagerProvider;

    private TripService tripService;

    @BeforeEach
    void setUp() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        ResilientDownstreamClient downstreamClient = new ResilientDownstreamClient(
                employeeClient, driverClient, vehicleClient, pickupAreaClient,
                cacheManagerProvider, meterRegistry);
        TripCacheService cacheService = new TripCacheService(tripRepository);
        tripService = new TripService(
                tripRepository, tripPassengerRepository,
                downstreamClient, cacheService,
                outboxPublisher, outboxEventRepository,
                tripAuditLogRepository, meterRegistry);
    }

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

    @Test
    void confirmEmployeeGroupCreatesPlanningTripAndSavesPassengers() {
        LocalDate tripDate = LocalDate.of(2026, 12, 10);
        TripGroupConfirmRequest request = new TripGroupConfirmRequest(
                tripDate, "s1", "to_office", 10L, List.of(102L, 101L)
        );
        PickupAreaResponse area = new PickupAreaResponse(10L, "AREA-1", "Sector 24", "Desc", true);
        EmployeeResponse emp1 = buildEmployee(101L, "EMP-1", 10L, true);
        EmployeeResponse emp2 = buildEmployee(102L, "EMP-2", 10L, true);

        when(pickupAreaClient.getPickupAreaById(10L)).thenReturn(area);
        when(employeeClient.getEmployeesByIds(List.of(102L, 101L))).thenReturn(List.of(emp1, emp2));
        when(tripPassengerRepository.existsActiveScheduleForEmployee(anyLong(), eq(tripDate), eq("S1"), eq("TO_OFFICE")))
                .thenReturn(false);
        when(tripRepository.save(any(Trip.class))).thenAnswer(inv -> {
            Trip t = inv.getArgument(0);
            ReflectionTestUtils.setField(t, "id", 55L);
            return t;
        });
        when(tripPassengerRepository.countByTripId(55L)).thenReturn(2L);

        TripResponse result = tripService.confirmEmployeeGroup(request);

        assertEquals(55L, result.getId());
        assertEquals("PLANNING", result.getStatus());
        assertEquals(2L, result.getPassengerCount());

        InOrder order = inOrder(tripRepository);
        order.verify(tripRepository).acquireScheduleLock("EMPLOYEE", "101:2026-12-10:S1:TO_OFFICE");
        order.verify(tripRepository).acquireScheduleLock("EMPLOYEE", "102:2026-12-10:S1:TO_OFFICE");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<TripPassenger>> paxCaptor = ArgumentCaptor.forClass(List.class);
        verify(tripPassengerRepository).saveAll(paxCaptor.capture());
        assertEquals(2, paxCaptor.getValue().size());
        verify(outboxPublisher).enqueue(
                eq("TRIP"), eq("55"), eq("TripConfirmed"),
                eq(OutboxPublisher.TRIP_EVENTS_TOPIC), eq("trip-55"), anyMap());
    }

    @Test
    void confirmEmployeeGroupRejectsDuplicateActiveScheduleAndAreaMismatch() {
        LocalDate tripDate = LocalDate.of(2026, 12, 10);
        PickupAreaResponse area = new PickupAreaResponse(10L, "AREA-1", "Sector 24", "Desc", true);
        when(pickupAreaClient.getPickupAreaById(10L)).thenReturn(area);

        // Area mismatch
        TripGroupConfirmRequest wrongAreaReq = new TripGroupConfirmRequest(
                tripDate, "S1", "TO_OFFICE", 10L, List.of(101L)
        );
        when(employeeClient.getEmployeesByIds(List.of(101L)))
                .thenReturn(List.of(buildEmployee(101L, "EMP-1", 99L, true)));
        assertThrows(IllegalArgumentException.class,
                () -> tripService.confirmEmployeeGroup(wrongAreaReq));

        // Duplicate schedule
        when(employeeClient.getEmployeesByIds(List.of(101L)))
                .thenReturn(List.of(buildEmployee(101L, "EMP-1", 10L, true)));
        when(tripPassengerRepository.existsActiveScheduleForEmployee(101L, tripDate, "S1", "TO_OFFICE"))
                .thenReturn(true);
        assertThrows(IllegalArgumentException.class,
                () -> tripService.confirmEmployeeGroup(wrongAreaReq));
        verify(tripRepository, never()).save(any());
    }

    @Test
    void assignEmployeeToTripPreventsDuplicateAndCapacityOverflow() {
        Trip trip = buildTrip(5L, 10L, null, 30L, "PLANNING");
        EmployeeResponse emp = buildEmployee(101L, "EMP-1", 10L, true);

        when(tripRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(trip));
        when(employeeClient.getEmployeeById(101L)).thenReturn(emp);

        // Already on this trip
        when(tripPassengerRepository.existsByTripIdAndEmployeeId(5L, 101L)).thenReturn(true);
        assertThrows(IllegalArgumentException.class,
                () -> tripService.assignEmployeeToTrip(5L, 101L));

        // Booked on another active trip in same slot
        when(tripPassengerRepository.existsByTripIdAndEmployeeId(5L, 101L)).thenReturn(false);
        when(tripPassengerRepository.existsActiveScheduleForEmployee(101L, trip.getTripDate(), "S1", "TO_OFFICE"))
                .thenReturn(true);
        assertThrows(IllegalArgumentException.class,
                () -> tripService.assignEmployeeToTrip(5L, 101L));

        // Vehicle capacity full
        when(tripPassengerRepository.existsActiveScheduleForEmployee(101L, trip.getTripDate(), "S1", "TO_OFFICE"))
                .thenReturn(false);
        when(vehicleClient.getVehicleById(30L))
                .thenReturn(new VehicleResponse(30L, "HR26AB1234", "Sedan", 4, true));
        when(tripPassengerRepository.countByTripId(5L)).thenReturn(4L);
        assertThrows(IllegalArgumentException.class,
                () -> tripService.assignEmployeeToTrip(5L, 101L));
        verify(tripPassengerRepository, never()).save(any());
    }

    @Test
    void cancelAssignedTripDeactivatesPassengersAndAllowsRebookingOnNewTrip() {
        Trip assignedTrip = buildTrip(7L, 10L, 20L, 30L, "ASSIGNED");
        TripPassenger passenger = new TripPassenger();
        passenger.setTrip(assignedTrip);
        passenger.setEmployeeId(101L);

        when(tripRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(assignedTrip));
        when(tripPassengerRepository.findByTripIdAndIsActiveTrue(7L)).thenReturn(List.of(passenger));
        when(tripRepository.save(assignedTrip)).thenReturn(assignedTrip);
        when(pickupAreaClient.getPickupAreaById(10L)).thenReturn(
                new PickupAreaResponse(10L, "AREA-1", "Sector 24", "Desc", true)
        );
        when(driverClient.getDriverById(20L)).thenReturn(
                new DriverResponse(20L, "DRV-1", "Rahul", "9876543210", "DL123", true)
        );
        when(vehicleClient.getVehicleById(30L)).thenReturn(
                new VehicleResponse(30L, "HR26AB1234", "Sedan", 4, true)
        );
        when(tripPassengerRepository.countByTripId(7L)).thenReturn(0L);

        TripResponse cancelled = tripService.updateTripStatus(7L, "CANCELLED");

        assertEquals("CANCELLED", cancelled.getStatus());
        assertFalse(passenger.isActive());
        verify(tripPassengerRepository).saveAll(List.of(passenger));

        // Now rebook same employee on new trip for same date/shift/direction
        Trip newTrip = buildTrip(8L, 10L, null, null, "PLANNING");
        when(tripRepository.findByIdForUpdate(8L)).thenReturn(Optional.of(newTrip));
        when(employeeClient.getEmployeeById(101L)).thenReturn(buildEmployee(101L, "EMP-1", 10L, true));
        when(tripPassengerRepository.existsByTripIdAndEmployeeId(8L, 101L)).thenReturn(false);
        when(tripPassengerRepository.existsActiveScheduleForEmployee(101L, newTrip.getTripDate(), "S1", "TO_OFFICE"))
                .thenReturn(false);
        when(tripPassengerRepository.countByTripId(8L)).thenReturn(1L);

        TripResponse rebooked = tripService.assignEmployeeToTrip(8L, 101L);

        assertEquals(8L, rebooked.getId());
        assertEquals(1L, rebooked.getPassengerCount());
        verify(tripPassengerRepository).save(any(TripPassenger.class));
    }

    @Test
    void assignDriverAndVehicleRejectsUnavailableOrConflictingResourcesAndCapacityViolations() {
        Trip trip = buildTrip(5L, 10L, null, null, "PLANNING");
        when(tripRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(trip));

        // Inactive driver
        when(driverClient.getDriverById(20L)).thenReturn(
                new DriverResponse(20L, "DRV-1", "Rahul", "9876543210", "DL123", false));
        when(vehicleClient.getVehicleById(30L)).thenReturn(
                new VehicleResponse(30L, "HR26AB1234", "Sedan", 4, true));
        assertThrows(IllegalStateException.class,
                () -> tripService.assignDriverAndVehicle(5L, 20L, 30L));

        // Inactive vehicle
        when(driverClient.getDriverById(20L)).thenReturn(
                new DriverResponse(20L, "DRV-1", "Rahul", "9876543210", "DL123", true));
        when(vehicleClient.getVehicleById(30L)).thenReturn(
                new VehicleResponse(30L, "HR26AB1234", "Sedan", 4, false));
        assertThrows(IllegalStateException.class,
                () -> tripService.assignDriverAndVehicle(5L, 20L, 30L));

        // Capacity violation
        when(vehicleClient.getVehicleById(30L)).thenReturn(
                new VehicleResponse(30L, "HR26AB1234", "Sedan", 2, true));
        when(tripPassengerRepository.countByTripId(5L)).thenReturn(3L);
        assertThrows(IllegalStateException.class,
                () -> tripService.assignDriverAndVehicle(5L, 20L, 30L));

        // Driver already assigned on same schedule (locked before checking)
        when(vehicleClient.getVehicleById(30L)).thenReturn(
                new VehicleResponse(30L, "HR26AB1234", "Sedan", 4, true));
        when(tripPassengerRepository.countByTripId(5L)).thenReturn(2L);
        when(tripRepository.existsByDriverIdAndTripDateAndShiftAndDirectionAndStatusNotAndIdNot(
                20L, trip.getTripDate(), "S1", "TO_OFFICE", "CANCELLED", 5L)).thenReturn(true);
        assertThrows(IllegalStateException.class,
                () -> tripService.assignDriverAndVehicle(5L, 20L, 30L));

        // Vehicle already assigned on same schedule
        when(tripRepository.existsByDriverIdAndTripDateAndShiftAndDirectionAndStatusNotAndIdNot(
                20L, trip.getTripDate(), "S1", "TO_OFFICE", "CANCELLED", 5L)).thenReturn(false);
        when(tripRepository.existsByVehicleIdAndTripDateAndShiftAndDirectionAndStatusNotAndIdNot(
                30L, trip.getTripDate(), "S1", "TO_OFFICE", "CANCELLED", 5L)).thenReturn(true);
        assertThrows(IllegalStateException.class,
                () -> tripService.assignDriverAndVehicle(5L, 20L, 30L));

        verify(tripRepository, atLeast(2)).acquireScheduleLock("DRIVER", "20:2026-12-10:S1:TO_OFFICE");
        verify(tripRepository, atLeast(2)).acquireScheduleLock("VEHICLE", "30:2026-12-10:S1:TO_OFFICE");
        verify(tripRepository, never()).save(any());
    }

    @Test
    void updateTripStatusCoversAllValidAndInvalidTransitions() {
        when(pickupAreaClient.getPickupAreaById(10L)).thenReturn(
                new PickupAreaResponse(10L, "AREA-1", "Sector 24", "Desc", true));
        when(driverClient.getDriverById(20L)).thenReturn(
                new DriverResponse(20L, "DRV-1", "Rahul", "9876543210", "DL123", true));
        when(vehicleClient.getVehicleById(30L)).thenReturn(
                new VehicleResponse(30L, "HR26AB1234", "Sedan", 4, true));

        // PLANNING -> ASSIGNED missing driver/vehicle rejected
        Trip missingFleet = buildTrip(1L, 10L, null, null, "PLANNING");
        when(tripRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(missingFleet));
        assertThrows(IllegalStateException.class,
                () -> tripService.updateTripStatus(1L, "ASSIGNED"));

        // PLANNING -> IN_PROGRESS rejected
        assertThrows(IllegalStateException.class,
                () -> tripService.updateTripStatus(1L, "IN_PROGRESS"));

        // Unknown status rejected
        assertThrows(IllegalArgumentException.class,
                () -> tripService.updateTripStatus(1L, "PAUSED"));

        // Valid chain: PLANNING -> ASSIGNED -> IN_PROGRESS -> COMPLETED
        Trip lifecycleTrip = buildTrip(2L, 10L, 20L, 30L, "PLANNING");
        when(tripRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(lifecycleTrip));
        when(tripRepository.save(lifecycleTrip)).thenReturn(lifecycleTrip);
        when(tripPassengerRepository.countByTripId(2L)).thenReturn(2L);

        assertEquals("ASSIGNED", tripService.updateTripStatus(2L, "assigned").getStatus());
        assertEquals("IN_PROGRESS", tripService.updateTripStatus(2L, "IN_PROGRESS").getStatus());
        // Cannot cancel once IN_PROGRESS
        assertThrows(IllegalStateException.class,
                () -> tripService.updateTripStatus(2L, "CANCELLED"));
        assertEquals("COMPLETED", tripService.updateTripStatus(2L, "COMPLETED").getStatus());
        // Cannot transition out of COMPLETED
        assertThrows(IllegalStateException.class,
                () -> tripService.updateTripStatus(2L, "IN_PROGRESS"));

        // PLANNING -> CANCELLED allowed
        Trip planningCancel = buildTrip(3L, 10L, null, null, "PLANNING");
        when(tripRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(planningCancel));
        when(tripPassengerRepository.findByTripIdAndIsActiveTrue(3L)).thenReturn(List.of());
        when(tripRepository.save(planningCancel)).thenReturn(planningCancel);
        assertEquals("CANCELLED", tripService.updateTripStatus(3L, "CANCELLED").getStatus());
    }

    @Test
    void previewEmployeeGroupsSplitsLargeAreaByAvailableVehiclesAndExplicitCapacity() {
        LocalDate tripDate = LocalDate.of(2026, 12, 10);
        when(tripPassengerRepository.findBookedEmployeeIdsForSchedule(tripDate, "S1", "TO_OFFICE"))
                .thenReturn(List.of());
        when(pickupAreaClient.getActivePickupAreas()).thenReturn(List.of(
                new PickupAreaResponse(10L, "AREA-1", "Sector 24", "Desc", true)
        ));
        when(employeeClient.getActiveEmployeesByPickupArea(10L)).thenReturn(List.of(
                buildEmployee(1L, "E1", 10L, true),
                buildEmployee(2L, "E2", 10L, true),
                buildEmployee(3L, "E3", 10L, true),
                buildEmployee(4L, "E4", 10L, true),
                buildEmployee(5L, "E5", 10L, true),
                buildEmployee(6L, "E6", 10L, true),
                buildEmployee(7L, "E7", 10L, true)
        ));
        when(vehicleClient.getActiveVehicles()).thenReturn(List.of(
                new VehicleResponse(30L, "V-BUSY", "Bus", 20, true),
                new VehicleResponse(31L, "V-SUV", "SUV", 4, true),
                new VehicleResponse(32L, "V-SEDAN", "Sedan", 3, true)
        ));
        when(tripRepository.findAssignedVehicleIdsForSchedule(tripDate, "S1", "TO_OFFICE"))
                .thenReturn(List.of(30L));

        List<TripGroupPreview> fleetBatches =
                tripService.previewEmployeeGroups(tripDate, "S1", "TO_OFFICE");

        assertEquals(2, fleetBatches.size());
        assertEquals(List.of(1L, 2L, 3L, 4L), fleetBatches.get(0).getEmployeeIds());
        assertEquals(1, fleetBatches.get(0).getBatchNumber());
        assertEquals(2, fleetBatches.get(0).getTotalBatches());
        assertEquals(31L, fleetBatches.get(0).getSuggestedVehicleId());
        assertEquals(List.of(5L, 6L, 7L), fleetBatches.get(1).getEmployeeIds());
        assertEquals(2, fleetBatches.get(1).getBatchNumber());
        assertEquals(32L, fleetBatches.get(1).getSuggestedVehicleId());
        assertFalse(fleetBatches.get(1).isRequiresAdminReview());

        List<TripGroupPreview> customBatches =
                tripService.previewEmployeeGroups(tripDate, "S1", "TO_OFFICE", 3);
        assertEquals(3, customBatches.size());
        assertEquals(List.of(1L, 2L, 3L), customBatches.get(0).getEmployeeIds());
        assertFalse(customBatches.get(0).isRequiresAdminReview());
        assertEquals(List.of(4L, 5L, 6L), customBatches.get(1).getEmployeeIds());
        assertNull(customBatches.get(1).getSuggestedVehicleId());
        assertTrue(customBatches.get(1).isRequiresAdminReview());
        assertEquals(List.of(7L), customBatches.get(2).getEmployeeIds());
        assertTrue(customBatches.get(2).isRequiresAdminReview());
    }

    @Test
    void previewEmployeeGroupsFlagsOverflowBatchesWithoutAvailableVehicleForAdminReview() {
        LocalDate tripDate = LocalDate.of(2026, 12, 10);
        when(tripPassengerRepository.findBookedEmployeeIdsForSchedule(tripDate, "S1", "TO_OFFICE"))
                .thenReturn(List.of());
        when(pickupAreaClient.getActivePickupAreas()).thenReturn(List.of(
                new PickupAreaResponse(10L, "AREA-1", "Sector 24", "Desc", true)
        ));
        List<EmployeeResponse> tenEmployees = java.util.stream.LongStream.rangeClosed(1, 10)
                .mapToObj(id -> buildEmployee(id, "E" + id, 10L, true))
                .toList();
        when(employeeClient.getActiveEmployeesByPickupArea(10L)).thenReturn(tenEmployees);
        when(vehicleClient.getActiveVehicles()).thenReturn(List.of(
                new VehicleResponse(31L, "V-SUV", "SUV", 4, true)
        ));
        when(tripRepository.findAssignedVehicleIdsForSchedule(tripDate, "S1", "TO_OFFICE"))
                .thenReturn(List.of());

        List<TripGroupPreview> batches =
                tripService.previewEmployeeGroups(tripDate, "S1", "TO_OFFICE");

        assertEquals(3, batches.size());
        // Batch 1 gets the 4-seat SUV (4 > 2 and vehicle assigned -> no review needed)
        assertEquals(4, batches.get(0).getEmployeeIds().size());
        assertEquals(31L, batches.get(0).getSuggestedVehicleId());
        assertFalse(batches.get(0).isRequiresAdminReview());

        // Batch 2 has 4 > 2 employees, but no available vehicle -> must require admin review
        assertEquals(4, batches.get(1).getEmployeeIds().size());
        assertNull(batches.get(1).getSuggestedVehicleId());
        assertTrue(batches.get(1).isRequiresAdminReview());

        // Batch 3 has 2 employees and no available vehicle -> must require admin review
        assertEquals(2, batches.get(2).getEmployeeIds().size());
        assertNull(batches.get(2).getSuggestedVehicleId());
        assertTrue(batches.get(2).isRequiresAdminReview());
    }

    private EmployeeResponse buildEmployee(
            Long id, String code, Long areaId, boolean active) {
        return new EmployeeResponse(
                id, code, "Name " + code, code.toLowerCase() + "@corp.com",
                "9999999999", areaId, "AREA-" + areaId, "Zone " + areaId,
                active, LocalDate.of(2026, 1, 1)
        );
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

    @Test
    @SuppressWarnings("unchecked")
    void getTripsPageAndMyTripsPageReturnPaginatedBatchedResponses() {
        Trip t1 = buildTrip(11L, 10L, 20L, 30L, "ASSIGNED");
        when(tripRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(t1)));
        when(pickupAreaClient.getPickupAreasByIds(List.of(10L))).thenReturn(List.of(
                new PickupAreaResponse(10L, "AREA-1", "Sector 24", "Desc", true)));
        when(driverClient.getDriversByIds(List.of(20L))).thenReturn(List.of(
                new DriverResponse(20L, "DRV-1", "Rahul", "9876543210", "DL1", true)));
        when(vehicleClient.getVehiclesByIds(List.of(30L))).thenReturn(List.of(
                new VehicleResponse(30L, "KA01AB1234", "SUV", 6, true)));
        when(tripPassengerRepository.countActiveByTripIds(List.of(11L)))
                .thenReturn(List.<Object[]>of(new Object[]{11L, 4L}));

        Page<TripResponse> adminPage = tripService.getTripsPage(
                LocalDate.of(2026, 12, 10), "S1", "ASSIGNED", 0, 10, "tripDate", "desc");
        assertEquals(1, adminPage.getTotalElements());
        assertEquals(4L, adminPage.getContent().get(0).getPassengerCount());

        EmployeeResponse emp = buildEmployee(99L, "EMP-99", 10L, true);
        when(employeeClient.getEmployeeByCode("EMP-99")).thenReturn(emp);
        when(tripPassengerRepository.findActiveTripsPageByEmployeeId(eq(99L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(t1)));

        Page<TripResponse> myPage = tripService.getMyTripsPage("EMP-99", 0, 10);
        assertEquals(1, myPage.getTotalElements());
        assertEquals("Rahul", myPage.getContent().get(0).getDriverName());
    }

    @Test
    void getTripStatsAndScheduleAvailabilityAggregateCorrectly() {
        when(tripRepository.countTripsGroupedByStatus()).thenReturn(List.of(
                new Object[]{"PLANNING", 2L},
                new Object[]{"ASSIGNED", 3L},
                new Object[]{"COMPLETED", 5L}
        ));
        TripStatsResponse stats = tripService.getTripStats();
        assertEquals(10L, stats.getTotalTrips());
        assertEquals(2L, stats.getPlanningCount());
        assertEquals(3L, stats.getAssignedCount());
        assertEquals(5L, stats.getCompletedCount());

        LocalDate date = LocalDate.of(2026, 12, 10);
        when(tripRepository.findAssignedDriverIdsForSchedule(date, "S1", "TO_OFFICE"))
                .thenReturn(List.of(20L));
        when(tripRepository.findAssignedVehicleIdsForSchedule(date, "S1", "TO_OFFICE"))
                .thenReturn(List.of(30L));
        when(driverClient.getActiveDrivers()).thenReturn(List.of(
                new DriverResponse(20L, "DRV-1", "Busy", "9999999999", "DL1", true),
                new DriverResponse(21L, "DRV-2", "Free", "8888888888", "DL2", true)));
        when(vehicleClient.getActiveVehicles()).thenReturn(List.of(
                new VehicleResponse(30L, "V1", "SUV", 4, true),
                new VehicleResponse(31L, "V2", "Van", 8, true)));

        ScheduleAvailabilityResponse availability =
                tripService.getScheduleAvailability(date, "s1", "to_office");
        assertEquals(1, availability.getAvailableDriverCount());
        assertEquals(1, availability.getAvailableVehicleCount());
        assertEquals(21L, availability.getAvailableDrivers().get(0).getId());
        assertEquals(31L, availability.getAvailableVehicles().get(0).getId());
    }
}
