
package com.employee.transport.repository;

import com.employee.transport.entity.PickupArea;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PickupAreaRepository
        extends JpaRepository<PickupArea, Long> {
}