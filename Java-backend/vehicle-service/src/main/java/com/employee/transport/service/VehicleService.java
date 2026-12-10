package com.employee.transport.service;

import com.employee.transport.entity.Vehicle;
import com.employee.transport.messaging.FleetEventPublisher;
import com.employee.transport.repository.VehicleRepository;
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
public class VehicleService {

    private final VehicleRepository vehicleRepository;
    private final VehicleReadCache vehicleReadCache;
    private final FleetEventPublisher fleetEventPublisher;

    @Transactional(readOnly = true)
    public List<Vehicle> getAllVehicles() {
        return vehicleRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Page<Vehicle> getVehiclesPage(
            int page, int size, String sortBy, String direction) {
        if (page < 0) {
            throw new IllegalArgumentException("Page number must be zero or greater.");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100.");
        }
        if (!List.of("id", "vehicleNumber", "vehicleType", "capacity").contains(sortBy)) {
            throw new IllegalArgumentException(
                    "Invalid sort field. Allowed fields: id, vehicleNumber, vehicleType, capacity.");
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
        return vehicleRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "vehicles:active", key = "'all'")
    public List<Vehicle> getActiveVehicles() {
        return vehicleRepository.findByActiveTrue();
    }

    @Transactional(readOnly = true)
    public List<Vehicle> getVehiclesByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return vehicleRepository.findAllById(ids);
    }

    @Transactional(readOnly = true)
    public Optional<Vehicle> getVehicleById(Long id) {
        return Optional.ofNullable(vehicleReadCache.findByIdCached(id));
    }

    @Transactional
    public Vehicle saveVehicle(Vehicle vehicle) {
        Vehicle saved = vehicleRepository.save(vehicle);
        vehicleReadCache.evictAll();
        fleetEventPublisher.publishVehicleChanged(saved.getId(), saved.getVehicleNumber(), saved.isActive());
        return saved;
    }

    @Transactional
    public Vehicle updateVehicle(Long id, Vehicle updatedVehicle) {
        Vehicle existingVehicle = vehicleRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Vehicle not found with ID: " + id));

        existingVehicle.setVehicleNumber(updatedVehicle.getVehicleNumber());
        existingVehicle.setVehicleType(updatedVehicle.getVehicleType());
        existingVehicle.setCapacity(updatedVehicle.getCapacity());

        Vehicle saved = vehicleRepository.save(existingVehicle);
        vehicleReadCache.evictAll();
        fleetEventPublisher.publishVehicleChanged(saved.getId(), saved.getVehicleNumber(), saved.isActive());
        return saved;
    }

    @Transactional
    public Vehicle deactivateVehicle(Long id) {
        return setActive(id, false);
    }

    @Transactional
    public Vehicle reactivateVehicle(Long id) {
        return setActive(id, true);
    }

    private Vehicle setActive(Long id, boolean active) {
        Vehicle vehicle = vehicleRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Vehicle not found with ID: " + id));
        vehicle.setActive(active);
        Vehicle saved = vehicleRepository.save(vehicle);
        vehicleReadCache.evictAll();
        fleetEventPublisher.publishVehicleChanged(saved.getId(), saved.getVehicleNumber(), saved.isActive());
        return saved;
    }
}
