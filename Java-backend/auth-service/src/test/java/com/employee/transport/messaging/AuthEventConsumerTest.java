package com.employee.transport.messaging;

import com.employee.transport.entity.ProcessedEvent;
import com.employee.transport.entity.UserAccount;
import com.employee.transport.repository.ProcessedEventRepository;
import com.employee.transport.repository.UserAccountRepository;
import com.employee.transport.service.AuthEmployeeCache;
import com.employee.transport.service.TokenRevocationService;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthEventConsumerTest {

    @Mock
    private ProcessedEventRepository processedEventRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private AuthEmployeeCache authEmployeeCache;
    @Mock
    private TokenRevocationService tokenRevocationService;

    @Test
    void processesEmployeeDeactivationOnceAndRevokesTokensDurablyAndInRedis() {
        AuthEventConsumer consumer = new AuthEventConsumer(
                processedEventRepository,
                userAccountRepository,
                authEmployeeCache,
                tokenRevocationService,
                new SimpleMeterRegistry()
        );

        UserAccount account = new UserAccount();
        account.setEmployeeId(55L);
        when(userAccountRepository.findByEmployeeId(55L)).thenReturn(Optional.of(account));

        String payload = """
                {
                  "eventId": "emp-evt-1",
                  "eventType": "EmployeeStatusChanged",
                  "aggregateId": "55",
                  "data": { "employeeId": 55, "employeeCode": "EMP-55", "active": false }
                }
                """;

        when(processedEventRepository.existsByConsumerGroupAndEventId(
                AuthEventConsumer.ONBOARDING_GROUP, "emp-evt-1")).thenReturn(false, true);

        consumer.onEmployeeEvent(payload);
        consumer.onEmployeeEvent(payload);

        assertNotNull(account.getTokenValidAfter());
        verify(userAccountRepository, times(1)).save(account);
        verify(processedEventRepository, times(1)).save(any(ProcessedEvent.class));
        verify(authEmployeeCache, times(1)).evictAll();
        verify(tokenRevocationService, times(1)).revokeTokensIssuedBeforeNow("EMP-55");
    }

    @Test
    void ignoresMissingUserAccountGracefullyOnEmployeeDeactivation() {
        AuthEventConsumer consumer = new AuthEventConsumer(
                processedEventRepository,
                userAccountRepository,
                authEmployeeCache,
                tokenRevocationService,
                new SimpleMeterRegistry()
        );

        when(userAccountRepository.findByEmployeeId(77L)).thenReturn(Optional.empty());
        when(processedEventRepository.existsByConsumerGroupAndEventId(
                AuthEventConsumer.ONBOARDING_GROUP, "emp-evt-no-account")).thenReturn(false);

        String payload = """
                {
                  "eventId": "emp-evt-no-account",
                  "eventType": "EmployeeStatusChanged",
                  "aggregateId": "77",
                  "data": { "employeeId": 77, "employeeCode": "EMP-77", "active": false }
                }
                """;

        consumer.onEmployeeEvent(payload);

        verify(userAccountRepository, never()).save(any());
        verifyNoInteractions(tokenRevocationService);
        verify(processedEventRepository, times(1)).save(any(ProcessedEvent.class));
        verify(authEmployeeCache, times(1)).evictAll();
    }
}
