package com.employee.transport.service;

import com.employee.transport.entity.Driver;
import com.employee.transport.repository.DriverRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DriverReadCache {

    private final DriverRepository driverRepository;

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "drivers:byId", key = "#id", unless = "#result == null")
    public Driver findByIdCached(Long id) {
        return driverRepository.findById(id).orElse(null);
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = "drivers:active", allEntries = true),
            @CacheEvict(cacheNames = "drivers:byId", allEntries = true)
    })
    public void evictAll() {
        // Handled by Spring Cache AOP
    }
}
