package com.employee.transport.messaging;

import com.employee.transport.entity.OutboxEvent;
import com.employee.transport.repository.OutboxEventRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeOutboxRelaySchedulerTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private ObjectProvider<KafkaTemplate> kafkaTemplateProvider;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @Test
    void schedulerHasNoTransactionWhileStoreUsesRequiresNew() throws Exception {
        Method publishMethod = EmployeeOutboxRelayScheduler.class.getMethod("publishPendingEvents");
        assertNull(publishMethod.getAnnotation(Transactional.class),
                "Employee relay scheduler must not hold DB transactions during Kafka broker I/O");

        Method claimMethod = EmployeeOutboxTransactionStore.class.getMethod(
                "claimBatch", String.class, String.class, Duration.class, int.class);
        Transactional claimTx = claimMethod.getAnnotation(Transactional.class);
        assertNotNull(claimTx);
        assertEquals(Propagation.REQUIRES_NEW, claimTx.propagation());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void claimsPublishesAndMarksOwnedOrEscalatesToDead() {
        EmployeeOutboxTransactionStore store = new EmployeeOutboxTransactionStore(outboxEventRepository);
        SimpleMeterRegistry metrics = new SimpleMeterRegistry();
        EmployeeOutboxRelayScheduler scheduler = new EmployeeOutboxRelayScheduler(
                store, kafkaTemplateProvider, metrics, true, "emp-worker-1", Duration.ofSeconds(30));

        OutboxEvent okEvent = event(1L, "evt-emp-1", "EMP-1001", 0);
        OutboxEvent failingEvent = event(2L, "evt-emp-2", "EMP-1002", 4);

        when(kafkaTemplateProvider.getIfAvailable()).thenReturn(kafkaTemplate);
        when(outboxEventRepository.claimDueEvents(
                eq(EmployeeOutboxPublisher.SERVICE_NAME), eq("emp-worker-1"), any(OffsetDateTime.class), eq(50)))
                .thenReturn(List.of(okEvent, failingEvent));

        CompletableFuture<SendResult<String, String>> okFuture = CompletableFuture.completedFuture(null);
        CompletableFuture<SendResult<String, String>> failFuture = new CompletableFuture<>();
        failFuture.completeExceptionally(new RuntimeException("Broker unavailable"));

        when(kafkaTemplate.send(any(ProducerRecord.class)))
                .thenReturn((CompletableFuture) okFuture)
                .thenReturn((CompletableFuture) failFuture);
        when(outboxEventRepository.markPublishedIfOwned(eq(1L), eq("emp-worker-1"), any())).thenReturn(1);
        when(outboxEventRepository.markFailedIfOwned(eq(2L), eq("emp-worker-1"), eq("DEAD"), eq(5), any(), any()))
                .thenReturn(1);

        scheduler.publishPendingEvents();

        verify(outboxEventRepository).markPublishedIfOwned(eq(1L), eq("emp-worker-1"), any(OffsetDateTime.class));
        verify(outboxEventRepository).markFailedIfOwned(
                eq(2L), eq("emp-worker-1"), eq("DEAD"), eq(5), any(OffsetDateTime.class), contains("Broker unavailable"));
        assertEquals(1.0, metrics.counter("etms.outbox.published", "eventType", "EmployeeCreated").count());
        assertEquals(1.0, metrics.counter("etms.outbox.failed", "eventType", "EmployeeCreated").count());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void renewsLeaseOnLongBatchAndCountsLeaseLossWhenStalledPastLease() throws Exception {
        assertTrue(EmployeeOutboxRelayScheduler.DEFAULT_LEASE.getSeconds()
                >= EmployeeOutboxRelayScheduler.BATCH_SIZE * EmployeeOutboxRelayScheduler.SEND_TIMEOUT_SECONDS);

        EmployeeOutboxTransactionStore store = new EmployeeOutboxTransactionStore(outboxEventRepository);
        SimpleMeterRegistry metrics = new SimpleMeterRegistry();
        EmployeeOutboxRelayScheduler scheduler = new EmployeeOutboxRelayScheduler(
                store, kafkaTemplateProvider, metrics, true, "emp-slow", Duration.ofMillis(100));

        OutboxEvent e1 = event(10L, "evt-emp-10", "EMP-10", 0);
        OutboxEvent e2 = event(11L, "evt-emp-11", "EMP-11", 0);
        when(kafkaTemplateProvider.getIfAvailable()).thenReturn(kafkaTemplate);
        when(outboxEventRepository.claimDueEvents(
                eq(EmployeeOutboxPublisher.SERVICE_NAME), eq("emp-slow"), any(OffsetDateTime.class), eq(50)))
                .thenReturn(List.of(e1, e2));
        when(outboxEventRepository.renewLeaseIfOwned(anyList(), eq("emp-slow"), any())).thenReturn(1);
        // Simulate e2 reclaimed by another worker before slow send completed
        when(outboxEventRepository.markPublishedIfOwned(eq(10L), eq("emp-slow"), any())).thenReturn(1);
        when(outboxEventRepository.markPublishedIfOwned(eq(11L), eq("emp-slow"), any())).thenReturn(0);
        when(kafkaTemplate.send(any(ProducerRecord.class))).thenAnswer(inv -> {
            Thread.sleep(65);
            return CompletableFuture.completedFuture(null);
        });

        scheduler.publishPendingEvents();

        verify(outboxEventRepository, atLeastOnce())
                .renewLeaseIfOwned(eq(List.of(11L)), eq("emp-slow"), any(OffsetDateTime.class));
        assertEquals(1.0, metrics.counter("etms.outbox.lease_renewed").count());
        assertEquals(1.0, metrics.counter("etms.outbox.published", "eventType", "EmployeeCreated").count());
        assertEquals(1.0, metrics.counter("etms.outbox.lease_lost", "eventType", "EmployeeCreated").count());
    }

    @Test
    @SuppressWarnings("unchecked")
    void schemaValidatorWaitsForV6ColumnsOrFailsWithClearDiagnostic() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        when(jdbcProvider.getIfAvailable()).thenReturn(jdbc);

        // Returns 0 on first check (trip-service still migrating V6), then 2 once V6 completes
        when(jdbc.queryForObject(anyString(), eq(Integer.class))).thenReturn(0, 2);
        EmployeeOutboxSchemaValidator waitingValidator = new EmployeeOutboxSchemaValidator(jdbcProvider, 2, 15L);
        assertDoesNotThrow(waitingValidator::afterPropertiesSet);

        // Permanently missing V6 schema -> actionable IllegalStateException
        when(jdbc.queryForObject(anyString(), eq(Integer.class))).thenReturn(0);
        EmployeeOutboxSchemaValidator failingValidator = new EmployeeOutboxSchemaValidator(jdbcProvider, 0, 10L);
        IllegalStateException ex = assertThrows(IllegalStateException.class, failingValidator::afterPropertiesSet);
        assertTrue(ex.getMessage().contains("Flyway V6"));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void concurrentEmployeeRelayWorkersClaimDisjointBatchesWithoutDoubleAck() throws Exception {
        var table = new ConcurrentHashMap<Long, OutboxEvent>();
        for (long i = 1; i <= 4; i++) {
            OutboxEvent ev = event(i, "evt-emp-conc-" + i, "EMP-" + i, 0);
            ev.setStatus("PENDING");
            ev.setNextAttemptAt(OffsetDateTime.now().minusSeconds(5));
            table.put(i, ev);
        }

        EmployeeOutboxTransactionStore sharedStore = new EmployeeOutboxTransactionStore(outboxEventRepository);
        when(outboxEventRepository.claimDueEvents(eq(EmployeeOutboxPublisher.SERVICE_NAME), any(), any(), anyInt()))
                .thenAnswer(inv -> {
                    String worker = inv.getArgument(1);
                    OffsetDateTime leaseUntil = inv.getArgument(2);
                    synchronized (table) {
                        List<OutboxEvent> batch = new CopyOnWriteArrayList<>();
                        for (OutboxEvent ev : table.values()) {
                            if ("PENDING".equals(ev.getStatus()) && batch.size() < 2) {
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

        List<String> sentKeys = new CopyOnWriteArrayList<>();
        KafkaTemplate mockTemplate = mock(KafkaTemplate.class);
        when(mockTemplate.send(any(ProducerRecord.class))).thenAnswer(inv -> {
            sentKeys.add((String) ((ProducerRecord) inv.getArgument(0)).key());
            return CompletableFuture.completedFuture(null);
        });
        ObjectProvider<KafkaTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mockTemplate);

        EmployeeOutboxRelayScheduler w1 = new EmployeeOutboxRelayScheduler(
                sharedStore, provider, new SimpleMeterRegistry(), true, "emp-relay-1", Duration.ofSeconds(30));
        EmployeeOutboxRelayScheduler w2 = new EmployeeOutboxRelayScheduler(
                sharedStore, provider, new SimpleMeterRegistry(), true, "emp-relay-2", Duration.ofSeconds(30));

        CountDownLatch latch = new CountDownLatch(1);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<?> f1 = pool.submit(() -> { latch.await(); w1.publishPendingEvents(); return null; });
            Future<?> f2 = pool.submit(() -> { latch.await(); w2.publishPendingEvents(); return null; });
            latch.countDown();
            f1.get(5, TimeUnit.SECONDS);
            f2.get(5, TimeUnit.SECONDS);
        }

        assertEquals(4, sentKeys.size());
        assertEquals(4L, sentKeys.stream().distinct().count());
        assertTrue(table.values().stream().allMatch(e -> "PUBLISHED".equals(e.getStatus())));
    }

    private static OutboxEvent event(Long id, String eventId, String key, int retryCount) {
        OutboxEvent e = new OutboxEvent();
        ReflectionTestUtils.setField(e, "id", id);
        e.setEventId(eventId);
        e.setServiceName(EmployeeOutboxPublisher.SERVICE_NAME);
        e.setAggregateType("EMPLOYEE");
        e.setAggregateId(key);
        e.setEventType("EmployeeCreated");
        e.setTopic(EmployeeOutboxPublisher.EMPLOYEE_EVENTS_TOPIC);
        e.setEventKey(key);
        e.setPayload("{\"eventId\":\"" + eventId + "\"}");
        e.setStatus("PROCESSING");
        e.setRetryCount(retryCount);
        return e;
    }
}
