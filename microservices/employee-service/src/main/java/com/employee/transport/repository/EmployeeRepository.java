
package com.employee.transport.repository;

import com.employee.transport.entity.Employee;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface EmployeeRepository
        extends JpaRepository<Employee, Long> {

            List<Employee> findByActiveTrue();
            List<Employee> findByActiveTrueAndPickupAreaId(Long pickupAreaId);
            Page<Employee> findAllBy(Pageable pageable);
            Optional<Employee> findByEmployeeCode(String employeeCode);
}
