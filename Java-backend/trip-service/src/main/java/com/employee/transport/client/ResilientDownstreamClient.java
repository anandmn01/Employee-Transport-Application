package com.employee.transport.client;

import com.employee.transport.dto.DriverResponse;
import com.employee.transport.dto.EmployeeResponse;
import com.employee.transport.dto.PickupAreaResponse;
import com.employee.transport.dto.VehicleResponse;
import com.employee.transport.exception.DownstreamServiceUnavailableException;
import feign.FeignException;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * Wraps synchronous OpenFeign calls with Resilience4j CircuitBreaker, Retry, and Bulkhead
 * policies plus Redis cache fallbacks for read-path graceful degradation.
 * Write-path mutations fail fast with HTTP 503 rather than saving unverified assignments.
 */
@Service
public class ResilientDownstreamClient {

    private static final Logger log = LoggerFactory.getLogger(ResilientDownstreamClient.class);

    private final EmployeeClient employeeClient;
    private final DriverClient driverClient;
    private final VehicleClient vehicleClient;
    private final PickupAreaClient pickupAreaClient;
    private final ObjectProvider<CacheManager> cacheManagerProvider;
    private final MeterRegistry meterRegistry;

    public ResilientDownstreamClient(
            EmployeeClient employeeClient,
            DriverClient driverClient,
            VehicleClient vehicleClient,
            PickupAreaClient pickupAreaClient,
            ObjectProvider<CacheManager> cacheManagerProvider,
            MeterRegistry meterRegistry) {
        this.employeeClient = employeeClient;
        this.driverClient = driverClient;
        this.vehicleClient = vehicleClient;
        this.pickupAreaClient = pickupAreaClient;
        this.cacheManagerProvider = cacheManagerProvider;
        this.meterRegistry = meterRegistry;
    }

    // ---- Driver Service Calls ----

    @CircuitBreaker(name = "driverService", fallbackMethod = "driverStrictFallback")
    @Retry(name = "driverService")
    @Bulkhead(name = "driverService")
    public DriverResponse getDriverForAssignment(Long driverId) {
        DriverResponse driver = driverClient.getDriverById(driverId);
        if (driver != null) {
            putCache("trips:driversById", driverId, driver);
        }
        return driver;
    }

    @CircuitBreaker(name = "driverService", fallbackMethod = "driverSafeFallback")
    @Retry(name = "driverService")
    @Bulkhead(name = "driverService")
    public DriverResponse getDriverByIdSafe(Long driverId) {
        DriverResponse driver = driverClient.getDriverById(driverId);
        if (driver != null) {
            putCache("trips:driversById", driverId, driver);
        }
        return driver;
    }

    @CircuitBreaker(name = "driverService", fallbackMethod = "driversByIdsSafeFallback")
    @Retry(name = "driverService")
    @Bulkhead(name = "driverService")
    public List<DriverResponse> getDriversByIdsSafe(List<Long> driverIds) {
        List<DriverResponse> drivers = driverClient.getDriversByIds(driverIds);
        if (drivers != null) {
            for (DriverResponse d : drivers) {
                if (d != null && d.getId() != null) {
                    putCache("trips:driversById", d.getId(), d);
                }
            }
        }
        return drivers != null ? drivers : List.of();
    }

    @CircuitBreaker(name = "driverService", fallbackMethod = "activeDriversSafeFallback")
    @Retry(name = "driverService")
    @Bulkhead(name = "driverService")
    public List<DriverResponse> getActiveDriversSafe() {
        List<DriverResponse> drivers = driverClient.getActiveDrivers();
        return drivers != null ? drivers : List.of();
    }

    private DriverResponse driverStrictFallback(Long driverId, Throwable ex) {
        if (ex instanceof FeignException.NotFound) {
            throw (FeignException.NotFound) ex;
        }
        recordFallback("driverService", "getDriverForAssignment", ex);
        throw new DownstreamServiceUnavailableException(
                "DRIVER-SERVICE",
                "Driver service is temporarily unavailable (" + reason(ex)
                        + "). Please retry shortly; no assignment changes were saved.",
                ex);
    }

    private DriverResponse driverSafeFallback(Long driverId, Throwable ex) {
        if (ex instanceof FeignException.NotFound) {
            return null;
        }
        recordFallback("driverService", "getDriverByIdSafe", ex);
        DriverResponse cached = getCache("trips:driversById", driverId, DriverResponse.class);
        if (cached != null) {
            return cached;
        }
        return new DriverResponse(
                driverId, "UNAVAILABLE", "Driver #" + driverId + " (service temporarily unavailable)",
                null, null, true);
    }

    private List<DriverResponse> driversByIdsSafeFallback(List<Long> driverIds, Throwable ex) {
        recordFallback("driverService", "getDriversByIdsSafe", ex);
        if (driverIds == null || driverIds.isEmpty()) {
            return List.of();
        }
        return driverIds.stream()
                .filter(Objects::nonNull)
                .map(id -> {
                    DriverResponse cached = getCache("trips:driversById", id, DriverResponse.class);
                    return cached != null ? cached : new DriverResponse(
                            id, "UNAVAILABLE", "Driver #" + id + " (unavailable)", null, null, true);
                })
                .toList();
    }

    private List<DriverResponse> activeDriversSafeFallback(Throwable ex) {
        recordFallback("driverService", "getActiveDriversSafe", ex);
        return List.of();
    }

    // ---- Vehicle Service Calls ----

    @CircuitBreaker(name = "vehicleService", fallbackMethod = "vehicleStrictFallback")
    @Retry(name = "vehicleService")
    @Bulkhead(name = "vehicleService")
    public VehicleResponse getVehicleForAssignment(Long vehicleId) {
        VehicleResponse vehicle = vehicleClient.getVehicleById(vehicleId);
        if (vehicle != null) {
            putCache("trips:vehiclesById", vehicleId, vehicle);
        }
        return vehicle;
    }

    @CircuitBreaker(name = "vehicleService", fallbackMethod = "vehicleSafeFallback")
    @Retry(name = "vehicleService")
    @Bulkhead(name = "vehicleService")
    public VehicleResponse getVehicleByIdSafe(Long vehicleId) {
        VehicleResponse vehicle = vehicleClient.getVehicleById(vehicleId);
        if (vehicle != null) {
            putCache("trips:vehiclesById", vehicleId, vehicle);
        }
        return vehicle;
    }

    @CircuitBreaker(name = "vehicleService", fallbackMethod = "vehiclesByIdsSafeFallback")
    @Retry(name = "vehicleService")
    @Bulkhead(name = "vehicleService")
    public List<VehicleResponse> getVehiclesByIdsSafe(List<Long> vehicleIds) {
        List<VehicleResponse> vehicles = vehicleClient.getVehiclesByIds(vehicleIds);
        if (vehicles != null) {
            for (VehicleResponse v : vehicles) {
                if (v != null && v.getId() != null) {
                    putCache("trips:vehiclesById", v.getId(), v);
                }
            }
        }
        return vehicles != null ? vehicles : List.of();
    }

    @CircuitBreaker(name = "vehicleService", fallbackMethod = "activeVehiclesSafeFallback")
    @Retry(name = "vehicleService")
    @Bulkhead(name = "vehicleService")
    @SuppressWarnings("unchecked")
    public List<VehicleResponse> getActiveVehiclesSafe() {
        List<VehicleResponse> vehicles = vehicleClient.getActiveVehicles();
        if (vehicles != null) {
            putCache("trips:activeVehicles", "all", vehicles);
            return vehicles;
        }
        return List.of();
    }

    private VehicleResponse vehicleStrictFallback(Long vehicleId, Throwable ex) {
        if (ex instanceof FeignException.NotFound) {
            throw (FeignException.NotFound) ex;
        }
        recordFallback("vehicleService", "getVehicleForAssignment", ex);
        throw new DownstreamServiceUnavailableException(
                "VEHICLE-SERVICE",
                "Vehicle service is temporarily unavailable (" + reason(ex)
                        + "). Please retry shortly; no assignment changes were saved.",
                ex);
    }

    private VehicleResponse vehicleSafeFallback(Long vehicleId, Throwable ex) {
        if (ex instanceof FeignException.NotFound) {
            return null;
        }
        recordFallback("vehicleService", "getVehicleByIdSafe", ex);
        VehicleResponse cached = getCache("trips:vehiclesById", vehicleId, VehicleResponse.class);
        if (cached != null) {
            return cached;
        }
        return new VehicleResponse(vehicleId, "UNAVAILABLE", "Vehicle #" + vehicleId, null, true);
    }

    private List<VehicleResponse> vehiclesByIdsSafeFallback(List<Long> vehicleIds, Throwable ex) {
        recordFallback("vehicleService", "getVehiclesByIdsSafe", ex);
        if (vehicleIds == null || vehicleIds.isEmpty()) {
            return List.of();
        }
        return vehicleIds.stream()
                .filter(Objects::nonNull)
                .map(id -> {
                    VehicleResponse cached = getCache("trips:vehiclesById", id, VehicleResponse.class);
                    return cached != null ? cached : new VehicleResponse(
                            id, "UNAVAILABLE", "Vehicle #" + id, null, true);
                })
                .toList();
    }

    @SuppressWarnings("unchecked")
    private List<VehicleResponse> activeVehiclesSafeFallback(Throwable ex) {
        recordFallback("vehicleService", "getActiveVehiclesSafe", ex);
        List<VehicleResponse> cached = getCache("trips:activeVehicles", "all", List.class);
        return cached != null ? cached : List.of();
    }

    // ---- Employee & PickupArea Service Calls ----

    @CircuitBreaker(name = "employeeService", fallbackMethod = "employeeByIdStrictFallback")
    @Retry(name = "employeeService")
    @Bulkhead(name = "employeeService")
    public EmployeeResponse getEmployeeByIdStrict(Long employeeId) {
        EmployeeResponse emp = employeeClient.getEmployeeById(employeeId);
        if (emp != null && emp.getEmployeeCode() != null) {
            putCache("trips:employeesByCode", emp.getEmployeeCode(), emp);
        }
        return emp;
    }

    @CircuitBreaker(name = "employeeService", fallbackMethod = "employeeByCodeFallback")
    @Retry(name = "employeeService")
    @Bulkhead(name = "employeeService")
    public EmployeeResponse getEmployeeByCode(String employeeCode) {
        EmployeeResponse emp = employeeClient.getEmployeeByCode(employeeCode);
        if (emp != null) {
            putCache("trips:employeesByCode", employeeCode, emp);
        }
        return emp;
    }

    @CircuitBreaker(name = "employeeService", fallbackMethod = "employeesByIdsStrictFallback")
    @Retry(name = "employeeService")
    @Bulkhead(name = "employeeService")
    public List<EmployeeResponse> getEmployeesByIdsStrict(List<Long> employeeIds) {
        List<EmployeeResponse> list = employeeClient.getEmployeesByIds(employeeIds);
        return list != null ? list : List.of();
    }

    @CircuitBreaker(name = "employeeService", fallbackMethod = "employeesByAreaFallback")
    @Retry(name = "employeeService")
    @Bulkhead(name = "employeeService")
    public List<EmployeeResponse> getActiveEmployeesByPickupArea(Long pickupAreaId) {
        List<EmployeeResponse> list = employeeClient.getActiveEmployeesByPickupArea(pickupAreaId);
        return list != null ? list : List.of();
    }

    @CircuitBreaker(name = "employeeService", fallbackMethod = "activeAreasFallback")
    @Retry(name = "employeeService")
    @Bulkhead(name = "employeeService")
    public List<PickupAreaResponse> getActivePickupAreas() {
        List<PickupAreaResponse> areas = pickupAreaClient.getActivePickupAreas();
        if (areas != null) {
            putCache("trips:activeAreas", "all", areas);
            return areas;
        }
        return List.of();
    }

    @CircuitBreaker(name = "employeeService", fallbackMethod = "areaStrictFallback")
    @Retry(name = "employeeService")
    @Bulkhead(name = "employeeService")
    public PickupAreaResponse getPickupAreaByIdStrict(Long areaId) {
        return pickupAreaClient.getPickupAreaById(areaId);
    }

    @CircuitBreaker(name = "employeeService", fallbackMethod = "areaSafeFallback")
    @Retry(name = "employeeService")
    @Bulkhead(name = "employeeService")
    public PickupAreaResponse getPickupAreaByIdSafe(Long areaId) {
        return pickupAreaClient.getPickupAreaById(areaId);
    }

    @CircuitBreaker(name = "employeeService", fallbackMethod = "areasByIdsSafeFallback")
    @Retry(name = "employeeService")
    @Bulkhead(name = "employeeService")
    public List<PickupAreaResponse> getPickupAreasByIdsSafe(List<Long> areaIds) {
        List<PickupAreaResponse> list = pickupAreaClient.getPickupAreasByIds(areaIds);
        return list != null ? list : List.of();
    }

    private EmployeeResponse employeeByIdStrictFallback(Long employeeId, Throwable ex) {
        if (ex instanceof FeignException.NotFound) {
            throw (FeignException.NotFound) ex;
        }
        recordFallback("employeeService", "getEmployeeByIdStrict", ex);
        throw new DownstreamServiceUnavailableException(
                "EMPLOYEE-SERVICE", "Employee service is temporarily unavailable.", ex);
    }

    private EmployeeResponse employeeByCodeFallback(String employeeCode, Throwable ex) {
        if (ex instanceof FeignException.NotFound) {
            throw (FeignException.NotFound) ex;
        }
        recordFallback("employeeService", "getEmployeeByCode", ex);
        EmployeeResponse cached = getCache("trips:employeesByCode", employeeCode, EmployeeResponse.class);
        if (cached != null) {
            return cached;
        }
        throw new DownstreamServiceUnavailableException(
                "EMPLOYEE-SERVICE", "Employee service is temporarily unavailable.", ex);
    }

    private List<EmployeeResponse> employeesByIdsStrictFallback(List<Long> ids, Throwable ex) {
        recordFallback("employeeService", "getEmployeesByIdsStrict", ex);
        throw new DownstreamServiceUnavailableException(
                "EMPLOYEE-SERVICE", "Employee service is temporarily unavailable.", ex);
    }

    private List<EmployeeResponse> employeesByAreaFallback(Long pickupAreaId, Throwable ex) {
        recordFallback("employeeService", "getActiveEmployeesByPickupArea", ex);
        throw new DownstreamServiceUnavailableException(
                "EMPLOYEE-SERVICE", "Employee service is temporarily unavailable.", ex);
    }

    @SuppressWarnings("unchecked")
    private List<PickupAreaResponse> activeAreasFallback(Throwable ex) {
        recordFallback("employeeService", "getActivePickupAreas", ex);
        List<PickupAreaResponse> cached = getCache("trips:activeAreas", "all", List.class);
        if (cached != null) {
            return cached;
        }
        throw new DownstreamServiceUnavailableException(
                "EMPLOYEE-SERVICE", "Employee service is temporarily unavailable.", ex);
    }

    private PickupAreaResponse areaStrictFallback(Long areaId, Throwable ex) {
        if (ex instanceof FeignException.NotFound) {
            throw (FeignException.NotFound) ex;
        }
        recordFallback("employeeService", "getPickupAreaByIdStrict", ex);
        throw new DownstreamServiceUnavailableException(
                "EMPLOYEE-SERVICE", "Employee service is temporarily unavailable.", ex);
    }

    private PickupAreaResponse areaSafeFallback(Long areaId, Throwable ex) {
        if (ex instanceof FeignException.NotFound) {
            return null;
        }
        recordFallback("employeeService", "getPickupAreaByIdSafe", ex);
        return new PickupAreaResponse(areaId, "ZONE-" + areaId, "Area #" + areaId, null, true);
    }

    private List<PickupAreaResponse> areasByIdsSafeFallback(List<Long> areaIds, Throwable ex) {
        recordFallback("employeeService", "getPickupAreasByIdsSafe", ex);
        if (areaIds == null || areaIds.isEmpty()) {
            return List.of();
        }
        return areaIds.stream()
                .filter(Objects::nonNull)
                .map(id -> new PickupAreaResponse(id, "ZONE-" + id, "Area #" + id, null, true))
                .toList();
    }

    // ---- Cache & Metric Helpers ----

    private void putCache(String cacheName, Object key, Object value) {
        CacheManager cm = cacheManagerProvider.getIfAvailable();
        if (cm == null) {
            return;
        }
        try {
            Cache cache = cm.getCache(cacheName);
            if (cache != null) {
                cache.put(key, value);
            }
        } catch (Exception ex) {
            log.debug("Cache snapshot write skipped for {}: {}", cacheName, ex.getMessage());
        }
    }

    private <T> T getCache(String cacheName, Object key, Class<T> type) {
        CacheManager cm = cacheManagerProvider.getIfAvailable();
        if (cm == null) {
            return null;
        }
        try {
            Cache cache = cm.getCache(cacheName);
            return cache != null ? cache.get(key, type) : null;
        } catch (Exception ex) {
            log.debug("Cache snapshot read skipped for {}: {}", cacheName, ex.getMessage());
            return null;
        }
    }

    private void recordFallback(String dependency, String operation, Throwable ex) {
        meterRegistry.counter("etms.resilience.fallback",
                "dependency", dependency,
                "operation", operation).increment();
        log.warn("Resilience4j fallback invoked for dependency={} operation={}: {}",
                dependency, operation, reason(ex));
    }

    private static String reason(Throwable ex) {
        return ex != null && ex.getMessage() != null ? ex.getClass().getSimpleName() : "circuit open";
    }
}
