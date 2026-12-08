
package com.employee.transport.repository;

import com.employee.transport.entity.TripPassenger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface TripPassengerRepository
        extends JpaRepository<TripPassenger, Long> {

    boolean existsByTripIdAndEmployeeId(
            Long tripId,
            Long employeeId
    );

    List<TripPassenger> findByTripId(Long tripId);

    List<TripPassenger> findByTripIdAndIsActiveTrue(Long tripId);

    @Query("""
        SELECT CASE WHEN COUNT(tp) > 0 THEN true ELSE false END
        FROM TripPassenger tp
        JOIN tp.trip t
        WHERE tp.employeeId = :employeeId
          AND tp.isActive = true
          AND t.tripDate = :tripDate
          AND t.shift = :shift
          AND t.direction = :direction
          AND t.status <> 'CANCELLED'
    """)
    boolean existsActiveScheduleForEmployee(
            @Param("employeeId") Long employeeId,
            @Param("tripDate") LocalDate tripDate,
            @Param("shift") String shift,
            @Param("direction") String direction
    );

    @Query("""
        SELECT COUNT(tp)
        FROM TripPassenger tp
        WHERE tp.trip.id = :tripId
          AND tp.isActive = true
    """)
    long countByTripId(@Param("tripId") Long tripId);
}
