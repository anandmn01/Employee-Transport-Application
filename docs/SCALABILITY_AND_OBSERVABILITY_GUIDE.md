# FleetPulse Scalability, Caching, Event-Driven & Observability Guide

This guide explains how each scalability, caching, messaging, fault-tolerance, and observability pattern is wired into **this repository**, using concrete code walkthroughs and runtime experiments you can run locally.

---

## 1. Database Scalability (PostgreSQL + HikariCP + JPA)

### Key Files
- Flyway V4 Migration: `Java-backend/trip-service/src/main/resources/db/migration/V4__scalability_indexes_and_outbox.sql`
- Pool & Hibernate Config: `Java-backend/*/src/main/resources/application.yaml`
- Paginated & Batched Queries: `TripRepository.java`, `TripPassengerRepository.java`, `TripService.java`, `EmployeeRepository.java`

### What Changed & Why It Matters
1. **Targeted Composite & Partial Indexes (`V4`)**
   - `idx_trip_passengers_emp_active_trip (employee_id, is_active, trip_id)` accelerates `GET /api/trips/my` and `/api/trips/my/page` so PostgreSQL resolves a single commuter's trips in milliseconds via index lookup instead of scanning all rows.
   - Partial index `idx_trip_passengers_trip_active (trip_id) WHERE is_active = true` makes `COUNT(*)` / `GROUP BY trip_id` passenger occupancy lookups tiny because cancelled/inactive rows are excluded from the index.
   - `idx_trips_date_shift_status` and `idx_trips_pickup_area_date` accelerate `/api/trips`, `/api/trips/page`, and schedule availability queries.
   - Partial indexes `idx_employees_active_pickup`, `idx_drivers_active`, and `idx_vehicles_active_capacity` keep active-fleet lookups fast as historical records grow.

2. **HikariCP Connection Pooling + Java 21 Virtual Threads**
   - Opening a PostgreSQL TCP connection per request costs ~20–50ms and exhausts Postgres RAM under load.
   - Each database service enforces a strict **HikariCP connection budget** calculated for PostgreSQL's default `max_connections = 100` across **2 horizontal replicas** (`<= 40` per stack replica, leaving ~24 connections for `psql`, Flyway, and superuser overhead):
     - `auth-service`: `6`, `driver-service`: `6`, `vehicle-service`: `6`, `employee-service`: `8`, `trip-service`: `12` -> **38 connections per full replica** (`76 <= 100` across 2 replicas; override via `HIKARI_MAX_POOL_SIZE` or put PgBouncer in front when scaling further).
   - Paired with `spring.threads.virtual.enabled: true` so blocking JDBC/HTTP waits never pin OS threads or require bloated pools.
   - `show-sql` defaults to `false` and Hibernate JDBC batching (`batch_size: 25`, `order_inserts: true`, `order_updates: true`) packs bulk passenger inserts into batched DB round-trips.

3. **Transactions, Isolation Levels, Locking & Deadlock Prevention**
   - State-mutating trip workflows (`confirmEmployeeGroup`, `assignDriverAndVehicle`, `assignEmployeeToTrip`, `updateTripStatus`) run with `@Transactional(isolation = Isolation.READ_COMMITTED, timeout = 15)` so lock waits cannot hang indefinitely.
   - Read endpoints run with `@Transactional(readOnly = true)`, skipping Hibernate dirty-checking overhead.
   - Deadlock prevention: `confirmEmployeeGroup` sorts `employeeIds` canonically before acquiring PostgreSQL advisory locks (`pg_advisory_xact_lock`), and `validateDriverAndVehicleForAssignment` always locks `DRIVER` before `VEHICLE` alongside pessimistic row locks (`findByIdForUpdate`).

4. **Pagination & N+1 Query Avoidance**
   - Admin trip table uses `GET /api/trips/page` (`JpaSpecificationExecutor<Trip>`) and commuters have `GET /api/trips/my/page`, bounding each query to `size <= 100` rows.
   - Admin dashboard summary uses a single `GROUP BY status` aggregate query (`GET /api/trips/stats`) cached in Redis instead of loading every historical trip row.
   - `EmployeeRepository` uses `@EntityGraph(attributePaths = "pickupArea")`, and `TripService.mapToResponses(List<Trip>)` batches `countActiveByTripIds` + downstream `/by-ids` lookups instead of querying trip-by-trip.

### Scenario Walkthrough: 10,000 Employees Request `GET /api/trips/my` Simultaneously
1. Requests enter **`api-gateway` (`:8081`)** -> Redis fixed-window rate limiter guards against abusive bursts (`300 req/min` default per IP).
2. Gateway validates JWTs statelessly + checks Redis revocation timestamp (`auth:revoked-before:<employeeCode>`) in <1ms with zero Postgres hit.
3. **`trip-service`** runs on **Java 21 Virtual Threads** and resolves `employeeCode -> employeeId` from Redis (`trips:employeesByCode`) instead of hammering `employee-service`.
4. PostgreSQL executes `findActiveTripsPageByEmployeeId` using `idx_trip_passengers_emp_active_trip` through bounded **HikariCP** connections (20 active max, preventing DB collapse).
5. Batched passenger counts (`idx_trip_passengers_trip_active`) and Redis-cached driver/vehicle/area snapshots hydrate the JSON page without N+1 queries.

---

## 2. Caching with Redis (Cache-Aside, TTL, Invalidation & Rate Limiting)

### Key Files
- `RedisCacheConfig.java` in `employee-service`, `driver-service`, `vehicle-service`, `auth-service`, `trip-service`
- `EmployeeReadCache.java`, `PickupAreaService.java`, `DriverReadCache.java`, `VehicleReadCache.java`, `TripCacheService.java`, `AuthEmployeeCache.java`
- `GatewayRateLimitFilter.java`, `JwtAuthenticationFilter.java` (`api-gateway`), `TokenRevocationService.java` (`auth-service`)

### Concepts Applied
- **Cache-Aside**: `@Cacheable` checks Redis first -> on miss queries DB/HTTP, writes JSON into Redis (`GenericJacksonJsonRedisSerializer` with private-field visibility for `@Setter(AccessLevel.NONE)` entity IDs), and returns -> subsequent reads skip PostgreSQL.
- **Per-Cache TTL Strategy**:
  - Semi-static pickup zones (`pickupAreas:active`, `pickupAreas:byId`): **10 min**
  - Employee, driver, vehicle catalogs (`employees:byCode`, `drivers:byId`, `vehicles:byId`): **2–5 min**
  - Volatile operational snapshots (`trips:stats`, `trips:availability`): **60 sec**
- **Consistency & Invalidation**:
  - Local writes call `@CacheEvict` immediately (e.g., `PickupAreaService` updates also evict `EmployeeReadCache` since `EmployeeResponse` embeds pickup area names/codes).
  - Cross-service writes invalidate caches asynchronously via Kafka events (`employee-events`, `fleet-events`).
  - Password changes, admin resets, and employee deactivation write `auth:revoked-before:<employeeCode>` in Redis **and** durably update `user_accounts.token_valid_after` in PostgreSQL (`V5`), while `POST /api/auth/logout` writes `auth:revoked-jti:<jti>` in Redis **and** persists `jti` into `public.revoked_tokens` (`V7`). In production (`docker-compose.prod.yml`), both `auth-service` (`TokenRevocationService`) and `api-gateway` (`JwtAuthenticationFilter`) isolate revocation state onto a dedicated `redis-security` instance configured with `--maxmemory-policy noeviction --appendonly yes` (so cache pressure on domain `redis` never evicts security tokens), paired with L1 memory fallback cache and strict `REVOCATION_FAILURE_POLICY=FAIL_CLOSED`.
  - Browser authentication uses `HttpOnly`, `SameSite=Strict` cookies (`ETMS_ACCESS_TOKEN`, default 1h TTL) paired with double-submit CSRF validation (`XSRF-TOKEN` / `X-XSRF-TOKEN`) instead of `localStorage`.
- **Resilient Cache Error Handling**: Custom `CacheErrorHandler` catches Redis timeouts/outages and logs a warning so reads fall back directly to PostgreSQL cleanly.

---

## 3. Asynchronous Event-Driven Architecture with Apache Kafka & Transactional Outbox

### Key Files
- `OutboxEvent.java`, `ProcessedEvent.java`, `TripAuditLog.java` (`V4` tables)
- `OutboxPublisher.java`, `OutboxTransactionStore.java`, `OutboxRelayScheduler.java`, `TripEventConsumer.java` (`trip-service`)
- `EmployeeOutboxPublisher.java`, `EmployeeOutboxTransactionStore.java`, `EmployeeOutboxRelayScheduler.java` (`employee-service`)
- `AuthEventConsumer.java` (`auth-service`)
- `FleetEventPublisher.java` (`driver-service`, `vehicle-service`)

### Concepts Applied
- **Transactional Outbox Pattern (`FOR UPDATE SKIP LOCKED` + Claim Leases, `V4` & `V6`)**:
  - When `TripService.confirmEmployeeGroup`, `assignDriverAndVehicle`, `updateTripStatus(..., "CANCELLED")`, or `EmployeeService.saveEmployee` commits, the event (`TripConfirmed`, `DriverAssigned`, `TripCancelled`, `EmployeeCreated`) is saved into `outbox_events` inside the **same PostgreSQL ACID transaction**.
  - The `@Scheduled` relay (`OutboxRelayScheduler` / `EmployeeOutboxRelayScheduler`) **does not** hold a database transaction across Kafka network calls:
    1. A short `REQUIRES_NEW` transaction (`OutboxTransactionStore.claimBatch`) atomically claims up to 50 due rows (`FOR UPDATE SKIP LOCKED`), stamps `status = 'PROCESSING'`, `claimed_by`, and a `310s` `claimed_until` lease (`V6`, sized above worst-case `50 * 5s` Kafka sends + 60s headroom), and commits immediately.
    2. Kafka `.send().get(5, TimeUnit.SECONDS)` executes lock-free outside any database transaction; for long-running batches past half-lease (`>= 155s`), remaining unprocessed row leases automatically renew via a short `REQUIRES_NEW` heartbeat (`renewBatchLease`).
    3. Each event outcome commits in its own short `REQUIRES_NEW` transaction fenced by `WHERE id = :id AND claimed_by = :workerId` (`PUBLISHED`, or `FAILED` with exponential backoff -> `DEAD` after 5 failures); stale workers that stall past a full lease increment `etms.outbox.lease_lost` without overwriting reclaimed state. `EmployeeOutboxSchemaValidator` also guards `employee-service` startup against missing `V6` columns if deployed before `trip-service`.
- **Partition Key Ordering**:
  - All trip events (`TripConfirmed`, `DriverAssigned`, `TripCancelled`) use Kafka key `trip-<tripId>`, guaranteeing strict ordering per trip inside a partition.
- **Consumer Groups**:
  - `trip-audit-notification-group` writes `trip_audit_logs` on `trip-events`.
  - `trip-cache-eviction-group` clears Redis snapshots on `employee-events` and `fleet-events`.
  - `employee-onboarding-group` (in `auth-service`) independently consumes `employee-events` to evict auth cache and revoke deactivated users' JWTs.
- **Idempotency + Retry Topics + Dead-Letter Topic (`-dlt`)**:
  - Every consumer checks `processed_events (consumer_group, event_id)` before applying side effects so duplicate deliveries are ignored cleanly.
  - Failed messages route through `@RetryableTopic` (3 attempts with exponential backoff `1s -> 2s -> 4s`) and move to `<topic>-dlt` (`@DltHandler`) without blocking healthy partitions.

---

## 4. Resilience & Fault Tolerance (Resilience4j)

### Key Files
- `ResilientDownstreamClient.java` (`trip-service`), `EmployeeClient.java` (`auth-service`)
- `Resilience4j` config blocks in `trip-service/application.yaml` and `auth-service/application.yaml`
- `GlobalExceptionHandler.java` & `AuthExceptionHandler.java` (`503 Service Unavailable` handlers)

### Concepts Applied
- **AOP Execution Order**: `CircuitBreaker (order 1, holds fallbackMethod)` -> `Retry (order 2, exponential backoff 300ms * 2^n)` -> `Bulkhead (order 3, max 25 concurrent calls)` + HTTP timeouts (`connectTimeout: 2s`, `readTimeout: 3s`).
- **`ignoreExceptions`**: `404 NotFound` / `400 BadRequest` bypass retries and do **not** trip circuit breakers.

### Scenario Walkthrough: Driver Service Goes Down During Admin Trip Assignment
1. First few failing calls hit `Retry` (3 attempts with exponential backoff). Once failure rate crosses `50%` over the `10`-call window, `driverService` CircuitBreaker switches to **`OPEN`** for `15s` (then **`HALF_OPEN`** for 3 test probes).
2. **Write Safety (`PUT /api/trips/{id}/assign`)**: Strict mutation fallback fails fast with HTTP **`503 Service Unavailable`** (`DownstreamServiceUnavailableException`) so no unverified driver is ever persisted to PostgreSQL.
3. **Graceful Read Degradation (`GET /api/trips`, `GET /api/trips/my`)**: Read-path fallback reads Redis snapshots (`trips:driversById`) or renders a placeholder (`"Driver #20 (unavailable)"`) so admins and employees still see their trip schedules smoothly!

---

## 5. Monitoring, Metrics, Tracing & Centralized Logging

### Infrastructure Stack (`docker-compose.yml`)
Start all infra containers alongside your PostgreSQL instance on `:9010`:

```powershell
docker compose up -d
```

| Tool | URL | Purpose |
| :--- | :--- | :--- |
| **Grafana** | `http://localhost:3000` | Authenticated UI (`GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD`, dashboards + Loki + Tempo) |
| **Prometheus** | `http://localhost:9090` | Scrapes `/actuator/prometheus` every 5s across all 7 backend ports (`8761`, `8081`–`8086`) |
| **Tempo** | `http://localhost:3200` (OTLP `:4318`) | Stores OpenTelemetry distributed traces propagated across Gateway -> Services -> Feign -> Kafka -> DB |
| **Loki + Promtail** | `http://localhost:3100` | Indexes low-cardinality labels (`level`, `service`); searches high-cardinality `traceId` via JSON `derivedFields` |
| **Kafka UI** | `http://localhost:8090` | Inspect `trip-events`, `employee-events`, `fleet-events`, retry/DLT topics, and consumer lag |
| **Circuit Breakers** | `http://localhost:8086/actuator/circuitbreakers` | Live `CLOSED` / `OPEN` / `HALF_OPEN` state & metrics |
| **Outbox & Audits** | `GET http://localhost:8081/api/trips/outbox` | Admin API view of the latest 50 outbox events & async audit records |
