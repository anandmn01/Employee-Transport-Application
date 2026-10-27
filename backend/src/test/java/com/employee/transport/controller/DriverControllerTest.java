
package com.employee.transport.controller;

import com.employee.transport.entity.Driver;
import com.employee.transport.service.DriverService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.http.MediaType;

import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@WebMvcTest(DriverController.class)
class DriverControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DriverService driverService;

    @Test
    void getAllDriversShouldReturn200() throws Exception {
        when(driverService.getAllDrivers()).thenReturn(List.of());

        mockMvc.perform(get("/api/drivers"))
                .andExpect(status().isOk());

        verify(driverService).getAllDrivers();
    }

    @Test
    void getDriverByIdWhenFoundShouldReturn200() throws Exception {
        Driver driver = new Driver();
        driver.setDriverCode("DRV001");
        driver.setFullName("Rahul Sharma");
        driver.setPhone("9876543210");
        driver.setLicenseNumber("DL1234567890");
        driver.setActive(true);

        when(driverService.getDriverById(1L))
                .thenReturn(Optional.of(driver));

        mockMvc.perform(get("/api/drivers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.driverCode").value("DRV001"))
                .andExpect(jsonPath("$.fullName").value("Rahul Sharma"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void getDriverByIdWhenNotFoundShouldReturn404() throws Exception {
        when(driverService.getDriverById(9999L))
                .thenReturn(Optional.empty());

        mockMvc.perform(get("/api/drivers/9999"))
                .andExpect(status().isNotFound());
    }

    
@Test
void createDriverWithValidDataShouldReturn200() throws Exception {
    Driver savedDriver = new Driver();
    savedDriver.setDriverCode("DRV003");
    savedDriver.setFullName("Neha Singh");
    savedDriver.setPhone("9876543210");
    savedDriver.setLicenseNumber("DL3334445556");
    savedDriver.setActive(true);

    when(driverService.saveDriver(any(Driver.class)))
            .thenReturn(savedDriver);

    String requestBody = """
            {
                "driverCode": "DRV003",
                "fullName": "Neha Singh",
                "phone": "9876543210",
                "licenseNumber": "DL3334445556"
            }
            """;

    mockMvc.perform(post("/api/drivers")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.driverCode").value("DRV003"))
            .andExpect(jsonPath("$.fullName").value("Neha Singh"));

    verify(driverService).saveDriver(any(Driver.class));
}


@Test
void createDriverWithInvalidPhoneShouldReturn400() throws Exception {
    String invalidRequest = """
            {
                "driverCode": "DRV004",
                "fullName": "Test Driver",
                "phone": "123",
                "licenseNumber": "DL4445556667"
            }
            """;

    mockMvc.perform(post("/api/drivers")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(invalidRequest))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.phone")
                    .value("Phone number must contain exactly 10 digits"));
}


@Test
void updateDriverWithInvalidPhoneShouldReturn400() throws Exception {
    String invalidRequest = """
            {
                "driverCode": "DRV001",
                "fullName": "Rahul Sharma",
                "phone": "123",
                "licenseNumber": "DL1234567890"
            }
            """;

    mockMvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .put("/api/drivers/1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(invalidRequest))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.phone")
                    .value("Phone number must contain exactly 10 digits"));
}


@Test
void updateDriverWithValidDataShouldReturn200() throws Exception {
    Driver updatedDriver = new Driver();
    updatedDriver.setDriverCode("DRV001");
    updatedDriver.setFullName("Rahul Sharma Updated");
    updatedDriver.setPhone("9876543210");
    updatedDriver.setLicenseNumber("DL1234567890");
    updatedDriver.setActive(true);

    when(driverService.updateDriver(
            org.mockito.ArgumentMatchers.eq(1L),
            any(Driver.class)))
            .thenReturn(updatedDriver);

    String requestBody = """
            {
                "driverCode": "DRV001",
                "fullName": "Rahul Sharma Updated",
                "phone": "9876543210",
                "licenseNumber": "DL1234567890"
            }
            """;

    mockMvc.perform(
            org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .put("/api/drivers/1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.driverCode").value("DRV001"))
            .andExpect(jsonPath("$.fullName")
                    .value("Rahul Sharma Updated"));

    verify(driverService).updateDriver(
            org.mockito.ArgumentMatchers.eq(1L),
            any(Driver.class));
}


}
