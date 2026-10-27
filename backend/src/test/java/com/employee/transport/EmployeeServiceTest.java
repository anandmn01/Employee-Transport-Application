
package com.employee.transport;

import com.employee.transport.repository.EmployeeRepository;
import com.employee.transport.repository.PickupAreaRepository;
import com.employee.transport.service.EmployeeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class EmployeeServiceTest {

    private EmployeeService employeeService;

    @BeforeEach
    void setUp() {
        EmployeeRepository employeeRepository =
                mock(EmployeeRepository.class);

        PickupAreaRepository pickupAreaRepository =
                mock(PickupAreaRepository.class);

        employeeService = new EmployeeService(
                employeeRepository,
                pickupAreaRepository
        );
    }

    @Test
    void negativePageNumberShouldBeRejected() {
        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> employeeService.getEmployeesPage(
                        -1, 5, "id", "asc")
        );

        assertEquals(
                "Page number must be zero or greater.",
                exception.getMessage()
        );
    }
    
@Test
void invalidPageSizeShouldBeRejected() {
    IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> employeeService.getEmployeesPage(
                    0, 101, "id", "asc")
    );

    assertEquals(
            "Page size must be between 1 and 100.",
            exception.getMessage()
    );
}

@Test
void invalidSortFieldShouldBeRejected() {
    IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> employeeService.getEmployeesPage(
                    0, 5, "password", "asc")
    );

    assertEquals(
            "Invalid sort field. Allowed fields: id, fullName, joiningDate, employeeCode.",
            exception.getMessage()
    );
}


@Test
void invalidSortDirectionShouldBeRejected() {
    IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> employeeService.getEmployeesPage(
                    0, 5, "id", "down")
    );

    assertEquals(
            "Invalid sort direction. Allowed values: asc, desc.",
            exception.getMessage()
    );
}

}
