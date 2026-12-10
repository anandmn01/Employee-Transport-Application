package com.employee.transport.service;

import com.employee.transport.dto.EmployeeResponse;
import com.employee.transport.entity.Employee;
import com.employee.transport.repository.EmployeeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EmployeeReadCache {

    private final EmployeeRepository employeeRepository;

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "employees:byId", key = "#id", unless = "#result == null")
    public EmployeeResponse findByIdCached(Long id) {
        return employeeRepository.findById(id)
                .map(EmployeeReadCache::toResponse)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "employees:byCode", key = "#employeeCode", unless = "#result == null")
    public EmployeeResponse findByCodeCached(String employeeCode) {
        return employeeRepository.findByEmployeeCode(employeeCode)
                .map(EmployeeReadCache::toResponse)
                .orElse(null);
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = "employees:byId", allEntries = true),
            @CacheEvict(cacheNames = "employees:byCode", allEntries = true),
            @CacheEvict(cacheNames = "employees:active", allEntries = true),
            @CacheEvict(cacheNames = "employees:activeByArea", allEntries = true)
    })
    public void evictEmployeeCaches() {
        // Handled by Spring Cache AOP
    }

    public static EmployeeResponse toResponse(Employee employee) {
        return new EmployeeResponse(
                employee.getId(),
                employee.getEmployeeCode(),
                employee.getFullName(),
                employee.getEmail(),
                employee.getPhone(),
                employee.getPickupArea().getId(),
                employee.getPickupArea().getAreaCode(),
                employee.getPickupArea().getAreaName(),
                employee.isActive(),
                employee.getJoiningDate()
        );
    }
}
