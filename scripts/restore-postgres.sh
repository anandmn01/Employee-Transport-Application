#!/usr/bin/env bash
set -euo pipefail

DUMP_FILE="${1:?Usage: restore-postgres.sh <path-to-dump-file>}"
PG_HOST="${PG_HOST:-127.0.0.1}"
PG_PORT="${PG_PORT:-5432}"
PG_USER="${PG_USER:-user}"
PG_DB="${PG_DB:-employee_transport_db}"
PG_PASSWORD="${DB_PASSWORD:?DB_PASSWORD must be set}"

if [ -f "${DUMP_FILE}.sha256" ]; then
  sha256sum -c "${DUMP_FILE}.sha256"
fi

export PGPASSWORD="$PG_PASSWORD"
pg_restore -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d "$PG_DB" --clean --if-exists "$DUMP_FILE"
echo "Restored backup $DUMP_FILE into $PG_DB"
