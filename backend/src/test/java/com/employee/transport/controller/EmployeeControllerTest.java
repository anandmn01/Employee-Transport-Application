
package com.employee.transport.controller;

import com.employee.transport.dto.EmployeeResponse;
import com.employee.transport.service.EmployeeService;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


@WebMvcTest(EmployeeController.class)
class EmployeeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EmployeeService employeeService;

    @Test
    void getAllEmployeesShouldReturn200() throws Exception {
        when(employeeService.getAllEmployees()).thenReturn(List.of());

        mockMvc.perform(get("/api/employees"))
                .andExpect(status().isOk());

        verify(employeeService).getAllEmployees();
    }

    
@Test
void getEmployeeByIdWhenFoundShouldReturn200() throws Exception {
    EmployeeResponse employee = new EmployeeResponse(
        1L,
        "EMP-TEST-001",
        "Test Employee",
        "test.employee@example.com",
        "9999999999",
        1L,
        "TEST-AREA-01",
        "Test Pickup Area",
        true,
        java.time.LocalDate.of(2026, 10, 25)
);

    when(employeeService.getEmployeeById(1L))
            .thenReturn(Optional.of(employee));

    mockMvc.perform(get("/api/employees/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(1))
            .andExpect(jsonPath("$.employeeCode").value("EMP-TEST-001"))
            .andExpect(jsonPath("$.fullName").value("Test Employee"));
}

@Test
void getEmployeeByIdWhenNotFoundShouldReturn404() throws Exception {
    when(employeeService.getEmployeeById(9999L))
            .thenReturn(Optional.empty());

    mockMvc.perform(get("/api/employees/9999"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.error")
                    .value("Employee not found with ID: 9999"));
}


@Test
void createEmployeeWithInvalidDataShouldReturn400() throws Exception {
    String invalidRequest = """
            {
                "employeeCode": "",
                "fullName": "",
                "email": "not-an-email",
                "phone": "123",
                "pickupAreaId": 1,
                "joiningDate": "2026-10-20"
            }
            """;

    mockMvc.perform(post("/api/employees")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(invalidRequest))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.employeeCode").exists())
            .andExpect(jsonPath("$.fullName").exists())
            .andExpect(jsonPath("$.email").exists())
            .andExpect(jsonPath("$.phone").exists());
}


}
