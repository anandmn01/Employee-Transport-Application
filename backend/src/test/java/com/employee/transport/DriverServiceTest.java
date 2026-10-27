
package com.employee.transport;
import java.util.Optional;

import com.employee.transport.repository.DriverRepository;
import com.employee.transport.service.DriverService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.employee.transport.entity.Driver;

import java.util.List;

class DriverServiceTest {

    private DriverRepository driverRepository;
    private DriverService driverService;

    @BeforeEach
    void setUp() {
        driverRepository = mock(DriverRepository.class);
        driverService = new DriverService(driverRepository);
    }

    @Test
    void getAllDriversShouldReturnRepositoryResults() {
        Driver driver = new Driver();
        driver.setDriverCode("DRV001");
        driver.setFullName("Rahul Sharma");

        when(driverRepository.findAll()).thenReturn(List.of(driver));

        List<Driver> result = driverService.getAllDrivers();

        assertEquals(1, result.size());
        assertEquals("DRV001", result.get(0).getDriverCode());
        verify(driverRepository).findAll();
    }

    @Test
    void getActiveDriversShouldReturnActiveRepositoryResults() {
        Driver driver = new Driver();
        driver.setDriverCode("DRV002");
        driver.setFullName("Amit Kumar");
        driver.setActive(true);

        when(driverRepository.findByActiveTrue()).thenReturn(List.of(driver));

        List<Driver> result = driverService.getActiveDrivers();

        assertEquals(1, result.size());
        assertTrue(result.get(0).isActive());
        verify(driverRepository).findByActiveTrue();
    }

    
@Test
void getDriverByIdShouldReturnDriverWhenFound() {
    Driver driver = new Driver();
    driver.setDriverCode("DRV001");
    driver.setFullName("Rahul Sharma");

    when(driverRepository.findById(1L))
            .thenReturn(Optional.of(driver));

    var result = driverService.getDriverById(1L);

    assertTrue(result.isPresent());
    assertEquals("DRV001", result.get().getDriverCode());
    verify(driverRepository).findById(1L);
}


@Test
void getDriverByIdShouldReturnEmptyWhenDriverNotFound() {
    when(driverRepository.findById(999L))
            .thenReturn(Optional.empty());

    var result = driverService.getDriverById(999L);

    assertFalse(result.isPresent());
    verify(driverRepository).findById(999L);
}

@Test
void saveDriverShouldReturnSavedDriver() {
    Driver driver = new Driver();
    driver.setDriverCode("DRV003");
    driver.setFullName("Neha Singh");
    driver.setPhone("9876543210");
    driver.setLicenseNumber("DL3334445556");

    when(driverRepository.save(driver)).thenReturn(driver);

    Driver result = driverService.saveDriver(driver);

    assertEquals("DRV003", result.getDriverCode());
    assertEquals("Neha Singh", result.getFullName());
    verify(driverRepository).save(driver);
}


@Test
void deactivateDriverShouldSetActiveToFalse() {
    Driver driver = new Driver();
    driver.setActive(true);

    when(driverRepository.findById(1L))
            .thenReturn(java.util.Optional.of(driver));
    when(driverRepository.save(driver)).thenReturn(driver);

    Driver result = driverService.deactivateDriver(1L);

    assertFalse(result.isActive());
    verify(driverRepository).save(driver);
}


@Test
void reactivateDriverShouldSetActiveToTrue() {
    Driver driver = new Driver();
    driver.setActive(false);

    when(driverRepository.findById(1L))
            .thenReturn(java.util.Optional.of(driver));
    when(driverRepository.save(driver)).thenReturn(driver);

    Driver result = driverService.reactivateDriver(1L);

    assertTrue(result.isActive());
    verify(driverRepository).save(driver);
}


}
