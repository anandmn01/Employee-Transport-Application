package com.employee.transport.client;

import com.employee.transport.dto.DriverResponse;
import com.employee.transport.dto.EmployeeResponse;
import com.employee.transport.exception.DownstreamServiceUnavailableException;
import feign.FeignException;
import feign.Request;
import feign.RequestTemplate;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCache;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ResilientDownstreamClientTest {

    @Mock
    private EmployeeClient employeeClient;
    @Mock
    private DriverClient driverClient;
    @Mock
    private VehicleClient vehicleClient;
    @Mock
    private PickupAreaClient pickupAreaClient;
    @Mock
    private ObjectProvider<CacheManager> cacheManagerProvider;
    @Mock
    private CacheManager cacheManager;

    private ResilientDownstreamClient client;
    private Cache driverCache;
    private Cache employeeCache;

    @BeforeEach
    void setUp() {
        driverCache = new ConcurrentMapCache("trips:driversById");
        employeeCache = new ConcurrentMapCache("trips:employeesByCode");

        client = new ResilientDownstreamClient(
                employeeClient, driverClient, vehicleClient, pickupAreaClient,
                cacheManagerProvider, new SimpleMeterRegistry());
    }

    @Test
    void driverMutationFallbackFailsFastAndPreserves404() throws Throwable {
        Request dummyReq = Request.create(
                Request.HttpMethod.GET, "/api/drivers/20", Map.of(), null,
                StandardCharsets.UTF_8, new RequestTemplate());
        FeignException.NotFound notFound = new FeignException.NotFound(
                "not found", dummyReq, null, null);

        var method = ResilientDownstreamClient.class.getDeclaredMethod(
                "driverStrictFallback", Long.class, Throwable.class);
        method.setAccessible(true);

        var ex404 = assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> method.invoke(client, 20L, notFound));
        assertInstanceOf(FeignException.NotFound.class, ex404.getCause());

        var ex503 = assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> method.invoke(client, 20L, new RuntimeException("Connection refused")));
        assertInstanceOf(DownstreamServiceUnavailableException.class, ex503.getCause());
        assertTrue(ex503.getCause().getMessage().contains("no assignment changes were saved"));
    }

    @Test
    void readPathFallbackUsesCachedSnapshotOrPlaceholderWithoutFailingTripView() throws Throwable {
        when(cacheManagerProvider.getIfAvailable()).thenReturn(cacheManager);
        when(cacheManager.getCache("trips:driversById")).thenReturn(driverCache);
        driverCache.put(20L, new DriverResponse(
                20L, "DRV-20", "Cached Rahul", "9876543210", "DL1", true));

        var listFallback = ResilientDownstreamClient.class.getDeclaredMethod(
                "driversByIdsSafeFallback", List.class, Throwable.class);
        listFallback.setAccessible(true);

        @SuppressWarnings("unchecked")
        List<DriverResponse> degraded = (List<DriverResponse>) listFallback.invoke(
                client, List.of(20L, 99L), new RuntimeException("timeout"));

        assertEquals(2, degraded.size());
        assertEquals("Cached Rahul", degraded.get(0).getFullName());
        assertEquals("UNAVAILABLE", degraded.get(1).getDriverCode());
    }

    @Test
    void employeeCodeFallbackServesCachedProfileWhenEmployeeServiceDown() throws Throwable {
        when(cacheManagerProvider.getIfAvailable()).thenReturn(cacheManager);
        when(cacheManager.getCache("trips:employeesByCode")).thenReturn(employeeCache);
        EmployeeResponse cachedEmp = new EmployeeResponse(
                10L, "EMP-10", "Ananya", "a@corp.com", "9999999999",
                1L, "Z1", "Zone 1", true, LocalDate.of(2026, 1, 1));
        employeeCache.put("EMP-10", cachedEmp);

        var empFallback = ResilientDownstreamClient.class.getDeclaredMethod(
                "employeeByCodeFallback", String.class, Throwable.class);
        empFallback.setAccessible(true);

        EmployeeResponse result = (EmployeeResponse) empFallback.invoke(
                client, "EMP-10", new RuntimeException("timeout"));
        assertEquals(10L, result.getId());
        assertEquals("EMP-10", result.getEmployeeCode());
    }
}
