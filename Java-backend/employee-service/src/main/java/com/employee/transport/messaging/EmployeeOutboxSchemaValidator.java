package com.employee.transport.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Ensures Flyway V6 outbox lease columns exist on shared public.outbox_events before
 * EmployeeOutboxRelayScheduler begins polling. Tolerates brief parallel startup races
 * when orchestrators start trip-service and employee-service simultaneously.
 */
@Component
@ConditionalOnProperty(name = "app.outbox.verify-schema", havingValue = "true", matchIfMissing = true)
public class EmployeeOutboxSchemaValidator implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(EmployeeOutboxSchemaValidator.class);

    private static final String V6_COLUMN_CHECK_SQL = """
            SELECT COUNT(*) FROM information_schema.columns
            WHERE table_schema = 'public'
              AND table_name = 'outbox_events'
              AND column_name IN ('claimed_by', 'claimed_until')
            """;

    private final ObjectProvider<JdbcTemplate> jdbcTemplateProvider;
    private final int waitSeconds;
    private final long pollIntervalMs;

    @Autowired
    public EmployeeOutboxSchemaValidator(
            ObjectProvider<JdbcTemplate> jdbcTemplateProvider,
            @Value("${app.outbox.schema-wait-seconds:30}") int waitSeconds) {
        this(jdbcTemplateProvider, waitSeconds, 1000L);
    }

    EmployeeOutboxSchemaValidator(
            ObjectProvider<JdbcTemplate> jdbcTemplateProvider,
            int waitSeconds,
            long pollIntervalMs) {
        this.jdbcTemplateProvider = jdbcTemplateProvider;
        this.waitSeconds = Math.max(0, waitSeconds);
        this.pollIntervalMs = Math.max(10L, pollIntervalMs);
    }

    @Override
    public void afterPropertiesSet() {
        JdbcTemplate jdbc = jdbcTemplateProvider.getIfAvailable();
        if (jdbc == null) {
            return;
        }
        verifyOrWait(jdbc);
    }

    void verifyOrWait(JdbcTemplate jdbc) {
        long deadline = System.currentTimeMillis() + (waitSeconds * 1000L);
        while (true) {
            try {
                Integer cols = jdbc.queryForObject(V6_COLUMN_CHECK_SQL, Integer.class);
                if (cols != null && cols >= 2) {
                    log.info("Verified public.outbox_events Flyway V6 lease schema (claimed_by, claimed_until)");
                    return;
                }
            } catch (Exception ex) {
                log.debug("Waiting for outbox_events schema readiness: {}", ex.getMessage());
            }

            if (System.currentTimeMillis() >= deadline) {
                throw new IllegalStateException(
                        "Schema mismatch: public.outbox_events is missing Flyway V6 lease columns "
                                + "(claimed_by, claimed_until). Run trip-service Flyway migrations (V1-V6) "
                                + "before starting employee-service.");
            }
            log.info("Waiting for trip-service Flyway V6 migrations on public.outbox_events...");
            try {
                Thread.sleep(pollIntervalMs);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for Flyway V6 schema", ie);
            }
        }
    }
}
