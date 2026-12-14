# FleetPulse (Employee Transport App) — Command Notes

Project root: `C:\Users\pc\StudioProjects\employee_mobile_app`

**Prerequisite:** PostgreSQL running on port `9010` (`employee_transport_db`, user `user`, default password `password`).

---

## 1. Start Infrastructure (Redis, Kafka, Prometheus, Grafana, Loki, Tempo)

```powershell
Set-Location "C:\Users\pc\StudioProjects\employee_mobile_app"
New-Item -ItemType Directory -Force -Path ".\logs" | Out-Null
docker compose up -d
```

Check containers are healthy:

```powershell
docker compose ps
```

---

## 2. Start All 7 Backend Services + React Frontend (Local Development)

Run from PowerShell (starts all 7 JARs in order, runs Flyway **`V1`–`V7`** owned by `trip-service`, captures boot logs in `$env:TEMP\etms-logs`, and starts Vite on `:5173`):

> **Local Dev Credentials Warning**: The variables below (`password`, `bootstrap-admin-local`, `change-me-local`, `FAIL_OPEN`, plaintext local Redis/Kafka) are **strictly for local development on `127.0.0.1`**. For **production deployment**, use [`docker-compose.prod.yml`](../docker-compose.prod.yml) + [`.env.production.example`](../.env.production.example) backed by your Secrets Manager / Vault with explicit required secrets (`:?`), `REVOCATION_FAILURE_POLICY=FAIL_CLOSED`, `COOKIE_SECURE=true`, TLS termination (`:443`), `redis-security` (`noeviction`), and encrypted Kafka `SASL_SSL`.

```powershell
Set-Location "C:\Users\pc\StudioProjects\employee_mobile_app"

# Stop any leftover backend Java processes
Get-CimInstance Win32_Process -Filter "Name='java.exe' AND CommandLine LIKE '%Java-backend%'" | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }

# LOCAL DEVELOPMENT ONLY — never reuse these values outside localhost!
$env:DB_PASSWORD = "password"
$env:ADMIN_BOOTSTRAP_SECRET = "bootstrap-admin-local"
$env:GRAFANA_ADMIN_PASSWORD = "change-me-local"
$env:REVOCATION_FAILURE_POLICY = "FAIL_OPEN"

$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$b1 = New-Object 'System.Byte[]' 32; $rng.GetBytes($b1)
$b2 = New-Object 'System.Byte[]' 32; $rng.GetBytes($b2)
$env:JWT_SECRET = [Convert]::ToBase64String($b1)
$env:INTERNAL_SERVICE_SECRET = [Convert]::ToBase64String($b2)

# Helper to launch JAR and fail fast with logs if a service exits
$bootLogs = Join-Path $env:TEMP "etms-logs"
New-Item -ItemType Directory -Force -Path $bootLogs | Out-Null

function Launch-Svc($name, $jar, $waitSec) {
    $out = Join-Path $bootLogs "$name.out.log"
    $err = Join-Path $bootLogs "$name.err.log"
    $p = Start-Process java -ArgumentList "-jar", $jar -RedirectStandardOutput $out -RedirectStandardError $err -WindowStyle Hidden -PassThru
    Start-Sleep $waitSec
    if ($p.HasExited) {
        Write-Host "`n[$name] FAILED TO START (exit code $($p.ExitCode)):" -ForegroundColor Red
        Get-Content $out -Tail 35 -ErrorAction SilentlyContinue
        Get-Content $err -Tail 20 -ErrorAction SilentlyContinue
        throw "Stopped startup because $name exited."
    }
    Write-Host "[$name] Running (PID $($p.Id))" -ForegroundColor Green
}

Launch-Svc "discovery-server" "Java-backend\discovery-server\target\discovery-server-0.0.1-SNAPSHOT.jar" 12
Launch-Svc "trip-service"     "Java-backend\trip-service\target\trip-service-0.0.1-SNAPSHOT.jar" 12
Launch-Svc "employee-service" "Java-backend\employee-service\target\employee-service-0.0.1-SNAPSHOT.jar" 10
Launch-Svc "driver-service"   "Java-backend\driver-service\target\driver-service-0.0.1-SNAPSHOT.jar" 10
Launch-Svc "vehicle-service"  "Java-backend\vehicle-service\target\vehicle-service-0.0.1-SNAPSHOT.jar" 10
Launch-Svc "auth-service"     "Java-backend\auth-service\target\auth-service-0.0.1-SNAPSHOT.jar" 10
Launch-Svc "api-gateway"      "Java-backend\api-gateway\target\api-gateway-0.0.1-SNAPSHOT.jar" 8

# Start React UI
Set-Location ".\react-frontend"
if (-not (Test-Path .\node_modules)) { npm install }
npm run dev
```

---

## 3. Minimal Mode (Run Without Docker Redis / Kafka / Observability)

Add these 3 lines right after `$env:DB_PASSWORD = "password"` before running the `Launch-Svc` block above:

```powershell
$env:CACHE_TYPE = "none"
$env:KAFKA_ENABLED = "false"
$env:OTEL_TRACING_ENABLED = "false"
```

---

## 4. First-Time Login / Admin Bootstrap

1. Open `http://localhost:5173/login`.
2. **Existing account:** Enter your Employee Code (e.g., `EMP-1001` or `EMP-1008`) and password -> **Sign In**.
3. **First-time Admin bootstrap:** Expand **First-Time Admin Bootstrap**, enter:
   - **Bootstrap Secret:** `bootstrap-admin-local`
   - **Initial Admin Password:** any 12–72 character password
   - Click **Provision Admin**, then sign in with `EMP-1001`.
4. **If starting on a completely empty database** (`"Configured administrator employee was not found."`), run this SQL once in `employee_transport_db`:

```sql
INSERT INTO public.pickup_areas (area_code, area_name, description, active)
VALUES ('AREA-HQ', 'Headquarters Zone', 'Default Admin Pickup Zone', true)
ON CONFLICT (area_code) DO NOTHING;

INSERT INTO public.employees (employee_code, full_name, email, phone, pickup_area_id, active, joining_date)
VALUES (
    'EMP-1001',
    'System Admin',
    'admin@fleetpulse.local',
    '9999999999',
    (SELECT id FROM public.pickup_areas WHERE area_code = 'AREA-HQ'),
    true,
    CURRENT_DATE
)
ON CONFLICT (employee_code) DO NOTHING;
```

---

## 5. Service & Monitoring URLs

| Service / Tool | Port | URL |
| :--- | :---: | :--- |
| React Web UI | `5173` | `http://localhost:5173` |
| API Gateway Health | `8081` | `http://localhost:8081/actuator/health` |
| Eureka Discovery | `8761` | `http://localhost:8761` |
| Employee Service | `8082` | `http://localhost:8082/actuator/health` |
| Auth Service | `8083` | `http://localhost:8083/actuator/health` |
| Driver Service | `8084` | `http://localhost:8084/actuator/health` |
| Vehicle Service | `8085` | `http://localhost:8085/actuator/health` |
| Trip Service | `8086` | `http://localhost:8086/actuator/health` |
| Circuit Breakers (Trip) | `8086` | `http://localhost:8086/actuator/circuitbreakers` |
| Grafana Dashboard | `3000` | `http://localhost:3000` (login: `$GRAFANA_ADMIN_USER` / `$GRAFANA_ADMIN_PASSWORD`) |
| Prometheus | `9090` | `http://localhost:9090` |
| Kafka UI | `8090` | `http://localhost:8090` |
| Tempo (Traces) | `3200` | `http://localhost:3200` |
| Loki (Logs API) | `3100` | `http://localhost:3100` |
| PostgreSQL | `9010` | `localhost:9010/employee_transport_db` |

---

## 6. Quick Health & Port Checks

```powershell
# Listening ports
Get-NetTCPConnection -LocalPort 9010,6379,9092,3000,8761,8081,8082,8083,8084,8085,8086,5173 -State Listen -ErrorAction SilentlyContinue | Select-Object LocalPort,OwningProcess

# API Gateway health
Invoke-RestMethod http://localhost:8081/actuator/health

# Trip Service Resilience4j circuit breakers
Invoke-RestMethod http://localhost:8086/actuator/circuitbreakers
```

---

## 7. Rebuild All Backend JARs (After Code Changes)

```powershell
Set-Location "C:\Users\pc\StudioProjects\employee_mobile_app"
foreach ($d in @('discovery-server','api-gateway','auth-service','employee-service','driver-service','vehicle-service','trip-service')) {
    & ".\Java-backend\$d\mvnw.cmd" -f ".\Java-backend\$d\pom.xml" clean package -DskipTests
}
```

---

## 8. Run Tests

**Backend unit & EmbeddedKafka tests:**

```powershell
.\Java-backend\api-gateway\mvnw.cmd -f .\Java-backend\api-gateway\pom.xml -Dtest=JwtServiceTest,GatewayRateLimitFilterTest,JwtAuthenticationAndCsrfFilterTest test
.\Java-backend\auth-service\mvnw.cmd -f .\Java-backend\auth-service\pom.xml -Dtest=AuthServiceTest,JwtServiceTest,AuthEventConsumerTest test
.\Java-backend\employee-service\mvnw.cmd -f .\Java-backend\employee-service\pom.xml -Dtest=EmployeeServiceTest,EmployeeOutboxRelaySchedulerTest test
.\Java-backend\driver-service\mvnw.cmd -f .\Java-backend\driver-service\pom.xml -Dtest=DriverServiceTest,DriverControllerTest,RedisSerializationTest test
.\Java-backend\vehicle-service\mvnw.cmd -f .\Java-backend\vehicle-service\pom.xml -Dtest=VehicleServiceTest,VehicleControllerTest test
.\Java-backend\trip-service\mvnw.cmd -f .\Java-backend\trip-service\pom.xml -Dtest=TripServiceTest,ResilientDownstreamClientTest,TripEventConsumerAndOutboxTest,TripKafkaDeliveryEmbeddedTest test
```

**Production Hardening, Migrations (`V1`–`V7`) & Backups:**

- Run dedicated `trip-service` migrations before rolling out other services outside Compose: `.\scripts\run-migrations.ps1` (`./scripts/run-migrations.sh`)
- Verify empty DB & pre-Flyway V1 upgrades on disposable test databases only: `.\scripts\verify-migrations.ps1 -ConfirmDisposableDb`
- Launch production-hardened stack (`edge-proxy` TLS `:443`, `SASL_SSL` Kafka, `noeviction` `redis-security`, `FAIL_CLOSED`, `COOKIE_SECURE=true`, Prometheus alerts, scheduled backups):
  `docker compose --env-file .env.production -f docker-compose.yml -f docker-compose.prod.yml --profile app --profile backup up -d --build`

**Frontend tests & build:**

```powershell
Set-Location "C:\Users\pc\StudioProjects\employee_mobile_app\react-frontend"
npm test
npm run build
```

---

## 9. Clean Shutdown

Press `Ctrl + C` in the Vite terminal, then stop the 7 backend Java processes and Docker infra (PostgreSQL `pgvector-db-lovable` stays running):

```powershell
Set-Location "C:\Users\pc\StudioProjects\employee_mobile_app"
Get-CimInstance Win32_Process -Filter "Name='java.exe' AND CommandLine LIKE '%Java-backend%'" | ForEach-Object { Stop-Process -Id $_.ProcessId -Force }
docker compose down
```
