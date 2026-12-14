#!/usr/bin/env bash
set -euo pipefail

PG_HOST="${PG_HOST:-127.0.0.1}"
PG_PORT="${PG_PORT:-5432}"
PG_USER="${PG_USER:-user}"
PG_PASSWORD="${PG_PASSWORD:-password}"
EMPTY_DB="${EMPTY_DB:-etms_mig_empty}"
V1_DB="${V1_DB:-etms_mig_v1}"

# Safety guard: refuse destructive DROP DATABASE commands unless explicitly opted in on disposable targets.
if [ "${CONFIRM_DISPOSABLE_DB:-false}" != "true" ]; then
  echo "SAFETY STOP: This script runs 'DROP DATABASE IF EXISTS' for '$EMPTY_DB' and '$V1_DB'." >&2
  echo "Export CONFIRM_DISPOSABLE_DB=true ONLY when targeting a disposable Postgres test instance." >&2
  exit 1
fi

case "$PG_HOST" in
  localhost|127.0.0.1|::1) ;;
  *)
    if [ "${ALLOW_REMOTE_DISPOSABLE_HOST:-false}" != "true" ]; then
      echo "SAFETY STOP: Refusing to drop databases on non-local host '$PG_HOST' without ALLOW_REMOTE_DISPOSABLE_HOST=true." >&2
      exit 1
    fi
    ;;
esac

for db in "$EMPTY_DB" "$V1_DB"; do
  case "$db" in
    postgres|template0|template1|employee_transport_db)
      echo "SAFETY STOP: Refusing protected database name '$db'." >&2
      exit 1
      ;;
  esac
  if [[ ! "$db" =~ ^[a-zA-Z0-9_]+$ ]]; then
    echo "SAFETY STOP: Invalid database identifier '$db'." >&2
    exit 1
  fi
done

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TRIP_DIR="$REPO_ROOT/Java-backend/trip-service"
V1_SQL="$TRIP_DIR/src/main/resources/db/migration/V1__initial_schema.sql"

export PGPASSWORD="$PG_PASSWORD"

cleanup() {
  psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d postgres -v ON_ERROR_STOP=1 \
    -c "DROP DATABASE IF EXISTS $EMPTY_DB WITH (FORCE);" >/dev/null 2>&1 || true
  psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d postgres -v ON_ERROR_STOP=1 \
    -c "DROP DATABASE IF EXISTS $V1_DB WITH (FORCE);" >/dev/null 2>&1 || true
}
trap cleanup EXIT

run_it() {
  local db_name="$1"
  DB_URL="jdbc:postgresql://${PG_HOST}:${PG_PORT}/${db_name}" \
  DB_PASSWORD="$PG_PASSWORD" \
    "$TRIP_DIR/mvnw" -B -f "$TRIP_DIR/pom.xml" test \
      -DargLine="-Duser.timezone=Asia/Kolkata" \
      -Dgroups=integration \
      -Dtest=TripPostgresIntegrationTest
}

echo "=== 1/2 Verifying Flyway V1->V7 on EMPTY disposable DB ($EMPTY_DB) ==="
psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d postgres -v ON_ERROR_STOP=1 \
  -c "DROP DATABASE IF EXISTS $EMPTY_DB WITH (FORCE);"
psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d postgres -v ON_ERROR_STOP=1 \
  -c "CREATE DATABASE $EMPTY_DB OWNER \"$PG_USER\";"
run_it "$EMPTY_DB"

echo "=== 2/2 Verifying Flyway baseline(V1)->V7 on EXISTING disposable pre-Flyway V1 DB ($V1_DB) ==="
psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d postgres -v ON_ERROR_STOP=1 \
  -c "DROP DATABASE IF EXISTS $V1_DB WITH (FORCE);"
psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d postgres -v ON_ERROR_STOP=1 \
  -c "CREATE DATABASE $V1_DB OWNER \"$PG_USER\";"
psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d "$V1_DB" -v ON_ERROR_STOP=1 -f "$V1_SQL"
psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d "$V1_DB" -v ON_ERROR_STOP=1 <<'SQL'
INSERT INTO public.pickup_areas (area_code, area_name, active) VALUES ('LEG-AREA', 'Legacy Zone', true);
INSERT INTO public.employees (employee_code, full_name, pickup_area_id, active) VALUES ('LEG-EMP-1', 'Legacy User', 1, true);
INSERT INTO public.trips (trip_date, shift, direction, pickup_area_id, status) VALUES ('2026-12-20', 'MORNING', 'PICKUP', 1, 'PLANNING');
INSERT INTO public.trip_passengers (trip_id, employee_id) VALUES (1, 1);
SQL
run_it "$V1_DB"

echo "=== Migration verification PASSED for both empty DB and existing pre-Flyway V1 DB ==="
