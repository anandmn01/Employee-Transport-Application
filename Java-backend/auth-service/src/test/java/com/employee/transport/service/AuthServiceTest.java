package com.employee.transport.service;

import com.employee.transport.dto.EmployeeDetails;
import com.employee.transport.dto.LoginResponse;
import com.employee.transport.entity.UserAccount;
import com.employee.transport.exception.AuthExceptionHandler;
import com.employee.transport.exception.DurableRevocationException;
import com.employee.transport.health.RevocationReadinessHealthIndicator;
import com.employee.transport.repository.UserAccountRepository;
import com.employee.transport.security.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.health.contributor.Status;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmployeeClient employeeClient;

    @Mock
    private JwtService jwtService;

    @Mock
    private TokenRevocationService tokenRevocationService;

    @InjectMocks
    private AuthService authService;

    @Test
    void getCurrentUserReturnsAuthenticatedUserInfo() {
        EmployeeDetails employee = new EmployeeDetails(10L, "EMP-10", "Anand", true);
        UserAccount account = new UserAccount();
        account.setEmployeeId(10L);
        account.setRole("EMPLOYEE");
        account.setActive(true);

        when(employeeClient.findByEmployeeCode("EMP-10")).thenReturn(Optional.of(employee));
        when(userAccountRepository.findByEmployeeId(10L)).thenReturn(Optional.of(account));

        LoginResponse response = authService.getCurrentUser("EMP-10");

        assertEquals("EMP-10", response.getEmployeeCode());
        assertEquals("Anand", response.getFullName());
        assertEquals("EMPLOYEE", response.getRole());
        assertNull(response.getAccessToken());
    }

    @Test
    void changePasswordRejectsIncorrectCurrentPassword() {
        EmployeeDetails employee = new EmployeeDetails(10L, "EMP-10", "Anand", true);
        UserAccount account = new UserAccount();
        account.setEmployeeId(10L);
        account.setPasswordHash("hashed");
        account.setActive(true);

        when(employeeClient.findByEmployeeCode("EMP-10")).thenReturn(Optional.of(employee));
        when(userAccountRepository.findByEmployeeId(10L)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        assertThrows(BadCredentialsException.class,
                () -> authService.changePassword("EMP-10", "wrong", "NewPass@123"));
        verify(userAccountRepository, never()).save(any());
    }

    @Test
    void changePasswordEncodesAndSavesWhenCurrentPasswordMatches() {
        EmployeeDetails employee = new EmployeeDetails(10L, "EMP-10", "Anand", true);
        UserAccount account = new UserAccount();
        account.setEmployeeId(10L);
        account.setPasswordHash("old-hash");
        account.setActive(true);

        when(employeeClient.findByEmployeeCode("EMP-10")).thenReturn(Optional.of(employee));
        when(userAccountRepository.findByEmployeeId(10L)).thenReturn(Optional.of(account));
        when(passwordEncoder.matches("OldPass@1", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPass@123")).thenReturn("new-hash");

        authService.changePassword("EMP-10", "OldPass@1", "NewPass@123");

        assertEquals("new-hash", account.getPasswordHash());
        verify(userAccountRepository).save(account);
        verify(tokenRevocationService).revokeTokensIssuedBeforeNow("EMP-10");
    }

    @Test
    @SuppressWarnings("unchecked")
    void tokenRevocationServicePersistsDurableJtiAndFallsBackToPostgres() {
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        when(redisProvider.getIfAvailable()).thenReturn(null);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        when(jdbcProvider.getIfAvailable()).thenReturn(jdbc);

        TokenRevocationService service = new TokenRevocationService(
                new RevocationRedisClient(redisProvider), jdbcProvider);

        service.revokeTokenId("jti-durable-1", Duration.ofMinutes(15));
        verify(jdbc).update(contains("INSERT INTO public.revoked_tokens"), eq("jti-durable-1"), any());

        when(jdbc.queryForObject(contains("public.revoked_tokens"), eq(Integer.class), eq("jti-durable-1")))
                .thenReturn(1);
        assertTrue(service.isJtiRevoked("jti-durable-1"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void revocationPersistsUserWideCutoffThrows503WhenDbFailsAndChecksDurableState() {
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        when(redisProvider.getIfAvailable()).thenReturn(null);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        when(jdbcProvider.getIfAvailable()).thenReturn(jdbc);

        TokenRevocationService service = new TokenRevocationService(
                new RevocationRedisClient(redisProvider), jdbcProvider);

        // User-wide revocation persists cutoff directly in PostgreSQL
        when(jdbc.update(contains("SET token_valid_after"), any(Timestamp.class), any(Timestamp.class), eq("EMP-99")))
                .thenReturn(1);
        service.revokeTokensIssuedBeforeNow("EMP-99");
        verify(jdbc).update(contains("SET token_valid_after"), any(Timestamp.class), any(Timestamp.class), eq("EMP-99"));

        // PostgreSQL unavailable during logout or user-wide revocation must fail loudly -> HTTP 503
        when(jdbc.update(contains("INSERT INTO public.revoked_tokens"), eq("jti-fail"), any()))
                .thenThrow(new DataAccessResourceFailureException("DB down during logout"));
        DurableRevocationException logoutEx = assertThrows(DurableRevocationException.class,
                () -> service.revokeTokenId("jti-fail", Duration.ofMinutes(15)));

        when(jdbc.update(contains("SET token_valid_after"), any(Timestamp.class), any(Timestamp.class), eq("EMP-99")))
                .thenThrow(new DataAccessResourceFailureException("DB down during cutoff"));
        assertThrows(DurableRevocationException.class, () -> service.revokeTokensIssuedBeforeNow("EMP-99"));

        var handlerResp = new AuthExceptionHandler().handleDurableRevocationFailure(logoutEx);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, handlerResp.getStatusCode());

        // Durable status lookup rejects pre-cutoff tokens and accepts post-cutoff tokens
        when(jdbc.queryForObject(contains("public.revoked_tokens"), eq(Integer.class), eq("jti-ok")))
                .thenReturn(0);
        Timestamp cutoff = Timestamp.from(Instant.now().minusSeconds(60));
        when(jdbc.query(contains("FROM public.user_accounts ua"), any(RowMapper.class), eq("EMP-55")))
                .thenReturn(List.<Object[]>of(new Object[]{true, true, cutoff}));

        assertTrue(service.isTokenRevokedDurably("EMP-55", "jti-ok", cutoff.toInstant().getEpochSecond() - 10));
        assertFalse(service.isTokenRevokedDurably("EMP-55", "jti-ok", cutoff.toInstant().getEpochSecond() + 10));
    }

    @Test
    @SuppressWarnings("unchecked")
    void userWideRevocationFailsExplicitlyWhenAccountIsMissing() {
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        when(jdbcProvider.getIfAvailable()).thenReturn(jdbc);
        when(jdbc.update(contains("SET token_valid_after"), any(Timestamp.class), any(Timestamp.class), eq("EMP-MISSING")))
                .thenReturn(0);

        TokenRevocationService service = new TokenRevocationService(
                new RevocationRedisClient(redisProvider), jdbcProvider);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.revokeTokensIssuedBeforeNow("EMP-MISSING"));
        assertTrue(ex.getMessage().contains("User account not found for employee: EMP-MISSING"));
        verifyNoInteractions(redisProvider);
    }

    @Test
    @SuppressWarnings("unchecked")
    void invalidatesWarmedSentinelWhenRedisWriteFailsAndRetriesPendingInvalidation() {
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisProvider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(valueOps);

        JdbcTemplate jdbc = mock(JdbcTemplate.class, withSettings().lenient());
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        when(jdbcProvider.getIfAvailable()).thenReturn(jdbc);
        when(jdbc.update(contains("INSERT INTO public.revoked_tokens"), anyString(), any())).thenReturn(1);
        when(jdbc.update(contains("SET token_valid_after"), any(Timestamp.class), any(Timestamp.class), eq("EMP-77")))
                .thenReturn(1);

        TokenRevocationService service = new TokenRevocationService(
                new RevocationRedisClient(redisProvider), jdbcProvider);

        // 1. Redis write fails on JTI revocation -> deletes warmed sentinel immediately
        doThrow(new RuntimeException("Redis write timeout"))
                .when(valueOps).set(eq("auth:revoked-jti:jti-redis-err"), eq("1"), any(Duration.class));

        service.revokeTokenId("jti-redis-err", Duration.ofMinutes(15));
        verify(redis).delete("auth:revocation:warmed");

        // 2. Redis write AND all sentinel invalidations fail on user-wide cutoff -> pending invalidation retried on next call
        doThrow(new RuntimeException("Redis cutoff timeout"))
                .when(valueOps).set(eq("auth:revoked-before:EMP-77"), anyString(), any(Duration.class));
        doThrow(new RuntimeException("Sentinel overwrite timeout"))
                .when(valueOps).set(eq("auth:revocation:warmed"), anyString(), any(Duration.class));
        when(redis.expire(eq("auth:revocation:warmed"), any(Duration.class)))
                .thenThrow(new RuntimeException("Sentinel expire timeout"));
        when(redis.delete("auth:revocation:warmed"))
                .thenThrow(new RuntimeException("Sentinel delete timeout"))
                .thenReturn(true);

        service.revokeTokensIssuedBeforeNow("EMP-77");
        service.revokeTokenId("jti-next", Duration.ofMinutes(15));

        verify(redis, atLeast(3)).delete("auth:revocation:warmed");
    }

    @Test
    @SuppressWarnings("unchecked")
    void durableStoreUnavailableThrowsDurableRevocationExceptionEverywhere() {
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redisProvider.getIfAvailable()).thenReturn(redis);

        ObjectProvider<JdbcTemplate> nullJdbcProvider = mock(ObjectProvider.class);
        when(nullJdbcProvider.getIfAvailable()).thenReturn(null);

        TokenRevocationService noDbService = new TokenRevocationService(
                new RevocationRedisClient(redisProvider), nullJdbcProvider);

        // 1. warmRedisFromDatabase invalidates any existing sentinel, throws DurableRevocationException, and never marks Redis warmed
        assertThrows(DurableRevocationException.class, noDbService::warmRedisFromDatabase);
        verify(redis).delete(TokenRevocationService.WARMED_SENTINEL_KEY);

        // 2. Writes must not succeed or touch Redis markers when PostgreSQL JdbcTemplate is absent
        assertThrows(DurableRevocationException.class, () -> noDbService.revokeTokensIssuedBeforeNow("EMP-99"));
        assertThrows(DurableRevocationException.class, () -> noDbService.revokeTokenId("jti-no-db", Duration.ofMinutes(10)));

        // 3. Reads must throw DurableRevocationException instead of returning false on DB outage or blank JTI
        assertThrows(DurableRevocationException.class, () -> noDbService.isJtiRevoked("jti-no-db"));
        assertThrows(DurableRevocationException.class, () -> noDbService.isJtiRevoked(" "));
        assertThrows(DurableRevocationException.class, () -> noDbService.isJtiRevoked(null));

        // 4. warmRedisFromDatabase also throws and leaves sentinel absent when PostgreSQL queries fail
        JdbcTemplate failingJdbc = mock(JdbcTemplate.class);
        ObjectProvider<JdbcTemplate> failingJdbcProvider = mock(ObjectProvider.class);
        when(failingJdbcProvider.getIfAvailable()).thenReturn(failingJdbc);
        when(failingJdbc.query(anyString(), any(RowMapper.class)))
                .thenThrow(new DataAccessResourceFailureException("DB down during warmup"));

        TokenRevocationService failingDbService = new TokenRevocationService(
                new RevocationRedisClient(redisProvider), failingJdbcProvider);
        assertThrows(DurableRevocationException.class, failingDbService::warmRedisFromDatabase);
        verify(redis, times(2)).delete(TokenRevocationService.WARMED_SENTINEL_KEY);
        verify(redis, never()).opsForValue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void startupReconciliationClearsOldSentinelAndOnlyMarksWarmedAfterCompleteSync() {
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redisProvider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(valueOps);

        JdbcTemplate jdbc = mock(JdbcTemplate.class, withSettings().lenient());
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        when(jdbcProvider.getIfAvailable()).thenReturn(jdbc);

        Timestamp futureExp = Timestamp.from(Instant.now().plusSeconds(900));
        Timestamp pastCutoff = Timestamp.from(Instant.now().minusSeconds(60));
        when(jdbc.query(contains("FROM public.revoked_tokens"), any(RowMapper.class)))
                .thenReturn(List.<Object[]>of(new Object[]{"jti-sync-1", futureExp}));
        when(jdbc.query(contains("FROM public.user_accounts ua"), any(RowMapper.class)))
                .thenReturn(List.<Object[]>of(new Object[]{"EMP-SYNC", pastCutoff}));

        // Fresh instance simulates Auth Service restart (in-memory AtomicBoolean resets to false)
        TokenRevocationService restartedService = new TokenRevocationService(
                new RevocationRedisClient(redisProvider), jdbcProvider);
        restartedService.warmRedisFromDatabase();

        InOrder order = inOrder(redis, jdbc, valueOps);
        order.verify(redis).delete(TokenRevocationService.WARMED_SENTINEL_KEY);
        order.verify(jdbc).query(contains("FROM public.revoked_tokens"), any(RowMapper.class));
        order.verify(jdbc).query(contains("FROM public.user_accounts ua"), any(RowMapper.class));
        order.verify(valueOps).set(eq("auth:revoked-jti:jti-sync-1"), eq("1"), any(Duration.class));
        order.verify(valueOps).set(eq("auth:revoked-before:EMP-SYNC"), anyString(), any(Duration.class));
        assertNotNull(restartedService.getActiveSentinelToken());
        assertTrue(restartedService.getActiveSentinelToken().startsWith("sync-"));
        order.verify(valueOps).set(
                eq(TokenRevocationService.WARMED_SENTINEL_KEY),
                eq(restartedService.getActiveSentinelToken()),
                any(Duration.class));

        // If Redis sync fails midway during warmup, sentinel must remain absent and never be set to "1"
        StringRedisTemplate flakyRedis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> flakyOps = mock(ValueOperations.class, withSettings().lenient());
        when(redisProvider.getIfAvailable()).thenReturn(flakyRedis);
        when(flakyRedis.opsForValue()).thenReturn(flakyOps);
        doThrow(new RuntimeException("Redis write failed mid-sync"))
                .when(flakyOps).set(startsWith(TokenRevocationService.REVOKED_BEFORE_PREFIX), anyString(), any(Duration.class));

        TokenRevocationService incompleteSyncService = new TokenRevocationService(
                new RevocationRedisClient(redisProvider), jdbcProvider);
        incompleteSyncService.warmRedisFromDatabase();

        verify(flakyOps).set(eq("auth:revoked-jti:jti-sync-1"), eq("1"), any(Duration.class));
        verify(flakyRedis, atLeast(2)).delete(TokenRevocationService.WARMED_SENTINEL_KEY);
        verify(flakyOps, never()).set(eq(TokenRevocationService.WARMED_SENTINEL_KEY), anyString(), any(Duration.class));

        // Individual runtime revocation write on an unwarmed Redis must NOT falsely set the warmed sentinel
        StringRedisTemplate healthyUnwarmedRedis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> healthyUnwarmedOps = mock(ValueOperations.class);
        when(redisProvider.getIfAvailable()).thenReturn(healthyUnwarmedRedis);
        when(healthyUnwarmedRedis.opsForValue()).thenReturn(healthyUnwarmedOps);
        when(jdbc.update(contains("INSERT INTO public.revoked_tokens"), anyString(), any())).thenReturn(1);
        incompleteSyncService.revokeTokenId("jti-single-runtime", Duration.ofMinutes(15));
        verify(healthyUnwarmedOps).set(eq("auth:revoked-jti:jti-single-runtime"), eq("1"), any(Duration.class));
        verify(healthyUnwarmedOps, never()).set(eq(TokenRevocationService.WARMED_SENTINEL_KEY), anyString(), any(Duration.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void durableStatusRejectsMissingAccountAndMissingIssuedAtWhenCutoffPresent() {
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        when(redisProvider.getIfAvailable()).thenReturn(null);
        JdbcTemplate jdbc = mock(JdbcTemplate.class, withSettings().lenient());
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        when(jdbcProvider.getIfAvailable()).thenReturn(jdbc);

        TokenRevocationService service = new TokenRevocationService(
                new RevocationRedisClient(redisProvider), jdbcProvider);

        when(jdbc.query(contains("FROM public.user_accounts ua"), any(RowMapper.class), eq("EMP-MISSING")))
                .thenReturn(List.of());
        assertTrue(service.isTokenRevokedDurably("EMP-MISSING", null, Instant.now().getEpochSecond()));

        Timestamp cutoff = Timestamp.from(Instant.now().minusSeconds(60));
        when(jdbc.queryForObject(contains("public.revoked_tokens"), eq(Integer.class), eq("jti-ok")))
                .thenReturn(0);
        when(jdbc.query(contains("FROM public.user_accounts ua"), any(RowMapper.class), eq("EMP-55")))
                .thenReturn(List.<Object[]>of(new Object[]{true, true, cutoff}));
        assertTrue(service.isTokenRevokedDurably("EMP-55", "jti-ok", null));

        assertThrows(DurableRevocationException.class, () -> service.isTokenRevokedDurably(null, " ", null));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void startupSentinelDeletionFailureWithAccessibleRedisInvalidatesCacheAndKeepsReadinessDown() {
        Map<String, String> sharedRedisStore = new ConcurrentHashMap<>();
        sharedRedisStore.put(TokenRevocationService.WARMED_SENTINEL_KEY, "1");

        StringRedisTemplate sharedRedis = mock(StringRedisTemplate.class, withSettings().lenient());
        ValueOperations<String, String> sharedOps = mock(ValueOperations.class, withSettings().lenient());
        when(sharedRedis.opsForValue()).thenReturn(sharedOps);
        when(sharedOps.get(anyString())).thenAnswer(inv -> sharedRedisStore.get(inv.getArgument(0, String.class)));
        doAnswer(inv -> {
            sharedRedisStore.put(inv.getArgument(0, String.class), inv.getArgument(1, String.class));
            return null;
        }).when(sharedOps).set(anyString(), anyString(), any(Duration.class));

        // 1. DEL fails during startup while Redis stays accessible -> fallback overwrites sentinel,
        // keeps Redis security state untrusted, and keeps readiness unhealthy (DOWN / REFUSING_TRAFFIC)
        when(sharedRedis.delete(TokenRevocationService.WARMED_SENTINEL_KEY))
                .thenThrow(new RuntimeException("Redis DEL failed during startup"));

        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        when(redisProvider.getIfAvailable()).thenReturn(sharedRedis);
        RevocationRedisClient redisClient = new RevocationRedisClient(redisProvider);

        JdbcTemplate jdbc = mock(JdbcTemplate.class, withSettings().lenient());
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        when(jdbcProvider.getIfAvailable()).thenReturn(jdbc);
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of());

        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        ObjectProvider<ApplicationEventPublisher> publisherProvider = mock(ObjectProvider.class);
        when(publisherProvider.getIfAvailable()).thenReturn(eventPublisher);

        TokenRevocationService service = new TokenRevocationService(redisClient, jdbcProvider, publisherProvider);
        RevocationReadinessHealthIndicator readinessIndicator = new RevocationReadinessHealthIndicator(service, redisClient);

        service.warmRedisFromDatabase();

        assertFalse(service.isRedisSecurityStateTrustworthy());
        assertEquals(TokenRevocationService.SENTINEL_INVALIDATED_VALUE,
                sharedRedisStore.get(TokenRevocationService.WARMED_SENTINEL_KEY));
        assertEquals(Status.DOWN, readinessIndicator.health().getStatus());

        ArgumentCaptor<AvailabilityChangeEvent> eventCaptor = ArgumentCaptor.forClass(AvailabilityChangeEvent.class);
        verify(eventPublisher, atLeastOnce()).publishEvent(eventCaptor.capture());
        assertEquals(ReadinessState.REFUSING_TRAFFIC, eventCaptor.getValue().getState());

        // 2. When DEL + SET + EXPIRE all fail while Gateway still reads stale "1", Auth Service keeps
        // sentinelInvalidationPending=true, untrusted state, and readiness DOWN until reconciliation succeeds
        StringRedisTemplate blockedRedis = mock(StringRedisTemplate.class, withSettings().lenient());
        ValueOperations<String, String> blockedOps = mock(ValueOperations.class, withSettings().lenient());
        when(blockedRedis.opsForValue()).thenReturn(blockedOps);
        when(blockedRedis.delete(TokenRevocationService.WARMED_SENTINEL_KEY))
                .thenThrow(new RuntimeException("DEL failed"));
        doThrow(new RuntimeException("SET failed"))
                .when(blockedOps).set(eq(TokenRevocationService.WARMED_SENTINEL_KEY), anyString(), any(Duration.class));
        when(blockedRedis.expire(eq(TokenRevocationService.WARMED_SENTINEL_KEY), any(Duration.class)))
                .thenThrow(new RuntimeException("EXPIRE failed"));
        when(redisProvider.getIfAvailable()).thenReturn(blockedRedis);

        service.warmRedisFromDatabase();

        assertFalse(service.isRedisSecurityStateTrustworthy());
        assertTrue(service.isSentinelInvalidationPending());
        assertEquals(Status.DOWN, readinessIndicator.health().getStatus());

        // 3. Once Redis recovers and full startup reconciliation succeeds, readiness flips UP
        reset(sharedRedis);
        when(sharedRedis.opsForValue()).thenReturn(sharedOps);
        when(sharedRedis.delete(TokenRevocationService.WARMED_SENTINEL_KEY))
                .thenAnswer(inv -> sharedRedisStore.remove(TokenRevocationService.WARMED_SENTINEL_KEY) != null);
        when(redisProvider.getIfAvailable()).thenReturn(sharedRedis);

        service.warmRedisFromDatabase();

        assertTrue(service.isRedisSecurityStateTrustworthy());
        assertFalse(service.isSentinelInvalidationPending());
        assertNotNull(service.getActiveSentinelToken());
        assertTrue(service.getActiveSentinelToken().startsWith("sync-"));
        assertEquals(service.getActiveSentinelToken(), sharedRedisStore.get(TokenRevocationService.WARMED_SENTINEL_KEY));
        assertEquals(Status.UP, readinessIndicator.health().getStatus());
        verify(eventPublisher, atLeast(2)).publishEvent(eventCaptor.capture());
        assertEquals(ReadinessState.ACCEPTING_TRAFFIC, eventCaptor.getValue().getState());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void scheduledReconciliationRestoresReadinessWithBackoffWhenRedisRecovers() throws Exception {
        StringRedisTemplate brokenRedis = mock(StringRedisTemplate.class, withSettings().lenient());
        ValueOperations<String, String> brokenOps = mock(ValueOperations.class, withSettings().lenient());
        when(brokenRedis.opsForValue()).thenReturn(brokenOps);
        when(brokenRedis.delete(TokenRevocationService.WARMED_SENTINEL_KEY))
                .thenThrow(new RuntimeException("DEL failed"));
        doThrow(new RuntimeException("SET failed"))
                .when(brokenOps).set(eq(TokenRevocationService.WARMED_SENTINEL_KEY), anyString(), any(Duration.class));
        when(brokenRedis.expire(eq(TokenRevocationService.WARMED_SENTINEL_KEY), any(Duration.class)))
                .thenThrow(new RuntimeException("EXPIRE failed"));

        StringRedisTemplate healthyRedis = mock(StringRedisTemplate.class, withSettings().lenient());
        ValueOperations<String, String> healthyOps = mock(ValueOperations.class, withSettings().lenient());
        when(healthyRedis.opsForValue()).thenReturn(healthyOps);

        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        when(redisProvider.getIfAvailable()).thenReturn(brokenRedis);
        RevocationRedisClient redisClient = new RevocationRedisClient(redisProvider);

        JdbcTemplate jdbc = mock(JdbcTemplate.class, withSettings().lenient());
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        when(jdbcProvider.getIfAvailable()).thenReturn(jdbc);
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of());

        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        ObjectProvider<ApplicationEventPublisher> publisherProvider = mock(ObjectProvider.class);
        when(publisherProvider.getIfAvailable()).thenReturn(eventPublisher);

        TokenRevocationService service = new TokenRevocationService(redisClient, jdbcProvider, publisherProvider, 100L);
        RevocationReadinessHealthIndicator readinessIndicator = new RevocationReadinessHealthIndicator(service, redisClient);

        // Startup fails while Redis is broken -> readiness DOWN / REFUSING_TRAFFIC
        service.warmRedisFromDatabase();
        assertFalse(service.isRedisSecurityStateTrustworthy());
        assertEquals(Status.DOWN, readinessIndicator.health().getStatus());

        // Scheduled tick 1 runs and applies backoff (>= 100ms); immediate tick 2 within backoff window is skipped
        service.reconcileRedisIfNeeded();
        service.reconcileRedisIfNeeded();
        verify(jdbc, times(4)).query(anyString(), any(RowMapper.class)); // 2 calls on startup + 2 calls on tick 1 only

        // Once backoff window elapses and Redis recovers, scheduled reconciliation restores UP / ACCEPTING_TRAFFIC
        Thread.sleep(130L);
        when(redisProvider.getIfAvailable()).thenReturn(healthyRedis);
        service.reconcileRedisIfNeeded();

        assertTrue(service.isRedisSecurityStateTrustworthy());
        assertFalse(service.isSentinelInvalidationPending());
        assertNotNull(service.getActiveSentinelToken());
        assertTrue(service.getActiveSentinelToken().startsWith("sync-"));
        assertEquals(Status.UP, readinessIndicator.health().getStatus());

        ArgumentCaptor<AvailabilityChangeEvent> eventCaptor = ArgumentCaptor.forClass(AvailabilityChangeEvent.class);
        verify(eventPublisher, atLeast(2)).publishEvent(eventCaptor.capture());
        assertEquals(ReadinessState.ACCEPTING_TRAFFIC, eventCaptor.getValue().getState());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void optionalRedisMarksServiceReadyAfterPostgresVerificationWhenRedisNotConfigured() {
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        // Simulate CACHE_TYPE=none disabling Redis fallback without querying Redis provider
        RevocationRedisClient disabledRedisClient = new RevocationRedisClient(
                redisProvider, "", 6379, "", "none");
        assertNull(disabledRedisClient.getTemplate());

        JdbcTemplate jdbc = mock(JdbcTemplate.class, withSettings().lenient());
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        when(jdbcProvider.getIfAvailable()).thenReturn(jdbc);
        when(jdbc.query(anyString(), any(RowMapper.class))).thenReturn(List.of());

        ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
        ObjectProvider<ApplicationEventPublisher> publisherProvider = mock(ObjectProvider.class);
        when(publisherProvider.getIfAvailable()).thenReturn(eventPublisher);

        TokenRevocationService service = new TokenRevocationService(disabledRedisClient, jdbcProvider, publisherProvider);
        RevocationReadinessHealthIndicator readinessIndicator = new RevocationReadinessHealthIndicator(service, disabledRedisClient);

        service.warmRedisFromDatabase();

        assertFalse(service.isRedisSecurityStateTrustworthy());
        assertFalse(service.isPostgresStoreFailed());
        assertEquals(Status.UP, readinessIndicator.health().getStatus());

        ArgumentCaptor<AvailabilityChangeEvent> eventCaptor = ArgumentCaptor.forClass(AvailabilityChangeEvent.class);
        verify(eventPublisher, times(1)).publishEvent(eventCaptor.capture());
        assertEquals(ReadinessState.ACCEPTING_TRAFFIC, eventCaptor.getValue().getState());

        // Scheduled tick is a clean no-op when Redis is not configured
        service.reconcileRedisIfNeeded();
        verify(jdbc, times(2)).query(anyString(), any(RowMapper.class));
        verifyNoInteractions(redisProvider);
    }
}
