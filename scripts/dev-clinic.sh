#!/usr/bin/env bash
# Start the clinic API and the doctor console locally.
# The API uses clinic_server on the shared Docker Postgres (127.0.0.1:5433).
# Pass --clone to replace the data inside clinic_server with a production copy
# so Flyway can migrate that copy. This Postgres is shared. The script never
# runs DROP DATABASE. Clone clears schemas inside clinic_server only.
set -euo pipefail
set -m

root="$(cd "$(dirname "$0")/.." && pwd)"
run_dir="$root/.run"
mkdir -p "$run_dir"
chmod 700 "$run_dir"

clone=0
for arg in "$@"; do
  case "$arg" in
    --clone) clone=1 ;;
    -h|--help)
      echo "Usage: scripts/dev-clinic.sh [--clone]"
      echo "  --clone  Replace data inside clinic_server on Docker Postgres (localhost:5433), then migrate it."
      exit 0
      ;;
    *)
      echo "Unknown argument: $arg" >&2
      exit 1
      ;;
  esac
done

ssh_host="${MEDMATE_SSH_HOST:-medmate.kvm8}"
local_host="${MEDMATE_LOCAL_DB_HOST:-localhost}"
local_port="${MEDMATE_LOCAL_DB_PORT:-5433}"
local_user="${LOCAL_PG_USER:-${MEDMATE_LOCAL_DB_USER:-postgres}}"
local_password="${LOCAL_PG_PASSWORD:-${MEDMATE_LOCAL_DB_PASSWORD:-postgres}}"
compose_file="${MEDMATE_LOCAL_COMPOSE:-/Volumes/SSD/appdata/docker/local-dev/compose.yaml}"
ssh_opts=(-o RequestTTY=no -o BatchMode=yes -o ExitOnForwardFailure=yes -o ServerAliveInterval=30)
owned_pids=()

if [[ "${DOCKER_HOST:-}" == *podman* ]]; then
  unset DOCKER_HOST
fi
if command -v docker >/dev/null 2>&1; then
  docker_bin=docker
elif [[ -x /Volumes/SSD/Applications/Docker.app/Contents/Resources/bin/docker ]]; then
  docker_bin=/Volumes/SSD/Applications/Docker.app/Contents/Resources/bin/docker
else
  echo "docker configuration error" >&2
  exit 1
fi

if [[ "$local_port" != "5433" ]]; then
  echo "Clinic local development uses the shared Postgres on port 5433." >&2
  exit 1
fi

cleanup() {
  local pid
  for pid in "${owned_pids[@]+"${owned_pids[@]}"}"; do
    kill -- "-$pid" 2>/dev/null || kill "$pid" 2>/dev/null || true
  done
}
trap cleanup EXIT INT TERM

listener() {
  lsof -nP -t -iTCP:"$1" -sTCP:LISTEN 2>/dev/null | head -1 || true
}

wait_for() {
  local url="$1"
  local label="$2"
  local attempt
  for attempt in $(seq 1 180); do
    if curl -fsS "$url" >/dev/null 2>&1; then
      echo "$label is up: $url"
      return 0
    fi
    sleep 1
  done
  echo "$label did not become ready: $url" >&2
  return 1
}

stop_clinic() {
  local pid="$1"
  local current="$pid"
  local stop="$pid"
  local cmd
  while [[ -n "$current" && "$current" != 1 ]]; do
    cmd="$(ps -o command= -p "$current" 2>/dev/null || true)"
    if [[ "$cmd" == *"spring-boot:run"* || "$cmd" == *"clinic_server"* ]]; then
      stop="$current"
    fi
    current="$(ps -o ppid= -p "$current" 2>/dev/null | tr -d ' ' || true)"
  done
  echo "Stopping the clinic server on port 8081."
  kill "$stop" 2>/dev/null || true
  local attempt
  for attempt in $(seq 1 20); do
    if [[ -z "$(listener 8081)" ]]; then
      return 0
    fi
    sleep 0.5
  done
  echo "Port 8081 is still in use." >&2
  return 1
}

local_psql() {
  PGPASSWORD="$local_password" psql -h "$local_host" -p "$local_port" -U "$local_user" -v ON_ERROR_STOP=1 "$@"
}

require_ident() {
  local label="$1"
  local name="$2"
  if [[ ! "$name" =~ ^[A-Za-z_][A-Za-z0-9_]*$ ]]; then
    echo "${label} must be one database name: ${name}" >&2
    exit 1
  fi
}

database_names() {
  local_psql -d postgres -Atqc "SELECT datname FROM pg_database WHERE datistemplate = false ORDER BY 1"
}

if ! "$docker_bin" info >/dev/null 2>&1; then
  open -a "/Volumes/SSD/Applications/Docker.app" >/dev/null 2>&1 || true
  for _ in $(seq 1 60); do
    "$docker_bin" info >/dev/null 2>&1 && break
    sleep 1
  done
fi
if ! "$docker_bin" info >/dev/null 2>&1; then
  echo "docker configuration error" >&2
  exit 1
fi

echo "Starting local Postgres on ${local_host}:${local_port}."
"$docker_bin" compose -f "$compose_file" up -d
for _ in $(seq 1 40); do
  if local_psql -d postgres -c "SELECT 1" >/dev/null 2>&1; then
    break
  fi
  sleep 0.5
done
if ! local_psql -d postgres -c "SELECT 1" >/dev/null 2>&1; then
  echo "Local Postgres did not accept connections on port ${local_port}." >&2
  exit 1
fi

api_pid="$(listener 8081)"
if [[ -n "$api_pid" ]]; then
  cmd="$(ps -o command= -p "$api_pid")"
  if [[ "$cmd" != *"clinic_server"* && "$cmd" != *"spring-boot"* ]]; then
    echo "Port 8081 is in use by another process." >&2
    exit 1
  fi
  stop_clinic "$api_pid"
fi

if [[ "$clone" == 1 ]]; then
  app_db="$(
    python3 - "$ssh_host" <<'PY'
import re, subprocess, sys

ssh_host = sys.argv[1]
text = subprocess.check_output(
    ["ssh", "-T", "-o", "RequestTTY=no", "-o", "BatchMode=yes", ssh_host, "cat",
     "/home/medmate/medmate-applications/.secrets/clinic_server.env"],
    text=True,
)
values = {}
for line in text.splitlines():
    if not line or line.startswith("#") or "=" not in line:
        continue
    key, value = line.split("=", 1)
    values[key] = value.strip().strip('"').strip("'")
url = values.get("SPRING_DATASOURCE_URL") or values.get("spring.datasource.url") or values.get("DATABASE_URL")
if not url:
    raise SystemExit("clinic production env has no database url")
match = re.match(r"(?:jdbc:)?postgres(?:ql)?://[^/]+/([^?]+)", url)
if not match or not re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*", match.group(1)):
    raise SystemExit(f"cannot parse datasource url: {url}")
print(match.group(1))
PY
  )"
  require_ident "Production database" "$app_db"
  echo "Replacing data inside clinic_server on ${local_host}:${local_port}. No database is dropped."
  local_psql -d postgres -c "SELECT 1 FROM pg_database WHERE datname = 'clinic_server'" | grep -q 1 \
    || local_psql -d postgres -c "CREATE DATABASE clinic_server"
  names_before="$run_dir/clinic-databases-before"
  names_after="$run_dir/clinic-databases-after"
  database_names >"$names_before"
  local_psql -d postgres -c "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = 'clinic_server' AND pid <> pg_backend_pid();"
  local_psql -d clinic_server <<'SQL'
DO $$
DECLARE
    schema_name text;
BEGIN
    FOR schema_name IN
        SELECT nspname
        FROM pg_namespace
        WHERE nspname <> 'information_schema'
          AND nspname NOT LIKE 'pg\_%' ESCAPE '\'
    LOOP
        EXECUTE format('DROP SCHEMA %I CASCADE', schema_name);
    END LOOP;
END $$;
CREATE SCHEMA public;
GRANT ALL ON SCHEMA public TO postgres;
GRANT ALL ON SCHEMA public TO public;
SQL
  ssh -T "${ssh_opts[@]}" "$ssh_host" \
    "docker compose -f /opt/stack/postgres/compose.yaml exec -T postgres pg_dump -U postgres --no-owner --no-acl -d ${app_db}" \
    | awk '
        BEGIN { IGNORECASE = 1 }
        /^[[:space:]]*(\\connect|DROP[[:space:]]+DATABASE|CREATE[[:space:]]+DATABASE)/ {
          print "Refusing a dump statement that drops or creates a database: " $0 > "/dev/stderr"
          exit 1
        }
        { print }
      ' \
    | "$docker_bin" exec -i postgres psql -U postgres -d clinic_server -v ON_ERROR_STOP=1 --single-transaction >/dev/null
  database_names >"$names_after"
  if ! cmp -s "$names_before" "$names_after"; then
    echo "Clone changed the set of databases on this Postgres. Nothing other than clinic_server may change." >&2
    diff -u "$names_before" "$names_after" >&2 || true
    exit 1
  fi
  rm -f "$names_before" "$names_after"
  echo "Local clinic_server now matches production ${app_db}. Flyway will apply any newer migrations on startup."
else
  local_psql -d postgres -c "SELECT 1 FROM pg_database WHERE datname = 'clinic_server'" | grep -q 1 \
    || local_psql -d postgres -c "CREATE DATABASE clinic_server"
fi

if ! command -v mvn >/dev/null 2>&1; then
  echo "mvn is required to start clinic_server." >&2
  exit 1
fi

echo "Starting clinic server on the local clinic_server database."
(
  cd "$root/apps/clinic_server"
  exec env \
    SPRING_PROFILES_ACTIVE=local \
    DATABASE_URL="jdbc:postgresql://${local_host}:${local_port}/clinic_server" \
    mvn -B spring-boot:run
) >"$run_dir/clinic_server.log" 2>&1 &
owned_pids+=("$!")
wait_for "http://127.0.0.1:8081/" "clinic server"

console_port=3206
if [[ -n "$(listener "$console_port")" ]]; then
  echo "doctorconsole is already listening on ${console_port}."
else
  if ! command -v pnpm >/dev/null 2>&1; then
    echo "pnpm is required to start doctorconsole." >&2
    exit 1
  fi
  if [[ ! -d "$root/apps/doctorconsole/node_modules" ]]; then
    echo "Installing doctorconsole dependencies."
    (cd "$root/apps/doctorconsole" && pnpm install)
  fi
  echo "Starting doctorconsole on ${console_port}."
  (cd "$root/apps/doctorconsole" && exec pnpm run dev -- --host 127.0.0.1) >"$run_dir/doctorconsole.log" 2>&1 &
  owned_pids+=("$!")
  wait_for "http://127.0.0.1:${console_port}" "doctorconsole"
fi

echo
echo "Local clinic apps are running."
echo "  API              http://127.0.0.1:8081"
echo "  Doctor console   http://127.0.0.1:3206"
echo "App database: ${local_host}:${local_port}/clinic_server."
if [[ "$clone" == 1 ]]; then
  echo "Started from a fresh production copy of clinic_server. Flyway migrates that database only."
else
  echo "Pass --clone to replace the data inside clinic_server with production before migrating."
fi
if [[ "${#owned_pids[@]}" -eq 0 ]]; then
  exit 0
fi
echo "Press Ctrl-C to stop the processes this script started."
wait
