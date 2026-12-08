package com.employee.transport.controller;

import com.employee.transport.dto.EmployeeCreateRequest;
import com.employee.transport.dto.EmployeeResponse;
import com.employee.transport.entity.Employee;
import com.employee.transport.service.EmployeeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/employees")
@RequiredArgsConstructor
public class EmployeeController {

    private final EmployeeService employeeService;

    @GetMapping("/me")
    public ResponseEntity<EmployeeResponse> getMyProfile(
            Authentication authentication) {
        String employeeCode = authentication.getName();
        EmployeeResponse employee = employeeService
                .getEmployeeByEmployeeCode(employeeCode)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Employee not found with code: " + employeeCode));
        return ResponseEntity.ok(employee);
    }

    @GetMapping
    public ResponseEntity<List<EmployeeResponse>> getAllEmployees() {
        return ResponseEntity.ok(employeeService.getAllEmployees());
    }

    @GetMapping("/page")
    public ResponseEntity<Page<EmployeeResponse>> getEmployeesPage(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "5") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "asc") String direction) {
        return ResponseEntity.ok(
                employeeService.getEmployeesPage(page, size, sortBy, direction));
    }

    @GetMapping("/active")
    public ResponseEntity<List<EmployeeResponse>> getActiveEmployees() {
        return ResponseEntity.ok(employeeService.getActiveEmployees());
    }

    @GetMapping("/by-ids")
    public ResponseEntity<List<EmployeeResponse>> getEmployeesByIds(
            @RequestParam List<Long> ids) {
        return ResponseEntity.ok(employeeService.getEmployeesByIds(ids));
    }

    @GetMapping("/{id}")
    public ResponseEntity<EmployeeResponse> getEmployeeById(@PathVariable Long id) {
        EmployeeResponse employee = employeeService.getEmployeeById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Employee not found with ID: " + id));
        return ResponseEntity.ok(employee);
    }

    @GetMapping("/code/{employeeCode}")
    public ResponseEntity<EmployeeResponse> getEmployeeByCode(
            @PathVariable String employeeCode) {
        EmployeeResponse employee = employeeService
                .getEmployeeByEmployeeCode(employeeCode)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Employee not found with code: " + employeeCode));
        return ResponseEntity.ok(employee);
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

        return ResponseEntity.ok(
                employeeService.saveEmployee(employee, request.getPickupAreaId()));
    }

    @PutMapping("/{id}")
    public ResponseEntity<EmployeeResponse> updateEmployee(
            @PathVariable Long id,
            @Valid @RequestBody EmployeeCreateRequest request) {
        Employee employee = new Employee();
        employee.setEmployeeCode(request.getEmployeeCode());
        employee.setFullName(request.getFullName());
        employee.setEmail(request.getEmail());
        employee.setPhone(request.getPhone());
        employee.setJoiningDate(request.getJoiningDate());

        return ResponseEntity.ok(
                employeeService.updateEmployee(id, employee, request.getPickupAreaId()));
    }

    @PatchMapping("/{id}/deactivate")
    public ResponseEntity<EmployeeResponse> deactivateEmployee(
            @PathVariable Long id) {
        return ResponseEntity.ok(employeeService.deactivateEmployee(id));
    }

    @PatchMapping("/{id}/reactivate")
    public ResponseEntity<EmployeeResponse> reactivateEmployee(
            @PathVariable Long id) {
        return ResponseEntity.ok(employeeService.reactivateEmployee(id));
    }

    @GetMapping("/active/pickup-area/{pickupAreaId}")
    public ResponseEntity<List<EmployeeResponse>> getActiveEmployeesByPickupArea(
            @PathVariable Long pickupAreaId) {
        return ResponseEntity.ok(
                employeeService.getActiveEmployeesByPickupArea(pickupAreaId));
    }
}
