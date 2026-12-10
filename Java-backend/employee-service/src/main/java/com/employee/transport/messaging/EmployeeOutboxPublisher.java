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

@Service
@RequiredArgsConstructor
public class EmployeeOutboxPublisher {

    public static final String EMPLOYEE_EVENTS_TOPIC = "employee-events";
    public static final String SERVICE_NAME = "employee-service";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final OutboxEventRepository outboxEventRepository;

    @Transactional(propagation = Propagation.MANDATORY)
    public OutboxEvent enqueue(
            String aggregateType,
            String aggregateId,
            String eventType,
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
        outbox.setTopic(EMPLOYEE_EVENTS_TOPIC);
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
