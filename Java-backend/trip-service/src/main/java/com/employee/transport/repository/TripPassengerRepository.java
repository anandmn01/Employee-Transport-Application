package com.employee.transport.repository;

import com.employee.transport.entity.Trip;
import com.employee.transport.entity.TripPassenger;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TripPassengerRepository
        extends JpaRepository<TripPassenger, Long> {

    boolean existsByTripIdAndEmployeeId(
            Long tripId,
            Long employeeId
    );

    List<TripPassenger> findByTripId(Long tripId);

    List<TripPassenger> findByTripIdAndIsActiveTrue(Long tripId);

    Optional<TripPassenger> findByTripIdAndEmployeeId(
            Long tripId,
            Long employeeId
    );

    boolean existsByTripIdAndEmployeeIdAndIsActiveTrue(
            Long tripId,
            Long employeeId
    );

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
        SELECT DISTINCT tp.employeeId
        FROM TripPassenger tp
        JOIN tp.trip t
        WHERE tp.isActive = true
          AND t.tripDate = :tripDate
          AND t.shift = :shift
          AND t.direction = :direction
          AND t.status <> 'CANCELLED'
    """)
    List<Long> findBookedEmployeeIdsForSchedule(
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

    @Query("""
        SELECT tp.trip.id, COUNT(tp)
        FROM TripPassenger tp
        WHERE tp.trip.id IN :tripIds
          AND tp.isActive = true
        GROUP BY tp.trip.id
    """)
    List<Object[]> countActiveByTripIds(@Param("tripIds") List<Long> tripIds);

    @Query("""
        SELECT tp.trip
        FROM TripPassenger tp
        WHERE tp.employeeId = :employeeId
          AND (tp.isActive = true OR tp.trip.status = 'CANCELLED')
        ORDER BY tp.trip.tripDate DESC, tp.trip.id DESC
    """)
    List<Trip> findActiveTripsByEmployeeId(@Param("employeeId") Long employeeId);

    @Query(
        value = """
            SELECT tp.trip
            FROM TripPassenger tp
            WHERE tp.employeeId = :employeeId
              AND (tp.isActive = true OR tp.trip.status = 'CANCELLED')
            ORDER BY tp.trip.tripDate DESC, tp.trip.id DESC
        """,
        countQuery = """
            SELECT COUNT(tp)
            FROM TripPassenger tp
            WHERE tp.employeeId = :employeeId
              AND (tp.isActive = true OR tp.trip.status = 'CANCELLED')
        """
    )
    Page<Trip> findActiveTripsPageByEmployeeId(
            @Param("employeeId") Long employeeId,
            Pageable pageable
    );
}
