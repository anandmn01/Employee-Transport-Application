
package com.employee.transport.service;

import com.employee.transport.entity.Driver;
import com.employee.transport.repository.DriverRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class DriverService {

    private final DriverRepository driverRepository;

    public DriverService(DriverRepository driverRepository) {
        this.driverRepository = driverRepository;
    }

    @Transactional(readOnly = true)
    public List<Driver> getAllDrivers() {
        return driverRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<Driver> getActiveDrivers() {
        return driverRepository.findByActiveTrue();
    }

    @Transactional(readOnly = true)
    public Optional<Driver> getDriverById(Long id) {
        return driverRepository.findById(id);
    }

    public Driver saveDriver(Driver driver) {
        return driverRepository.save(driver);
    }

    public Driver updateDriver(Long id, Driver updatedDriver) {
        Driver existingDriver = driverRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Driver not found with ID: " + id));

        existingDriver.setDriverCode(updatedDriver.getDriverCode());
        existingDriver.setFullName(updatedDriver.getFullName());
        existingDriver.setPhone(updatedDriver.getPhone());
        existingDriver.setLicenseNumber(updatedDriver.getLicenseNumber());

        return driverRepository.save(existingDriver);
    }

    public Driver deactivateDriver(Long id) {
        Driver driver = driverRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Driver not found with ID: " + id));

        driver.setActive(false);
        return driverRepository.save(driver);
    }

    public Driver reactivateDriver(Long id) {
        Driver driver = driverRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Driver not found with ID: " + id));

        driver.setActive(true);
        return driverRepository.save(driver);
    }
}
