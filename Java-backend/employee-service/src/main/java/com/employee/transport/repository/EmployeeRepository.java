
package com.employee.transport.repository;

import com.employee.transport.entity.Employee;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository
        extends JpaRepository<Employee, Long> {

    @Override
    @EntityGraph(attributePaths = "pickupArea")
    List<Employee> findAll();

    @Override
    @EntityGraph(attributePaths = "pickupArea")
    List<Employee> findAllById(Iterable<Long> ids);

    @EntityGraph(attributePaths = "pickupArea")
    List<Employee> findByActiveTrue();

    @EntityGraph(attributePaths = "pickupArea")
    List<Employee> findByActiveTrueAndPickupAreaId(Long pickupAreaId);

    @EntityGraph(attributePaths = "pickupArea")
    Page<Employee> findAllBy(Pageable pageable);

    @EntityGraph(attributePaths = "pickupArea")
    Optional<Employee> findByEmployeeCode(String employeeCode);
}
