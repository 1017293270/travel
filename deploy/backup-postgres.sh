#!/usr/bin/env sh
set -eu

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
PROJECT_DIR=$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)
BACKUP_DIR="$SCRIPT_DIR/backups"
TIMESTAMP=$(date -u "+%Y%m%dT%H%M%SZ")
FINAL_PATH="$BACKUP_DIR/nextstop-$TIMESTAMP.dump"
TEMP_PATH="$FINAL_PATH.partial"
RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-7}"

case "$RETENTION_DAYS" in
  ''|*[!0-9]*) RETENTION_DAYS=7 ;;
esac
[ "$RETENTION_DAYS" -ge 1 ] || RETENTION_DAYS=7

mkdir -p "$BACKUP_DIR"

if [ -e "$FINAL_PATH" ] || [ -e "$TEMP_PATH" ]; then
  echo "Refusing to overwrite an existing backup: $FINAL_PATH" >&2
  exit 1
fi

cleanup() {
  if [ -f "$TEMP_PATH" ]; then
    rm -f -- "$TEMP_PATH"
  fi
}
trap cleanup EXIT HUP INT TERM

docker compose \
  --project-directory "$PROJECT_DIR" \
  -f "$PROJECT_DIR/docker-compose.yml" \
  exec -T postgres sh -ec \
  'exec pg_dump --format=custom --no-owner --no-privileges --username="$POSTGRES_USER" --dbname="$POSTGRES_DB"' \
  > "$TEMP_PATH"

if [ ! -s "$TEMP_PATH" ]; then
  echo "Backup is empty; no final backup was written." >&2
  exit 1
fi

mv -- "$TEMP_PATH" "$FINAL_PATH"
trap - EXIT HUP INT TERM
find "$BACKUP_DIR" -type f -name 'nextstop-*.dump' \
  -mtime "+$RETENTION_DAYS" -delete
echo "Backup created: $FINAL_PATH"
