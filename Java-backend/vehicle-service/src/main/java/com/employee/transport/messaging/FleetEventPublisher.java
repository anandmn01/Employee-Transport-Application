package com.employee.transport.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Service
public class FleetEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(FleetEventPublisher.class);
    private static final String TOPIC = "fleet-events";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @SuppressWarnings("rawtypes")
    private final ObjectProvider<KafkaTemplate> kafkaTemplateProvider;
    private final boolean kafkaEnabled;

    @SuppressWarnings("rawtypes")
    public FleetEventPublisher(
            ObjectProvider<KafkaTemplate> kafkaTemplateProvider,
            @Value("${app.kafka.enabled:true}") boolean kafkaEnabled) {
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.kafkaEnabled = kafkaEnabled;
    }

    public void publishVehicleChanged(Long vehicleId, String vehicleNumber, boolean active) {
        if (!kafkaEnabled) {
            return;
        }
        String eventId = UUID.randomUUID().toString();
        String traceId = MDC.get("traceId");
        String payload = JSON.writeValueAsString(Map.of(
                "eventId", eventId,
                "eventType", "VehicleChanged",
                "aggregateType", "VEHICLE",
                "aggregateId", String.valueOf(vehicleId),
                "occurredAt", OffsetDateTime.now().toString(),
                "traceId", traceId != null ? traceId : "",
                "data", Map.of("vehicleId", vehicleId, "vehicleNumber", vehicleNumber, "active", active)
        ));
        sendAfterCommit("vehicle-" + vehicleId, payload);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void sendAfterCommit(String key, String payload) {
        KafkaTemplate template = kafkaTemplateProvider.getIfAvailable();
        if (template == null) {
            return;
        }
        Runnable task = () -> {
            try {
                template.send(TOPIC, key, payload);
            } catch (Exception ex) {
                log.warn("Non-fatal fleet-events Kafka publish error for key={}: {}",
                        key, ex.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    task.run();
                }
            });
        } else {
            task.run();
        }
    }
}
