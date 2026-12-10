package com.employee.transport.service;

import com.employee.transport.entity.Driver;
import com.employee.transport.messaging.FleetEventPublisher;
import com.employee.transport.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class DriverService {

    private final DriverRepository driverRepository;
    private final DriverReadCache driverReadCache;
    private final FleetEventPublisher fleetEventPublisher;

    @Transactional(readOnly = true)
    public List<Driver> getAllDrivers() {
        return driverRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Page<Driver> getDriversPage(
            int page, int size, String sortBy, String direction) {
        if (page < 0) {
            throw new IllegalArgumentException("Page number must be zero or greater.");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100.");
        }
        if (!List.of("id", "driverCode", "fullName").contains(sortBy)) {
            throw new IllegalArgumentException(
                    "Invalid sort field. Allowed fields: id, driverCode, fullName.");
        }
        if (direction == null
                || (!"asc".equalsIgnoreCase(direction) && !"desc".equalsIgnoreCase(direction))) {
            throw new IllegalArgumentException(
                    "Invalid sort direction. Allowed values: asc, desc.");
        }

        Sort.Direction sortDirection = "desc".equalsIgnoreCase(direction)
                ? Sort.Direction.DESC
                : Sort.Direction.ASC;
        Pageable pageable = PageRequest.of(page, size, Sort.by(sortDirection, sortBy));
        return driverRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "drivers:active", key = "'all'")
    public List<Driver> getActiveDrivers() {
        return driverRepository.findByActiveTrue();
    }

    @Transactional(readOnly = true)
    public List<Driver> getDriversByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return driverRepository.findAllById(ids);
    }

    @Transactional(readOnly = true)
    public Optional<Driver> getDriverById(Long id) {
        return Optional.ofNullable(driverReadCache.findByIdCached(id));
    }

    @Transactional
    public Driver saveDriver(Driver driver) {
        Driver saved = driverRepository.save(driver);
        driverReadCache.evictAll();
        fleetEventPublisher.publishDriverChanged(saved.getId(), saved.getDriverCode(), saved.isActive());
        return saved;
    }

    @Transactional
    public Driver updateDriver(Long id, Driver updatedDriver) {
        Driver existingDriver = driverRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Driver not found with ID: " + id));

        existingDriver.setDriverCode(updatedDriver.getDriverCode());
        existingDriver.setFullName(updatedDriver.getFullName());
        existingDriver.setPhone(updatedDriver.getPhone());
        existingDriver.setLicenseNumber(updatedDriver.getLicenseNumber());

        Driver saved = driverRepository.save(existingDriver);
        driverReadCache.evictAll();
        fleetEventPublisher.publishDriverChanged(saved.getId(), saved.getDriverCode(), saved.isActive());
        return saved;
    }

    @Transactional
    public Driver deactivateDriver(Long id) {
        return setActive(id, false);
    }

    @Transactional
    public Driver reactivateDriver(Long id) {
        return setActive(id, true);
    }

    private Driver setActive(Long id, boolean active) {
        Driver driver = driverRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Driver not found with ID: " + id));
        driver.setActive(active);
        Driver saved = driverRepository.save(driver);
        driverReadCache.evictAll();
        fleetEventPublisher.publishDriverChanged(saved.getId(), saved.getDriverCode(), saved.isActive());
        return saved;
    }
}
