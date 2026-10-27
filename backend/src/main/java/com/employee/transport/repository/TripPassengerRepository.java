
package com.employee.transport.repository;

import com.employee.transport.entity.TripPassenger;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TripPassengerRepository
        extends JpaRepository<TripPassenger, Long> {

    boolean existsByTripIdAndEmployeeId(
            Long tripId,
            Long employeeId
    );
    List<TripPassenger> findByTripId(Long tripId);
    boolean existsByEmployeeIdAndTripTripDateAndTripShiftAndTripDirection(
        Long employeeId,
        java.time.LocalDate tripDate,
        String shift,
        String direction);

    long countByTripId(Long tripId);
}
