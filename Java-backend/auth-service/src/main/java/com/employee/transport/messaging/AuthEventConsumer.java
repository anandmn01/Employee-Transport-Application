package com.employee.transport.messaging;

import com.employee.transport.entity.ProcessedEvent;
import com.employee.transport.repository.ProcessedEventRepository;
import com.employee.transport.repository.UserAccountRepository;
import com.employee.transport.service.AuthEmployeeCache;
import com.employee.transport.service.TokenRevocationService;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.DltHandler;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class AuthEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(AuthEventConsumer.class);
    public static final String ONBOARDING_GROUP = "employee-onboarding-group";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ProcessedEventRepository processedEventRepository;
    private final UserAccountRepository userAccountRepository;
    private final AuthEmployeeCache authEmployeeCache;
    private final TokenRevocationService tokenRevocationService;
    private final MeterRegistry meterRegistry;

    @RetryableTopic(
            attempts = "3",
            backOff = @BackOff(delay = 1000, multiplier = 2.0),
            dltTopicSuffix = "-dlt"
    )
    @KafkaListener(
            topics = "employee-events",
            groupId = ONBOARDING_GROUP,
            autoStartup = "${app.kafka.enabled:true}"
    )
    @Transactional
    public void onEmployeeEvent(String payload) {
        Map<String, Object> envelope = JSON.readValue(payload, new TypeReference<>() {});
        String eventId = asString(envelope.get("eventId"));
        String eventType = asString(envelope.get("eventType"));
        String aggregateId = asString(envelope.get("aggregateId"));
        if (eventId == null || eventType == null) {
            return;
        }

        if (processedEventRepository.existsByConsumerGroupAndEventId(ONBOARDING_GROUP, eventId)) {
            return;
        }

        ProcessedEvent marker = new ProcessedEvent();
        marker.setConsumerGroup(ONBOARDING_GROUP);
        marker.setEventId(eventId);
        marker.setEventType(eventType);
        marker.setAggregateId(aggregateId != null ? aggregateId : "0");
        processedEventRepository.save(marker);

        authEmployeeCache.evictAll();

        @SuppressWarnings("unchecked")
        Map<String, Object> data = envelope.get("data") instanceof Map<?, ?> map
                ? (Map<String, Object>) map
                : Map.of();
        String employeeCode = asString(data.get("employeeCode"));

        if ("EmployeeStatusChanged".equals(eventType)
                && Boolean.FALSE.equals(data.get("active"))
                && employeeCode != null) {
            Long empId = parseLongSafe(aggregateId);
            if (empId != null) {
                var accountOpt = userAccountRepository.findByEmployeeId(empId);
                if (accountOpt.isEmpty()) {
                    log.info("Skipping JWT revocation for deactivated employeeCode={} employeeId={} (no login account provisioned)",
                            employeeCode, empId);
                } else {
                    var account = accountOpt.get();
                    account.setTokenValidAfter(Instant.now());
                    userAccountRepository.save(account);
                    tokenRevocationService.revokeTokensIssuedBeforeNow(employeeCode);
                    log.info("Revoked active JWTs after employee deactivation event employeeCode={} eventId={}",
                            employeeCode, eventId);
                }
            } else {
                tokenRevocationService.revokeTokensIssuedBeforeNow(employeeCode);
                log.info("Revoked active JWTs after employee deactivation event employeeCode={} eventId={}",
                        employeeCode, eventId);
            }
        } else if ("EmployeeCreated".equals(eventType)) {
            log.info("Auth onboarding consumer synced EmployeeCreated employeeCode={} eventId={}",
                    employeeCode, eventId);
        }

        meterRegistry.counter("etms.kafka.consumed",
                "group", ONBOARDING_GROUP, "eventType", eventType).increment();
    }

    @DltHandler
    public void onEmployeeEventDlt(
            String payload,
            @Header(name = KafkaHeaders.RECEIVED_TOPIC, required = false) String topic) {
        meterRegistry.counter("etms.kafka.dlt", "topic", topic != null ? topic : "unknown").increment();
        log.error("Auth consumer DLT topic={} payload={}", topic, payload);
    }

    private String asString(Object value) {
        return value != null ? String.valueOf(value) : null;
    }

    private Long parseLongSafe(String value) {
        try {
            return value != null ? Long.parseLong(value) : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
