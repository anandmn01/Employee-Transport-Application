package com.employee.transport.service;

import com.employee.transport.dto.EmployeeResponse;
import com.employee.transport.entity.Employee;
import com.employee.transport.entity.PickupArea;
import com.employee.transport.messaging.EmployeeOutboxPublisher;
import com.employee.transport.repository.EmployeeRepository;
import com.employee.transport.repository.PickupAreaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private PickupAreaRepository pickupAreaRepository;

    @Mock
    private EmployeeReadCache employeeReadCache;

    @Mock
    private EmployeeOutboxPublisher outboxPublisher;

    @InjectMocks
    private EmployeeService employeeService;

    @Test
    void saveEmployeeAttachesPickupAreaAndMapsResponse() {
        PickupArea area = new PickupArea();
        ReflectionTestUtils.setField(area, "id", 10L);
        area.setAreaCode("AREA-1");
        area.setAreaName("Sector 24");

        Employee employee = new Employee();
        employee.setEmployeeCode("EMP-101");
        employee.setFullName("Ananya");
        employee.setEmail("ananya@corp.com");
        employee.setPhone("9876543210");
        employee.setJoiningDate(LocalDate.of(2026, 1, 15));

        when(pickupAreaRepository.findById(10L)).thenReturn(Optional.of(area));
        when(employeeRepository.save(employee)).thenAnswer(inv -> {
            Employee saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 55L);
            return saved;
        });

        EmployeeResponse response = employeeService.saveEmployee(employee, 10L);

        assertEquals(55L, response.getId());
        assertEquals("EMP-101", response.getEmployeeCode());
        assertEquals(10L, response.getPickupAreaId());
        assertEquals("AREA-1", response.getPickupAreaCode());
        assertEquals("Sector 24", response.getPickupAreaName());
        verify(employeeReadCache).evictEmployeeCaches();
        verify(outboxPublisher).enqueue(eq("EMPLOYEE"), eq("55"), eq("EmployeeCreated"), eq("EMP-101"), anyMap());
    }

    @Test
    void getEmployeesPageRejectsUnsupportedSortField() {
        assertThrows(IllegalArgumentException.class,
                () -> employeeService.getEmployeesPage(0, 10, "password", "asc"));
        verifyNoInteractions(employeeRepository);
    }
}
