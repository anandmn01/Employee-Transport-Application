#!/usr/bin/env bash
set -euo pipefail

# Performs a full restore drill of a PostgreSQL .dump archive into a disposable test database
# and verifies schema + Flyway history readability before dropping the temporary database.
DUMP_FILE="${1:?Usage: verify-backup-restore.sh <path-to-dump-file>}"
PG_HOST="${PG_HOST:-127.0.0.1}"
PG_PORT="${PG_PORT:-5432}"
PG_USER="${PG_USER:-user}"
PG_PASSWORD="${DB_PASSWORD:?DB_PASSWORD must be set}"
DISPOSABLE_DB="${DISPOSABLE_DB:-etms_restore_verify}"

if [ "${CONFIRM_DISPOSABLE_DB:-false}" != "true" ]; then
  echo "SAFETY STOP: This drill executes DROP DATABASE IF EXISTS '$DISPOSABLE_DB'. Export CONFIRM_DISPOSABLE_DB=true ONLY on disposable targets." >&2
  exit 1
fi

case "$DISPOSABLE_DB" in
  postgres|template0|template1|employee_transport_db)
    echo "SAFETY STOP: Refusing protected database name '$DISPOSABLE_DB'." >&2
    exit 1
    ;;
esac

if [ -f "${DUMP_FILE}.sha256" ]; then
  sha256sum -c "${DUMP_FILE}.sha256"
fi

pg_restore --list "$DUMP_FILE" >/dev/null

export PGPASSWORD="$PG_PASSWORD"
cleanup() {
  psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d postgres -v ON_ERROR_STOP=1 \
    -c "DROP DATABASE IF EXISTS $DISPOSABLE_DB WITH (FORCE);" >/dev/null 2>&1 || true
}
trap cleanup EXIT

psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d postgres -v ON_ERROR_STOP=1 \
  -c "DROP DATABASE IF EXISTS $DISPOSABLE_DB WITH (FORCE);"
psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d postgres -v ON_ERROR_STOP=1 \
  -c "CREATE DATABASE $DISPOSABLE_DB OWNER \"$PG_USER\";"

pg_restore -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d "$DISPOSABLE_DB" --no-owner --exit-on-error "$DUMP_FILE"

MIGRATION_COUNT="$(psql -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d "$DISPOSABLE_DB" -Atc \
  "SELECT COUNT(*) FROM public.flyway_schema_history WHERE success = true;")"
echo "Restore drill PASSED on disposable DB '$DISPOSABLE_DB' (verified $MIGRATION_COUNT successful Flyway migrations)."
