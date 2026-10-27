
package com.employee.transport.controller;

import com.employee.transport.entity.Vehicle;
import com.employee.transport.service.VehicleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(VehicleController.class)
class VehicleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private VehicleService vehicleService;

    private Vehicle createVehicle() {
        Vehicle vehicle = new Vehicle();
        vehicle.setVehicleNumber("HR26TEST01");
        vehicle.setVehicleType("SUV");
        vehicle.setCapacity(5);
        vehicle.setActive(true);
        return vehicle;
    }

    @Test
    void getAllVehiclesShouldReturn200() throws Exception {
        when(vehicleService.getAllVehicles())
                .thenReturn(List.of(createVehicle()));

        mockMvc.perform(get("/api/vehicles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].vehicleNumber")
                        .value("HR26TEST01"));
    }

    @Test
    void getActiveVehiclesShouldReturn200() throws Exception {
        when(vehicleService.getActiveVehicles())
                .thenReturn(List.of(createVehicle()));

        mockMvc.perform(get("/api/vehicles/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].active").value(true));
    }

    @Test
    void getVehicleByIdWhenFoundShouldReturn200() throws Exception {
        when(vehicleService.getVehicleById(1L))
                .thenReturn(Optional.of(createVehicle()));

        mockMvc.perform(get("/api/vehicles/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleType").value("SUV"));
    }

    @Test
    void getVehicleByIdWhenNotFoundShouldReturn404() throws Exception {
        when(vehicleService.getVehicleById(999L))
                .thenReturn(Optional.empty());

        mockMvc.perform(get("/api/vehicles/999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void createVehicleWithValidDataShouldReturn200() throws Exception {
        Vehicle vehicle = createVehicle();
        when(vehicleService.saveVehicle(any(Vehicle.class)))
                .thenReturn(vehicle);

        mockMvc.perform(post("/api/vehicles")
                        .contentType("application/json")
                        .content("""
                                {
                                  "vehicleNumber": "HR26TEST01",
                                  "vehicleType": "SUV",
                                  "capacity": 5
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleNumber")
                        .value("HR26TEST01"));
    }

    @Test
    void createVehicleWithZeroCapacityShouldReturn400()
            throws Exception {
        mockMvc.perform(post("/api/vehicles")
                        .contentType("application/json")
                        .content("""
                                {
                                  "vehicleNumber": "HR26TEST02",
                                  "vehicleType": "SUV",
                                  "capacity": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.capacity")
                        .value("Vehicle capacity must be at least 1"));
    }

    @Test
    void createVehicleWithEmptyVehicleTypeShouldReturn400()
            throws Exception {
        mockMvc.perform(post("/api/vehicles")
                        .contentType("application/json")
                        .content("""
                                {
                                  "vehicleNumber": "HR26TEST03",
                                  "vehicleType": "",
                                  "capacity": 5
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.vehicleType")
                        .value("Vehicle type is required"));
    }

    @Test
    void updateVehicleWithValidDataShouldReturn200() throws Exception {
        Vehicle vehicle = createVehicle();
        when(vehicleService.updateVehicle(
                org.mockito.ArgumentMatchers.eq(1L),
                any(Vehicle.class)))
                .thenReturn(vehicle);

        mockMvc.perform(put("/api/vehicles/1")
                        .contentType("application/json")
                        .content("""
                                {
                                  "vehicleNumber": "HR26TEST01",
                                  "vehicleType": "SUV",
                                  "capacity": 5
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(5));
    }

    @Test
    void deactivateVehicleShouldReturn200() throws Exception {
        Vehicle vehicle = createVehicle();
        vehicle.setActive(false);
        when(vehicleService.deactivateVehicle(1L))
                .thenReturn(vehicle);

        mockMvc.perform(patch("/api/vehicles/1/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void reactivateVehicleShouldReturn200() throws Exception {
        Vehicle vehicle = createVehicle();
        when(vehicleService.reactivateVehicle(1L))
                .thenReturn(vehicle);

        mockMvc.perform(patch("/api/vehicles/1/reactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }
}
