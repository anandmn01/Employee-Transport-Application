# 🚌 Employee Transportation Management System

[![Java](https://img.shields.io/badge/Java-21-orange.svg?style=for-the-badge&logo=openjdk&logoColor=white)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1.1-6DB33F.svg?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![Flutter](https://img.shields.io/badge/Flutter-3.x-02569B.svg?style=for-the-badge&logo=flutter&logoColor=white)](https://flutter.dev/)
[![Dart](https://img.shields.io/badge/Dart-3.x-0175C2.svg?style=for-the-badge&logo=dart&logoColor=white)](https://dart.dev/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-15+-4169E1.svg?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![License](https://img.shields.io/badge/License-MIT-green.svg?style=for-the-badge)](LICENSE)

An enterprise-grade, full-stack corporate mobility and commute orchestration platform designed to streamline employee transportation logistics, cab assignment, automated ride pooling, and live tracking.

Built with a scalable **Java 21 & Spring Boot** microservices-ready REST backend, a reactive **PostgreSQL** relational persistence layer, and a cross-platform **Flutter** client featuring a modern **Glassmorphism** design system.

---

## 📸 Application Preview

<p align="center">
  <img src="assets/screenshots/login_screen.png" alt="Employee Transportation Portal" width="850px" style="border-radius: 12px; box-shadow: 0 8px 30px rgba(0,0,0,0.12);" />
</p>

---

## 🌟 Key Features

### 👤 Employee Self-Service & Commute Booking
- **Role-Based Authentication**: Secure employee and administrator login with BCrypt encrypted credentials.
- **Trip Dashboard**: View daily scheduled pick-up/drop-off rides, assigned cab number, driver contact details, and route stops.
- **Trip History & Logs**: Complete timeline of historical commutes and ride status records.
- **Live Cab Tracking & Route Visualization**: Real-time commute tracking interface with intuitive status updates.

### 🧠 Intelligent Trip Batching & Dispatch Algorithm
- **Automated Employee Grouping**: Clusters commuters based on shift timings, pickup geographic locations, and target office destination to minimize cab mileage and company overhead.
- **Batch Preview & Confirmation**: Dispatchers can preview proposed ride groups and confirm trip allocations dynamically.
- **Capacity Optimization**: Prevents overbooking by matching vehicle seating capacities to grouped passengers.

### 🚗 Fleet & Driver Management
- **Driver Profiles**: License numbers, contact information, active duty status, and assigned vehicle logging.
- **Vehicle Fleet Catalog**: Capacity ratings, registration plates, model specs, and maintenance tracking.
- **Dynamic Reassignment**: Effortlessly reallocate vehicles and drivers to handle unplanned route shifts.

### 🎨 Glassmorphic UI/UX Architecture
- Premium translucent card styling, frosted backdrop blur filters, and vibrant fluid gradients.
- Responsive layout engineered for seamless execution across **Web browsers (Chrome, Edge, Safari)**, **Android**, **iOS**, and **Desktop**.

---

## 🏗️ Architecture & Technology Stack

```mermaid
graph TD
    subgraph Frontend ["Frontend (Flutter Client)"]
        UI["Glassmorphic UI / Widgets"]
        State["Screen State Management"]
        Client["HTTP REST Client"]
    end

    subgraph Backend ["Backend (Spring Boot Service)"]
        Security["Spring Security & CORS"]
        Controllers["REST Controllers (/api/*)"]
        Services["Business Services & Grouping Engine"]
        Repos["Spring Data JPA Repositories"]
    end

    subgraph Database ["Persistence Layer"]
        Postgres[("PostgreSQL Database")]
    end

    UI --> State
    State --> Client
    Client -- "JSON / REST API" --> Security
    Security --> Controllers
    Controllers --> Services
    Services --> Repos
    Repos --> Postgres
```

### Technology Highlights
- **Backend**: Spring Boot 4.x / 3.x, Java 21, Spring Data JPA (Hibernate), Spring Security, Spring Validation, Maven.
- **Database**: PostgreSQL with Hibernate DDL auto-schema updates.
- **Frontend**: Flutter 3.x, Dart 3.x, Cupertino & Material Icons, HTTP client.
- **Architecture**: Modular layered architecture (Controller → Service → Repository → Entity/DTO).

---

## 🚀 Backend Execution Guide

Follow these step-by-step instructions to set up, configure, and run the backend server.

### 1. Prerequisites
Ensure you have the following installed on your machine:
- **Java Development Kit (JDK 21 or later)**: Verify with `java -version`
- **PostgreSQL Database (v14+)**: Installed and running
- **Git**: Installed and configured

---

### 2. Database Setup

1. Start your PostgreSQL service.
2. Open your terminal or `psql` shell and create the database:

```sql
CREATE DATABASE employee_transport_db;
```

3. Ensure a database user exists with permissions to this database (default user `postgres` or `user`):

```sql
-- Optional: Create dedicated user if desired
CREATE USER transport_user WITH ENCRYPTED PASSWORD '<YOUR_DB_PASSWORD>';
GRANT ALL PRIVILEGES ON DATABASE employee_transport_db TO transport_user;
```

---

### 3. Backend Configuration

The configuration file is located at `backend/src/main/resources/application.properties`:

```properties
spring.application.name=employee-transport-backend

# Server Port
server.port=8080

# PostgreSQL Database Connection
# If using standard PostgreSQL port (5432), set url accordingly:
spring.datasource.url=jdbc:postgresql://localhost:9010/employee_transport_db
spring.datasource.username=user
spring.datasource.password=${DB_PASSWORD:password}

# JPA / Hibernate Configurations
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=true
spring.jpa.open-in-view=false
```

> **Tip**: You can adjust `spring.datasource.url`, `spring.datasource.username`, or set an environment variable `DB_PASSWORD` matching your PostgreSQL setup.

---

### 4. Running the Backend

You can run the application directly using the Maven Wrapper included in the repository without needing Maven installed globally.

#### On Windows (PowerShell / Command Prompt):
```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

#### On Linux / macOS:
```bash
cd backend
chmod +x mvnw
./mvnw spring-boot:run
```

#### Alternative: Build & Run Executable JAR
```bash
cd backend
./mvnw clean package -DskipTests
java -jar target/backend-0.0.1-SNAPSHOT.jar
```

---

### 5. Verify Backend Health

Once started, test that the API is up and running by opening your browser or running:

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

---

### 6. Initial Account Setup & Testing

To create an initial user login account:

```bash
curl -X POST http://localhost:8080/api/auth/accounts \
  -H "Content-Type: application/json" \
  -d '{
    "employeeId": 1,
    "password": "<YOUR_ACCOUNT_PASSWORD>",
    "role": "EMPLOYEE"
  }'
```

To test logging in with the newly created account:

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "employeeId": 1,
    "password": "<YOUR_ACCOUNT_PASSWORD>"
  }'
```

---

## 📱 Frontend Execution Guide

The frontend is a Flutter application configured for web and mobile platforms.

### 1. Prerequisites
- **Flutter SDK**: `^3.18.0` or higher ([Install Flutter](https://docs.flutter.dev/get-started/install))
- **Google Chrome** (for web execution) or an Android / iOS device / emulator.

### 2. Install Dependencies
```bash
cd frontend
flutter pub get
```

### 3. Launch Application

#### Run on Chrome (Web):
```bash
flutter run -d chrome
```

#### Run on Android / iOS:
```bash
# Check connected devices
flutter devices

# Run on selected device
flutter run
```

---

## 📡 REST API Reference

| Module | Method | Endpoint | Description |
| :--- | :---: | :--- | :--- |
| **System** | `GET` | `/api/health` | Service health status check |
| **Auth** | `POST` | `/api/auth/login` | Authenticate user credentials & retrieve role/token |
| **Auth** | `POST` | `/api/auth/accounts` | Register or provision credentials for an employee |
| **Employees**| `GET` | `/api/employees` | List all registered corporate employees |
| **Employees**| `POST` | `/api/employees` | Register new employee with shift & pickup point |
| **Drivers** | `GET` | `/api/drivers` | Retrieve fleet drivers catalog |
| **Drivers** | `POST` | `/api/drivers` | Add a new transport driver |
| **Vehicles**| `GET` | `/api/vehicles` | List vehicles and seating capacities |
| **Vehicles**| `POST` | `/api/vehicles` | Register new fleet vehicle |
| **Trips** | `GET` | `/api/trips` | Retrieve all scheduled commutes |
| **Trips** | `POST` | `/api/trips` | Create a new trip schedule |
| **Trips** | `GET` | `/api/trips/group-preview` | Preview automated passenger grouping by date/shift |
| **Trips** | `POST` | `/api/trips/confirm-group` | Confirm and batch grouped passenger rides |
| **Trips** | `PUT` | `/api/trips/{id}/assign` | Assign designated driver and vehicle to trip |

---

## 📂 Project Structure

```text
employee_mobile_app/
├── assets/
│   └── screenshots/              # Application preview screenshots
│       └── login_screen.png
├── backend/                      # Spring Boot 4 / Java 21 REST API
│   ├── mvnw / mvnw.cmd           # Maven Wrapper
│   ├── pom.xml                   # Maven dependencies and build configuration
│   └── src/
│       ├── main/
│       │   ├── java/com/employee/transport/
│       │   │   ├── config/       # SecurityConfig, CORS, PasswordEncoder
│       │   │   ├── controller/   # REST Controllers (Auth, Trip, Driver, etc.)
│       │   │   ├── dto/          # Data Transfer Objects (Requests & Responses)
│       │   │   ├── entity/       # JPA Entities (Employee, Trip, Vehicle, etc.)
│       │   │   ├── repository/   # Spring Data JPA interfaces
│       │   │   └── service/      # Business logic & Ride Batching Engine
│       │   └── resources/
│       │       └── application.properties # Server & DataSource configurations
│       └── test/                 # Automated Unit and Integration tests
├── frontend/                     # Cross-Platform Flutter Application
│   ├── lib/
│   │   ├── screens/              # UI Views (Login, Dashboard, Tracking, etc.)
│   │   ├── theme/                # Custom Glassmorphism Theme & Color palettes
│   │   ├── widgets/              # Reusable GlassCard, GlassButton, GlassBackground
│   │   └── main.dart             # Flutter app entry point
│   └── pubspec.yaml              # Flutter packages & dependencies
└── README.md                     # Project documentation & execution guide
```

---

## 🔒 Security & Best Practices
- **Password Hashing**: Passwords stored using industry-standard `BCryptPasswordEncoder` with salt generation.
- **Data Transfer Isolation**: Strict DTO mapping between internal database entities and public REST endpoints to prevent mass-assignment attacks.
- **Controlled CORS**: Cross-Origin Resource Sharing enabled for authorized Flutter client domains.
- **Input Validation**: Request validation with `@Valid`, `@NotBlank`, and `@NotNull` across all incoming payloads.

---

## 👨‍💻 Developer & Portfolio Note

Developed as a showcase of modern full-stack development, distributed architecture design, and human-centered mobile interface engineering.

- **Author**: Anand
- **GitHub**: [@anandmn01](https://github.com/anandmn01)
- **Repository**: [employee_mobile_app](https://github.com/anandmn01/employee_mobile_app)

---

## 📄 License

This project is licensed under the [MIT License](LICENSE).

