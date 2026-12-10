#!/usr/bin/env bash
set -euo pipefail

GATEWAY_URL="${GATEWAY_URL:-http://127.0.0.1:8081}"
FRONTEND_URL="${FRONTEND_URL:-http://127.0.0.1:5173}"
GRAFANA_URL="${GRAFANA_URL:-http://127.0.0.1:3000}"
BOOTSTRAP_SECRET="${ADMIN_BOOTSTRAP_SECRET:?ADMIN_BOOTSTRAP_SECRET must be set}"

ADMIN_JAR="$(mktemp)"
EMP_JAR="$(mktemp)"
trap 'rm -f "$ADMIN_JAR" "$EMP_JAR" /tmp/e2e_resp.json' EXIT

extract_xsrf() {
  awk '$6 == "XSRF-TOKEN" {val=$7} END {print val}' "$1"
}

echo "1. Waiting for Discovery, API Gateway & Frontend..."
for svc in "$GATEWAY_URL/actuator/health" "$FRONTEND_URL/"; do
  ok=false
  for _ in $(seq 1 45); do
    if curl -fsS "$svc" >/dev/null 2>&1; then
      ok=true
      break
    fi
    sleep 3
  done
  if [ "$ok" != true ]; then
    echo "Service did not become healthy in time: $svc" >&2
    exit 1
  fi
done

echo "2. Verifying Grafana enforces login authentication (blocks anonymous API access)..."
grafana_code="$(curl -s -o /dev/null -w '%{http_code}' "$GRAFANA_URL/api/datasources")"
if [ "$grafana_code" != "401" ] && [ "$grafana_code" != "403" ]; then
  echo "Expected Grafana /api/datasources to reject anonymous requests (401/403), got $grafana_code" >&2
  exit 1
fi

echo "3. Verifying Gateway JWT enforcement across protected service routes..."
for route in "/api/employees" "/api/drivers" "/api/vehicles" "/api/trips"; do
  code="$(curl -s -o /dev/null -w '%{http_code}' "$GATEWAY_URL$route")"
  if [ "$code" != "401" ]; then
    echo "Expected unauthenticated $route to return 401 via Gateway JWT filter, got $code" >&2
    exit 1
  fi
done

echo "4. Seeding initial EMP-1001 employee record for clean bootstrap & waiting for Eureka discovery..."
docker compose exec -T postgres psql -U user -d employee_transport_db -v ON_ERROR_STOP=1 <<'SQL'
INSERT INTO public.pickup_areas (area_code, area_name, description, active)
VALUES ('HQ-CORE', 'Headquarters Core Zone', 'Seeded for E2E bootstrap', true)
ON CONFLICT (area_code) DO NOTHING;

INSERT INTO public.employees (employee_code, full_name, email, phone, pickup_area_id, active)
SELECT 'EMP-1001', 'Fleet Admin', 'admin@fleetpulse.local', '9999900001', pa.id, true
FROM public.pickup_areas pa WHERE pa.area_code = 'HQ-CORE'
ON CONFLICT (employee_code) DO NOTHING;
SQL

echo "5. Bootstrapping EMP-1001 Admin & signing in via HttpOnly cookie..."
bootstrap_ok=false
for _ in $(seq 1 30); do
  bootstrap_code="$(curl -s -o /tmp/e2e_resp.json -w '%{http_code}' \
    -X POST "$GATEWAY_URL/api/auth/bootstrap-admin" \
    -H "Content-Type: application/json" \
    -H "X-Admin-Bootstrap-Secret: $BOOTSTRAP_SECRET" \
    -d '{"password":"AdminPass12345!"}')"
  if [ "$bootstrap_code" = "201" ] || [ "$bootstrap_code" = "200" ] || [ "$bootstrap_code" = "409" ]; then
    bootstrap_ok=true
    break
  fi
  sleep 3
done
if [ "$bootstrap_ok" != true ]; then
  echo "Bootstrap failed: last code=$bootstrap_code body=$(cat /tmp/e2e_resp.json)" >&2
  exit 1
fi

curl -fsS -c "$ADMIN_JAR" -b "$ADMIN_JAR" \
  -X POST "$GATEWAY_URL/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"employeeCode":"EMP-1001","password":"AdminPass12345!"}' >/tmp/e2e_resp.json

admin_xsrf="$(extract_xsrf "$ADMIN_JAR")"
if [ -z "$admin_xsrf" ]; then
  echo "Expected XSRF-TOKEN cookie after admin login" >&2
  exit 1
fi

echo "6. Verifying CSRF double-submit enforcement (missing X-XSRF-TOKEN must fail 403)..."
csrf_code="$(curl -s -o /dev/null -w '%{http_code}' \
  -b "$ADMIN_JAR" \
  -X POST "$GATEWAY_URL/api/pickup-areas" \
  -H "Content-Type: application/json" \
  -d '{"areaCode":"CSRF-TEST","areaName":"CSRF Test","description":"test"}')"
if [ "$csrf_code" != "403" ]; then
  echo "Expected missing X-XSRF-TOKEN header to return 403, got $csrf_code" >&2
  exit 1
fi

echo "7. Running complete Admin & Employee gateway workflow..."
for _ in $(seq 1 20); do
  if curl -fsS -b "$ADMIN_JAR" "$GATEWAY_URL/api/pickup-areas" >/dev/null 2>&1 \
    && curl -fsS -b "$ADMIN_JAR" "$GATEWAY_URL/api/drivers" >/dev/null 2>&1 \
    && curl -fsS -b "$ADMIN_JAR" "$GATEWAY_URL/api/vehicles" >/dev/null 2>&1 \
    && curl -fsS -b "$ADMIN_JAR" "$GATEWAY_URL/api/trips" >/dev/null 2>&1; then
    break
  fi
  sleep 3
done

area_json="$(curl -fsS -b "$ADMIN_JAR" -X POST "$GATEWAY_URL/api/pickup-areas" \
  -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $admin_xsrf" \
  -d '{"areaCode":"E2E-Z1","areaName":"E2E Zone 1","description":"CI smoke zone"}')"
area_id="$(echo "$area_json" | python3 -c "import sys,json; print(json.load(sys.stdin)['id'])")"

emp_json="$(curl -fsS -b "$ADMIN_JAR" -X POST "$GATEWAY_URL/api/employees" \
  -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $admin_xsrf" \
  -d "{\"employeeCode\":\"EMP-2001\",\"fullName\":\"E2E Commuter\",\"email\":\"emp2001@fleetpulse.local\",\"phone\":\"9876543210\",\"pickupAreaId\":$area_id}")"
emp_id="$(echo "$emp_json" | python3 -c "import sys,json; print(json.load(sys.stdin)['id'])")"

curl -fsS -b "$ADMIN_JAR" -X POST "$GATEWAY_URL/api/auth/accounts" \
  -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $admin_xsrf" \
  -d '{"employeeCode":"EMP-2001","password":"EmployeePass123!"}' >/dev/null

drv_json="$(curl -fsS -b "$ADMIN_JAR" -X POST "$GATEWAY_URL/api/drivers" \
  -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $admin_xsrf" \
  -d '{"driverCode":"DRV-E2E-1","fullName":"E2E Driver","phone":"9123456789","licenseNumber":"DL-E2E-001"}')"
drv_id="$(echo "$drv_json" | python3 -c "import sys,json; print(json.load(sys.stdin)['id'])")"

veh_json="$(curl -fsS -b "$ADMIN_JAR" -X POST "$GATEWAY_URL/api/vehicles" \
  -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $admin_xsrf" \
  -d '{"vehicleNumber":"E2E-VAN-01","vehicleType":"VAN","capacity":4}')"
veh_id="$(echo "$veh_json" | python3 -c "import sys,json; print(json.load(sys.stdin)['id'])")"

preview_json="$(curl -fsS -b "$ADMIN_JAR" "$GATEWAY_URL/api/trips/group-preview?tripDate=2027-02-01&shift=MORNING&direction=PICKUP")"
echo "$preview_json" | python3 -c "import sys,json; data=json.load(sys.stdin); assert any(g.get('pickupAreaId')==$area_id for g in data)"

trip_json="$(curl -fsS -b "$ADMIN_JAR" -X POST "$GATEWAY_URL/api/trips/confirm-group" \
  -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $admin_xsrf" \
  -d "{\"tripDate\":\"2027-02-01\",\"shift\":\"MORNING\",\"direction\":\"PICKUP\",\"pickupAreaId\":$area_id,\"employeeIds\":[$emp_id]}")"
trip_id="$(echo "$trip_json" | python3 -c "import sys,json; print(json.load(sys.stdin)['id'])")"

curl -fsS -b "$ADMIN_JAR" -X PUT "$GATEWAY_URL/api/trips/$trip_id/assign?driverId=$drv_id&vehicleId=$veh_id" \
  -H "X-XSRF-TOKEN: $admin_xsrf" >/dev/null

curl -fsS -b "$ADMIN_JAR" -X PUT "$GATEWAY_URL/api/trips/$trip_id/status" \
  -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $admin_xsrf" \
  -d '{"status":"IN_PROGRESS"}' >/dev/null

curl -fsS -b "$ADMIN_JAR" -X PUT "$GATEWAY_URL/api/trips/$trip_id/status" \
  -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $admin_xsrf" \
  -d '{"status":"COMPLETED"}' >/dev/null

curl -fsS -b "$ADMIN_JAR" "$GATEWAY_URL/api/trips/stats" >/dev/null
curl -fsS -b "$ADMIN_JAR" "$GATEWAY_URL/api/trips/outbox" >/dev/null

echo "8. Verifying Employee session RBAC + /api/trips/my + immediate jti logout revocation..."
curl -fsS -c "$EMP_JAR" -b "$EMP_JAR" \
  -X POST "$GATEWAY_URL/api/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"employeeCode":"EMP-2001","password":"EmployeePass123!"}' >/dev/null

emp_xsrf="$(extract_xsrf "$EMP_JAR")"
my_trips="$(curl -fsS -b "$EMP_JAR" "$GATEWAY_URL/api/trips/my")"
echo "$my_trips" | python3 -c "import sys,json; data=json.load(sys.stdin); assert any(t.get('id')==$trip_id for t in data)"

rbac_code="$(curl -s -o /dev/null -w '%{http_code}' -b "$EMP_JAR" -X POST "$GATEWAY_URL/api/trips/confirm-group" -H "Content-Type: application/json" -H "X-XSRF-TOKEN: $emp_xsrf" -d '{}')"
if [ "$rbac_code" != "403" ]; then
  echo "Expected EMPLOYEE role calling admin endpoint to receive 403, got $rbac_code" >&2
  exit 1
fi

curl -fsS -c "$EMP_JAR" -b "$EMP_JAR" \
  -X POST "$GATEWAY_URL/api/auth/logout" \
  -H "X-XSRF-TOKEN: $emp_xsrf" >/dev/null

revoked_code="$(curl -s -o /dev/null -w '%{http_code}' -b "$EMP_JAR" "$GATEWAY_URL/api/trips/my")"
if [ "$revoked_code" != "401" ]; then
  echo "Expected revoked employee cookie to return 401 after logout, got $revoked_code" >&2
  exit 1
fi

echo "=== Full Docker Compose + API Gateway E2E smoke test PASSED ==="
