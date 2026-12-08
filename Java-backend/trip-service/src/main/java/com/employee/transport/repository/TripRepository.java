package com.employee.transport.repository;

import com.employee.transport.entity.Trip;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TripRepository extends JpaRepository<Trip, Long> {

    List<Trip> findByTripDate(LocalDate tripDate);

    List<Trip> findByStatus(String status);

    List<Trip> findByShift(String shift);

    List<Trip> findByTripDateAndShift(LocalDate tripDate, String shift);

    List<Trip> findByTripDateAndStatus(LocalDate tripDate, String status);

    List<Trip> findByShiftAndStatus(String shift, String status);

    List<Trip> findByTripDateAndShiftAndStatus(
            LocalDate tripDate,
            String shift,
            String status
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Trip t WHERE t.id = :tripId")
    Optional<Trip> findByIdForUpdate(@Param("tripId") Long tripId);

    boolean existsByDriverIdAndTripDateAndShiftAndDirectionAndStatusNotAndIdNot(
            Long driverId,
            LocalDate tripDate,
            String shift,
            String direction,
            String status,
            Long tripId
    );

    boolean existsByVehicleIdAndTripDateAndShiftAndDirectionAndStatusNotAndIdNot(
            Long vehicleId,
            LocalDate tripDate,
            String shift,
            String direction,
            String status,
            Long tripId
    );
}
