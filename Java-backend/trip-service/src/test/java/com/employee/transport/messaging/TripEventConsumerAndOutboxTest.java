package com.employee.transport.messaging;

import com.employee.transport.entity.OutboxEvent;
import com.employee.transport.entity.ProcessedEvent;
import com.employee.transport.entity.TripAuditLog;
import com.employee.transport.repository.OutboxEventRepository;
import com.employee.transport.repository.ProcessedEventRepository;
import com.employee.transport.repository.TripAuditLogRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TripEventConsumerAndOutboxTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;
    @Mock
    private ProcessedEventRepository processedEventRepository;
    @Mock
    private TripAuditLogRepository tripAuditLogRepository;
    @Mock
    private ObjectProvider<CacheManager> cacheManagerProvider;
    @Mock
    private CacheManager cacheManager;
    @Mock
    @SuppressWarnings("rawtypes")
    private ObjectProvider<KafkaTemplate> kafkaTemplateProvider;
    @Mock
    @SuppressWarnings("rawtypes")
    private KafkaTemplate kafkaTemplate;

    @Test
    void outboxSchedulerDoesNotHoldTransactionAcrossKafkaSendAndHandlesLeaseFencing() throws NoSuchMethodException {
        // Verify @Scheduled publishPendingEvents has NO @Transactional wrapper
        var scheduledMethod = OutboxRelayScheduler.class.getDeclaredMethod("publishPendingEvents");
        assertNull(scheduledMethod.getAnnotation(Transactional.class));

        when(outboxEventRepository.save(any(OutboxEvent.class))).thenAnswer(inv -> {
            OutboxEvent e = inv.getArgument(0);
            ReflectionTestUtils.setField(e, "id", 101L);
            return e;
        });

        OutboxPublisher publisher = new OutboxPublisher(outboxEventRepository);
        OutboxEvent created = publisher.enqueue(
                "TRIP", "42", "TripConfirmed", OutboxPublisher.TRIP_EVENTS_TOPIC,
                "trip-42", Map.of("tripId", 42L, "passengerCount", 4));

        OutboxTransactionStore store = new OutboxTransactionStore(outboxEventRepository);
        when(kafkaTemplateProvider.getIfAvailable()).thenReturn(kafkaTemplate);
        when(outboxEventRepository.claimDueEvents(
                eq(OutboxPublisher.SERVICE_NAME), eq("worker-A"), any(OffsetDateTime.class), eq(50)))
                .thenReturn(List.of(created));
        @SuppressWarnings("unchecked")
        CompletableFuture<SendResult<Object, Object>> okFuture =
                CompletableFuture.completedFuture(null);
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenReturn(okFuture);
        when(outboxEventRepository.markPublishedIfOwned(eq(101L), eq("worker-A"), any(OffsetDateTime.class)))
                .thenReturn(1);

        OutboxRelayScheduler scheduler = new OutboxRelayScheduler(
                store, kafkaTemplateProvider, new SimpleMeterRegistry(),
                true, "worker-A", Duration.ofSeconds(30));
        scheduler.publishPendingEvents();

        verify(outboxEventRepository).claimDueEvents(
                eq(OutboxPublisher.SERVICE_NAME), eq("worker-A"), any(OffsetDateTime.class), eq(50));
        verify(outboxEventRepository).markPublishedIfOwned(
                eq(101L), eq("worker-A"), any(OffsetDateTime.class));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void concurrentRelayWorkersClaimDisjointBatchesAndRecoverExpiredLeasesWithoutDoubleAck() throws Exception {
        // Simulate 4 outbox events and an expired PROCESSING lease claimed by an abandoned worker
        Map<Long, OutboxEvent> table = new ConcurrentHashMap<>();
        for (long i = 1; i <= 4; i++) {
            OutboxEvent ev = new OutboxEvent();
            ReflectionTestUtils.setField(ev, "id", i);
            ev.setEventId("evt-" + i);
            ev.setEventType("TripConfirmed");
            ev.setTopic(OutboxPublisher.TRIP_EVENTS_TOPIC);
            ev.setEventKey("trip-" + i);
            ev.setPayload("{\"eventId\":\"evt-" + i + "\"}");
            ev.setStatus(i == 4 ? "PROCESSING" : "PENDING");
            if (i == 4) {
                ev.setClaimedBy("crashed-worker");
                ev.setClaimedUntil(OffsetDateTime.now().minusSeconds(10));
            }
            ev.setNextAttemptAt(OffsetDateTime.now().minusSeconds(5));
            table.put(i, ev);
        }

        OutboxTransactionStore sharedStore = new OutboxTransactionStore(outboxEventRepository);
        synchronized (table) {
            when(outboxEventRepository.claimDueEvents(any(), any(), any(), anyInt())).thenAnswer(inv -> {
                String worker = inv.getArgument(1);
                OffsetDateTime leaseUntil = inv.getArgument(2);
                synchronized (table) {
                    List<OutboxEvent> batch = new CopyOnWriteArrayList<>();
                    for (OutboxEvent ev : table.values()) {
                        boolean due = "PENDING".equals(ev.getStatus())
                                || ("PROCESSING".equals(ev.getStatus())
                                && ev.getClaimedUntil() != null
                                && !ev.getClaimedUntil().isAfter(OffsetDateTime.now()));
                        if (due && batch.size() < 2) {
                            ev.setStatus("PROCESSING");
                            ev.setClaimedBy(worker);
                            ev.setClaimedUntil(leaseUntil);
                            batch.add(ev);
                        }
                    }
                    return batch;
                }
            });
            when(outboxEventRepository.markPublishedIfOwned(anyLong(), any(), any())).thenAnswer(inv -> {
                Long id = inv.getArgument(0);
                String worker = inv.getArgument(1);
                synchronized (table) {
                    OutboxEvent ev = table.get(id);
                    if (ev != null && worker.equals(ev.getClaimedBy())) {
                        ev.setStatus("PUBLISHED");
                        ev.setClaimedBy(null);
                        ev.setClaimedUntil(null);
                        return 1;
                    }
                    return 0;
                }
            });
        }

        Set<String> publishedKeys = ConcurrentHashMap.newKeySet();
        List<String> allSends = new CopyOnWriteArrayList<>();
        KafkaTemplate mockTemplate = mock(KafkaTemplate.class);
        when(mockTemplate.send(any(ProducerRecord.class))).thenAnswer(inv -> {
            ProducerRecord rec = inv.getArgument(0);
            publishedKeys.add((String) rec.key());
            allSends.add((String) rec.key());
            return CompletableFuture.completedFuture(null);
        });
        ObjectProvider<KafkaTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mockTemplate);

        OutboxRelayScheduler relayA = new OutboxRelayScheduler(
                sharedStore, provider, new SimpleMeterRegistry(), true, "relay-A", Duration.ofSeconds(30));
        OutboxRelayScheduler relayB = new OutboxRelayScheduler(
                sharedStore, provider, new SimpleMeterRegistry(), true, "relay-B", Duration.ofSeconds(30));

        CountDownLatch startLatch = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            var f1 = pool.submit(() -> {
                startLatch.await();
                relayA.publishPendingEvents();
                return null;
            });
            var f2 = pool.submit(() -> {
                startLatch.await();
                relayB.publishPendingEvents();
                return null;
            });
            startLatch.countDown();
            f1.get(5, TimeUnit.SECONDS);
            f2.get(5, TimeUnit.SECONDS);
        }

        // All 4 events (including abandoned crashed-worker lease #4) claimed cleanly once across the 2 workers
        assertEquals(4, allSends.size());
        assertEquals(4, publishedKeys.size());
        assertTrue(table.values().stream().allMatch(e -> "PUBLISHED".equals(e.getStatus())));

        // Verify stale worker fencing rejects late markPublishedIfOwned from previous owner
        assertFalse(sharedStore.markPublished(1L, "crashed-worker"));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void slowBatchRenewsLeaseAndPublishExceedingFullLeaseIsFencedCleanly() throws Exception {
        assertTrue(OutboxRelayScheduler.DEFAULT_LEASE.getSeconds()
                        >= OutboxRelayScheduler.BATCH_SIZE * OutboxRelayScheduler.SEND_TIMEOUT_SECONDS,
                "Default lease must exceed worst-case 50*5s blocking send time");

        OutboxTransactionStore store = new OutboxTransactionStore(outboxEventRepository);
        SimpleMeterRegistry metrics = new SimpleMeterRegistry();

        OutboxEvent e1 = outboxEvent(11L, "evt-slow-1", "trip-11");
        OutboxEvent e2 = outboxEvent(12L, "evt-slow-2", "trip-12");
        OutboxEvent e3 = outboxEvent(13L, "evt-slow-3", "trip-13");

        // 1. Batch takes ~210ms total vs 120ms lease -> heartbeat renews lease mid-batch
        when(kafkaTemplateProvider.getIfAvailable()).thenReturn(kafkaTemplate);
        when(outboxEventRepository.claimDueEvents(
                eq(OutboxPublisher.SERVICE_NAME), eq("renew-worker"), any(), eq(50)))
                .thenReturn(List.of(e1, e2, e3));
        when(outboxEventRepository.renewLeaseIfOwned(anyList(), eq("renew-worker"), any())).thenReturn(2);
        when(outboxEventRepository.markPublishedIfOwned(anyLong(), eq("renew-worker"), any())).thenReturn(1);
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenAnswer(inv -> {
            Thread.sleep(70);
            return CompletableFuture.completedFuture(null);
        });

        OutboxRelayScheduler renewingScheduler = new OutboxRelayScheduler(
                store, kafkaTemplateProvider, metrics, true, "renew-worker", Duration.ofMillis(120));
        renewingScheduler.publishPendingEvents();

        verify(outboxEventRepository, atLeastOnce())
                .renewLeaseIfOwned(argThat(ids -> ids.contains(13L)), eq("renew-worker"), any(OffsetDateTime.class));
        assertTrue(metrics.counter("etms.outbox.lease_renewed").count() >= 1.0);
        assertEquals(3.0, metrics.counter("etms.outbox.published", "eventType", "TripConfirmed").count());

        // 2. Single Kafka send hangs past full 80ms lease -> another worker reclaims & publishes -> slow worker fenced
        OutboxEvent stalled = outboxEvent(99L, "evt-stalled", "trip-99");
        stalled.setStatus("PENDING");
        stalled.setNextAttemptAt(OffsetDateTime.now().minusSeconds(1));
        AtomicReference<String> owner = new AtomicReference<>(null);
        AtomicReference<String> status = new AtomicReference<>("PENDING");

        OutboxEventRepository stalledRepo = mock(OutboxEventRepository.class);
        OutboxTransactionStore sharedStore = new OutboxTransactionStore(stalledRepo);

        when(stalledRepo.claimDueEvents(eq(OutboxPublisher.SERVICE_NAME), anyString(), any(), eq(50)))
                .thenAnswer(inv -> {
                    String caller = inv.getArgument(1);
                    if ("PENDING".equals(status.get()) || ("PROCESSING".equals(status.get()) && "slow-worker".equals(owner.get()))) {
                        status.set("PROCESSING");
                        owner.set(caller);
                        stalled.setClaimedBy(caller);
                        return List.of(stalled);
                    }
                    return List.of();
                });
        when(stalledRepo.markPublishedIfOwned(eq(99L), anyString(), any())).thenAnswer(inv -> {
            String caller = inv.getArgument(1);
            if (caller.equals(owner.get())) {
                status.set("PUBLISHED");
                owner.set(null);
                return 1;
            }
            return 0;
        });

        CountDownLatch slowSendStarted = new CountDownLatch(1);
        CountDownLatch fastWorkerDone = new CountDownLatch(1);

        KafkaTemplate slowTemplate = mock(KafkaTemplate.class);
        when(slowTemplate.send(any(ProducerRecord.class))).thenAnswer(inv -> {
            slowSendStarted.countDown();
            assertTrue(fastWorkerDone.await(5, TimeUnit.SECONDS));
            return CompletableFuture.completedFuture(null);
        });
        KafkaTemplate fastTemplate = mock(KafkaTemplate.class);
        when(fastTemplate.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        ObjectProvider<KafkaTemplate> slowProvider = mock(ObjectProvider.class);
        when(slowProvider.getIfAvailable()).thenReturn(slowTemplate);
        ObjectProvider<KafkaTemplate> fastProvider = mock(ObjectProvider.class);
        when(fastProvider.getIfAvailable()).thenReturn(fastTemplate);

        SimpleMeterRegistry slowMetrics = new SimpleMeterRegistry();
        OutboxRelayScheduler slowWorker = new OutboxRelayScheduler(
                sharedStore, slowProvider, slowMetrics, true, "slow-worker", Duration.ofMillis(80));
        OutboxRelayScheduler fastWorker = new OutboxRelayScheduler(
                sharedStore, fastProvider, new SimpleMeterRegistry(), true, "fast-worker", Duration.ofMillis(80));

        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<?> slowFuture = pool.submit(slowWorker::publishPendingEvents);
            assertTrue(slowSendStarted.await(5, TimeUnit.SECONDS));
            Thread.sleep(95); // exceeds 80ms lease while slow-worker is blocked in Kafka I/O
            fastWorker.publishPendingEvents();
            fastWorkerDone.countDown();
            slowFuture.get(5, TimeUnit.SECONDS);
        }

        assertEquals("PUBLISHED", status.get());
        assertEquals(1.0, slowMetrics.counter("etms.outbox.lease_lost", "eventType", "TripConfirmed").count());
        assertEquals(0.0, slowMetrics.counter("etms.outbox.published", "eventType", "TripConfirmed").count());
    }

    private static OutboxEvent outboxEvent(Long id, String eventId, String key) {
        OutboxEvent ev = new OutboxEvent();
        ReflectionTestUtils.setField(ev, "id", id);
        ev.setEventId(eventId);
        ev.setServiceName(OutboxPublisher.SERVICE_NAME);
        ev.setAggregateType("TRIP");
        ev.setAggregateId("1");
        ev.setEventType("TripConfirmed");
        ev.setTopic(OutboxPublisher.TRIP_EVENTS_TOPIC);
        ev.setEventKey(key);
        ev.setPayload("{\"eventId\":\"" + eventId + "\"}");
        ev.setStatus("PROCESSING");
        return ev;
    }

    @Test
    void tripEventConsumerIsIdempotentAfterCrashAndEvictsCachesOnCatalogChange() {
        TripEventConsumer consumer = new TripEventConsumer(
                processedEventRepository, tripAuditLogRepository,
                cacheManagerProvider, new SimpleMeterRegistry());

        String tripJson = """
                {
                  "eventId": "evt-100",
                  "eventType": "DriverAssigned",
                  "aggregateType": "TRIP",
                  "aggregateId": "42",
                  "traceId": "abc123",
                  "data": { "driverId": 20, "vehicleId": 30 }
                }
                """;

        // Simulates consumer crash after DB commit before broker ACK, followed by Kafka redelivery
        when(processedEventRepository.existsByConsumerGroupAndEventId(
                TripEventConsumer.AUDIT_GROUP, "evt-100")).thenReturn(false, true);

        consumer.onTripEvent(tripJson, "trip-42");
        consumer.onTripEvent(tripJson, "trip-42");

        verify(processedEventRepository, times(1)).save(any(ProcessedEvent.class));
        ArgumentCaptor<TripAuditLog> auditCaptor = ArgumentCaptor.forClass(TripAuditLog.class);
        verify(tripAuditLogRepository, times(1)).save(auditCaptor.capture());
        assertTrue(auditCaptor.getValue().getSummary().contains("driverId=20"));

        Cache availCache = new ConcurrentMapCache("trips:availability");
        availCache.put("slot", "stale");
        when(cacheManagerProvider.getIfAvailable()).thenReturn(cacheManager);
        when(cacheManager.getCache("trips:availability")).thenReturn(availCache);
        when(processedEventRepository.existsByConsumerGroupAndEventId(
                TripEventConsumer.CACHE_GROUP, "evt-200")).thenReturn(false);

        String fleetJson = """
                {
                  "eventId": "evt-200",
                  "eventType": "DriverChanged",
                  "aggregateType": "DRIVER",
                  "aggregateId": "20",
                  "data": { "driverId": 20, "active": false }
                }
                """;
        consumer.onCatalogEvent(fleetJson);
        assertNull(availCache.get("slot"));
    }

    @Test
    void consumerThrowsOnPoisonMessageAndRecordsDltMetric() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        TripEventConsumer consumer = new TripEventConsumer(
                processedEventRepository, tripAuditLogRepository,
                cacheManagerProvider, registry);

        String poisonJson = """
                {
                  "eventId": "evt-poison",
                  "eventType": "TripConfirmed",
                  "aggregateType": "TRIP",
                  "aggregateId": "99",
                  "data": { "simulateFailure": true }
                }
                """;

        assertThrows(IllegalStateException.class,
                () -> consumer.onTripEvent(poisonJson, "trip-99"));
        verifyNoInteractions(tripAuditLogRepository);

        consumer.onTripEventDlt(poisonJson, "trip-events-dlt");
        assertEquals(1.0, registry.counter("etms.kafka.dlt", "topic", "trip-events-dlt").count());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void outboxRepublishesWhenKafkaSucceedsButDbStatusUpdateFailsAndConsumerDeduplicates() {
        OutboxTransactionStore store = new OutboxTransactionStore(outboxEventRepository);
        SimpleMeterRegistry metrics = new SimpleMeterRegistry();

        OutboxEvent event = outboxEvent(55L, "evt-db-status-fail", "trip-55");
        String payload = """
                {
                  "eventId": "evt-db-status-fail",
                  "eventType": "TripConfirmed",
                  "aggregateType": "TRIP",
                  "aggregateId": "55",
                  "data": { "passengerCount": 2 }
                }
                """;
        event.setPayload(payload);

        // Poll #1 claims and Kafka send succeeds, then markPublishedIfOwned fails on DB error; Poll #2 recovers & marks PUBLISHED
        when(kafkaTemplateProvider.getIfAvailable()).thenReturn(kafkaTemplate);
        when(outboxEventRepository.claimDueEvents(
                eq(OutboxPublisher.SERVICE_NAME), eq("relay-retry"), any(), eq(50)))
                .thenReturn(List.of(event), List.of(event));

        List<String> brokerDeliveredPayloads = new CopyOnWriteArrayList<>();
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenAnswer(inv -> {
            brokerDeliveredPayloads.add((String) ((ProducerRecord) inv.getArgument(0)).value());
            return CompletableFuture.completedFuture(null);
        });
        when(outboxEventRepository.markPublishedIfOwned(eq(55L), eq("relay-retry"), any()))
                .thenThrow(new RuntimeException("DB connection dropped before PUBLISHED commit"))
                .thenReturn(1);

        OutboxRelayScheduler relay = new OutboxRelayScheduler(
                store, kafkaTemplateProvider, metrics, true, "relay-retry", Duration.ofSeconds(30));

        relay.publishPendingEvents();
        assertEquals(1.0, metrics.counter("etms.outbox.failed", "eventType", "TripConfirmed").count());
        relay.publishPendingEvents();

        assertEquals(2, brokerDeliveredPayloads.size());
        assertEquals(1.0, metrics.counter("etms.outbox.published", "eventType", "TripConfirmed").count());

        // Consumer receives both at-least-once deliveries yet persists side effects exactly once
        TripEventConsumer consumer = new TripEventConsumer(
                processedEventRepository, tripAuditLogRepository, cacheManagerProvider, metrics);
        when(processedEventRepository.existsByConsumerGroupAndEventId(
                TripEventConsumer.AUDIT_GROUP, "evt-db-status-fail")).thenReturn(false, true);

        for (String delivered : brokerDeliveredPayloads) {
            consumer.onTripEvent(delivered, "trip-55");
        }
        verify(processedEventRepository, times(1)).save(any(ProcessedEvent.class));
        verify(tripAuditLogRepository, times(1)).save(any(TripAuditLog.class));
    }
}
