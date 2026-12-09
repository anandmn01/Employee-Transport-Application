package com.employee.transport.controller;

import com.employee.transport.entity.Vehicle;
import com.employee.transport.exception.GlobalExceptionHandler;
import com.employee.transport.service.VehicleService;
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
class VehicleControllerTest {

    @Mock
    private VehicleService vehicleService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new VehicleController(vehicleService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void createAndUpdateVehicleReturn200WhenValid() throws Exception {
        Vehicle saved = buildVehicle(1L, "KA01AB1234", "Sedan", 4, true);
        when(vehicleService.saveVehicle(any(Vehicle.class))).thenReturn(saved);

        mockMvc.perform(post("/api/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "vehicleNumber": "KA01AB1234",
                              "vehicleType": "Sedan",
                              "capacity": 4
                            }
                            """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.vehicleNumber").value("KA01AB1234"))
                .andExpect(jsonPath("$.capacity").value(4));

        Vehicle updated = buildVehicle(1L, "KA01AB1234", "SUV", 6, true);
        when(vehicleService.updateVehicle(eq(1L), any(Vehicle.class))).thenReturn(updated);

        mockMvc.perform(put("/api/vehicles/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "vehicleNumber": "KA01AB1234",
                              "vehicleType": "SUV",
                              "capacity": 6
                            }
                            """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleType").value("SUV"))
                .andExpect(jsonPath("$.capacity").value(6));
    }

    @Test
    void deactivateAndReactivateVehicleReturnUpdatedStatus() throws Exception {
        when(vehicleService.deactivateVehicle(1L))
                .thenReturn(buildVehicle(1L, "KA01AB1234", "Sedan", 4, false));
        when(vehicleService.reactivateVehicle(1L))
                .thenReturn(buildVehicle(1L, "KA01AB1234", "Sedan", 4, true));

        mockMvc.perform(patch("/api/vehicles/1/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(patch("/api/vehicles/1/reactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void vehicleCapacityAndDuplicateValidationReturnStructuredErrors() throws Exception {
        mockMvc.perform(post("/api/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "vehicleNumber": "KA01AB1234",
                              "vehicleType": "Sedan",
                              "capacity": 0
                            }
                            """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.capacity").exists());

        mockMvc.perform(put("/api/vehicles/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "vehicleNumber": "",
                              "vehicleType": "",
                              "capacity": null
                            }
                            """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.vehicleNumber").exists())
                .andExpect(jsonPath("$.fieldErrors.vehicleType").exists())
                .andExpect(jsonPath("$.fieldErrors.capacity").exists());

        when(vehicleService.saveVehicle(any(Vehicle.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate vehicle_number"));

        mockMvc.perform(post("/api/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "vehicleNumber": "KA01AB1234",
                              "vehicleType": "Sedan",
                              "capacity": 4
                            }
                            """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message")
                        .value("Vehicle number already exists or violates a database constraint."));
    }

    @Test
    void notFoundAndInvalidRequestsReturnStructuredErrors() throws Exception {
        when(vehicleService.getVehicleById(999L)).thenReturn(Optional.empty());
        when(vehicleService.deactivateVehicle(999L))
                .thenThrow(new IllegalArgumentException("Vehicle not found with ID: 999"));

        mockMvc.perform(get("/api/vehicles/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Vehicle not found with ID: 999"));

        mockMvc.perform(patch("/api/vehicles/999/deactivate"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(get("/api/vehicles/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(post("/api/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Invalid JSON request body."));
    }

    private Vehicle buildVehicle(
            Long id, String number, String type, Integer capacity, boolean active) {
        Vehicle v = new Vehicle();
        ReflectionTestUtils.setField(v, "id", id);
        v.setVehicleNumber(number);
        v.setVehicleType(type);
        v.setCapacity(capacity);
        v.setActive(active);
        return v;
    }
}
