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

- **Stateless JWT & Role-Based Security**: `auth-service` authenticates employees with BCrypt (`min 8`, `max 72` chars) and issues HS-signed JWTs validated at `api-gateway` and every downstream microservice (`ADMIN` vs `EMPLOYEE`), plus secret-guarded admin bootstrapping (`/api/auth/bootstrap-admin`), self-service `/api/auth/me`, and `/api/auth/change-password`.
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

    Client -- "REST + Bearer JWT" --> Gateway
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

All microservices run with `spring.jpa.hibernate.ddl-auto: none` so Hibernate never mutates production schemas unpredictably. Versioned DDL is owned by `trip-service` via **Flyway** (`Java-backend/trip-service/src/main/resources/db/migration/`):

1. **`V1__initial_schema.sql`** — Creates base tables (`pickup_areas`, `employees`, `user_accounts`, `drivers`, `vehicles`, `trips`, `trip_passengers` + `uk_trip_passenger`).
2. **`V2__trip_passenger_schedule_trigger_and_index.sql`** — Adds `trip_passengers.trip_date`, `shift`, `direction`, and `is_active`, installs `set_trip_passenger_assignment_details()` + trigger `trg_set_trip_passenger_assignment_details`, and creates partial unique index `uk_employee_trip_schedule_active` (`WHERE is_active = true`).
3. **`V3__driver_vehicle_schedule_unique_indexes.sql`** — Creates partial unique indexes `uk_trips_driver_schedule_active` and `uk_trips_vehicle_schedule_active` (`WHERE ... IS NOT NULL AND status <> 'CANCELLED'`).

Flyway is configured with `baseline-on-migrate: true` and `baseline-version: 1`, so:
- A **fresh empty database** automatically applies `V1 -> V2 -> V3` on `trip-service` startup.
- An **existing pre-Flyway database** baselines cleanly on `V1` and applies idempotent `V2` and `V3` safely.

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
2. **Trip Service (`:8086`)** *(runs Flyway `V1`–`V3` database migrations automatically)*:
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
.\Java-backend\api-gateway\mvnw.cmd -f .\Java-backend\api-gateway\pom.xml test -Dtest=JwtServiceTest

# auth-service
.\Java-backend\auth-service\mvnw.cmd -f .\Java-backend\auth-service\pom.xml test -Dtest=AuthServiceTest,JwtServiceTest

# driver-service
.\Java-backend\driver-service\mvnw.cmd -f .\Java-backend\driver-service\pom.xml test -Dtest=DriverServiceTest,DriverControllerTest

# employee-service
.\Java-backend\employee-service\mvnw.cmd -f .\Java-backend\employee-service\pom.xml test -Dtest=EmployeeServiceTest

# vehicle-service
.\Java-backend\vehicle-service\mvnw.cmd -f .\Java-backend\vehicle-service\pom.xml test -Dtest=VehicleServiceTest,VehicleControllerTest

# trip-service
.\Java-backend\trip-service\mvnw.cmd -f .\Java-backend\trip-service\pom.xml test -Dtest=TripServiceTest
```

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
│   ├── api-gateway/                # Spring Cloud Gateway WebMVC + CORS + JWT (:8081)
│   ├── employee-service/           # Employee & Pickup Zone Service (:8082)
│   ├── auth-service/               # Authentication & Credential Service (:8083)
│   ├── driver-service/             # Driver Catalog Service (:8084)
│   ├── vehicle-service/            # Vehicle Fleet Service (:8085)
│   └── trip-service/               # Trip Orchestration, OpenFeign & Flyway (:8086)
├── react-frontend/                 # React + Vite Web Portal (:5173)
└── README.md
```

---

## 👨‍💻 Author & Repository

- **Author**: Anand Kumar
- **GitHub**: [@anandmn01](https://github.com/anandmn01)
- **Repository**: [Employee-Transport-Application](https://github.com/anandmn01/Employee-Transport-Application)
