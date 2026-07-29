#!/usr/bin/env sh
set -eu

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
PROJECT_DIR=$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)
BACKUP_DIR="$SCRIPT_DIR/backups"
TIMESTAMP=$(date -u "+%Y%m%dT%H%M%SZ")
FINAL_PATH="$BACKUP_DIR/nextstop-$TIMESTAMP.dump"
TEMP_PATH="$FINAL_PATH.partial"
AVATAR_FINAL_PATH="$BACKUP_DIR/nextstop-$TIMESTAMP-avatars.tar.gz"
AVATAR_TEMP_PATH="$AVATAR_FINAL_PATH.partial"
RETENTION_DAYS="${BACKUP_RETENTION_DAYS:-7}"
API_STOPPED_FOR_BACKUP=0
BACKUP_COMPLETED=0

case "$RETENTION_DAYS" in
  ''|*[!0-9]*) RETENTION_DAYS=7 ;;
esac
[ "$RETENTION_DAYS" -ge 1 ] || RETENTION_DAYS=7

mkdir -p "$BACKUP_DIR"

if [ -e "$FINAL_PATH" ] || [ -e "$TEMP_PATH" ] || \
   [ -e "$AVATAR_FINAL_PATH" ] || [ -e "$AVATAR_TEMP_PATH" ]; then
  echo "Refusing to overwrite an existing backup: $FINAL_PATH" >&2
  exit 1
fi

cleanup() {
  if [ -f "$TEMP_PATH" ]; then
    rm -f -- "$TEMP_PATH"
  fi
  if [ -f "$AVATAR_TEMP_PATH" ]; then
    rm -f -- "$AVATAR_TEMP_PATH"
  fi
  if [ "$BACKUP_COMPLETED" -ne 1 ]; then
    rm -f -- "$FINAL_PATH" "$AVATAR_FINAL_PATH"
  fi
  if [ "$API_STOPPED_FOR_BACKUP" -eq 1 ]; then
    docker compose \
      --project-directory "$PROJECT_DIR" \
      -f "$PROJECT_DIR/docker-compose.yml" \
      up -d --no-deps --wait api >/dev/null 2>&1 || \
      echo "Backup finished, but the API service could not be restarted." >&2
  fi
}
trap cleanup EXIT
trap 'exit 130' HUP INT TERM

RUNNING_SERVICES=$(
  docker compose \
    --project-directory "$PROJECT_DIR" \
    -f "$PROJECT_DIR/docker-compose.yml" \
    ps --status running --services
)
if printf '%s\n' "$RUNNING_SERVICES" | grep -qx api; then
  API_STOPPED_FOR_BACKUP=1
  docker compose \
    --project-directory "$PROJECT_DIR" \
    -f "$PROJECT_DIR/docker-compose.yml" \
    stop api
fi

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

docker compose \
  --project-directory "$PROJECT_DIR" \
  -f "$PROJECT_DIR/docker-compose.yml" \
  run --rm --no-deps -T \
  --user 0:0 \
  --entrypoint sh api -ec '
    set -eu
    stage="/tmp/nextstop-avatar-backup"
    rm -rf -- "$stage"
    mkdir -p -- "$stage/avatars"
    cp -a /data/avatars/. "$stage/avatars/"
    {
      printf "%s\n" "format=nextstop-avatar-backup-v1"
      printf "timestamp=%s\n" "$1"
    } >"$stage/avatars/.nextstop-backup-manifest"
    exec tar -C "$stage" -czf - avatars
  ' nextstop-avatar-backup "$TIMESTAMP" > "$AVATAR_TEMP_PATH"

if [ ! -s "$AVATAR_TEMP_PATH" ]; then
  echo "Avatar backup is empty; no final avatar backup was written." >&2
  exit 1
fi

mv -- "$TEMP_PATH" "$FINAL_PATH"
mv -- "$AVATAR_TEMP_PATH" "$AVATAR_FINAL_PATH"
BACKUP_COMPLETED=1

if [ "$API_STOPPED_FOR_BACKUP" -eq 1 ]; then
  docker compose \
    --project-directory "$PROJECT_DIR" \
    -f "$PROJECT_DIR/docker-compose.yml" \
    up -d --no-deps --wait api
  API_STOPPED_FOR_BACKUP=0
fi

trap - EXIT HUP INT TERM
find "$BACKUP_DIR" -maxdepth 1 -type f -name 'nextstop-*.dump' \
  -mtime "+$RETENTION_DAYS" -print |
  while IFS= read -r expired_dump; do
    expired_name=$(basename -- "$expired_dump")
    expired_timestamp=$(
      printf '%s\n' "$expired_name" |
        sed -n 's/^nextstop-\([0-9]\{8\}T[0-9]\{6\}Z\)\.dump$/\1/p'
    )
    if [ -n "$expired_timestamp" ]; then
      rm -f -- \
        "$expired_dump" \
        "$BACKUP_DIR/nextstop-$expired_timestamp-avatars.tar.gz"
    fi
  done
echo "Database backup created: $FINAL_PATH"
echo "Avatar backup created: $AVATAR_FINAL_PATH"
