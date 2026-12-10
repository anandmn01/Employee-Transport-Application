package com.employee.transport.messaging;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DomainEventEnvelope {

    private String eventId;
    private String eventType;
    private String aggregateType;
    private String aggregateId;
    private String occurredAt;
    private String traceId;
    private Map<String, Object> data;
}
