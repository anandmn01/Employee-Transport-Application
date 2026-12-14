package com.employee.transport.service;

import com.employee.transport.exception.DurableRevocationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Records and queries token revocation markers across BOTH:
 * 1) Isolated non-evicting Redis (redis-security) for O(1) Gateway validation
 * 2) Durable PostgreSQL storage (V5 user_accounts.token_valid_after + V7 revoked_tokens)
 *
 * If Redis writes fail, the warmed sentinel key is invalidated so API Gateway immediately falls back
 * to PostgreSQL-backed revocation verification instead of trusting stale cache state.
 */
@Service
public class TokenRevocationService {

    public static final String REVOKED_BEFORE_PREFIX = "auth:revoked-before:";
    public static final String REVOKED_JTI_PREFIX = "auth:revoked-jti:";
    public static final String WARMED_SENTINEL_KEY = "auth:revocation:warmed";
    public static final String SENTINEL_INVALIDATED_VALUE = "INVALIDATED";

    private static final Logger log = LoggerFactory.getLogger(TokenRevocationService.class);
    private static final Duration RETENTION = Duration.ofHours(25);
    private static final long MAX_RECONCILE_BACKOFF_MS = 60_000L;

    private final RevocationRedisClient revocationRedisClient;
    private final ObjectProvider<JdbcTemplate> jdbcTemplateProvider;
    private final ObjectProvider<ApplicationEventPublisher> eventPublisherProvider;
    private final long reconcileBaseDelayMs;
    private final AtomicBoolean sentinelInvalidationPending = new AtomicBoolean(false);
    private final AtomicBoolean redisSecurityStateTrustworthy = new AtomicBoolean(false);
    private final AtomicReference<String> activeSentinelToken = new AtomicReference<>();
    private final AtomicBoolean reconciliationInProgress = new AtomicBoolean(false);
    private final AtomicBoolean postgresStoreFailed = new AtomicBoolean(false);
    private final AtomicInteger consecutiveReconcileFailures = new AtomicInteger(0);
    private final AtomicLong nextReconcileAllowedAtMs = new AtomicLong(0L);

    @Autowired
    public TokenRevocationService(
            RevocationRedisClient revocationRedisClient,
            ObjectProvider<JdbcTemplate> jdbcTemplateProvider,
            ObjectProvider<ApplicationEventPublisher> eventPublisherProvider,
            @Value("${app.security.revocation.reconcile-base-delay-ms:5000}") long reconcileBaseDelayMs) {
        this.revocationRedisClient = revocationRedisClient;
        this.jdbcTemplateProvider = jdbcTemplateProvider;
        this.eventPublisherProvider = eventPublisherProvider;
        this.reconcileBaseDelayMs = Math.max(100L, reconcileBaseDelayMs);
    }

    public TokenRevocationService(
            RevocationRedisClient revocationRedisClient,
            ObjectProvider<JdbcTemplate> jdbcTemplateProvider,
            ObjectProvider<ApplicationEventPublisher> eventPublisherProvider) {
        this(revocationRedisClient, jdbcTemplateProvider, eventPublisherProvider, 5000L);
    }

    public TokenRevocationService(
            RevocationRedisClient revocationRedisClient,
            ObjectProvider<JdbcTemplate> jdbcTemplateProvider) {
        this(revocationRedisClient, jdbcTemplateProvider, null, 5000L);
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warmRedisFromDatabase() {
        activeSentinelToken.set(null);
        redisSecurityStateTrustworthy.set(false);
        StringRedisTemplate redis = revocationRedisClient.getTemplate();
        boolean sentinelDeleted = false;
        if (redis != null) {
            sentinelDeleted = tryDeleteSentinel(redis);
            if (!sentinelDeleted) {
                // DEL failed while Redis may still serve stale sentinel to Gateway: immediately attempt
                // overwrite / expiry fallback so Gateway refuses the warmed-cache fast path.
                boolean fallbackInvalidated = tryFallbackSentinelInvalidation(redis);
                sentinelInvalidationPending.set(!fallbackInvalidated);
            }
        }

        JdbcTemplate jdbc = requireJdbcTemplateOrRefuseTraffic();

        final List<Object[]> revokedJtis;
        final List<Object[]> cutoffs;
        try {
            revokedJtis = jdbc.query(
                    "SELECT jti, expires_at FROM public.revoked_tokens WHERE expires_at > CURRENT_TIMESTAMP",
                    (rs, rowNum) -> new Object[]{rs.getString("jti"), rs.getTimestamp("expires_at")});

            cutoffs = jdbc.query("""
                    SELECT e.employee_code, ua.token_valid_after
                    FROM public.user_accounts ua
                    JOIN public.employees e ON ua.employee_id = e.id
                    WHERE ua.token_valid_after IS NOT NULL
                    """,
                    (rs, rowNum) -> new Object[]{rs.getString("employee_code"), rs.getTimestamp("token_valid_after")});
            postgresStoreFailed.set(false);
        } catch (Exception ex) {
            postgresStoreFailed.set(true);
            markRedisUntrustworthy();
            throw new DurableRevocationException(
                    "Unable to query PostgreSQL durable revocation store during Redis reconciliation", ex);
        }

        if (redis == null) {
            // Redis is optional for local development: PostgreSQL store is verified ready.
            activeSentinelToken.set(null);
            redisSecurityStateTrustworthy.set(false);
            sentinelInvalidationPending.set(false);
            consecutiveReconcileFailures.set(0);
            nextReconcileAllowedAtMs.set(0L);
            publishReadiness(ReadinessState.ACCEPTING_TRAFFIC);
            log.info("Redis revocation cache not configured; verified PostgreSQL durable store and marking service ready");
            return;
        }
        if (!sentinelDeleted) {
            markRedisUntrustworthy();
            log.error("Startup sentinel deletion failed for {}; keeping Redis security state untrusted and Auth Service readiness unhealthy",
                    WARMED_SENTINEL_KEY);
            return;
        }

        try {
            Instant now = Instant.now();
            for (Object[] row : revokedJtis) {
                String jti = (String) row[0];
                Timestamp exp = (Timestamp) row[1];
                if (jti == null || exp == null) {
                    continue;
                }
                Duration ttl = Duration.between(now, exp.toInstant());
                if (!ttl.isNegative() && !ttl.isZero()) {
                    redis.opsForValue().set(REVOKED_JTI_PREFIX + jti.trim(), "1", ttl);
                }
            }

            for (Object[] row : cutoffs) {
                String code = (String) row[0];
                Timestamp cutoff = (Timestamp) row[1];
                if (code == null || cutoff == null) {
                    continue;
                }
                redis.opsForValue().set(
                        REVOKED_BEFORE_PREFIX + code.trim(),
                        String.valueOf(cutoff.toInstant().getEpochSecond()),
                        RETENTION);
            }

            // Generate a fresh sync epoch token so Gateway never trusts stale sentinels left before a restart.
            String nextEpoch = "sync-" + UUID.randomUUID();
            redis.opsForValue().set(WARMED_SENTINEL_KEY, nextEpoch, RETENTION);
            sentinelInvalidationPending.set(false);
            markRedisTrustworthy(nextEpoch);
            log.info("Warmed security revocation Redis cache from PostgreSQL durable store (jtis={}, cutoffs={})",
                    revokedJtis.size(), cutoffs.size());
        } catch (Exception ex) {
            invalidateWarmedSentinel(redis);
            log.warn("Unable to populate security revocation cache in Redis; leaving {} absent: {}",
                    WARMED_SENTINEL_KEY, ex.getMessage());
        }
    }

    @Scheduled(fixedDelayString = "${app.security.revocation.reconcile-poll-ms:5000}")
    public void reconcileRedisIfNeeded() {
        StringRedisTemplate redis = revocationRedisClient.getTemplate();
        if (redis == null) {
            return;
        }
        if (redisSecurityStateTrustworthy.get() && !sentinelInvalidationPending.get()) {
            return;
        }
        long nowMs = System.currentTimeMillis();
        if (nowMs < nextReconcileAllowedAtMs.get()) {
            return;
        }
        if (!reconciliationInProgress.compareAndSet(false, true)) {
            return;
        }
        try {
            warmRedisFromDatabase();
            if (!redisSecurityStateTrustworthy.get() || sentinelInvalidationPending.get()) {
                recordReconcileBackoff(System.currentTimeMillis());
            }
        } catch (Exception ex) {
            recordReconcileBackoff(System.currentTimeMillis());
            log.warn("Scheduled Redis revocation reconciliation failed (attempt={}): {}",
                    consecutiveReconcileFailures.get(), ex.getMessage());
        } finally {
            reconciliationInProgress.set(false);
        }
    }

    public boolean isRedisSecurityStateTrustworthy() {
        return redisSecurityStateTrustworthy.get();
    }

    public boolean isSentinelInvalidationPending() {
        return sentinelInvalidationPending.get();
    }

    public String getActiveSentinelToken() {
        return activeSentinelToken.get();
    }

    public boolean isPostgresStoreFailed() {
        return postgresStoreFailed.get();
    }

    public void revokeTokensIssuedBeforeNow(String employeeCode) {
        if (employeeCode == null || employeeCode.isBlank()) {
            throw new IllegalArgumentException("Employee code must not be blank");
        }
        String normalizedCode = employeeCode.trim();
        Instant cutoff = Instant.now();

        JdbcTemplate jdbc = requireJdbcTemplate();
        int updatedRows;
        try {
            updatedRows = jdbc.update("""
                    UPDATE public.user_accounts ua
                    SET token_valid_after = GREATEST(COALESCE(ua.token_valid_after, ?), ?)
                    FROM public.employees e
                    WHERE ua.employee_id = e.id
                      AND e.employee_code = ?
                    """, Timestamp.from(cutoff), Timestamp.from(cutoff), normalizedCode);
        } catch (Exception ex) {
            log.error("Failed to persist durable user-wide token revocation cutoff for {}: {}",
                    normalizedCode, ex.getMessage());
            throw new DurableRevocationException(
                    "Unable to record durable user revocation cutoff; please retry.", ex);
        }

        if (updatedRows <= 0) {
            log.warn("User-wide revocation skipped/rejected: no user_accounts row matched employeeCode={}",
                    normalizedCode);
            throw new IllegalArgumentException(
                    "User account not found for employee: " + normalizedCode);
        }

        writeRevocationMarkerToRedis(
                REVOKED_BEFORE_PREFIX + normalizedCode,
                String.valueOf(cutoff.getEpochSecond()),
                RETENTION,
                "user cutoff employeeCode=" + normalizedCode);
    }

    public void revokeTokenId(String jti, Duration ttl) {
        if (jti == null || jti.isBlank()) {
            throw new IllegalArgumentException("Token identifier (jti) must not be blank");
        }
        String normalizedJti = jti.trim();
        Duration effectiveTtl = (ttl == null || ttl.isNegative() || ttl.isZero())
                ? Duration.ofMinutes(5)
                : ttl;

        JdbcTemplate jdbc = requireJdbcTemplate();
        try {
            Timestamp expiresAt = Timestamp.from(Instant.now().plus(effectiveTtl));
            jdbc.update("""
                    INSERT INTO public.revoked_tokens (jti, expires_at)
                    VALUES (?, ?)
                    ON CONFLICT (jti) DO UPDATE
                    SET expires_at = GREATEST(public.revoked_tokens.expires_at, EXCLUDED.expires_at)
                    """, normalizedJti, expiresAt);
            jdbc.update("DELETE FROM public.revoked_tokens WHERE expires_at < CURRENT_TIMESTAMP");
        } catch (Exception ex) {
            log.error("Failed to persist durable logout JTI revocation for jti={}: {}",
                    normalizedJti, ex.getMessage());
            throw new DurableRevocationException(
                    "Unable to durably record logout revocation; please retry.", ex);
        }

        writeRevocationMarkerToRedis(
                REVOKED_JTI_PREFIX + normalizedJti,
                "1",
                effectiveTtl,
                "logout jti=" + normalizedJti);
    }

    public boolean isJtiRevoked(String jti) {
        if (jti == null || jti.isBlank()) {
            throw new DurableRevocationException("JWT is missing required token identifier (jti)");
        }
        String normalizedJti = jti.trim();
        StringRedisTemplate redis = revocationRedisClient.getTemplate();
        if (redis != null) {
            flushPendingSentinelInvalidation(redis);
            if (redisSecurityStateTrustworthy.get()) {
                try {
                    if (redis.opsForValue().get(REVOKED_JTI_PREFIX + normalizedJti) != null) {
                        return true;
                    }
                } catch (Exception ex) {
                    log.warn("Redis JTI lookup failed for jti={}; falling back to PostgreSQL: {}",
                            normalizedJti, ex.getMessage());
                }
            }
        }
        JdbcTemplate jdbc = requireJdbcTemplate();
        try {
            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM public.revoked_tokens WHERE jti = ? AND expires_at >= CURRENT_TIMESTAMP",
                    Integer.class,
                    normalizedJti);
            if (count == null) {
                throw new DurableRevocationException("Invalid query result from PostgreSQL revocation store");
            }
            return count > 0;
        } catch (DurableRevocationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new DurableRevocationException("Failed to verify durable logout revocation state", ex);
        }
    }

    public boolean isTokenRevokedDurably(String employeeCode, String jti, Long issuedAtEpochSec) {
        StringRedisTemplate redis = revocationRedisClient.getTemplate();
        if (redis != null) {
            flushPendingSentinelInvalidation(redis);
        }

        JdbcTemplate jdbc = requireJdbcTemplate();
        boolean hasEmployeeCode = employeeCode != null && !employeeCode.isBlank();
        boolean hasJti = jti != null && !jti.isBlank();
        if (!hasEmployeeCode && !hasJti) {
            throw new DurableRevocationException("Durable revocation verification requires employeeCode or jti");
        }
        try {
            if (hasJti) {
                Integer jtiCount = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM public.revoked_tokens WHERE jti = ? AND expires_at >= CURRENT_TIMESTAMP",
                        Integer.class,
                        jti.trim());
                if (jtiCount == null) {
                    throw new DurableRevocationException("Invalid query result from PostgreSQL revocation store");
                }
                if (jtiCount > 0) {
                    return true;
                }
            }

            if (hasEmployeeCode) {
                List<Object[]> accounts = jdbc.query("""
                        SELECT ua.active AS account_active, e.active AS employee_active, ua.token_valid_after
                        FROM public.user_accounts ua
                        JOIN public.employees e ON ua.employee_id = e.id
                        WHERE e.employee_code = ?
                        """,
                        (rs, rowNum) -> new Object[]{
                                rs.getBoolean("account_active"),
                                rs.getBoolean("employee_active"),
                                rs.getTimestamp("token_valid_after")
                        },
                        employeeCode.trim());
                if (accounts.isEmpty()) {
                    return true;
                }
                Object[] row = accounts.get(0);
                boolean accountActive = Boolean.TRUE.equals(row[0]);
                boolean employeeActive = Boolean.TRUE.equals(row[1]);
                Timestamp cutoff = (Timestamp) row[2];
                if (!accountActive || !employeeActive) {
                    return true;
                }
                if (cutoff != null && (issuedAtEpochSec == null
                        || issuedAtEpochSec < cutoff.toInstant().getEpochSecond())) {
                    return true;
                }
            }
            return false;
        } catch (DurableRevocationException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("PostgreSQL durable revocation verification error for employeeCode={} jti={}: {}",
                    employeeCode, jti, ex.getMessage());
            throw new DurableRevocationException("Unable to verify durable revocation status", ex);
        }
    }

    private JdbcTemplate requireJdbcTemplateOrRefuseTraffic() {
        JdbcTemplate jdbc = jdbcTemplateProvider != null ? jdbcTemplateProvider.getIfAvailable() : null;
        if (jdbc == null) {
            postgresStoreFailed.set(true);
            markRedisUntrustworthy();
            throw new DurableRevocationException("PostgreSQL revocation store is unavailable");
        }
        return jdbc;
    }

    private JdbcTemplate requireJdbcTemplate() {
        JdbcTemplate jdbc = jdbcTemplateProvider != null ? jdbcTemplateProvider.getIfAvailable() : null;
        if (jdbc == null) {
            throw new DurableRevocationException("PostgreSQL revocation store is unavailable");
        }
        return jdbc;
    }

    private void writeRevocationMarkerToRedis(String key, String value, Duration ttl, String context) {
        StringRedisTemplate redis = revocationRedisClient.getTemplate();
        if (redis == null) {
            return;
        }
        try {
            flushPendingSentinelInvalidation(redis);
            redis.opsForValue().set(key, value, ttl);
            if (sentinelInvalidationPending.get()) {
                invalidateWarmedSentinel(redis);
            }
        } catch (Exception ex) {
            log.warn("Redis revocation write failed for {} ({}); invalidating {} so Gateway falls back to PostgreSQL",
                    context, ex.getMessage(), WARMED_SENTINEL_KEY);
            invalidateWarmedSentinel(redis);
        }
    }

    private void flushPendingSentinelInvalidation(StringRedisTemplate redis) {
        if (sentinelInvalidationPending.get()) {
            invalidateWarmedSentinel(redis);
        }
    }

    private void invalidateWarmedSentinel(StringRedisTemplate redis) {
        consecutiveReconcileFailures.set(0);
        nextReconcileAllowedAtMs.set(0L);
        markRedisUntrustworthy();
        if (tryDeleteSentinel(redis)) {
            sentinelInvalidationPending.set(false);
            return;
        }
        boolean fallbackInvalidated = tryFallbackSentinelInvalidation(redis);
        sentinelInvalidationPending.set(!fallbackInvalidated);
    }

    private boolean tryDeleteSentinel(StringRedisTemplate redis) {
        try {
            redis.delete(WARMED_SENTINEL_KEY);
            sentinelInvalidationPending.set(false);
            return true;
        } catch (Exception delEx) {
            sentinelInvalidationPending.set(true);
            log.error("Failed to delete Redis warmed sentinel {}: {}",
                    WARMED_SENTINEL_KEY, delEx.getMessage());
            return false;
        }
    }

    private boolean tryFallbackSentinelInvalidation(StringRedisTemplate redis) {
        try {
            redis.opsForValue().set(WARMED_SENTINEL_KEY, SENTINEL_INVALIDATED_VALUE, RETENTION);
            log.warn("Overwrote stale Redis sentinel {} with '{}' so Gateway falls back to PostgreSQL",
                    WARMED_SENTINEL_KEY, SENTINEL_INVALIDATED_VALUE);
            return true;
        } catch (Exception setEx) {
            log.error("Failed to overwrite Redis warmed sentinel {}: {}",
                    WARMED_SENTINEL_KEY, setEx.getMessage());
        }
        try {
            redis.expire(WARMED_SENTINEL_KEY, Duration.ofMillis(1));
            log.warn("Expired stale Redis sentinel {} as fallback invalidation", WARMED_SENTINEL_KEY);
            return true;
        } catch (Exception expEx) {
            log.error("Failed to expire Redis warmed sentinel {} after delete/overwrite failures: {}",
                    WARMED_SENTINEL_KEY, expEx.getMessage());
            return false;
        }
    }

    private void markRedisUntrustworthy() {
        activeSentinelToken.set(null);
        redisSecurityStateTrustworthy.set(false);
        publishReadiness(ReadinessState.REFUSING_TRAFFIC);
    }

    private void markRedisTrustworthy(String epochToken) {
        activeSentinelToken.set(epochToken);
        redisSecurityStateTrustworthy.set(true);
        consecutiveReconcileFailures.set(0);
        nextReconcileAllowedAtMs.set(0L);
        publishReadiness(ReadinessState.ACCEPTING_TRAFFIC);
    }

    private void recordReconcileBackoff(long nowMs) {
        int failures = consecutiveReconcileFailures.incrementAndGet();
        long backoffMs = Math.min(MAX_RECONCILE_BACKOFF_MS,
                reconcileBaseDelayMs * (1L << Math.min(failures - 1, 4)));
        nextReconcileAllowedAtMs.set(nowMs + backoffMs);
    }

    private void publishReadiness(ReadinessState state) {
        ApplicationEventPublisher publisher = eventPublisherProvider != null
                ? eventPublisherProvider.getIfAvailable()
                : null;
        if (publisher != null) {
            AvailabilityChangeEvent.publish(publisher, this, state);
        }
    }
}
