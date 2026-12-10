package com.employee.transport.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TripStatsResponse {

    private long totalTrips;
    private long planningCount;
    private long assignedCount;
    private long inProgressCount;
    private long completedCount;
    private long cancelledCount;
}
