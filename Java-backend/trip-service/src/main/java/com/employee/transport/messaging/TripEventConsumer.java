package com.employee.transport.messaging;

import com.employee.transport.entity.ProcessedEvent;
import com.employee.transport.entity.TripAuditLog;
import com.employee.transport.repository.ProcessedEventRepository;
import com.employee.transport.repository.TripAuditLogRepository;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class TripEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(TripEventConsumer.class);
    public static final String AUDIT_GROUP = "trip-audit-notification-group";
    public static final String CACHE_GROUP = "trip-cache-eviction-group";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ProcessedEventRepository processedEventRepository;
    private final TripAuditLogRepository tripAuditLogRepository;
    private final ObjectProvider<CacheManager> cacheManagerProvider;
    private final MeterRegistry meterRegistry;

    @RetryableTopic(
            attempts = "3",
            backOff = @BackOff(delayString = "${app.kafka.retry-delay-ms:1000}", multiplier = 2.0),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(
            topics = OutboxPublisher.TRIP_EVENTS_TOPIC,
            groupId = AUDIT_GROUP,
            autoStartup = "${app.kafka.enabled:true}"
    )
    @Transactional
    public void onTripEvent(
            String payload,
            @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key) {

        DomainEventEnvelope envelope = JSON.readValue(payload, DomainEventEnvelope.class);
        if (envelope == null || envelope.getEventId() == null) {
            return;
        }

        // Simulation toggle to verify retry topics and DLT routing safely during learning exercises
        Map<String, Object> data = envelope.getData();
        if (data != null && Boolean.TRUE.equals(data.get("simulateFailure"))) {
            throw new IllegalStateException(
                    "Simulated consumer failure for eventId=" + envelope.getEventId());
        }

        if (processedEventRepository.existsByConsumerGroupAndEventId(
                AUDIT_GROUP, envelope.getEventId())) {
            log.info("Skipping duplicate Kafka event eventId={} group={}",
                    envelope.getEventId(), AUDIT_GROUP);
            return;
        }

        ProcessedEvent marker = new ProcessedEvent();
        marker.setConsumerGroup(AUDIT_GROUP);
        marker.setEventId(envelope.getEventId());
        marker.setEventType(envelope.getEventType());
        marker.setAggregateId(envelope.getAggregateId() != null ? envelope.getAggregateId() : "0");
        processedEventRepository.save(marker);

        TripAuditLog audit = new TripAuditLog();
        audit.setEventId(envelope.getEventId());
        audit.setEventType(envelope.getEventType());
        audit.setTripId(parseLongSafe(envelope.getAggregateId()));
        audit.setTraceId(envelope.getTraceId());
        audit.setSummary(buildTripSummary(envelope));
        tripAuditLogRepository.save(audit);

        meterRegistry.counter("etms.kafka.consumed",
                "group", AUDIT_GROUP, "eventType", envelope.getEventType()).increment();
        log.info("Processed trip event type={} key={} eventId={} traceId={} summary={}",
                envelope.getEventType(), key, envelope.getEventId(),
                envelope.getTraceId(), audit.getSummary());
    }

    @DltHandler
    public void onTripEventDlt(
            String payload,
            @Header(name = KafkaHeaders.RECEIVED_TOPIC, required = false) String topic) {
        meterRegistry.counter("etms.kafka.dlt", "topic", topic != null ? topic : "unknown").increment();
        log.error("Message sent to Dead-Letter Topic={} payload={}", topic, payload);
    }

    @KafkaListener(
            topics = {"employee-events", "fleet-events"},
            groupId = CACHE_GROUP,
            autoStartup = "${app.kafka.enabled:true}"
    )
    @Transactional
    public void onCatalogEvent(String payload) {
        DomainEventEnvelope envelope = JSON.readValue(payload, DomainEventEnvelope.class);
        if (envelope == null || envelope.getEventId() == null) {
            return;
        }
        if (processedEventRepository.existsByConsumerGroupAndEventId(
                CACHE_GROUP, envelope.getEventId())) {
            return;
        }

        ProcessedEvent marker = new ProcessedEvent();
        marker.setConsumerGroup(CACHE_GROUP);
        marker.setEventId(envelope.getEventId());
        marker.setEventType(envelope.getEventType());
        marker.setAggregateId(envelope.getAggregateId() != null ? envelope.getAggregateId() : "0");
        processedEventRepository.save(marker);

        evictCaches("trips:availability", "trips:activeAreas", "trips:activeVehicles",
                "trips:driversById", "trips:vehiclesById", "trips:employeesByCode");

        if ("EmployeeCreated".equals(envelope.getEventType())) {
            TripAuditLog audit = new TripAuditLog();
            audit.setEventId(envelope.getEventId());
            audit.setEventType(envelope.getEventType());
            audit.setEmployeeId(parseLongSafe(envelope.getAggregateId()));
            audit.setTraceId(envelope.getTraceId());
            audit.setSummary("Employee onboarding event synced for ID " + envelope.getAggregateId());
            tripAuditLogRepository.save(audit);
        }

        meterRegistry.counter("etms.kafka.consumed",
                "group", CACHE_GROUP, "eventType", envelope.getEventType()).increment();
    }

    private void evictCaches(String... names) {
        CacheManager cm = cacheManagerProvider.getIfAvailable();
        if (cm == null) {
            return;
        }
        for (String name : names) {
            Cache cache = cm.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }
    }

    private String buildTripSummary(DomainEventEnvelope envelope) {
        Map<String, Object> data = envelope.getData();
        return switch (envelope.getEventType()) {
            case "TripConfirmed" -> "Trip #" + envelope.getAggregateId()
                    + " confirmed (date=" + safeStr(data, "tripDate")
                    + ", shift=" + safeStr(data, "shift")
                    + ", passengers=" + safeStr(data, "passengerCount") + ")";
            case "DriverAssigned" -> "Trip #" + envelope.getAggregateId()
                    + " assigned driverId=" + safeStr(data, "driverId")
                    + ", vehicleId=" + safeStr(data, "vehicleId");
            case "TripCancelled" -> "Trip #" + envelope.getAggregateId()
                    + " cancelled; passengers notified & freed ("
                    + safeStr(data, "releasedPassengers") + ")";
            default -> envelope.getEventType() + " on aggregate " + envelope.getAggregateId();
        };
    }

    private String safeStr(Map<String, Object> data, String key) {
        return data != null && data.get(key) != null ? String.valueOf(data.get(key)) : "-";
    }

    private Long parseLongSafe(String value) {
        try {
            return value != null ? Long.parseLong(value) : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
