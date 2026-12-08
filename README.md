# 🚌 Employee Transportation Management System

[![Java](https://img.shields.io/badge/Java-21-orange.svg?style=for-the-badge&logo=openjdk&logoColor=white)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.2-6DB33F.svg?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Spring Cloud](https://img.shields.io/badge/Spring_Cloud-2026.0.0-6DB33F.svg?style=for-the-badge&logo=spring&logoColor=white)](https://spring.io/projects/spring-cloud)
[![Flutter](https://img.shields.io/badge/Flutter-3.x-02569B.svg?style=for-the-badge&logo=flutter&logoColor=white)](https://flutter.dev/)
[![Dart](https://img.shields.io/badge/Dart-3.x-0175C2.svg?style=for-the-badge&logo=dart&logoColor=white)](https://dart.dev/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-15+-4169E1.svg?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)

An enterprise-grade, full-stack corporate mobility and commute orchestration platform designed to streamline employee transportation logistics, cab assignment, automated ride pooling, and trip lifecycle management.

The repository includes a **Spring Cloud Microservices architecture** (Eureka Service Discovery, API Gateway, JWT & Internal Service Token security, OpenFeign inter-service communication, and pessimistic row locking), a **monolithic Spring Boot reference backend**, a **PostgreSQL** persistence layer, and a cross-platform **Flutter** client featuring a modern **Glassmorphism** design system.

---

## 📸 Application Preview

<p align="center">
  <img src="assets/screenshots/login_screen.png" alt="Employee Transportation Portal" width="850px" style="border-radius: 12px; box-shadow: 0 8px 30px rgba(0,0,0,0.12);" />
</p>

---

## 🌟 Key Features

### 🔐 Authentication & Role-Based Security
- **Stateless JWT Authentication**: `auth-service` authenticates employees with `BCryptPasswordEncoder` and issues signed HMAC-SHA JWT tokens consumed by the API Gateway and downstream services.
- **Role-Based Access Control (RBAC)**: Strict separation between `ADMIN` and `EMPLOYEE` capabilities, plus a secret-protected `/api/auth/bootstrap-admin` flow and admin password reset.
- **Service-to-Service Security**: Internal microservice requests (`trip-service` OpenFeign clients and `auth-service` lookups) authenticate via a shared `X-Internal-Service-Token` header (`ROLE_SERVICE`).

### 🧠 Intelligent Trip Batching & Lifecycle Control
- **Automated Employee Grouping**: Clusters active commuters by shift (`S1`/`S2`), pickup area, and direction (`TO_OFFICE`/`FROM_OFFICE`), flagging small batches for admin review.
- **Concurrency & Conflict Protection**: Uses JPA `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`findByIdForUpdate`) to prevent double-booking employees, drivers, or vehicles across overlapping schedules and enforce valid status transitions (`PLANNING` → `ASSIGNED` → `IN_PROGRESS` → `COMPLETED` / `CANCELLED`).
- **Capacity Enforcement**: Verifies assigned vehicle seating capacity against active trip passengers.

### 🚗 Fleet, Driver & Employee Operations
- **Employee & Pickup Area Management**: Paginated employee listings, code lookups, activation/deactivation toggles, and pickup zone assignments.
- **Driver & Vehicle Catalogs**: Registration, updates, capacity rules, and active/inactive lifecycle endpoints.

### 🎨 Glassmorphic Flutter Client
- Translucent glass cards, backdrop blur filters, and fluid gradients across login, employee self-registration, trip dashboard, route visualization, cab tracking, and profile screens.
- Cross-platform support targeting **Web**, **Android**, **iOS**, and **Desktop**.

---

## 🏗️ Microservices Architecture

```mermaid
graph TD
    Client["Flutter Client (Web / Mobile)"]
    Gateway["API Gateway (:8081)<br/>Spring Cloud Gateway + JWT Filter"]
    Eureka["Discovery Server (:8761)<br/>Netflix Eureka Registry"]

    Auth["auth-service (:8083)<br/>JWT Issuance & Accounts"]
    Employee["employee-service (:8082)<br/>Employees & Pickup Areas"]
    Driver["driver-service (:8084)<br/>Drivers Catalog"]
    Vehicle["vehicle-service (:8085)<br/>Vehicles & Capacity"]
    Trip["trip-service (:8086)<br/>Trip Batching & Lifecycle"]

    DB[("PostgreSQL (:9010)<br/>employee_transport_db")]

    Client -- "HTTPS / REST + Bearer JWT" --> Gateway
    Gateway -. "Service Lookup" .-> Eureka
    Gateway --> Auth
    Gateway --> Employee
    Gateway --> Driver
    Gateway --> Vehicle
    Gateway --> Trip

    Auth -- "RestClient + Internal Token" --> Employee
    Trip -- "OpenFeign + Internal Token" --> Employee
    Trip -- "OpenFeign + Internal Token" --> Driver
    Trip -- "OpenFeign + Internal Token" --> Vehicle

    Auth --> DB
    Employee --> DB
    Driver --> DB
    Vehicle --> DB
    Trip --> DB
```

### Service Registry & Port Map

| Service | Directory | Port | Responsibility |
| :--- | :--- | :---: | :--- |
| **Discovery Server** | `microservices/discovery-server` | `8761` | Netflix Eureka service registry |
| **API Gateway** | `microservices/api-gateway` | `8081` | Centralized routing & stateless JWT validation |
| **Employee Service** | `microservices/employee-service` | `8082` | Employee profiles, pagination & pickup areas |
| **Auth Service** | `microservices/auth-service` | `8083` | Login, JWT generation, admin bootstrap & password resets |
| **Driver Service** | `microservices/driver-service` | `8084` | Driver CRUD and active/inactive status management |
| **Vehicle Service** | `microservices/vehicle-service` | `8085` | Vehicle fleet, capacity validation & status management |
| **Trip Service** | `microservices/trip-service` | `8086` | Ride grouping, driver/vehicle assignment & trip status transitions |
| **Monolith Backend** *(Legacy/Standalone)* | `backend` | `8080` | Single-process Spring Boot alternative for quick standalone local runs |

---

## 🚀 Backend Execution Guide

### 1. Prerequisites
- **Java Development Kit (JDK 21+)** — verify with `java -version`
- **PostgreSQL (v14+)** — running on port `9010` (or adjust `spring.datasource.url` in `application.yaml` / `application.properties`)
- **Git**

---

### 2. Database Setup

Start PostgreSQL and create the database:

```sql
CREATE DATABASE employee_transport_db;

-- Optional: Create dedicated user matching default datasource username
CREATE USER "user" WITH ENCRYPTED PASSWORD '<YOUR_DB_PASSWORD>';
GRANT ALL PRIVILEGES ON DATABASE employee_transport_db TO "user";
```

---

### 3. Option A — Running the Microservices Stack (`microservices/`)

#### Step 1: Set Required Environment Variables
All microservices read secrets from environment variables (never hardcoded):

```powershell
# PowerShell (Windows)
$env:DB_PASSWORD = "<YOUR_DB_PASSWORD>"
$env:JWT_SECRET = "<YOUR_BASE64_ENCODED_256BIT_JWT_SECRET>"
$env:INTERNAL_SERVICE_SECRET = "<YOUR_INTERNAL_SERVICE_SECRET>"
$env:ADMIN_BOOTSTRAP_SECRET = "<YOUR_ADMIN_BOOTSTRAP_SECRET>"
```

```bash
# Bash (Linux / macOS)
export DB_PASSWORD="<YOUR_DB_PASSWORD>"
export JWT_SECRET="<YOUR_BASE64_ENCODED_256BIT_JWT_SECRET>"
export INTERNAL_SERVICE_SECRET="<YOUR_INTERNAL_SERVICE_SECRET>"
export ADMIN_BOOTSTRAP_SECRET="<YOUR_ADMIN_BOOTSTRAP_SECRET>"
```

> **Tip**: Generate a valid Base64 256-bit `JWT_SECRET` in PowerShell or OpenSSL:
> `openssl rand -base64 32`

#### Step 2: Start Services in Order
Each service includes its own Maven Wrapper (`mvnw.cmd` on Windows, `./mvnw` on Linux/macOS):

1. **Start Discovery Server (`:8761`) first:**
   ```powershell
   cd microservices/discovery-server
   .\mvnw.cmd spring-boot:run
   ```
2. **Start Core Domain Services (`:8082` – `:8086`) in separate terminals:**
   ```powershell
   cd microservices/employee-service; .\mvnw.cmd spring-boot:run
   cd microservices/auth-service;     .\mvnw.cmd spring-boot:run
   cd microservices/driver-service;   .\mvnw.cmd spring-boot:run
   cd microservices/vehicle-service;  .\mvnw.cmd spring-boot:run
   cd microservices/trip-service;     .\mvnw.cmd spring-boot:run
   ```
3. **Start API Gateway (`:8081`):**
   ```powershell
   cd microservices/api-gateway
   .\mvnw.cmd spring-boot:run
   ```

Verify Eureka registration at `http://localhost:8761` and route all client requests through `http://localhost:8081`.

---

### 4. Option B — Running the Standalone Monolith (`backend/`)

If you want to run a single Spring Boot process without Eureka or the API Gateway:

1. Review `backend/src/main/resources/application.properties` (`server.port=8080`, `jdbc:postgresql://localhost:9010/employee_transport_db`).
2. Run via the Maven Wrapper:

```powershell
# Windows PowerShell
cd backend
.\mvnw.cmd spring-boot:run
```

```bash
# Linux / macOS
cd backend
chmod +x mvnw
./mvnw spring-boot:run
```

#### Verify Health Endpoint
```bash
curl http://localhost:8080/api/health
```

**Expected Response**:
```json
{
  "status": "UP",
  "message": "Employee Transportation Backend is running"
}
```

#### Initial Account Creation & Login Example
```bash
curl -X POST http://localhost:8081/api/auth/accounts \
  -H "Authorization: Bearer <ADMIN_JWT_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{
    "employeeCode": "EMP-1001",
    "password": "<YOUR_ACCOUNT_PASSWORD>"
  }'
```

```bash
curl -X POST http://localhost:8081/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "employeeCode": "EMP-1001",
    "password": "<YOUR_ACCOUNT_PASSWORD>"
  }'
```

---

## 📱 Frontend Execution Guide (`frontend/`)

### 1. Prerequisites
- **Flutter SDK**: `^3.18.0` or higher ([Install Flutter](https://docs.flutter.dev/get-started/install))
- **Google Chrome** (for web) or an Android / iOS device / emulator

### 2. Install Dependencies & Launch
```bash
cd frontend
flutter pub get
flutter run -d chrome
```

---

## 📡 Core REST API Reference

*(Routed through `http://localhost:8081` via API Gateway, or `http://localhost:8080` on the standalone backend)*

| Service / Module | Method | Endpoint | Access | Description |
| :--- | :---: | :--- | :---: | :--- |
| **Auth** | `POST` | `/api/auth/login` | Public | Authenticate employee & issue JWT |
| **Auth** | `POST` | `/api/auth/bootstrap-admin` | Bootstrap Secret | Provision initial `ADMIN` account |
| **Auth** | `POST` | `/api/auth/accounts` | `ADMIN` | Create login credentials for an employee |
| **Auth** | `PUT` | `/api/auth/accounts/{employeeCode}/password` | `ADMIN` | Reset an employee's password |
| **Employees** | `GET` | `/api/employees` / `/api/employees/page` | `ADMIN` | List or paginate employees |
| **Employees** | `POST` | `/api/employees` | `ADMIN` | Register a new employee |
| **Pickup Areas** | `GET` | `/api/pickup-areas/active` | `ADMIN` / `SERVICE` | List active pickup zones |
| **Drivers** | `GET` / `POST` | `/api/drivers` | `ADMIN` | View or add fleet drivers |
| **Vehicles** | `GET` / `POST` | `/api/vehicles` | `ADMIN` | View or add fleet vehicles |
| **Trips** | `GET` | `/api/trips` / `/api/trips/{id}` | `ADMIN` / `EMPLOYEE` | View scheduled commutes |
| **Trips** | `POST` | `/api/trips` | `ADMIN` | Create a new trip in `PLANNING` state |
| **Trips** | `GET` | `/api/trips/group-preview` | `ADMIN` | Preview automated passenger grouping |
| **Trips** | `POST` | `/api/trips/confirm-group` | `ADMIN` | Batch grouped employees into a trip |
| **Trips** | `PUT` | `/api/trips/{tripId}/assign` | `ADMIN` | Assign driver and vehicle to a trip |
| **Trips** | `PUT` | `/api/trips/{tripId}/status` | `ADMIN` | Transition trip status (`ASSIGNED`, `IN_PROGRESS`, `COMPLETED`, `CANCELLED`) |

---

## 📂 Project Structure

```text
Employee-Transport-Application/
├── assets/
│   └── screenshots/                # UI preview screenshots
├── backend/                        # Standalone Spring Boot monolith + unit/MockMvc test suite
├── frontend/                       # Cross-platform Flutter app (Glassmorphism UI)
├── microservices/
│   ├── discovery-server/           # Netflix Eureka Server (:8761)
│   ├── api-gateway/                # Spring Cloud Gateway + JWT Security (:8081)
│   ├── employee-service/           # Employee & Pickup Area Service (:8082)
│   ├── auth-service/               # Authentication & JWT Issuance (:8083)
│   ├── driver-service/             # Driver Management Service (:8084)
│   ├── vehicle-service/            # Vehicle Fleet Service (:8085)
│   └── trip-service/               # Trip Scheduling & OpenFeign Orchestration (:8086)
└── README.md
```

---

## 👨‍💻 Author & Repository

- **Author**: Anand Kumar
- **GitHub**: [@anandmn01](https://github.com/anandmn01)
- **Repository**: [Employee-Transport-Application](https://github.com/anandmn01/Employee-Transport-Application)
