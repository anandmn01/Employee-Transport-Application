package com.employee.transport;

import com.employee.transport.entity.OutboxEvent;
import com.employee.transport.entity.Trip;
import com.employee.transport.entity.TripPassenger;
import com.employee.transport.messaging.OutboxPublisher;
import com.employee.transport.messaging.OutboxTransactionStore;
import com.employee.transport.repository.OutboxEventRepository;
import com.employee.transport.repository.ProcessedEventRepository;
import com.employee.transport.repository.TripAuditLogRepository;
import com.employee.transport.repository.TripPassengerRepository;
import com.employee.transport.repository.TripRepository;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.TimeZone;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
@SpringBootTest
@TestPropertySource(properties = {
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "eureka.client.register-with-eureka=false",
        "eureka.client.fetch-registry=false",
        "spring.cache.type=${TEST_CACHE_TYPE:none}",
        "app.kafka.enabled=${KAFKA_LIVE_TEST:false}",
        "spring.kafka.listener.auto-startup=${KAFKA_LIVE_TEST:false}",
        "app.outbox.poll-ms=600000",
        "management.tracing.export.otlp.enabled=false",
        "spring.flyway.enabled=true",
        "app.security.jwt-secret=${JWT_SECRET:dGVzdC1qd3Qtc2VjcmV0LWZvci1jaS12YWxpZGF0aW9uLW9ubHktMzItYnl0ZXM=}",
        "app.security.internal-service-secret=${INTERNAL_SERVICE_SECRET:test-internal-secret}"
})
class TripPostgresIntegrationTest {

    static {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private OutboxTransactionStore outboxTransactionStore;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private TripPassengerRepository tripPassengerRepository;

    @Autowired
    private ProcessedEventRepository processedEventRepository;

    @Autowired
    private TripAuditLogRepository tripAuditLogRepository;

    @Autowired(required = false)
    private CacheManager cacheManager;

    @Autowired(required = false)
    private KafkaTemplate<String, String> kafkaTemplate;

    @Test
    void verifiesFlywayV1ThroughV6IndexesTriggersAndSchema() {
        List<String> appliedVersions = jdbcTemplate.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = true AND version IS NOT NULL ORDER BY installed_rank",
                String.class);
        assertTrue(appliedVersions.containsAll(List.of("1", "2", "3", "4", "5", "6", "7")),
                "Expected Flyway migrations V1-V7 to be applied cleanly, found: " + appliedVersions);

        List<String> indexes = jdbcTemplate.queryForList(
                "SELECT indexname FROM pg_indexes WHERE schemaname = 'public'",
                String.class);
        assertTrue(indexes.containsAll(List.of(
                "uk_employee_trip_schedule_active",
                "uk_trips_driver_schedule_active",
                "uk_trips_vehicle_schedule_active",
                "idx_trips_date_shift_status",
                "idx_trip_passengers_emp_active_trip",
                "idx_outbox_events_claimable",
                "idx_revoked_tokens_expires_at"
        )), "Missing expected partial/scalability indexes: " + indexes);

        Integer revokedTableCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='public' AND table_name='revoked_tokens'",
                Integer.class);
        assertEquals(1, revokedTableCount);

        Integer isActiveCol = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='public' AND table_name='trip_passengers' AND column_name='is_active'",
                Integer.class);
        assertEquals(1, isActiveCol);

        Integer tokenValidAfterCol = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema='public' AND table_name='user_accounts' AND column_name='token_valid_after'",
                Integer.class);
        assertEquals(1, tokenValidAfterCol);
    }

    @Test
    void outboxSkipLockedClaimsConcurrentlyAndRecoversExpiredLeases() throws Exception {
        String evtId1 = "it-outbox-" + UUID.randomUUID();
        String evtId2 = "it-outbox-" + UUID.randomUUID();

        try {
            jdbcTemplate.update(
                    "DELETE FROM public.outbox_events WHERE event_id IN (?, ?)", evtId1, evtId2);

            OutboxEvent e1 = buildPendingOutbox(evtId1, "trip-9001");
            OutboxEvent e2 = buildPendingOutbox(evtId2, "trip-9002");
            outboxEventRepository.saveAll(List.of(e1, e2));

            // 1. Two relay workers claim concurrently with batch size 1 -> disjoint claims via SKIP LOCKED
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Callable<List<OutboxEvent>> claimWorker1 = () -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return outboxTransactionStore.claimBatch("it-trip-service", "worker-1", Duration.ofSeconds(30), 1);
                };
                Callable<List<OutboxEvent>> claimWorker2 = () -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return outboxTransactionStore.claimBatch("it-trip-service", "worker-2", Duration.ofSeconds(30), 1);
                };

                Future<List<OutboxEvent>> f1 = pool.submit(claimWorker1);
                Future<List<OutboxEvent>> f2 = pool.submit(claimWorker2);
                assertTrue(ready.await(5, TimeUnit.SECONDS));
                start.countDown();

                List<OutboxEvent> claimed1 = f1.get(10, TimeUnit.SECONDS);
                List<OutboxEvent> claimed2 = f2.get(10, TimeUnit.SECONDS);

                assertEquals(1, claimed1.size());
                assertEquals(1, claimed2.size());
                assertNotEquals(claimed1.get(0).getId(), claimed2.get(0).getId(),
                        "FOR UPDATE SKIP LOCKED must never assign the same outbox row to two workers");

                // 2. Active lease cannot be claimed by another worker
                assertTrue(outboxTransactionStore.claimBatch("it-trip-service", "worker-3", Duration.ofSeconds(30), 10).isEmpty());

                // 3. Simulate worker-1 crashing -> expire its lease -> worker-3 reclaims cleanly
                Long leasedId = claimed1.get(0).getId();
                String originalOwner = jdbcTemplate.queryForObject(
                        "SELECT claimed_by FROM public.outbox_events WHERE id = ?", String.class, leasedId);
                assertEquals("worker-1", originalOwner);

                jdbcTemplate.update(
                        "UPDATE public.outbox_events SET claimed_until = CURRENT_TIMESTAMP - INTERVAL '10 seconds' WHERE id = ?",
                        leasedId);

                List<OutboxEvent> reclaimed = outboxTransactionStore.claimBatch(
                        "it-trip-service", "worker-3", Duration.ofSeconds(30), 10);
                assertEquals(1, reclaimed.size());
                assertEquals(leasedId, reclaimed.get(0).getId());

                // 4. Stale worker-1 cannot overwrite reclaimed row; worker-3 succeeds
                assertFalse(outboxTransactionStore.markPublished(leasedId, "worker-1"));
                assertTrue(outboxTransactionStore.markPublished(leasedId, "worker-3"));

                String statusAfter = jdbcTemplate.queryForObject(
                        "SELECT status FROM public.outbox_events WHERE id = ?", String.class, leasedId);
                assertEquals("PUBLISHED", statusAfter);
            } finally {
                pool.shutdownNow();
            }
        } finally {
            jdbcTemplate.update("DELETE FROM public.outbox_events WHERE event_id IN (?, ?)", evtId1, evtId2);
        }
    }

    @Test
    void enforcesDatabaseLevelScheduleUniquenessAndPagination() {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        Long areaId = jdbcTemplate.queryForObject(
                "INSERT INTO public.pickup_areas (area_code, area_name, active) VALUES (?, ?, true) RETURNING id",
                Long.class, "IT-AREA-" + tag, "IT Area " + tag);
        Long empId = jdbcTemplate.queryForObject(
                "INSERT INTO public.employees (employee_code, full_name, pickup_area_id, active) VALUES (?, ?, ?, true) RETURNING id",
                Long.class, "IT-EMP-" + tag, "IT Emp " + tag, areaId);
        Long drvId = jdbcTemplate.queryForObject(
                "INSERT INTO public.drivers (driver_code, full_name, phone, license_number, active) VALUES (?, ?, ?, ?, true) RETURNING id",
                Long.class, "IT-DRV-" + tag, "IT Driver", "99999" + tag.substring(0, 5), "LIC-" + tag);
        Long vehId = jdbcTemplate.queryForObject(
                "INSERT INTO public.vehicles (vehicle_number, vehicle_type, capacity, active) VALUES (?, 'VAN', 4, true) RETURNING id",
                Long.class, "ITV-" + tag);

        List<Long> createdTripIds = new ArrayList<>();
        try {
            LocalDate scheduleDate = LocalDate.of(2027, 1, 15);

            Trip t1 = new Trip();
            t1.setTripDate(scheduleDate);
            t1.setShift("MORNING");
            t1.setDirection("PICKUP");
            t1.setPickupAreaId(areaId);
            t1.setDriverId(drvId);
            t1.setVehicleId(vehId);
            t1.setStatus("ASSIGNED");
            t1 = tripRepository.saveAndFlush(t1);
            createdTripIds.add(t1.getId());

            TripPassenger tp = new TripPassenger();
            tp.setTrip(t1);
            tp.setEmployeeId(empId);
            tp.setActive(true);
            tripPassengerRepository.saveAndFlush(tp);

            // Second active trip claiming same driver on same slot violates uk_trips_driver_schedule_active
            Trip conflictingDriverTrip = new Trip();
            conflictingDriverTrip.setTripDate(scheduleDate);
            conflictingDriverTrip.setShift("MORNING");
            conflictingDriverTrip.setDirection("PICKUP");
            conflictingDriverTrip.setPickupAreaId(areaId);
            conflictingDriverTrip.setDriverId(drvId);
            conflictingDriverTrip.setStatus("ASSIGNED");
            assertThrows(DataIntegrityViolationException.class,
                    () -> tripRepository.saveAndFlush(conflictingDriverTrip));

            // Second trip with distinct driver/vehicle violates uk_employee_trip_schedule_active for same passenger
            Trip t2 = new Trip();
            t2.setTripDate(scheduleDate);
            t2.setShift("MORNING");
            t2.setDirection("PICKUP");
            t2.setPickupAreaId(areaId);
            t2.setStatus("PLANNING");
            t2 = tripRepository.saveAndFlush(t2);
            createdTripIds.add(t2.getId());

            TripPassenger conflictingPassenger = new TripPassenger();
            conflictingPassenger.setTrip(t2);
            conflictingPassenger.setEmployeeId(empId);
            conflictingPassenger.setActive(true);
            assertThrows(DataIntegrityViolationException.class,
                    () -> tripPassengerRepository.saveAndFlush(conflictingPassenger));

            var page = tripRepository.findAll(PageRequest.of(0, 10));
            assertTrue(page.getTotalElements() >= 1);
        } finally {
            for (Long id : createdTripIds) {
                jdbcTemplate.update("DELETE FROM public.trip_passengers WHERE trip_id = ?", id);
                jdbcTemplate.update("DELETE FROM public.trips WHERE id = ?", id);
            }
            jdbcTemplate.update("DELETE FROM public.vehicles WHERE id = ?", vehId);
            jdbcTemplate.update("DELETE FROM public.drivers WHERE id = ?", drvId);
            jdbcTemplate.update("DELETE FROM public.employees WHERE id = ?", empId);
            jdbcTemplate.update("DELETE FROM public.pickup_areas WHERE id = ?", areaId);
        }
    }

    @Test
    void verifiesLiveRedisCacheWhenEnabled() {
        if (!"redis".equalsIgnoreCase(System.getenv("TEST_CACHE_TYPE"))) {
            return;
        }
        assertNotNull(cacheManager);
        Cache cache = cacheManager.getCache("tripDashboardStats");
        assertNotNull(cache);
        String key = "it-redis-" + UUID.randomUUID();
        try {
            cache.put(key, "ok");
            assertEquals("ok", cache.get(key, String.class));
        } finally {
            cache.evict(key);
        }
    }

    @Test
    void verifiesLiveKafkaRoundtripWhenEnabled() throws Exception {
        if (!"true".equalsIgnoreCase(System.getenv("KAFKA_LIVE_TEST"))) {
            return;
        }
        assertNotNull(kafkaTemplate);
        String eventId = "live-kafka-" + UUID.randomUUID();
        String payload = """
                {
                  "eventId": "%s",
                  "eventType": "TripConfirmed",
                  "aggregateType": "TRIP",
                  "aggregateId": "777",
                  "traceId": "it-trace-1",
                  "data": { "tripId": 777, "tripDate": "2027-01-15", "shift": "MORNING", "passengerCount": 4 }
                }
                """.formatted(eventId);
        try {
            kafkaTemplate.send(OutboxPublisher.TRIP_EVENTS_TOPIC, "trip-777", payload)
                    .get(10, TimeUnit.SECONDS);

            long deadline = System.currentTimeMillis() + 15_000;
            boolean found = false;
            while (System.currentTimeMillis() < deadline) {
                if (processedEventRepository.existsByConsumerGroupAndEventId("trip-audit-notification-group", eventId)) {
                    found = true;
                    break;
                }
                Thread.sleep(200);
            }
            assertTrue(found, "Expected live Kafka consumer to persist ProcessedEvent row for " + eventId);
        } finally {
            jdbcTemplate.update("DELETE FROM public.trip_audit_logs WHERE event_id = ?", eventId);
            jdbcTemplate.update("DELETE FROM public.processed_events WHERE event_id = ?", eventId);
        }
    }

    private static OutboxEvent buildPendingOutbox(String eventId, String key) {
        OutboxEvent event = new OutboxEvent();
        event.setEventId(eventId);
        event.setServiceName("it-trip-service");
        event.setAggregateType("TRIP");
        event.setAggregateId("9001");
        event.setEventType("TripConfirmed");
        event.setTopic(OutboxPublisher.TRIP_EVENTS_TOPIC);
        event.setEventKey(key);
        event.setPayload("{\"eventId\":\"" + eventId + "\"}");
        event.setStatus("PENDING");
        event.setRetryCount(0);
        event.setNextAttemptAt(OffsetDateTime.now().minusSeconds(5));
        return event;
    }
}
