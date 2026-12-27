# FleetPulse — Employee Transport Management System

[![Java](https://img.shields.io/badge/Java-21-orange.svg?style=for-the-badge&logo=openjdk&logoColor=white)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2.0-6DB33F.svg?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring Cloud](https://img.shields.io/badge/Spring_Cloud-2026.0.0-6DB33F.svg?style=for-the-badge&logo=spring&logoColor=white)](https://spring.io/projects/spring-cloud)
[![React](https://img.shields.io/badge/React-18-61DAFB.svg?style=for-the-badge&logo=react&logoColor=black)](https://react.dev/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-15+-4169E1.svg?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)

A full-stack corporate employee commute and fleet management platform built with **Spring Boot / Spring Cloud microservices** (`Java-backend/`), **PostgreSQL + Flyway** (`V1`–`V7`), **Redis**, **Kafka**, **OpenTelemetry / Grafana**, and a **React + Vite** portal (`react-frontend/`).

<p align="center">
  <img src="assets/screenshots/login_screen.png" alt="FleetPulse Login Screen" width="820px" />
</p>

---

## Key Features

- **Secure Auth & Session Revocation**: HttpOnly + `SameSite=Strict` JWT cookies, double-submit CSRF protection (`X-XSRF-TOKEN`), Redis revocation cache with epoch-bound sentinel validation, automatic startup/scheduled reconciliation, and PostgreSQL durable fallbacks (`user_accounts.token_valid_after`, `revoked_tokens`).
- **Automated Shift Batching & Dispatch**: Groups unassigned active employees by pickup zone into vehicle-capacity batches, flags small (`<= 2`) or vehicle-less groups for admin review, and tracks trips (`PLANNING -> ASSIGNED -> IN_PROGRESS -> COMPLETED` / `CANCELLED`).
- **Double-Booking & Failure Protection**: PostgreSQL advisory locks + partial unique indexes prevent concurrent driver, vehicle, and employee conflicts; Resilience4j circuit breakers/retries/bulkheads guard inter-service calls.
- **Event-Driven Outbox & Observability**: PostgreSQL transactional outbox relays (short-transaction lease claims + Kafka dead-letter retries) plus Prometheus, Grafana, Loki, Tempo, and Kafka UI.
- **Role-Aware React Portal**: Dedicated workflows for **Admins** (pickup areas, drivers, vehicles, employees, trip grouping/dispatch) and **Employees** (**My Trips**, password change, sign out).

---

## Architecture & Service Ports

```mermaid
graph LR
    UI["React UI (:5173)"] --> GW["API Gateway (:8081)"]
    GW -. "Discovery" .-> EUR["Eureka (:8761)"]
    GW --> AUTH["Auth (:8083)"]
    GW --> EMP["Employee (:8082)"]
    GW --> DRV["Driver (:8084)"]
    GW --> VEH["Vehicle (:8085)"]
    GW --> TRIP["Trip (:8086)"]
    AUTH --> EMP
    TRIP --> EMP
    TRIP --> DRV
    TRIP --> VEH
    AUTH & EMP & DRV & VEH & TRIP --> PG[("PostgreSQL (:9010)")]
    GW & AUTH --> RD[("Redis (:6379)")]
    EMP & DRV & VEH & AUTH & TRIP --> KF["Kafka (:9092)"]
```

| Component | Path | Port | Purpose |
| :--- | :--- | :---: | :--- |
| **React Frontend** | `react-frontend` | `5173` | Web UI & Nginx `/api/` proxy |
| **API Gateway** | `Java-backend/api-gateway` | `8081` | Routing, rate limiting, JWT/CSRF validation |
| **Employee Service** | `Java-backend/employee-service` | `8082` | Employees & pickup areas + outbox |
| **Auth Service** | `Java-backend/auth-service` | `8083` | Login, bootstrap, accounts, token revocation |
| **Driver Service** | `Java-backend/driver-service` | `8084` | Driver CRUD & availability caching |
| **Vehicle Service** | `Java-backend/vehicle-service` | `8085` | Vehicle fleet & capacity validation |
| **Trip Service** | `Java-backend/trip-service` | `8086` | Grouping, scheduling, Flyway `V1`–`V7` |
| **Discovery Server** | `Java-backend/discovery-server` | `8761` | Netflix Eureka service registry |

---

## Quick Start with Docker

> **Note (Windows WSL 2):** Make sure Docker Desktop has at least **4 GB RAM / 4 CPUs** (e.g. `memory=4GB`, `processors=4` in `%USERPROFILE%\.wslconfig`) when running all containers together.

### 1. Create `.env` with a strong `JWT_SECRET`
```powershell
Copy-Item .env.example .env -Force
$bytes = New-Object 'System.Byte[]' 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$jwt = [Convert]::ToBase64String($bytes)
(Get-Content .env) -replace '^JWT_SECRET=$', "JWT_SECRET=$jwt" | Set-Content .env
```

### 2. Build and start the full stack
```powershell
New-Item -ItemType Directory -Force -Path ".\logs" | Out-Null
docker compose --profile app up -d --build
```
*(In a hurry on low RAM? Run `docker compose --profile app up -d postgres redis kafka discovery-server trip-service employee-service driver-service vehicle-service auth-service api-gateway react-frontend` to skip the 6 monitoring containers.)*

### 3. Seed the initial Admin employee (`EMP-1001`) once
```powershell
docker compose exec -T postgres psql -U user -d employee_transport_db -v ON_ERROR_STOP=1 -c "
INSERT INTO public.pickup_areas (area_code, area_name, description, active)
VALUES ('HQ-CORE', 'Headquarters Core Zone', 'Initial admin zone', true) ON CONFLICT (area_code) DO NOTHING;
INSERT INTO public.employees (employee_code, full_name, email, phone, pickup_area_id, active)
SELECT 'EMP-1001', 'Fleet Admin', 'admin@fleetpulse.local', '9999900001', pa.id, true
FROM public.pickup_areas pa WHERE pa.area_code = 'HQ-CORE' ON CONFLICT (employee_code) DO NOTHING;
"
```

### 4. Open and test live
- **Web App:** `http://localhost:5173` — expand **First-Time Admin Bootstrap**, enter `ADMIN_BOOTSTRAP_SECRET` from `.env` (`change-me-bootstrap-secret` unless changed) + a 12–72 char password, click **Provision Admin**, then sign in as `EMP-1001`.
- **Gateway Health:** `http://localhost:8081/actuator/health`
- **Eureka Dashboard:** `http://localhost:8761`
- **Kafka UI:** `http://localhost:8090`
- **Grafana:** `http://localhost:3000` (`GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` from `.env`)
- **Prometheus:** `http://localhost:9090`

---

## Local Development & Production Guides

- **Local JARs / minimal mode & full command cheatsheet:** [docs/RUN_COMMANDS_NOTES.md](docs/RUN_COMMANDS_NOTES.md) *(Startup order: `discovery-server` -> `trip-service` [Flyway `V1`–`V7`] -> `employee`/`driver`/`vehicle`/`auth` -> `api-gateway` -> `react-frontend`)*.
- **Architecture, caching, outbox & monitoring guide:** [docs/SCALABILITY_AND_OBSERVABILITY_GUIDE.md](docs/SCALABILITY_AND_OBSERVABILITY_GUIDE.md).
- **Production Compose override:** [docker-compose.prod.yml](docker-compose.prod.yml) + [`.env.production.example`](.env.production.example) add Edge TLS (`:443`), non-evicting `redis-security`, Kafka `SASL_SSL`, `FAIL_CLOSED` revocation, Prometheus alerts, and Postgres backups.

---

## Testing

```powershell
# Frontend unit tests + Vite production build
cd react-frontend; npm test; npm run build; cd ..

# Example backend unit suite (see docs/RUN_COMMANDS_NOTES.md for all 6 testable modules)
.\Java-backend\auth-service\mvnw.cmd -f .\Java-backend\auth-service\pom.xml "-Dtest=JwtServiceTest,AuthServiceTest,AuthEventConsumerTest" test
.\Java-backend\api-gateway\mvnw.cmd -f .\Java-backend\api-gateway\pom.xml "-Dtest=JwtServiceTest,GatewayRateLimitFilterTest,JwtAuthenticationAndCsrfFilterTest" test
```

Full Docker E2E smoke test (Bash, seeds test data via Gateway):
```bash
set -a && source .env && set +a
./scripts/e2e-gateway-smoke.sh
```
*(CI workflow: [`.github/workflows/ci.yml`](.github/workflows/ci.yml). Avoid reusing disposable migration DB names `etms_mig_empty` / `etms_mig_v1` in `scripts/verify-migrations.*` for real data.)*

---

## Project Structure

```text
Employee-Transport-Application/
├── Java-backend/        # 7 Spring Boot microservices + shared multi-stage Dockerfile
├── react-frontend/      # React + Vite web portal + Nginx config
├── observability/       # Prometheus (+ alerts.yml), Grafana, Tempo, Loki, Promtail
├── deploy/nginx/        # Production TLS edge proxy configuration
├── scripts/             # Flyway migration runners, backups, cert helpers, E2E smoke test
├── docs/                # Daily command notes & scalability/observability guide
├── docker-compose.yml   # Local infra + full containerized app (--profile app)
├── docker-compose.prod.yml
└── .github/workflows/ci.yml
```

---

## Author

- **Anand Kumar** — [@anandmn01](https://github.com/anandmn01)
- Repository: [Employee-Transport-Application](https://github.com/anandmn01/Employee-Transport-Application)
