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
import org.springframework.kafka.support.SendResult;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Method;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CompletableFuture;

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
