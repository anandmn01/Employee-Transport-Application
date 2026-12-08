package com.employee.transport.repository;

import com.employee.transport.entity.PickupArea;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PickupAreaRepository
        extends JpaRepository<PickupArea, Long> {

    List<PickupArea> findByActiveTrue();
}
