#!/usr/bin/env bash
set -euo pipefail

# Creates a compressed custom-format PostgreSQL backup, verifies SHA256 + pg_restore archive TOC,
# and prunes expired backups. For a complete SQL replay check, run scripts/verify-backup-restore.sh
# against a disposable database.
REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BACKUP_DIR="${BACKUP_DIR:-$REPO_ROOT/backups}"
PG_HOST="${PG_HOST:-127.0.0.1}"
PG_PORT="${PG_PORT:-5432}"
PG_USER="${PG_USER:-user}"
PG_DB="${PG_DB:-employee_transport_db}"
PG_PASSWORD="${DB_PASSWORD:?DB_PASSWORD must be set}"
RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-14}"

mkdir -p "$BACKUP_DIR"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
OUT_FILE="$BACKUP_DIR/${PG_DB}_${STAMP}.dump"

export PGPASSWORD="$PG_PASSWORD"
pg_dump -h "$PG_HOST" -p "$PG_PORT" -U "$PG_USER" -d "$PG_DB" -Fc -f "$OUT_FILE"
sha256sum "$OUT_FILE" > "${OUT_FILE}.sha256"

# Validate archive header and table of contents readability (pg_restore --list)
TOC_LIST="$(pg_restore --list "$OUT_FILE")"
TOC_LINES="$(printf '%s\n' "$TOC_LIST" | grep -vcE '^(;|$)' || true)"
if [ "$TOC_LINES" -le 0 ]; then
  echo "Backup verification failed: pg_restore --list returned 0 TOC entries for $OUT_FILE" >&2
  exit 1
fi

find "$BACKUP_DIR" -type f \( -name "*.dump" -o -name "*.dump.sha256" \) -mtime "+$RETENTION_DAYS" -delete
echo "Backup created, SHA256 hashed, and pg_restore --list TOC validated ($TOC_LINES entries) at $OUT_FILE"
echo "Note: Run scripts/verify-backup-restore.sh periodically against a disposable DB to verify full SQL replay."
