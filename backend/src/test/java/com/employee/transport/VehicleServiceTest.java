
package com.employee.transport;

import com.employee.transport.entity.Vehicle;
import com.employee.transport.repository.VehicleRepository;
import com.employee.transport.service.VehicleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VehicleServiceTest {

    @Mock
    private VehicleRepository vehicleRepository;

    @InjectMocks
    private VehicleService vehicleService;

    private Vehicle vehicle;

    @BeforeEach
    void setUp() {
        vehicle = new Vehicle();
        vehicle.setVehicleNumber("HR26TEST01");
        vehicle.setVehicleType("SUV");
        vehicle.setCapacity(5);
        vehicle.setActive(true);
    }

    @Test
    void getAllVehiclesShouldReturnRepositoryResults() {
        when(vehicleRepository.findAll()).thenReturn(List.of(vehicle));

        List<Vehicle> result = vehicleService.getAllVehicles();

        assertEquals(1, result.size());
        assertEquals("HR26TEST01", result.get(0).getVehicleNumber());
        verify(vehicleRepository).findAll();
    }

    @Test
    void getActiveVehiclesShouldReturnActiveRepositoryResults() {
        when(vehicleRepository.findByActiveTrue()).thenReturn(List.of(vehicle));

        List<Vehicle> result = vehicleService.getActiveVehicles();

        assertEquals(1, result.size());
        assertTrue(result.get(0).isActive());
        verify(vehicleRepository).findByActiveTrue();
    }

    @Test
    void getVehicleByIdShouldReturnVehicleWhenFound() {
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));

        Optional<Vehicle> result = vehicleService.getVehicleById(1L);

        assertTrue(result.isPresent());
        assertEquals("HR26TEST01", result.get().getVehicleNumber());
    }

    @Test
    void getVehicleByIdShouldReturnEmptyWhenNotFound() {
        when(vehicleRepository.findById(999L)).thenReturn(Optional.empty());

        Optional<Vehicle> result = vehicleService.getVehicleById(999L);

        assertTrue(result.isEmpty());
    }

    @Test
    void saveVehicleShouldReturnSavedVehicle() {
        when(vehicleRepository.save(vehicle)).thenReturn(vehicle);

        Vehicle result = vehicleService.saveVehicle(vehicle);

        assertEquals("HR26TEST01", result.getVehicleNumber());
        verify(vehicleRepository).save(vehicle);
    }

    @Test
    void deactivateVehicleShouldSetActiveToFalse() {
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.save(vehicle)).thenReturn(vehicle);

        Vehicle result = vehicleService.deactivateVehicle(1L);

        assertFalse(result.isActive());
        verify(vehicleRepository).save(vehicle);
    }

    @Test
    void reactivateVehicleShouldSetActiveToTrue() {
        vehicle.setActive(false);
        when(vehicleRepository.findById(1L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.save(vehicle)).thenReturn(vehicle);

        Vehicle result = vehicleService.reactivateVehicle(1L);

        assertTrue(result.isActive());
        verify(vehicleRepository).save(vehicle);
    }
}
