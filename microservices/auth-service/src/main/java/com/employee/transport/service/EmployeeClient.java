
package com.employee.transport.service;

import com.employee.transport.dto.EmployeeDetails;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.Optional;

@Component
public class EmployeeClient {

    private final RestClient restClient;

    public EmployeeClient(
            @Value("${services.employee.base-url:http://localhost:8082}")
            String employeeServiceUrl,

            @Value("${security.internal.secret}")
            String internalSecret) {

        this.restClient = RestClient.builder()
                .baseUrl(employeeServiceUrl)
                .defaultHeader(
                        "X-Internal-Service-Token",
                        internalSecret
                )
                .build();
    }

    public Optional<EmployeeDetails> findByEmployeeCode(
            String employeeCode) {

        try {
            EmployeeDetails employee = restClient.get()
                    .uri("/api/employees/code/{employeeCode}", employeeCode)
                    .retrieve()
                    .body(EmployeeDetails.class);

            return Optional.ofNullable(employee);

        } catch (HttpClientErrorException.NotFound exception) {
            return Optional.empty();
        }
    }
}
