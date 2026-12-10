package com.employee.transport.messaging;

import com.employee.transport.entity.OutboxEvent;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class EmployeeOutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(EmployeeOutboxRelayScheduler.class);
    static final int MAX_RETRIES = 5;
    static final int BATCH_SIZE = 50;
    static final Duration DEFAULT_LEASE = Duration.ofSeconds(30);

    private final EmployeeOutboxTransactionStore transactionStore;
    @SuppressWarnings("rawtypes")
    private final ObjectProvider<KafkaTemplate> kafkaTemplateProvider;
    private final MeterRegistry meterRegistry;
    private final boolean enabled;
    private final String workerId;
    private final Duration leaseDuration;

    @Autowired
    @SuppressWarnings("rawtypes")
    public EmployeeOutboxRelayScheduler(
            EmployeeOutboxTransactionStore transactionStore,
            ObjectProvider<KafkaTemplate> kafkaTemplateProvider,
            MeterRegistry meterRegistry,
            @Value("${app.kafka.enabled:true}") boolean enabled) {
        this(transactionStore, kafkaTemplateProvider, meterRegistry, enabled,
                "emp-relay-" + UUID.randomUUID().toString().substring(0, 8), DEFAULT_LEASE);
    }

    @SuppressWarnings("rawtypes")
    EmployeeOutboxRelayScheduler(
            EmployeeOutboxTransactionStore transactionStore,
            ObjectProvider<KafkaTemplate> kafkaTemplateProvider,
            MeterRegistry meterRegistry,
            boolean enabled,
            String workerId,
            Duration leaseDuration) {
        this.transactionStore = transactionStore;
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.meterRegistry = meterRegistry;
        this.enabled = enabled;
        this.workerId = workerId;
        this.leaseDuration = leaseDuration;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-ms:2000}")
    @SuppressWarnings({"rawtypes", "unchecked"})
    public void publishPendingEvents() {
        if (!enabled) {
            return;
        }
        KafkaTemplate kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaTemplate == null) {
            return;
        }

        List<OutboxEvent> claimed = transactionStore.claimBatch(
                EmployeeOutboxPublisher.SERVICE_NAME, workerId, leaseDuration, BATCH_SIZE);

        for (OutboxEvent event : claimed) {
            try {
                ProducerRecord record = new ProducerRecord(
                        event.getTopic(),
                        event.getEventKey(),
                        event.getPayload()
                );
                record.headers().add(new RecordHeader(
                        "eventId", event.getEventId().getBytes(StandardCharsets.UTF_8)));
                record.headers().add(new RecordHeader(
                        "eventType", event.getEventType().getBytes(StandardCharsets.UTF_8)));
                if (event.getTraceId() != null) {
                    record.headers().add(new RecordHeader(
                            "traceId", event.getTraceId().getBytes(StandardCharsets.UTF_8)));
                }

                kafkaTemplate.send(record).get(5, TimeUnit.SECONDS);

                boolean updated = transactionStore.markPublished(event.getId(), workerId);
                if (!updated) {
                    log.warn("Skipped employee markPublished for eventId={} because lease was reclaimed",
                            event.getEventId());
                }
                meterRegistry.counter("etms.outbox.published", "eventType", event.getEventType())
                        .increment();
            } catch (Exception ex) {
                transactionStore.markFailed(
                        event.getId(), workerId, event.getRetryCount(), MAX_RETRIES, ex.getMessage());
                meterRegistry.counter("etms.outbox.failed", "eventType", event.getEventType())
                        .increment();
                log.warn("Employee outbox publish failed eventId={} worker={}: {}",
                        event.getEventId(), workerId, ex.getMessage());
            }
        }
    }
}
