
package com.employee.transport.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(
    name = "trip_passengers",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_trip_passenger",
            columnNames = {"trip_id", "employee_id"}
        )
    }
)
@Getter
@Setter
@NoArgsConstructor
public class TripPassenger {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter(AccessLevel.NONE)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(
        name = "trip_date",
        insertable = false,
        updatable = false
    )
    private LocalDate tripDate;

    @Column(
        name = "shift",
        insertable = false,
        updatable = false
    )
    private String shift;

    @Column(
        name = "direction",
        insertable = false,
        updatable = false
    )
    private String direction;

    @Column(name = "is_active", nullable = false)
    private boolean isActive = true;
}
