package com.employee.transport.messaging;

import com.employee.transport.entity.OutboxEvent;
import com.employee.transport.entity.ProcessedEvent;
import com.employee.transport.entity.TripAuditLog;
import com.employee.transport.repository.OutboxEventRepository;
import com.employee.transport.repository.ProcessedEventRepository;
import com.employee.transport.repository.TripAuditLogRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.kafka.autoconfigure.KafkaAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.repository.query.FluentQuery;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = TripKafkaDeliveryEmbeddedTest.KafkaTestConfig.class)
@EmbeddedKafka(
        partitions = 3,
        topics = {
                OutboxPublisher.TRIP_EVENTS_TOPIC,
                "employee-events",
                "fleet-events"
        }
)
@TestPropertySource(properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.admin.fail-fast=false",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "app.kafka.enabled=true",
        "app.kafka.retry-delay-ms=100"
})
@DirtiesContext
class TripKafkaDeliveryEmbeddedTest {

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private InMemoryProcessedEventRepo processedRepo;

    @Autowired
    private InMemoryAuditLogRepo auditLogRepo;

    @Autowired
    private MeterRegistry meterRegistry;

    @Test
    void verifiesTripEventOrderingDuplicateIdempotencyAndDltRecoveryOnEmbeddedKafka() throws Exception {
        // 1. Ordered lifecycle events for the SAME trip (same partition key "trip-42")
        List<String> types = List.of("TripConfirmed", "DriverAssigned", "TripCancelled");
        for (int i = 0; i < types.size(); i++) {
            String evtId = "ordered-evt-" + i;
            String payload = payloadJson(evtId, types.get(i), "42", false);
            kafkaTemplate.send(OutboxPublisher.TRIP_EVENTS_TOPIC, "trip-42", payload)
                    .get(5, TimeUnit.SECONDS);
        }

        waitUntil(() -> auditLogRepo.saved.size() >= 3, 10_000);
        List<String> observedOrder = auditLogRepo.saved.stream()
                .filter(a -> Long.valueOf(42L).equals(a.getTripId()))
                .map(TripAuditLog::getEventType)
                .toList();
        assertEquals(types, observedOrder);

        // 2. At-least-once duplicate republication with identical eventId -> consumer deduplicates
        String dupPayload = payloadJson("ordered-evt-1", "DriverAssigned", "42", false);
        kafkaTemplate.send(OutboxPublisher.TRIP_EVENTS_TOPIC, "trip-42", dupPayload)
                .get(5, TimeUnit.SECONDS);
        Thread.sleep(600);
        long matchingCount = auditLogRepo.saved.stream()
                .filter(a -> "ordered-evt-1".equals(a.getEventId()))
                .count();
        assertEquals(1L, matchingCount);

        // 3. Poison pill routes through retry topics -> -dlt, then remediated message recovers cleanly
        String poisonPayload = payloadJson("poison-evt-1", "TripConfirmed", "88", true);
        kafkaTemplate.send(OutboxPublisher.TRIP_EVENTS_TOPIC, "trip-88", poisonPayload)
                .get(5, TimeUnit.SECONDS);

        waitUntil(() -> meterRegistry.counter(
                "etms.kafka.dlt", "topic", "trip-events-dlt").count() >= 1.0, 15_000);
        assertFalse(auditLogRepo.saved.stream().anyMatch(a -> "poison-evt-1".equals(a.getEventId())));

        String remediatedPayload = payloadJson("remediated-evt-1", "TripConfirmed", "88", false);
        kafkaTemplate.send(OutboxPublisher.TRIP_EVENTS_TOPIC, "trip-88", remediatedPayload)
                .get(5, TimeUnit.SECONDS);
        waitUntil(() -> auditLogRepo.saved.stream()
                .anyMatch(a -> "remediated-evt-1".equals(a.getEventId())), 10_000);
    }

    private static void waitUntil(java.util.function.BooleanSupplier condition, long timeoutMs)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(100);
        }
        fail("Condition not met within " + timeoutMs + "ms");
    }

    private static String payloadJson(String eventId, String eventType, String tripId, boolean simulateFailure) {
        return """
                {
                  "eventId": "%s",
                  "eventType": "%s",
                  "aggregateType": "TRIP",
                  "aggregateId": "%s",
                  "traceId": "trace-test-1",
                  "data": { "tripId": %s, "driverId": 20, "vehicleId": 30, "passengerCount": 3, "releasedPassengers": 3, "tripDate": "2026-12-11", "shift": "S1", "simulateFailure": %s }
                }
                """.formatted(eventId, eventType, tripId, tripId, simulateFailure);
    }

    @Configuration
    @ImportAutoConfiguration(KafkaAutoConfiguration.class)
    @EnableKafka
    @Import(TripEventConsumer.class)
    static class KafkaTestConfig {

        @Bean
        ProducerFactory<String, String> producerFactory(EmbeddedKafkaBroker broker) {
            return new DefaultKafkaProducerFactory<>(Map.of(
                    ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString(),
                    ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                    ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class
            ));
        }

        @Bean
        KafkaTemplate<String, String> kafkaTemplate(ProducerFactory<String, String> pf) {
            return new KafkaTemplate<>(pf);
        }

        @Bean
        ConsumerFactory<String, String> consumerFactory(EmbeddedKafkaBroker broker) {
            return new DefaultKafkaConsumerFactory<>(Map.of(
                    ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, broker.getBrokersAsString(),
                    ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                    ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                    ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class
            ));
        }

        @Bean
        ConcurrentKafkaListenerContainerFactory<String, String> kafkaListenerContainerFactory(
                ConsumerFactory<String, String> cf) {
            ConcurrentKafkaListenerContainerFactory<String, String> factory =
                    new ConcurrentKafkaListenerContainerFactory<>();
            factory.setConsumerFactory(cf);
            return factory;
        }

        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }

        @Bean
        InMemoryProcessedEventRepo processedEventRepository() {
            return new InMemoryProcessedEventRepo();
        }

        @Bean
        InMemoryAuditLogRepo tripAuditLogRepository() {
            return new InMemoryAuditLogRepo();
        }
    }

    static class InMemoryProcessedEventRepo implements ProcessedEventRepository {
        final Set<String> keys = ConcurrentHashMap.newKeySet();

        @Override
        public boolean existsByConsumerGroupAndEventId(String consumerGroup, String eventId) {
            return keys.contains(consumerGroup + "::" + eventId);
        }

        @Override
        public <S extends ProcessedEvent> S save(S entity) {
            keys.add(entity.getConsumerGroup() + "::" + entity.getEventId());
            return entity;
        }

        @Override public void flush() {}
        @Override public <S extends ProcessedEvent> S saveAndFlush(S entity) { return save(entity); }
        @Override public <S extends ProcessedEvent> List<S> saveAllAndFlush(Iterable<S> entities) { return List.of(); }
        @Override public void deleteAllInBatch(Iterable<ProcessedEvent> entities) {}
        @Override public void deleteAllByIdInBatch(Iterable<Long> ids) {}
        @Override public void deleteAllInBatch() {}
        @Override public ProcessedEvent getOne(Long id) { return null; }
        @Override public ProcessedEvent getById(Long id) { return null; }
        @Override public ProcessedEvent getReferenceById(Long id) { return null; }
        @Override public <S extends ProcessedEvent> List<S> findAll(Example<S> example) { return List.of(); }
        @Override public <S extends ProcessedEvent> List<S> findAll(Example<S> example, Sort sort) { return List.of(); }
        @Override public <S extends ProcessedEvent> List<S> saveAll(Iterable<S> entities) { return List.of(); }
        @Override public Optional<ProcessedEvent> findById(Long id) { return Optional.empty(); }
        @Override public boolean existsById(Long id) { return false; }
        @Override public List<ProcessedEvent> findAll() { return List.of(); }
        @Override public List<ProcessedEvent> findAllById(Iterable<Long> ids) { return List.of(); }
        @Override public long count() { return keys.size(); }
        @Override public void deleteById(Long id) {}
        @Override public void delete(ProcessedEvent entity) {}
        @Override public void deleteAllById(Iterable<? extends Long> ids) {}
        @Override public void deleteAll(Iterable<? extends ProcessedEvent> entities) {}
        @Override public void deleteAll() {}
        @Override public List<ProcessedEvent> findAll(Sort sort) { return List.of(); }
        @Override public Page<ProcessedEvent> findAll(Pageable pageable) { return Page.empty(); }
        @Override public <S extends ProcessedEvent> Optional<S> findOne(Example<S> example) { return Optional.empty(); }
        @Override public <S extends ProcessedEvent> Page<S> findAll(Example<S> example, Pageable pageable) { return Page.empty(); }
        @Override public <S extends ProcessedEvent> long count(Example<S> example) { return 0; }
        @Override public <S extends ProcessedEvent> boolean exists(Example<S> example) { return false; }
        @Override public <S extends ProcessedEvent, R> R findBy(Example<S> example, Function<FluentQuery.FetchableFluentQuery<S>, R> queryFunction) { return null; }
    }

    static class InMemoryAuditLogRepo implements TripAuditLogRepository {
        final List<TripAuditLog> saved = new CopyOnWriteArrayList<>();

        @Override
        public <S extends TripAuditLog> S save(S entity) {
            saved.add(entity);
            return entity;
        }

        @Override
        public List<TripAuditLog> findTop50ByOrderByCreatedAtDesc() {
            return saved;
        }

        @Override public void flush() {}
        @Override public <S extends TripAuditLog> S saveAndFlush(S entity) { return save(entity); }
        @Override public <S extends TripAuditLog> List<S> saveAllAndFlush(Iterable<S> entities) { return List.of(); }
        @Override public void deleteAllInBatch(Iterable<TripAuditLog> entities) {}
        @Override public void deleteAllByIdInBatch(Iterable<Long> ids) {}
        @Override public void deleteAllInBatch() {}
        @Override public TripAuditLog getOne(Long id) { return null; }
        @Override public TripAuditLog getById(Long id) { return null; }
        @Override public TripAuditLog getReferenceById(Long id) { return null; }
        @Override public <S extends TripAuditLog> List<S> findAll(Example<S> example) { return List.of(); }
        @Override public <S extends TripAuditLog> List<S> findAll(Example<S> example, Sort sort) { return List.of(); }
        @Override public <S extends TripAuditLog> List<S> saveAll(Iterable<S> entities) { return List.of(); }
        @Override public Optional<TripAuditLog> findById(Long id) { return Optional.empty(); }
        @Override public boolean existsById(Long id) { return false; }
        @Override public List<TripAuditLog> findAll() { return saved; }
        @Override public List<TripAuditLog> findAllById(Iterable<Long> ids) { return List.of(); }
        @Override public long count() { return saved.size(); }
        @Override public void deleteById(Long id) {}
        @Override public void delete(TripAuditLog entity) {}
        @Override public void deleteAllById(Iterable<? extends Long> ids) {}
        @Override public void deleteAll(Iterable<? extends TripAuditLog> entities) {}
        @Override public void deleteAll() {}
        @Override public List<TripAuditLog> findAll(Sort sort) { return saved; }
        @Override public Page<TripAuditLog> findAll(Pageable pageable) { return Page.empty(); }
        @Override public <S extends TripAuditLog> Optional<S> findOne(Example<S> example) { return Optional.empty(); }
        @Override public <S extends TripAuditLog> Page<S> findAll(Example<S> example, Pageable pageable) { return Page.empty(); }
        @Override public <S extends TripAuditLog> long count(Example<S> example) { return 0; }
        @Override public <S extends TripAuditLog> boolean exists(Example<S> example) { return false; }
        @Override public <S extends TripAuditLog, R> R findBy(Example<S> example, Function<FluentQuery.FetchableFluentQuery<S>, R> queryFunction) { return null; }
    }
}
