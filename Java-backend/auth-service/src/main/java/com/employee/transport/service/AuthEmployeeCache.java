package com.employee.transport.service;

import com.employee.transport.dto.EmployeeDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class AuthEmployeeCache {

    private final EmployeeClient employeeClient;

    @Cacheable(cacheNames = "auth:employeesByCode", key = "#employeeCode", unless = "#result == null")
    public EmployeeDetails findByEmployeeCodeCached(String employeeCode) {
        return employeeClient.findByEmployeeCode(employeeCode).orElse(null);
    }

    public Optional<EmployeeDetails> findOptionalByCode(String employeeCode) {
        return Optional.ofNullable(findByEmployeeCodeCached(employeeCode));
    }

    @CacheEvict(cacheNames = "auth:employeesByCode", allEntries = true)
    public void evictAll() {
        // Handled by Spring Cache AOP
    }
}
