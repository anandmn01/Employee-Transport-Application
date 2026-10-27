
package com.employee.transport.repository;

import com.employee.transport.entity.Trip;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TripRepository extends JpaRepository<Trip, Long> {

    @Query("""
        SELECT t FROM Trip t
        JOIN FETCH t.pickupArea
        LEFT JOIN FETCH t.driver
        LEFT JOIN FETCH t.vehicle
        """)
    List<Trip> findAllWithDetails();

    @Query("""
    SELECT t FROM Trip t
    JOIN FETCH t.pickupArea
    LEFT JOIN FETCH t.driver
    LEFT JOIN FETCH t.vehicle
    WHERE t.tripDate = :tripDate
    """)
List<Trip> findByTripDateWithDetails(
        @Param("tripDate") LocalDate tripDate
);

@Query("""
    SELECT t FROM Trip t
    JOIN FETCH t.pickupArea
    LEFT JOIN FETCH t.driver
    LEFT JOIN FETCH t.vehicle
    WHERE t.status = :status
    """)
List<Trip> findByStatusWithDetails(@Param("status") String status);
@Query("""
    SELECT t FROM Trip t
    JOIN FETCH t.pickupArea
    LEFT JOIN FETCH t.driver
    LEFT JOIN FETCH t.vehicle
    WHERE t.tripDate = :tripDate
      AND t.shift = :shift
    """)
List<Trip> findByTripDateAndShiftWithDetails(
        @Param("tripDate") LocalDate tripDate,
        @Param("shift") String shift
);

    @Query("""
        SELECT t FROM Trip t
        JOIN FETCH t.pickupArea
        LEFT JOIN FETCH t.driver
        LEFT JOIN FETCH t.vehicle
        WHERE t.id = :id
        """)
    Optional<Trip> findByIdWithDetails(@Param("id") Long id);

    List<Trip> findByTripDate(LocalDate tripDate);

    List<Trip> findByStatus(String status);

    List<Trip> findByTripDateAndShift(LocalDate tripDate, String shift);
}
