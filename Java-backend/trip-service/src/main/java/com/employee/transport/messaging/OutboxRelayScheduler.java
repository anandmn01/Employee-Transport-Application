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
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);
    static final int MAX_RETRIES = 5;
    static final int BATCH_SIZE = 50;
    static final long SEND_TIMEOUT_SECONDS = 5L;
    static final long LEASE_HEADROOM_SECONDS = 60L;
    // Bounded safely above worst-case single-batch Kafka blocking duration (50 * 5s + 60s = 310s)
    static final Duration DEFAULT_LEASE = Duration.ofSeconds(
            BATCH_SIZE * SEND_TIMEOUT_SECONDS + LEASE_HEADROOM_SECONDS);

    private final OutboxTransactionStore transactionStore;
    @SuppressWarnings("rawtypes")
    private final ObjectProvider<KafkaTemplate> kafkaTemplateProvider;
    private final MeterRegistry meterRegistry;
    private final boolean enabled;
    private final String workerId;
    private final Duration leaseDuration;

    @Autowired
    @SuppressWarnings("rawtypes")
    public OutboxRelayScheduler(
            OutboxTransactionStore transactionStore,
            ObjectProvider<KafkaTemplate> kafkaTemplateProvider,
            MeterRegistry meterRegistry,
            @Value("${app.kafka.enabled:true}") boolean enabled,
            @Value("${app.outbox.lease-seconds:310}") long leaseSeconds) {
        this(transactionStore, kafkaTemplateProvider, meterRegistry, enabled,
                "trip-relay-" + UUID.randomUUID().toString().substring(0, 8),
                Duration.ofSeconds(Math.max(10L, leaseSeconds)));
    }

    @SuppressWarnings("rawtypes")
    OutboxRelayScheduler(
            OutboxTransactionStore transactionStore,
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

        // Phase 1: Short DB transaction commits claim lease and immediately releases pool connection
        List<OutboxEvent> claimed = transactionStore.claimBatch(
                OutboxPublisher.SERVICE_NAME, workerId, leaseDuration, BATCH_SIZE);
        if (claimed.isEmpty()) {
            return;
        }

        long renewThresholdNanos = Math.max(1L, leaseDuration.toNanos() / 2);
        long lastRenewedNanos = System.nanoTime();

        // Phase 2 & 3: Send to Kafka outside DB TX, renewing leases past half-lease and fencing final updates
        for (int i = 0; i < claimed.size(); i++) {
            if (i > 0 && (System.nanoTime() - lastRenewedNanos) >= renewThresholdNanos) {
                List<Long> remainingIds = claimed.subList(i, claimed.size())
                        .stream()
                        .map(OutboxEvent::getId)
                        .toList();
                int renewed = transactionStore.renewBatchLease(remainingIds, workerId, leaseDuration);
                if (renewed > 0) {
                    meterRegistry.counter("etms.outbox.lease_renewed").increment(renewed);
                }
                lastRenewedNanos = System.nanoTime();
            }

            OutboxEvent event = claimed.get(i);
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

                kafkaTemplate.send(record).get(SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS);

                boolean updated = transactionStore.markPublished(event.getId(), workerId);
                if (updated) {
                    meterRegistry.counter("etms.outbox.published", "eventType", event.getEventType())
                            .increment();
                } else {
                    meterRegistry.counter("etms.outbox.lease_lost", "eventType", event.getEventType())
                            .increment();
                    log.warn("Skipped markPublished for eventId={} worker={} because lease was reclaimed",
                            event.getEventId(), workerId);
                }
            } catch (Exception ex) {
                boolean updated = transactionStore.markFailed(
                        event.getId(), workerId, event.getRetryCount(), MAX_RETRIES, ex.getMessage());
                if (!updated) {
                    meterRegistry.counter("etms.outbox.lease_lost", "eventType", event.getEventType())
                            .increment();
                }
                meterRegistry.counter("etms.outbox.failed", "eventType", event.getEventType())
                        .increment();
                log.warn("Outbox publish failed for eventId={} type={} worker={}: {}",
                        event.getEventId(), event.getEventType(), workerId, ex.getMessage());
            }
        }
    }

    String getWorkerId() {
        return workerId;
    }
}
