# 🚌 Employee Transportation Management System

[![Java](https://img.shields.io/badge/Java-21-orange.svg?style=for-the-badge&logo=openjdk&logoColor=white)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2.0-6DB33F.svg?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring Cloud](https://img.shields.io/badge/Spring_Cloud-2026.0.0-6DB33F.svg?style=for-the-badge&logo=spring&logoColor=white)](https://spring.io/projects/spring-cloud)
[![Flyway](https://img.shields.io/badge/Flyway-12.11-CC0200.svg?style=for-the-badge&logo=flyway&logoColor=white)](https://flywaydb.org/)
[![React](https://img.shields.io/badge/React-18-61DAFB.svg?style=for-the-badge&logo=react&logoColor=black)](https://react.dev/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-15+-4169E1.svg?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)

An enterprise corporate commute and fleet orchestration platform built with **Spring Boot / Spring Cloud Microservices** (`Java-backend/`), **PostgreSQL + Flyway** database migrations, and a **React + Vite** operations/commuter web portal (`react-frontend/`).

---

## 📸 Application Preview

<p align="center">
  <img src="assets/screenshots/login_screen.png" alt="Employee Transportation Portal" width="850px" style="border-radius: 12px; box-shadow: 0 8px 30px rgba(0,0,0,0.12);" />
</p>

---

## 🌟 Key Capabilities

- **Hardened JWT Cookie, CSRF & Non-Evicting Revocation Store**: `auth-service` authenticates employees with BCrypt (`min 8`, `max 72` chars) and sets `HttpOnly`, `SameSite=Strict` session cookies (`ETMS_ACCESS_TOKEN`) alongside a readable double-submit `XSRF-TOKEN` cookie (`X-XSRF-TOKEN` header verified by `api-gateway`), plus secret-guarded admin bootstrapping (`/api/auth/bootstrap-admin`), `/api/auth/me`, `/api/auth/change-password`, and `/api/auth/logout`.
- **Isolated Security Redis (`noeviction` + AOF) & Durable Fallbacks**: Production Compose isolates token revocation markers (`auth:revoked-jti:*`, `auth:revoked-before:*`) on a dedicated `redis-security` instance configured with `--maxmemory-policy noeviction --appendonly yes`, separated from evictable domain caches (`redis` `allkeys-lru`), alongside durable PostgreSQL `user_accounts.token_valid_after` (`V5`) and `revoked_tokens` (`V7`) tables and strict `REVOCATION_FAILURE_POLICY=FAIL_CLOSED` (`503` if `redis-security` is unreachable).
- **Internal Service Authentication**: Inter-service calls (`auth-service -> employee-service` via `RestClient`, and `trip-service -> employee/driver/vehicle-service` via OpenFeign) authenticate using `X-Internal-Service-Token` (`ROLE_SERVICE`).
- **Capacity-Aware Trip Grouping**: `GET /api/trips/group-preview` clusters unassigned active employees by pickup zone and splits oversized groups into vehicle-capacity-sized batches, automatically setting `requiresAdminReview = true` when a batch has `<= 2` passengers or no suitable unassigned vehicle is available.
- **Database & Concurrency Protection**:
  - Trip workflow states (`PLANNING -> ASSIGNED -> IN_PROGRESS -> COMPLETED`, or `PLANNING/ASSIGNED -> CANCELLED`).
  - Transaction-scoped PostgreSQL advisory locks (`pg_advisory_xact_lock`) on driver, vehicle, and employee schedule keys plus pessimistic row locking (`findByIdForUpdate`) prevent concurrent double-booking.
  - PostgreSQL partial unique indexes enforce uniqueness at the storage level for active passengers (`uk_employee_trip_schedule_active`), drivers (`uk_trips_driver_schedule_active`), and vehicles (`uk_trips_vehicle_schedule_active`).
- **React Operations & Commuter Portal**: Role-aware dashboard, trip batching & dispatch controls, fleet/pickup-zone CRUD, employee login provisioning, password resets, and commuter trip schedules.

---

## 🏗️ Microservices Architecture

```mermaid
graph TD
    Client["React Web UI (:5173)<br/>react-frontend/"]
    Gateway["API Gateway (:8081)<br/>Spring Cloud Gateway WebMVC + CORS + JWT"]
    Eureka["Discovery Server (:8761)<br/>Netflix Eureka Registry"]

    Auth["auth-service (:8083)<br/>JWT Issuance & Account Credentials"]
    Employee["employee-service (:8082)<br/>Employees & Pickup Zones"]
    Driver["driver-service (:8084)<br/>Driver Catalog"]
    Vehicle["vehicle-service (:8085)<br/>Vehicle Fleet & Capacity"]
    Trip["trip-service (:8086)<br/>Trip Batching, Dispatch & Flyway"]

    DB[("PostgreSQL (:9010)<br/>employee_transport_db")]

    Client -- "REST + HttpOnly Cookie + X-XSRF-TOKEN" --> Gateway
    Gateway -. "Service Discovery" .-> Eureka
    Gateway --> Auth
    Gateway --> Employee
    Gateway --> Driver
    Gateway --> Vehicle
    Gateway --> Trip

    Auth -- "RestClient + X-Internal-Service-Token" --> Employee
    Trip -- "OpenFeign + X-Internal-Service-Token" --> Employee
    Trip -- "OpenFeign + X-Internal-Service-Token" --> Driver
    Trip -- "OpenFeign + X-Internal-Service-Token" --> Vehicle

    Auth --> DB
    Employee --> DB
    Driver --> DB
    Vehicle --> DB
    Trip --> DB
```

### Service Registry & Port Map

| Service | Directory | Port | Responsibility |
| :--- | :--- | :---: | :--- |
| **Discovery Server** | `Java-backend/discovery-server` | `8761` | Netflix Eureka service registry |
| **API Gateway** | `Java-backend/api-gateway` | `8081` | Centralized CORS, routing, JWT check, JSON error fallback, Actuator health |
| **Employee Service** | `Java-backend/employee-service` | `8082` | Employee CRUD, pagination, pickup zones, `/api/employees/me` |
| **Auth Service** | `Java-backend/auth-service` | `8083` | Login, JWT issuance, admin bootstrap, account creation & password updates |
| **Driver Service** | `Java-backend/driver-service` | `8084` | Driver CRUD, pagination, license tracking, activate/deactivate |
| **Vehicle Service** | `Java-backend/vehicle-service` | `8085` | Vehicle fleet CRUD, pagination, capacity validation, activate/deactivate |
| **Trip Service** | `Java-backend/trip-service` | `8086` | Automated group preview/confirm, fleet assignment, status lifecycle & Flyway migrations |
| **React Frontend** | `react-frontend` | `5173` | Vite + React web portal communicating via `:8081` |

---

## 🗄️ Database Setup & Flyway Migrations

All microservices run with `spring.jpa.hibernate.ddl-auto: none` so Hibernate never mutates production schemas unpredictably, and share a strict **HikariCP connection budget** (`6 + 6 + 6 + 8 + 12 = 38` max connections per stack replica across `auth`, `employee`, `driver`, `vehicle`, and `trip`).

Versioned schema migrations are **owned exclusively by `trip-service`** via **Flyway** (`Java-backend/trip-service/src/main/resources/db/migration/`):

1. **`V1__initial_schema.sql`** — Creates base tables (`pickup_areas`, `employees`, `user_accounts`, `drivers`, `vehicles`, `trips`, `trip_passengers` + `uk_trip_passenger`).
2. **`V2__trip_passenger_schedule_trigger_and_index.sql`** — Adds `trip_passengers.trip_date`, `shift`, `direction`, and `is_active`, installs `set_trip_passenger_assignment_details()` + trigger `trg_set_trip_passenger_assignment_details`, and creates partial unique index `uk_employee_trip_schedule_active` (`WHERE is_active = true`).
3. **`V3__driver_vehicle_schedule_unique_indexes.sql`** — Creates partial unique indexes `uk_trips_driver_schedule_active` and `uk_trips_vehicle_schedule_active` (`WHERE ... IS NOT NULL AND status <> 'CANCELLED'`).
4. **`V4__scalability_indexes_and_outbox.sql`** — Adds composite/partial query indexes across trips and employees plus asynchronous messaging & idempotency tables (`outbox_events`, `processed_events`, `trip_audit_logs`).
5. **`V5__token_revocation_durable_column.sql`** — Adds `user_accounts.token_valid_after` so token-cutoff revocations survive Redis restarts/flushes and Gateway fallback verification.
6. **`V6__outbox_claim_lease.sql`** — Adds `outbox_events.claimed_by`, `claimed_until`, and partial index `idx_outbox_events_claimable` so outbox relays claim rows in a short `REQUIRES_NEW` transaction, publish to Kafka lock-free with `310s` bounded leases + heartbeat renewal, and recover abandoned worker leases automatically.
7. **`V7__revoked_tokens.sql`** — Adds `public.revoked_tokens (jti, expires_at)` + `idx_revoked_tokens_expires_at` so explicit logout revocations are persisted durably in PostgreSQL alongside `redis-security`.

Flyway is configured with `baseline-on-migrate: true` and `baseline-version: 1`, so:
- A **fresh empty database** automatically applies `V1 -> V2 -> V3 -> V4 -> V5 -> V6 -> V7` on `trip-service` startup.
- An **existing pre-Flyway database** baselines cleanly on `V1` and applies idempotent `V2` through `V7` safely.
- **`trip-service` owns and must execute V1–V7 before `auth-service`, `employee-service`, `driver-service`, and `vehicle-service` start** (enforced by `depends_on: condition: service_healthy` in Compose; `employee-service` also verifies `V6` `claimed_by`/`claimed_until` readiness on boot via `EmployeeOutboxSchemaValidator`; Kubernetes/VM deployments can run `./scripts/run-migrations.sh` as a pre-deploy Job).

### Create the Database (PostgreSQL on `:9010`)

```sql
CREATE DATABASE employee_transport_db;

-- Optional: Create user matching default datasource configuration
CREATE USER "user" WITH ENCRYPTED PASSWORD '<YOUR_DB_PASSWORD>';
GRANT ALL PRIVILEGES ON DATABASE employee_transport_db TO "user";
```

---

## 🔐 Environment Variables

Never hardcode secrets in configuration files or source code. Export these variables before launching the services:

| Variable | Used By | Purpose | Default / Example |
| :--- | :--- | :--- | :--- |
| `DB_PASSWORD` | All 5 DB services | PostgreSQL user password | `<YOUR_DB_PASSWORD>` |
| `JWT_SECRET` | Gateway + 5 backend services | Base64-encoded HMAC-SHA secret (>= 256-bit) | `<YOUR_BASE64_JWT_SECRET>` |
| `INTERNAL_SERVICE_SECRET` | `auth`, `employee`, `driver`, `vehicle`, `trip` | Shared secret sent in `X-Internal-Service-Token` | `<YOUR_INTERNAL_SECRET>` |
| `ADMIN_BOOTSTRAP_SECRET` | `auth-service` | Secret header `X-Admin-Bootstrap-Secret` for `/api/auth/bootstrap-admin` | `<YOUR_BOOTSTRAP_SECRET>` |
| `REVOCATION_FAILURE_POLICY` | `api-gateway` | `FAIL_OPEN` (dev) or `FAIL_CLOSED` (prod `503` on Redis outage) | `FAIL_OPEN` (`FAIL_CLOSED` in prod) |
| `COOKIE_SECURE` | `auth-service` | Set `HttpOnly` JWT & CSRF cookie `Secure` flag (`true` under HTTPS) | `false` (`true` in prod) |
| `REDIS_PASSWORD` | `api-gateway` + 5 DB services | Redis `--requirepass` credential | empty dev / **required in prod** |
| `GRAFANA_ADMIN_USER` / `PASSWORD` | `grafana` | Authenticated Grafana UI login | `admin` / **required in prod** |
| `KAFKA_SECURITY_PROTOCOL` | All 5 Kafka services | Broker transport security (`PLAINTEXT` dev, `SASL_SSL` prod) | `PLAINTEXT` (`SASL_SSL` in prod) |
| `KAFKA_SSL_KEYSTORE_PASSWORD` / `TRUSTSTORE_PASSWORD` | `kafka` + 5 Kafka services | PKCS12 TLS keystore & truststore passwords | **required in prod** |
| `EMPLOYEE_SERVICE_URL` | `auth-service` (optional) | Direct URL override for `EmployeeClient` | `http://localhost:8082` |
| `FLYWAY_ENABLED` | `trip-service` (optional) | Enable/disable automatic Flyway migration on startup | `true` |
| `VITE_API_BASE_URL` | `react-frontend` (optional) | API Gateway URL used by the React UI (`react-frontend/.env`) | `http://localhost:8081` |

Generate a secure Base64 `JWT_SECRET`:

```bash
openssl rand -base64 32
```

### Windows PowerShell Environment Example

```powershell
$env:DB_PASSWORD = "<YOUR_DB_PASSWORD>"
$env:JWT_SECRET = "<YOUR_BASE64_256BIT_JWT_SECRET>"
$env:INTERNAL_SERVICE_SECRET = "<YOUR_INTERNAL_SERVICE_SECRET>"
$env:ADMIN_BOOTSTRAP_SECRET = "<YOUR_ADMIN_BOOTSTRAP_SECRET>"
```

### Linux / macOS Bash Environment Example

```bash
export DB_PASSWORD="<YOUR_DB_PASSWORD>"
export JWT_SECRET="<YOUR_BASE64_256BIT_JWT_SECRET>"
export INTERNAL_SERVICE_SECRET="<YOUR_INTERNAL_SERVICE_SECRET>"
export ADMIN_BOOTSTRAP_SECRET="<YOUR_ADMIN_BOOTSTRAP_SECRET>"
```

---

## 🚀 Service Startup Order

Start the modules in the following order (in separate terminals sharing the environment variables above):

1. **Discovery Server (`:8761`)**:
   ```powershell
   cd Java-backend/discovery-server
   .\mvnw.cmd spring-boot:run
   ```
2. **Trip Service (`:8086`)** *(owns and runs Flyway `V1`–`V7` database migrations automatically)*:
   ```powershell
   cd Java-backend/trip-service
   .\mvnw.cmd spring-boot:run
   ```
3. **Core Domain & Auth Services (`:8082`–`:8085`)**:
   ```powershell
   cd Java-backend/employee-service; .\mvnw.cmd spring-boot:run
   cd Java-backend/driver-service;   .\mvnw.cmd spring-boot:run
   cd Java-backend/vehicle-service;  .\mvnw.cmd spring-boot:run
   cd Java-backend/auth-service;     .\mvnw.cmd spring-boot:run
   ```
4. **API Gateway (`:8081`)** *(once Eureka `http://localhost:8761` shows all 5 services registered)*:
   ```powershell
   cd Java-backend/api-gateway
   .\mvnw.cmd spring-boot:run
   ```
5. **React Web UI (`:5173`)**:
   ```powershell
   cd react-frontend
   npm install
   npm run dev
   ```

Verify gateway health at `http://localhost:8081/actuator/health` and open the React UI at `http://localhost:5173`.

> **First-time Admin Provisioning**: Seed or insert the initial `EMP-1001` record in `pickup_areas` / `employees` (or reuse an existing DB containing `EMP-1001`), then call `POST http://localhost:8081/api/auth/bootstrap-admin` (or open the **First-Time Admin Bootstrap** panel on `/login`).

---

## 🧪 Testing Commands

### Backend Unit & Controller Tests

Each microservice has its own Maven Wrapper (`.\mvnw.cmd` on Windows, `./mvnw` on Linux/macOS):

```powershell
# api-gateway
.\Java-backend\api-gateway\mvnw.cmd -f .\Java-backend\api-gateway\pom.xml test -Dtest=JwtServiceTest,GatewayRateLimitFilterTest,JwtAuthenticationAndCsrfFilterTest

# auth-service
.\Java-backend\auth-service\mvnw.cmd -f .\Java-backend\auth-service\pom.xml test -Dtest=AuthServiceTest,JwtServiceTest,AuthEventConsumerTest

# driver-service
.\Java-backend\driver-service\mvnw.cmd -f .\Java-backend\driver-service\pom.xml test -Dtest=DriverServiceTest,DriverControllerTest,RedisSerializationTest

# employee-service
.\Java-backend\employee-service\mvnw.cmd -f .\Java-backend\employee-service\pom.xml test -Dtest=EmployeeServiceTest,EmployeeOutboxRelaySchedulerTest

# vehicle-service
.\Java-backend\vehicle-service\mvnw.cmd -f .\Java-backend\vehicle-service\pom.xml test -Dtest=VehicleServiceTest,VehicleControllerTest

# trip-service (unit + @EmbeddedKafka delivery, ordering & DLT recovery; use -Dgroups=integration with live Postgres)
.\Java-backend\trip-service\mvnw.cmd -f .\Java-backend\trip-service\pom.xml test -Dtest=TripServiceTest,ResilientDownstreamClientTest,TripEventConsumerAndOutboxTest,TripKafkaDeliveryEmbeddedTest
```

### Scalability, Redis, Kafka, Docker & Observability Stack

Start secured infra (`127.0.0.1`-bound Redis `:6379`, Kafka `:9092`, Kafka UI `:8090`, Prometheus `:9090`, Tempo `:3200`/`4318`, Loki `:3100`, Promtail, authenticated Grafana `:3000`):

```powershell
docker compose up -d
```

Or build and start the entire containerized stack (`postgres` + 7 Spring Boot services + React Nginx UI) after configuring `.env` from [`.env.example`](.env.example):

```powershell
docker compose --profile app up -d --build
```

For **production hardening**, populate secrets via your Secrets Manager / Vault (or `.env.production` modeled on [`.env.production.example`](.env.production.example)), supply CA-signed / ACME PKI certificates under `deploy/certs/kafka` and `deploy/certs/edge` (`./scripts/generate-prod-certs.sh` creates self-signed certificates for **staging/local validation only**, not public production hostnames), and launch with HTTPS edge termination (`edge-proxy` `:443`), encrypted Kafka `SASL_SSL`, isolated `noeviction` `redis-security`, private internal ports, `FAIL_CLOSED` JWT revocation, Prometheus alert rules (`observability/prometheus/alerts.yml` matching Micrometer `application="API-GATEWAY"`), and optional scheduled backups (`--profile backup` running `pg_dump -Fc`, SHA256, and `pg_restore --list` archive checks; run `CONFIRM_DISPOSABLE_DB=true ./scripts/verify-backup-restore.sh <dump>` periodically against a disposable DB for full SQL replay validation):

```bash
./scripts/generate-prod-certs.sh   # STAGING / LOCAL ONLY; use real CA/ACME certs for public production hostnames
docker compose --env-file .env.production -f docker-compose.yml -f docker-compose.prod.yml --profile app --profile backup up -d --build
```

> [!WARNING]
> **Disposable Migration Test Warning**: `scripts/verify-migrations.ps1` and `scripts/verify-migrations.sh` execute `DROP DATABASE IF EXISTS` on disposable test schemas (`etms_mig_empty`, `etms_mig_v1`). Both scripts require explicit opt-in (`-ConfirmDisposableDb` / `CONFIRM_DISPOSABLE_DB=true`) and refuse remote or production database names—never reuse `etms_mig_empty` or `etms_mig_v1` for persistent data.

CI/CD pipeline: [`.github/workflows/ci.yml`](.github/workflows/ci.yml).

See [docs/SCALABILITY_AND_OBSERVABILITY_GUIDE.md](docs/SCALABILITY_AND_OBSERVABILITY_GUIDE.md) and [docs/RUN_COMMANDS_NOTES.md](docs/RUN_COMMANDS_NOTES.md) for deep architecture walkthroughs and daily commands.

*(Full `@SpringBootTest` context tests run when PostgreSQL on `:9010` and runtime environment variables `JWT_SECRET`, `INTERNAL_SERVICE_SECRET`, and `ADMIN_BOOTSTRAP_SECRET` are active.)*

### React Frontend Tests & Production Build

```powershell
cd react-frontend
npm test
npm run build
```

---

## 📂 Project Structure

```text
Employee-Transport-Application/
├── assets/
│   └── screenshots/
├── Java-backend/
│   ├── discovery-server/           # Netflix Eureka Server (:8761)
│   ├── api-gateway/                # Spring Cloud Gateway WebMVC, Rate Limiter, JWT (:8081)
│   ├── employee-service/           # Employee & Pickup Zone Service, Redis, Outbox (:8082)
│   ├── auth-service/               # Authentication, Token Revocation, Kafka Consumer (:8083)
│   ├── driver-service/             # Driver Catalog Service, Redis, Fleet Events (:8084)
│   ├── vehicle-service/            # Vehicle Fleet Service, Redis, Fleet Events (:8085)
│   └── trip-service/               # Trip Orchestration, Resilience4j, Kafka, Flyway (:8086)
├── deploy/
│   └── nginx/
│       └── nginx-tls.conf          # Production HTTPS/TLS termination proxy (:443 -> Gateway & React)
├── docs/
│   ├── RUN_COMMANDS_NOTES.md
│   └── SCALABILITY_AND_OBSERVABILITY_GUIDE.md
├── observability/                  # Prometheus (incl. alerts.yml), Tempo, Loki, Promtail, Grafana provisioning
├── react-frontend/                 # React + Vite Web Portal (:5173)
├── scripts/                        # Migration runner, backup/restore, TLS cert gen, & CI smoke tests
├── docker-compose.yml
├── docker-compose.prod.yml
├── .env.example
├── .env.production.example
├── .github/workflows/ci.yml
└── README.md
```

---

## 👨‍💻 Author & Repository

- **Author**: Anand Kumar
- **GitHub**: [@anandmn01](https://github.com/anandmn01)
- **Repository**: [Employee-Transport-Application](https://github.com/anandmn01/Employee-Transport-Application)
