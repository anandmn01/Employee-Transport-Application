package com.employee.transport.service;

import com.employee.transport.entity.Driver;
import com.employee.transport.messaging.FleetEventPublisher;
import com.employee.transport.repository.DriverRepository;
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
class DriverServiceTest {

    @Mock
    private DriverRepository driverRepository;

    @Mock
    private DriverReadCache driverReadCache;

    @Mock
    private FleetEventPublisher fleetEventPublisher;

    @InjectMocks
    private DriverService driverService;

    @Test
    void saveDriverPersistsDriver() {
        Driver driver = buildDriver(null, "DRV-101", "Rahul Verma", "9876543210", "DL-1234", true);
        when(driverRepository.save(driver)).thenAnswer(inv -> {
            Driver saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 1L);
            return saved;
        });

        Driver result = driverService.saveDriver(driver);

        assertEquals(1L, result.getId());
        assertEquals("DRV-101", result.getDriverCode());
        assertTrue(result.isActive());
        verify(driverRepository).save(driver);
        verify(driverReadCache).evictAll();
        verify(fleetEventPublisher).publishDriverChanged(1L, "DRV-101", true);
    }

    @Test
    void updateDriverUpdatesFieldsAndThrowsWhenNotFound() {
        Driver existing = buildDriver(5L, "DRV-101", "Old Name", "9876543210", "DL-100", true);
        Driver updated = buildDriver(null, "DRV-101", "New Name", "9999988888", "DL-200", true);

        when(driverRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(driverRepository.save(existing)).thenReturn(existing);

        Driver result = driverService.updateDriver(5L, updated);

        assertEquals("New Name", result.getFullName());
        assertEquals("9999988888", result.getPhone());
        assertEquals("DL-200", result.getLicenseNumber());

        when(driverRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> driverService.updateDriver(99L, updated));
    }

    @Test
    void deactivateAndReactivateUpdateActiveFlag() {
        Driver driver = buildDriver(3L, "DRV-103", "Aman", "9876543211", "DL-300", true);
        when(driverRepository.findById(3L)).thenReturn(Optional.of(driver));
        when(driverRepository.save(driver)).thenReturn(driver);

        Driver deactivated = driverService.deactivateDriver(3L);
        assertFalse(deactivated.isActive());

        Driver reactivated = driverService.reactivateDriver(3L);
        assertTrue(reactivated.isActive());
        verify(driverRepository, times(2)).save(driver);
    }

    @Test
    void getDriversPageValidatesParametersAndDelegates() {
        assertThrows(IllegalArgumentException.class,
                () -> driverService.getDriversPage(-1, 5, "id", "asc"));
        assertThrows(IllegalArgumentException.class,
                () -> driverService.getDriversPage(0, 101, "id", "asc"));
        assertThrows(IllegalArgumentException.class,
                () -> driverService.getDriversPage(0, 5, "licenseNumber", "asc"));
        assertThrows(IllegalArgumentException.class,
                () -> driverService.getDriversPage(0, 5, "id", "up"));

        Driver d = buildDriver(1L, "DRV-1", "Rahul", "9876543210", "DL-1", true);
        when(driverRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(d)));

        Page<Driver> page = driverService.getDriversPage(0, 5, "fullName", "desc");
        assertEquals(1, page.getTotalElements());
    }

    private Driver buildDriver(
            Long id, String code, String name, String phone, String license, boolean active) {
        Driver d = new Driver();
        if (id != null) {
            ReflectionTestUtils.setField(d, "id", id);
        }
        d.setDriverCode(code);
        d.setFullName(name);
        d.setPhone(phone);
        d.setLicenseNumber(license);
        d.setActive(active);
        return d;
    }
}
