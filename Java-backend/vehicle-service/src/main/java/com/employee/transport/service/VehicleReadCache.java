package com.employee.transport.service;

import com.employee.transport.entity.Vehicle;
import com.employee.transport.repository.VehicleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class VehicleReadCache {

    private final VehicleRepository vehicleRepository;

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "vehicles:byId", key = "#id", unless = "#result == null")
    public Vehicle findByIdCached(Long id) {
        return vehicleRepository.findById(id).orElse(null);
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = "vehicles:active", allEntries = true),
            @CacheEvict(cacheNames = "vehicles:byId", allEntries = true)
    })
    public void evictAll() {
        // Handled by Spring Cache AOP
    }
}
