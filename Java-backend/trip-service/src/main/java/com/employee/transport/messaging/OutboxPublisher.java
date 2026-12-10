package com.employee.transport.messaging;

import com.employee.transport.entity.OutboxEvent;
import com.employee.transport.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

/**
 * Enqueues domain events inside the caller's database transaction (Transactional Outbox pattern).
 * Guarantees that DB state and outgoing Kafka events commit or roll back atomically.
 */
@Service
@RequiredArgsConstructor
public class OutboxPublisher {

    public static final String TRIP_EVENTS_TOPIC = "trip-events";
    public static final String SERVICE_NAME = "trip-service";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final OutboxEventRepository outboxEventRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public OutboxEvent enqueue(
            String aggregateType,
            String aggregateId,
            String eventType,
            String topic,
            String eventKey,
            Map<String, Object> data) {

        String eventId = UUID.randomUUID().toString();
        String traceId = MDC.get("traceId");
        OffsetDateTime now = OffsetDateTime.now();

        DomainEventEnvelope envelope = new DomainEventEnvelope(
                eventId,
                eventType,
                aggregateType,
                aggregateId,
                now.toString(),
                traceId,
                data
        );

        OutboxEvent outbox = new OutboxEvent();
        outbox.setEventId(eventId);
        outbox.setServiceName(SERVICE_NAME);
        outbox.setAggregateType(aggregateType);
        outbox.setAggregateId(aggregateId);
        outbox.setEventType(eventType);
        outbox.setTopic(topic);
        outbox.setEventKey(eventKey);
        outbox.setPayload(JSON.writeValueAsString(envelope));
        outbox.setTraceId(traceId);
        outbox.setStatus("PENDING");
        outbox.setRetryCount(0);
        outbox.setNextAttemptAt(now);
        outbox.setCreatedAt(now);

        return outboxEventRepository.save(outbox);
    }
}
