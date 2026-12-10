package com.employee.transport.service;

import com.employee.transport.dto.EmployeeDetails;
import com.employee.transport.exception.DownstreamServiceUnavailableException;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Optional;

@Component
public class EmployeeClient {

    private static final Logger log = LoggerFactory.getLogger(EmployeeClient.class);

    private final RestClient restClient;
    private final ObjectProvider<CacheManager> cacheManagerProvider;

    public EmployeeClient(
            @Value("${services.employee.base-url:http://localhost:8082}")
            String employeeServiceUrl,
            @Value("${security.internal.secret}")
            String internalSecret,
            ObjectProvider<CacheManager> cacheManagerProvider) {

        this.cacheManagerProvider = cacheManagerProvider;

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2))
                .build();

        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(3));

        this.restClient = RestClient.builder()
                .baseUrl(employeeServiceUrl)
                .requestFactory(requestFactory)
                .defaultHeader(
                        "X-Internal-Service-Token",
                        internalSecret
                )
                .build();
    }

    @CircuitBreaker(name = "employeeService", fallbackMethod = "findByEmployeeCodeFallback")
    @Retry(name = "employeeService")
    @Bulkhead(name = "employeeService")
    public Optional<EmployeeDetails> findByEmployeeCode(String employeeCode) {
        try {
            EmployeeDetails employee = restClient.get()
                    .uri("/api/employees/code/{employeeCode}", employeeCode)
                    .retrieve()
                    .body(EmployeeDetails.class);

            if (employee != null) {
                putCachedEmployee(employeeCode, employee);
            }
            return Optional.ofNullable(employee);

        } catch (HttpClientErrorException.NotFound exception) {
            return Optional.empty();
        }
    }

    private Optional<EmployeeDetails> findByEmployeeCodeFallback(
            String employeeCode, Throwable ex) {
        log.warn("Auth EmployeeClient fallback triggered for {}: {}",
                employeeCode, ex.getMessage());

        EmployeeDetails cached = getCachedEmployee(employeeCode);
        if (cached != null) {
            return Optional.of(cached);
        }
        throw new DownstreamServiceUnavailableException(
                "Employee service is temporarily unavailable. Please try again shortly.",
                ex);
    }

    private void putCachedEmployee(String code, EmployeeDetails employee) {
        CacheManager cm = cacheManagerProvider.getIfAvailable();
        if (cm == null) {
            return;
        }
        try {
            Cache cache = cm.getCache("auth:employeesByCode");
            if (cache != null) {
                cache.put(code, employee);
            }
        } catch (Exception ignored) {
            // Non-fatal
        }
    }

    private EmployeeDetails getCachedEmployee(String code) {
        CacheManager cm = cacheManagerProvider.getIfAvailable();
        if (cm == null) {
            return null;
        }
        try {
            Cache cache = cm.getCache("auth:employeesByCode");
            return cache != null ? cache.get(code, EmployeeDetails.class) : null;
        } catch (Exception ignored) {
            return null;
        }
    }
}
