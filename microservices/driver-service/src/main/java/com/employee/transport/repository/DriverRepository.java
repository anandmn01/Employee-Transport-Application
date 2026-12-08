
package com.employee.transport.repository;

import com.employee.transport.entity.Driver;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DriverRepository extends JpaRepository<Driver, Long> {

    Optional<Driver> findByDriverCode(String driverCode);

    Optional<Driver> findByLicenseNumber(String licenseNumber);

    List<Driver> findByActiveTrue();
}
