package com.employee.transport.controller;

import com.employee.transport.entity.Driver;
import com.employee.transport.exception.GlobalExceptionHandler;
import com.employee.transport.service.DriverService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class DriverControllerTest {

    @Mock
    private DriverService driverService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new DriverController(driverService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createAndUpdateDriverReturn200WhenValid() throws Exception {
        Driver saved = buildDriver(1L, "DRV-101", "Rahul Verma", "9876543210", "DL-1234", true);
        when(driverService.saveDriver(any(Driver.class))).thenReturn(saved);

        mockMvc.perform(post("/api/drivers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "driverCode": "DRV-101",
                              "fullName": "Rahul Verma",
                              "phone": "9876543210",
                              "licenseNumber": "DL-1234"
                            }
                            """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.driverCode").value("DRV-101"))
                .andExpect(jsonPath("$.active").value(true));

        Driver updated = buildDriver(1L, "DRV-101", "Rahul Kumar", "9999988888", "DL-5678", true);
        when(driverService.updateDriver(eq(1L), any(Driver.class))).thenReturn(updated);

        mockMvc.perform(put("/api/drivers/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "driverCode": "DRV-101",
                              "fullName": "Rahul Kumar",
                              "phone": "9999988888",
                              "licenseNumber": "DL-5678"
                            }
                            """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Rahul Kumar"))
                .andExpect(jsonPath("$.licenseNumber").value("DL-5678"));
    }

    @Test
    void deactivateAndReactivateDriverReturnUpdatedStatus() throws Exception {
        when(driverService.deactivateDriver(1L))
                .thenReturn(buildDriver(1L, "DRV-101", "Rahul", "9876543210", "DL-1", false));
        when(driverService.reactivateDriver(1L))
                .thenReturn(buildDriver(1L, "DRV-101", "Rahul", "9876543210", "DL-1", true));

        mockMvc.perform(patch("/api/drivers/1/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(patch("/api/drivers/1/reactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void createDriverRejectsInvalidFieldsAndDuplicateIdentifiers() throws Exception {
        mockMvc.perform(post("/api/drivers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "driverCode": "",
                              "fullName": "Rahul",
                              "phone": "12345",
                              "licenseNumber": "DL-1"
                            }
                            """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.driverCode").exists())
                .andExpect(jsonPath("$.fieldErrors.phone").exists());

        when(driverService.saveDriver(any(Driver.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        mockMvc.perform(post("/api/drivers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "driverCode": "DRV-101",
                              "fullName": "Rahul",
                              "phone": "9876543210",
                              "licenseNumber": "DL-1"
                            }
                            """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Driver code or license number already exists."));
    }

    @Test
    void notFoundAndMalformedRequestsReturnStructuredErrors() throws Exception {
        when(driverService.getDriverById(999L)).thenReturn(Optional.empty());
        when(driverService.updateDriver(eq(999L), any(Driver.class)))
                .thenThrow(new IllegalArgumentException("Driver not found with ID: 999"));

        mockMvc.perform(get("/api/drivers/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Driver not found with ID: 999"));

        mockMvc.perform(put("/api/drivers/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "driverCode": "DRV-999",
                              "fullName": "Ghost",
                              "phone": "9876543210",
                              "licenseNumber": "DL-999"
                            }
                            """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(get("/api/drivers/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(post("/api/drivers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid JSON request body."));
    }

    private Driver buildDriver(
            Long id, String code, String name, String phone, String license, boolean active) {
        Driver d = new Driver();
        ReflectionTestUtils.setField(d, "id", id);
        d.setDriverCode(code);
        d.setFullName(name);
        d.setPhone(phone);
        d.setLicenseNumber(license);
        d.setActive(active);
        return d;
    }
}
