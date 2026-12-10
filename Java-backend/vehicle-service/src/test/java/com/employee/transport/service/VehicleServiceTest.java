package com.employee.transport.service;

import com.employee.transport.entity.Vehicle;
import com.employee.transport.messaging.FleetEventPublisher;
import com.employee.transport.repository.VehicleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VehicleServiceTest {

    @Mock
    private VehicleRepository vehicleRepository;

    @Mock
    private VehicleReadCache vehicleReadCache;

    @Mock
    private FleetEventPublisher fleetEventPublisher;

    @InjectMocks
    private VehicleService vehicleService;

    @Test
    void saveVehiclePersistsVehicle() {
        Vehicle vehicle = buildVehicle(null, "KA01AB1234", "SUV", 6, true);
        when(vehicleRepository.save(vehicle)).thenAnswer(inv -> {
            Vehicle saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 1L);
            return saved;
        });

        Vehicle result = vehicleService.saveVehicle(vehicle);

        assertEquals(1L, result.getId());
        assertEquals("KA01AB1234", result.getVehicleNumber());
        assertEquals(6, result.getCapacity());
        assertTrue(result.isActive());
        verify(vehicleReadCache).evictAll();
        verify(fleetEventPublisher).publishVehicleChanged(1L, "KA01AB1234", true);
    }

    @Test
    void updateVehicleUpdatesFieldsAndThrowsWhenNotFound() {
        Vehicle existing = buildVehicle(2L, "KA01AB1234", "Sedan", 4, true);
        Vehicle updated = buildVehicle(null, "KA01AB9999", "Van", 8, true);

        when(vehicleRepository.findById(2L)).thenReturn(Optional.of(existing));
        when(vehicleRepository.save(existing)).thenReturn(existing);

        Vehicle result = vehicleService.updateVehicle(2L, updated);

        assertEquals("KA01AB9999", result.getVehicleNumber());
        assertEquals("Van", result.getVehicleType());
        assertEquals(8, result.getCapacity());

        when(vehicleRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> vehicleService.updateVehicle(99L, updated));
    }

    @Test
    void deactivateAndReactivateUpdateActiveFlag() {
        Vehicle vehicle = buildVehicle(4L, "KA01XY4444", "Sedan", 4, true);
        when(vehicleRepository.findById(4L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.save(vehicle)).thenReturn(vehicle);

        Vehicle deactivated = vehicleService.deactivateVehicle(4L);
        assertFalse(deactivated.isActive());

        Vehicle reactivated = vehicleService.reactivateVehicle(4L);
        assertTrue(reactivated.isActive());
        verify(vehicleRepository, times(2)).save(vehicle);
    }

    @Test
    void getVehiclesPageValidatesParametersAndDelegates() {
        assertThrows(IllegalArgumentException.class,
                () -> vehicleService.getVehiclesPage(-1, 5, "id", "asc"));
        assertThrows(IllegalArgumentException.class,
                () -> vehicleService.getVehiclesPage(0, 0, "id", "asc"));
        assertThrows(IllegalArgumentException.class,
                () -> vehicleService.getVehiclesPage(0, 5, "active", "asc"));
        assertThrows(IllegalArgumentException.class,
                () -> vehicleService.getVehiclesPage(0, 5, "capacity", "sideways"));

        Vehicle v = buildVehicle(1L, "KA01AB1234", "SUV", 6, true);
        when(vehicleRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(v)));

        Page<Vehicle> page = vehicleService.getVehiclesPage(0, 5, "capacity", "desc");
        assertEquals(1, page.getTotalElements());
    }

    private Vehicle buildVehicle(
            Long id, String number, String type, Integer capacity, boolean active) {
        Vehicle v = new Vehicle();
        if (id != null) {
            ReflectionTestUtils.setField(v, "id", id);
        }
        v.setVehicleNumber(number);
        v.setVehicleType(type);
        v.setCapacity(capacity);
        v.setActive(active);
        return v;
    }
}
