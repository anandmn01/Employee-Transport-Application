package com.employee.transport.service;

import com.employee.transport.dto.EmployeeResponse;
import com.employee.transport.entity.Employee;
import com.employee.transport.entity.PickupArea;
import com.employee.transport.repository.EmployeeRepository;
import com.employee.transport.repository.PickupAreaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final PickupAreaRepository pickupAreaRepository;

    @Transactional(readOnly = true)
    public List<EmployeeResponse> getAllEmployees() {
        return employeeRepository.findAll()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<EmployeeResponse> getEmployeesPage(
            int page, int size, String sortBy, String direction) {

        if (page < 0) {
            throw new IllegalArgumentException(
                    "Page number must be zero or greater.");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and 100.");
        }
        if (!List.of("id", "fullName", "joiningDate", "employeeCode")
                .contains(sortBy)) {
            throw new IllegalArgumentException(
                    "Invalid sort field. Allowed fields: id, fullName, joiningDate, employeeCode.");
        }
        if (direction == null
                || (!"asc".equalsIgnoreCase(direction)
                && !"desc".equalsIgnoreCase(direction))) {
            throw new IllegalArgumentException(
                    "Invalid sort direction. Allowed values: asc, desc.");
        }

        Sort.Direction sortDirection = "desc".equalsIgnoreCase(direction)
                ? Sort.Direction.DESC
                : Sort.Direction.ASC;

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(sortDirection, sortBy)
        );

        return employeeRepository.findAllBy(pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public List<EmployeeResponse> getActiveEmployees() {
        return employeeRepository.findByActiveTrue()
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EmployeeResponse> getActiveEmployeesByPickupArea(
            Long pickupAreaId) {
        return employeeRepository
                .findByActiveTrueAndPickupAreaId(pickupAreaId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EmployeeResponse> getEmployeesByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return employeeRepository.findAllById(ids)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<EmployeeResponse> getEmployeeById(Long id) {
        return employeeRepository.findById(id)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Optional<EmployeeResponse> getEmployeeByEmployeeCode(
            String employeeCode) {
        return employeeRepository.findByEmployeeCode(employeeCode)
                .map(this::toResponse);
    }

    @Transactional
    public EmployeeResponse saveEmployee(Employee employee, Long pickupAreaId) {
        PickupArea pickupArea = pickupAreaRepository.findById(pickupAreaId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Pickup area not found with ID: " + pickupAreaId));

        employee.setPickupArea(pickupArea);
        Employee savedEmployee = employeeRepository.save(employee);
        return toResponse(savedEmployee);
    }

    @Transactional
    public EmployeeResponse updateEmployee(
            Long id,
            Employee updatedEmployee,
            Long pickupAreaId) {
        Employee existingEmployee = employeeRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Employee not found with ID: " + id));

        PickupArea pickupArea = pickupAreaRepository.findById(pickupAreaId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Pickup area not found with ID: " + pickupAreaId));

        existingEmployee.setEmployeeCode(updatedEmployee.getEmployeeCode());
        existingEmployee.setFullName(updatedEmployee.getFullName());
        existingEmployee.setEmail(updatedEmployee.getEmail());
        existingEmployee.setPhone(updatedEmployee.getPhone());
        existingEmployee.setJoiningDate(updatedEmployee.getJoiningDate());
        existingEmployee.setPickupArea(pickupArea);

        Employee savedEmployee = employeeRepository.save(existingEmployee);
        return toResponse(savedEmployee);
    }

    @Transactional
    public EmployeeResponse deactivateEmployee(Long id) {
        return setEmployeeActive(id, false);
    }

    @Transactional
    public EmployeeResponse reactivateEmployee(Long id) {
        return setEmployeeActive(id, true);
    }

    private EmployeeResponse setEmployeeActive(Long id, boolean active) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Employee not found with ID: " + id));

        employee.setActive(active);
        Employee savedEmployee = employeeRepository.save(employee);
        return toResponse(savedEmployee);
    }

    private EmployeeResponse toResponse(Employee employee) {
        return new EmployeeResponse(
                employee.getId(),
                employee.getEmployeeCode(),
                employee.getFullName(),
                employee.getEmail(),
                employee.getPhone(),
                employee.getPickupArea().getId(),
                employee.getPickupArea().getAreaCode(),
                employee.getPickupArea().getAreaName(),
                employee.isActive(),
                employee.getJoiningDate()
        );
    }
}
