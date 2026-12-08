
package com.employee.transport.controller;
import org.springframework.data.domain.Page;

import com.employee.transport.dto.EmployeeResponse;
import com.employee.transport.entity.Employee;
import com.employee.transport.service.EmployeeService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.employee.transport.dto.EmployeeCreateRequest;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.RequestParam;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import java.util.List;

@RestController
@RequestMapping("/api/employees")
@RequiredArgsConstructor
public class EmployeeController {

    private final EmployeeService employeeService;

    @GetMapping
    public ResponseEntity<List<EmployeeResponse>> getAllEmployees() {
        return ResponseEntity.ok(
                employeeService.getAllEmployees()
        );
    }

    

@GetMapping("/page")
public ResponseEntity<Page<EmployeeResponse>> getEmployeesPage(
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "5") int size,
        @RequestParam(defaultValue = "id") String sortBy,
        @RequestParam(defaultValue = "asc") String direction) {

    return ResponseEntity.ok(
            employeeService.getEmployeesPage(
                    page, size, sortBy, direction)
    );
}



    
@GetMapping("/active")
public ResponseEntity<List<EmployeeResponse>> getActiveEmployees() {
    return ResponseEntity.ok(
            employeeService.getActiveEmployees()
    );
}


    
@GetMapping("/{id}")
public ResponseEntity<?> getEmployeeById(@PathVariable Long id) {

    return employeeService.getEmployeeById(id)
            .<ResponseEntity<?>>map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity
                    .status(404)
                    .body(java.util.Map.of(
                            "error", "Employee not found with ID: " + id
                    )));
}

@GetMapping("/code/{employeeCode}")
public ResponseEntity<?> getEmployeeByCode(
        @PathVariable String employeeCode) {

    return employeeService.getEmployeeByEmployeeCode(employeeCode)
            .<ResponseEntity<?>>map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity
                    .status(404)
                    .body(java.util.Map.of(
                            "error", "Employee not found with code: " + employeeCode
                    )));
}
    @PostMapping
public ResponseEntity<EmployeeResponse> createEmployee(
        @Valid @RequestBody EmployeeCreateRequest request) {

    Employee employee = new Employee();
    employee.setEmployeeCode(request.getEmployeeCode());
    employee.setFullName(request.getFullName());
    employee.setEmail(request.getEmail());
    employee.setPhone(request.getPhone());
    employee.setJoiningDate(request.getJoiningDate());

    EmployeeResponse savedEmployee =
            employeeService.saveEmployee(employee, request.getPickupAreaId());

    return ResponseEntity.ok(savedEmployee);
}


@PutMapping("/{id}")
public ResponseEntity<?> updateEmployee(
        @PathVariable Long id,
        @Valid @RequestBody EmployeeCreateRequest request) {

    Employee employee = new Employee();
    employee.setEmployeeCode(request.getEmployeeCode());
    employee.setFullName(request.getFullName());
    employee.setEmail(request.getEmail());
    employee.setPhone(request.getPhone());
    employee.setJoiningDate(request.getJoiningDate());

    EmployeeResponse updatedEmployee = employeeService.updateEmployee(
            id, employee, request.getPickupAreaId());

    return ResponseEntity.ok(updatedEmployee);
}


@PatchMapping("/{id}/deactivate")
public ResponseEntity<EmployeeResponse> deactivateEmployee(
        @PathVariable Long id) {

    return ResponseEntity.ok(
            employeeService.deactivateEmployee(id)
    );
}


@PatchMapping("/{id}/reactivate")
public ResponseEntity<EmployeeResponse> reactivateEmployee(
        @PathVariable Long id) {

    return ResponseEntity.ok(
            employeeService.reactivateEmployee(id)
    );
}

@GetMapping("/active/pickup-area/{pickupAreaId}")
public ResponseEntity<List<EmployeeResponse>> getActiveEmployeesByPickupArea(
        @PathVariable Long pickupAreaId) {

    List<EmployeeResponse> employees =
            employeeService.getActiveEmployees()
                    .stream()
                    .filter(employee ->
                            pickupAreaId.equals(employee.getPickupAreaId()))
                    .toList();

    return ResponseEntity.ok(employees);
}

}
