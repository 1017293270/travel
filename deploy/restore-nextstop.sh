#!/usr/bin/env sh
set -eu

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
PROJECT_DIR=$(CDPATH= cd -- "$SCRIPT_DIR/.." && pwd)
COMPOSE_FILE="$PROJECT_DIR/docker-compose.yml"
PRODUCTION_COMPOSE_FILE="$PROJECT_DIR/docker-compose.production.yml"
RESTORE_ID="$$-$(date -u '+%Y%m%dT%H%M%SZ')"
CONTAINER_DATABASE_PATH="/tmp/nextstop-restore-$RESTORE_ID.dump"
DATABASE_BACKUP=
AVATAR_BACKUP=
VERIFY_ONLY=0
CONFIRM_RESTORE=
WRITERS_WERE_RUNNING=
WRITERS_STOPPED=0
RESTORE_SUCCEEDED=0
DATABASE_COPIED=0
STAGING_CLEANUP_NEEDED=0
DATABASE_SWITCHED=0
AVATAR_STAGED=0
DATABASE_SUFFIX=$(printf '%s' "$RESTORE_ID" | tr -cd 'A-Za-z0-9' | cut -c1-16)
STAGING_DATABASE="nextstop_stage_$DATABASE_SUFFIX"
PRE_RESTORE_DATABASE="nextstop_before_$DATABASE_SUFFIX"

usage() {
  cat <<'EOF'
Usage:
  sh deploy/restore-nextstop.sh \
    --database deploy/backups/nextstop-YYYYMMDDTHHMMSSZ.dump \
    --avatars deploy/backups/nextstop-YYYYMMDDTHHMMSSZ-avatars.tar.gz \
    [--verify-only | --confirm RESTORE_LIVE]

--verify-only validates both archives without changing persistent data.
--confirm RESTORE_LIVE replaces the live POSTGRES_DB and avatar_data volume.
EOF
}

compose() {
  if [ -f "$PRODUCTION_COMPOSE_FILE" ]; then
    docker compose \
      --project-directory "$PROJECT_DIR" \
      -f "$COMPOSE_FILE" \
      -f "$PRODUCTION_COMPOSE_FILE" \
      "$@"
  else
    docker compose \
      --project-directory "$PROJECT_DIR" \
      -f "$COMPOSE_FILE" \
      "$@"
  fi
}

resolve_file() {
  candidate=$1
  label=$2
  if [ ! -f "$candidate" ]; then
    echo "$label does not exist or is not a file: $candidate" >&2
    exit 1
  fi
  if [ ! -s "$candidate" ]; then
    echo "$label is empty: $candidate" >&2
    exit 1
  fi
  candidate_dir=$(CDPATH= cd -- "$(dirname -- "$candidate")" && pwd)
  printf '%s/%s\n' "$candidate_dir" "$(basename -- "$candidate")"
}

cleanup() {
  if [ "$DATABASE_COPIED" -eq 1 ]; then
    compose exec -T postgres \
      rm -f -- "$CONTAINER_DATABASE_PATH" >/dev/null 2>&1 || true
  fi
  if [ "$STAGING_CLEANUP_NEEDED" -eq 1 ]; then
    compose exec -T postgres sh -ec '
      dropdb \
        --if-exists \
        --force \
        --maintenance-db=template1 \
        --username="$POSTGRES_USER" \
      "$1"
    ' nextstop-cleanup "$STAGING_DATABASE" >/dev/null 2>&1 || true
  fi
  if [ "$AVATAR_STAGED" -eq 1 ]; then
    compose run --rm --no-deps -T \
      --user 0:0 \
      --entrypoint sh api -ec \
      'rm -rf -- /data/avatars/.nextstop-restore-stage' \
      >/dev/null 2>&1 || true
  fi
  if [ "$WRITERS_STOPPED" -eq 1 ] && [ "$RESTORE_SUCCEEDED" -ne 1 ]; then
    echo "Restore did not complete. api/web/nginx were intentionally left stopped." >&2
    echo "Fix the cause and rerun the restore before starting application services." >&2
    if [ "$DATABASE_SWITCHED" -eq 1 ]; then
      echo "The previous live database is available as $PRE_RESTORE_DATABASE." >&2
    fi
  fi
}

while [ "$#" -gt 0 ]; do
  case "$1" in
    --database)
      [ "$#" -ge 2 ] || {
        echo "--database requires a path." >&2
        exit 1
      }
      DATABASE_BACKUP=$2
      shift 2
      ;;
    --avatars)
      [ "$#" -ge 2 ] || {
        echo "--avatars requires a path." >&2
        exit 1
      }
      AVATAR_BACKUP=$2
      shift 2
      ;;
    --verify-only)
      VERIFY_ONLY=1
      shift
      ;;
    --confirm)
      [ "$#" -ge 2 ] || {
        echo "--confirm requires RESTORE_LIVE." >&2
        exit 1
      }
      CONFIRM_RESTORE=$2
      shift 2
      ;;
    -h|--help)
      usage
      exit 0
      ;;
    *)
      echo "Unknown argument: $1" >&2
      usage >&2
      exit 1
      ;;
  esac
done

if [ -z "$DATABASE_BACKUP" ] || [ -z "$AVATAR_BACKUP" ]; then
  usage >&2
  exit 1
fi
if [ "$VERIFY_ONLY" -eq 1 ] && [ -n "$CONFIRM_RESTORE" ]; then
  echo "--verify-only and --confirm cannot be used together." >&2
  exit 1
fi

DATABASE_BACKUP=$(resolve_file "$DATABASE_BACKUP" "Database backup")
AVATAR_BACKUP=$(resolve_file "$AVATAR_BACKUP" "Avatar backup")
DATABASE_NAME=$(basename -- "$DATABASE_BACKUP")
AVATAR_NAME=$(basename -- "$AVATAR_BACKUP")
DATABASE_TIMESTAMP=$(
  printf '%s\n' "$DATABASE_NAME" |
    sed -n 's/^nextstop-\([0-9]\{8\}T[0-9]\{6\}Z\)\.dump$/\1/p'
)
AVATAR_TIMESTAMP=$(
  printf '%s\n' "$AVATAR_NAME" |
    sed -n 's/^nextstop-\([0-9]\{8\}T[0-9]\{6\}Z\)-avatars\.tar\.gz$/\1/p'
)

if [ -z "$DATABASE_TIMESTAMP" ]; then
  echo "Unexpected database backup name: $DATABASE_NAME" >&2
  exit 1
fi
if [ -z "$AVATAR_TIMESTAMP" ]; then
  echo "Unexpected avatar backup name: $AVATAR_NAME" >&2
  exit 1
fi
if [ "$DATABASE_TIMESTAMP" != "$AVATAR_TIMESTAMP" ]; then
  echo "Database and avatar backups are not the same timestamped pair." >&2
  exit 1
fi

WORK_DIR=$(mktemp -d "${TMPDIR:-/tmp}/nextstop-restore.XXXXXX")
DATABASE_SNAPSHOT="$WORK_DIR/$DATABASE_NAME"
AVATAR_SNAPSHOT="$WORK_DIR/$AVATAR_NAME"
AVATAR_LIST="$WORK_DIR/avatar-list"
cp -- "$DATABASE_BACKUP" "$DATABASE_SNAPSHOT"
cp -- "$AVATAR_BACKUP" "$AVATAR_SNAPSHOT"
cleanup_all() {
  case "$WORK_DIR" in
    "${TMPDIR:-/tmp}"/nextstop-restore.*)
      rm -rf -- "$WORK_DIR"
      ;;
  esac
  cleanup
}
trap cleanup_all EXIT
trap 'exit 130' HUP INT TERM
if ! tar -tzf "$AVATAR_SNAPSHOT" >"$AVATAR_LIST"; then
  echo "Avatar archive is not a readable gzip-compressed tar archive." >&2
  exit 1
fi
if ! awk '
  $0 != "avatars" && $0 != "avatars/" && $0 !~ /^avatars\// { exit 1 }
  $0 ~ /(^|\/)\.\.(\/|$)/ || $0 ~ /^\// { exit 1 }
' "$AVATAR_LIST"; then
  echo "Avatar archive contains an unsafe or unexpected path." >&2
  exit 1
fi
if tar -tvzf "$AVATAR_SNAPSHOT" | awk '
  substr($0, 1, 1) != "-" && substr($0, 1, 1) != "d" { exit 1 }
'; then
  :
else
  echo "Avatar archive contains a link or unsupported entry type." >&2
  exit 1
fi
AVATAR_MANIFEST=$(
  tar -xOzf "$AVATAR_SNAPSHOT" avatars/.nextstop-backup-manifest 2>/dev/null ||
    true
)
EXPECTED_MANIFEST=$(printf '%s\n%s' \
  'format=nextstop-avatar-backup-v1' \
  "timestamp=$DATABASE_TIMESTAMP")
if [ "$AVATAR_MANIFEST" != "$EXPECTED_MANIFEST" ]; then
  echo "Avatar backup manifest is missing, invalid, or timestamp-mismatched." >&2
  exit 1
fi

compose config --quiet
docker run --rm -i \
  postgres:17-alpine \
  pg_restore --list <"$DATABASE_SNAPSHOT" >/dev/null

echo "Verified database archive: $DATABASE_BACKUP"
echo "Verified avatar archive: $AVATAR_BACKUP"

if [ "$VERIFY_ONLY" -eq 1 ]; then
  echo "Verification completed; no service or persistent data was changed."
  exit 0
fi
if [ "$CONFIRM_RESTORE" != "RESTORE_LIVE" ]; then
  echo "Live restore requires --confirm RESTORE_LIVE." >&2
  exit 1
fi

compose up -d --wait postgres
compose cp "$DATABASE_SNAPSHOT" "postgres:$CONTAINER_DATABASE_PATH"
DATABASE_COPIED=1

AVATAR_STAGED=1
compose run --rm --no-deps -T \
  --user 0:0 \
  --entrypoint sh api -ec '
    set -eu
    stage="/data/avatars/.nextstop-restore-stage"
    rm -rf -- "$stage"
    mkdir -p -- "$stage"
    tar \
      --no-same-owner \
      --no-same-permissions \
      --strip-components=1 \
      -C "$stage" \
      -xzf -
    rm -f -- "$stage/.nextstop-backup-manifest"
  ' <"$AVATAR_SNAPSHOT"

STAGING_CLEANUP_NEEDED=1
compose exec -T postgres sh -ec '
  set -eu
  staging="$1"
  dump_path="$2"
  dropdb \
    --if-exists \
    --force \
    --maintenance-db=template1 \
    --username="$POSTGRES_USER" \
    "$staging"
  createdb \
    --maintenance-db=template1 \
    --username="$POSTGRES_USER" \
    --owner="$POSTGRES_USER" \
    "$staging"
  pg_restore \
    --exit-on-error \
    --single-transaction \
    --no-owner \
    --no-privileges \
    --username="$POSTGRES_USER" \
    --dbname="$staging" \
    "$dump_path"
  exec psql \
    --no-psqlrc \
    --set=ON_ERROR_STOP=1 \
    --username="$POSTGRES_USER" \
    --dbname="$staging" \
    --command="SELECT 1"
' nextstop-restore "$STAGING_DATABASE" "$CONTAINER_DATABASE_PATH"

TARGET_DATABASE=$(
  compose exec -T postgres sh -ec 'printf "%s" "$POSTGRES_DB"'
)
if [ -z "$TARGET_DATABASE" ]; then
  echo "The live PostgreSQL database name is empty." >&2
  exit 1
fi
case "$TARGET_DATABASE" in
  template0|template1|"$STAGING_DATABASE"|"$PRE_RESTORE_DATABASE")
    echo "The configured live PostgreSQL database name is unsafe to switch." >&2
    exit 1
    ;;
esac

RUNNING_SERVICES=$(compose ps --status running --services)
for service in api web nginx caddy; do
  if printf '%s\n' "$RUNNING_SERVICES" | grep -qx "$service"; then
    WRITERS_WERE_RUNNING="$WRITERS_WERE_RUNNING $service"
  fi
done

echo "WARNING: replacing live database '$TARGET_DATABASE' and avatar_data." >&2
if [ -n "$WRITERS_WERE_RUNNING" ]; then
  # The list contains only the fixed service names selected above.
  # shellcheck disable=SC2086
  WRITERS_STOPPED=1
  compose stop $WRITERS_WERE_RUNNING
fi

compose exec -T postgres sh -ec '
  set -eu
  live="$POSTGRES_DB"
  staging="$1"
  rollback="$2"
  if psql \
    --no-psqlrc \
    --tuples-only \
    --no-align \
    --username="$POSTGRES_USER" \
    --dbname=template1 \
    --command="SELECT 1 FROM pg_database WHERE datname = '"'"'$rollback'"'"'" |
    grep -q 1; then
    echo "Pre-restore database already exists: $rollback" >&2
    exit 1
  fi
  psql \
    --no-psqlrc \
    --set=ON_ERROR_STOP=1 \
    --set=live="$live" \
    --set=rollback="$rollback" \
    --username="$POSTGRES_USER" \
    --dbname=template1 <<'"'"'SQL'"'"'
SELECT pg_terminate_backend(pid)
FROM pg_stat_activity
WHERE datname = :'"'"'live'"'"' AND pid <> pg_backend_pid();
ALTER DATABASE :"live" RENAME TO :"rollback";
SQL
  if ! psql \
    --no-psqlrc \
    --set=ON_ERROR_STOP=1 \
    --set=staging="$staging" \
    --set=live="$live" \
    --username="$POSTGRES_USER" \
    --dbname=template1 <<'"'"'SQL'"'"'
ALTER DATABASE :"staging" RENAME TO :"live";
SQL
  then
    psql \
      --no-psqlrc \
      --set=ON_ERROR_STOP=1 \
      --set=rollback="$rollback" \
      --set=live="$live" \
      --username="$POSTGRES_USER" \
      --dbname=template1 <<'"'"'SQL'"'"'
ALTER DATABASE :"rollback" RENAME TO :"live";
SQL
    exit 1
  fi
' nextstop-restore "$STAGING_DATABASE" "$PRE_RESTORE_DATABASE"
DATABASE_SWITCHED=1
STAGING_CLEANUP_NEEDED=0

compose run --rm --no-deps -T \
  --user 0:0 \
  --entrypoint sh api -ec '
    set -eu
    stage="/data/avatars/.nextstop-restore-stage"
    test -d "$stage"
    find /data/avatars -mindepth 1 -maxdepth 1 \
      ! -name ".nextstop-restore-stage" -exec rm -rf -- {} +
    cp -a "$stage/." /data/avatars/
    rm -rf -- "$stage"
    chown -R 10001:10001 /data/avatars
    find /data/avatars -type d -exec chmod 700 -- {} +
    find /data/avatars -type f -exec chmod 600 -- {} +
  '
AVATAR_STAGED=0

if [ -n "$WRITERS_WERE_RUNNING" ]; then
  # shellcheck disable=SC2086
  compose up -d --no-deps --wait $WRITERS_WERE_RUNNING
  WRITERS_STOPPED=0
fi

RESTORE_SUCCEEDED=1
echo "Restore completed from pair $DATABASE_TIMESTAMP."
echo "Database restored: $TARGET_DATABASE"
echo "Avatar volume restored: avatar_data"
echo "Pre-restore database retained for rollback: $PRE_RESTORE_DATABASE"
