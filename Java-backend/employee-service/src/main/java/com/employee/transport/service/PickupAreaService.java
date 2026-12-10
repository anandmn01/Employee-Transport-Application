package com.employee.transport.service;

import com.employee.transport.dto.PickupAreaCreateRequest;
import com.employee.transport.entity.PickupArea;
import com.employee.transport.messaging.EmployeeOutboxPublisher;
import com.employee.transport.repository.PickupAreaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class PickupAreaService {

    private final PickupAreaRepository pickupAreaRepository;
    private final EmployeeReadCache employeeReadCache;
    private final EmployeeOutboxPublisher outboxPublisher;

    @Transactional(readOnly = true)
    public List<PickupArea> getAllPickupAreas() {
        return pickupAreaRepository.findAll();
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "pickupAreas:active", key = "'all'")
    public List<PickupArea> getActivePickupAreas() {
        return pickupAreaRepository.findByActiveTrue();
    }

    @Transactional(readOnly = true)
    public List<PickupArea> getPickupAreasByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return pickupAreaRepository.findAllById(ids);
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "pickupAreas:byId", key = "#id")
    public PickupArea getPickupAreaById(Long id) {
        return pickupAreaRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Pickup area not found with ID: " + id));
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = "pickupAreas:active", allEntries = true),
            @CacheEvict(cacheNames = "pickupAreas:byId", allEntries = true)
    })
    public PickupArea createPickupArea(PickupAreaCreateRequest request) {
        PickupArea area = new PickupArea();
        area.setAreaCode(request.getAreaCode());
        area.setAreaName(request.getAreaName());
        area.setDescription(request.getDescription());
        area.setActive(true);
        PickupArea saved = pickupAreaRepository.save(area);
        outboxPublisher.enqueue("PICKUP_AREA", String.valueOf(saved.getId()),
                "PickupAreaChanged", String.valueOf(saved.getId()),
                Map.of("pickupAreaId", saved.getId(), "areaCode", saved.getAreaCode(), "active", saved.isActive()));
        return saved;
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = "pickupAreas:active", allEntries = true),
            @CacheEvict(cacheNames = "pickupAreas:byId", key = "#id")
    })
    public PickupArea updatePickupArea(Long id, PickupAreaCreateRequest request) {
        PickupArea area = pickupAreaRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Pickup area not found with ID: " + id));
        area.setAreaCode(request.getAreaCode());
        area.setAreaName(request.getAreaName());
        area.setDescription(request.getDescription());
        PickupArea saved = pickupAreaRepository.save(area);
        employeeReadCache.evictEmployeeCaches();
        outboxPublisher.enqueue("PICKUP_AREA", String.valueOf(saved.getId()),
                "PickupAreaChanged", String.valueOf(saved.getId()),
                Map.of("pickupAreaId", saved.getId(), "areaCode", saved.getAreaCode(), "active", saved.isActive()));
        return saved;
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(cacheNames = "pickupAreas:active", allEntries = true),
            @CacheEvict(cacheNames = "pickupAreas:byId", key = "#id")
    })
    public PickupArea setAreaActive(Long id, boolean active) {
        PickupArea area = pickupAreaRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Pickup area not found with ID: " + id));
        area.setActive(active);
        PickupArea saved = pickupAreaRepository.save(area);
        employeeReadCache.evictEmployeeCaches();
        outboxPublisher.enqueue("PICKUP_AREA", String.valueOf(saved.getId()),
                "PickupAreaChanged", String.valueOf(saved.getId()),
                Map.of("pickupAreaId", saved.getId(), "areaCode", saved.getAreaCode(), "active", saved.isActive()));
        return saved;
    }
}
