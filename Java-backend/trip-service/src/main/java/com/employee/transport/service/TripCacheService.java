package com.employee.transport.service;

import com.employee.transport.dto.TripStatsResponse;
import com.employee.transport.repository.TripRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TripCacheService {

    private final TripRepository tripRepository;

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = "trips:stats", key = "'summary'")
    public TripStatsResponse getTripStatsCached() {
        long planning = 0;
        long assigned = 0;
        long inProgress = 0;
        long completed = 0;
        long cancelled = 0;

        for (Object[] row : tripRepository.countTripsGroupedByStatus()) {
            String rowStatus = row[0] != null ? row[0].toString() : "";
            long count = row[1] instanceof Number number ? number.longValue() : 0L;
            switch (rowStatus) {
                case "PLANNING" -> planning += count;
                case "ASSIGNED" -> assigned += count;
                case "IN_PROGRESS" -> inProgress += count;
                case "COMPLETED" -> completed += count;
                case "CANCELLED" -> cancelled += count;
                default -> { }
            }
        }

        long total = planning + assigned + inProgress + completed + cancelled;
        return new TripStatsResponse(
                total, planning, assigned, inProgress, completed, cancelled);
    }

    @Caching(evict = {
            @CacheEvict(cacheNames = "trips:stats", allEntries = true),
            @CacheEvict(cacheNames = "trips:availability", allEntries = true)
    })
    public void evictTripCaches() {
        // Handled by Spring Cache AOP
    }
}
