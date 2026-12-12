#!/usr/bin/env bash
# Start every app locally.
# The pharmacy API uses the shared Docker Postgres for its own database and the
# production catalog database through an SSH tunnel. Pass --clone to replace only
# the local app database on Docker Postgres (localhost:5433/pharmacy_server) with a copy of
# production before startup, so Flyway can migrate that copy and prove the
# pending migrations. This Postgres is shared. The script never runs
# DROP DATABASE. Clone clears schemas inside pharmacy_server only.
# Admin and partner console have no database; their dev servers proxy to the local API.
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
      echo "Usage: scripts/dev-prod-db.sh [--clone]"
      echo "  --clone  Replace only pharmacy_server on Docker Postgres (localhost:5433), then migrate it."
      exit 0
      ;;
    *)
      echo "Unknown argument: $arg" >&2
      exit 1
      ;;
  esac
done

ssh_host="${MEDMATE_SSH_HOST:-medmate.kvm8}"
db_port="${MEDMATE_PROD_DB_PORT:-15432}"
local_host="${MEDMATE_LOCAL_DB_HOST:-localhost}"
local_port="${MEDMATE_LOCAL_DB_PORT:-5433}"
local_db="${MEDMATE_LOCAL_DB:-pharmacy_server}"
local_user="${LOCAL_PG_USER:-${MEDMATE_LOCAL_DB_USER:-postgres}}"
local_password="${LOCAL_PG_PASSWORD:-${MEDMATE_LOCAL_DB_PASSWORD:-postgres}}"
compose_file="${MEDMATE_LOCAL_COMPOSE:-/Volumes/SSD/appdata/docker/local-dev/compose.yaml}"
ssh_opts=(-o RequestTTY=no -o BatchMode=yes -o ExitOnForwardFailure=yes -o ServerAliveInterval=30)
env_file="$run_dir/pharmacy-prod.env"
tunnel_pid=""
tunnel_owned=0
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

cleanup() {
  local pid
  for pid in "${owned_pids[@]+"${owned_pids[@]}"}"; do
    kill -- "-$pid" 2>/dev/null || kill "$pid" 2>/dev/null || true
  done
  if [[ "$tunnel_owned" == 1 && -n "$tunnel_pid" ]]; then
    kill "$tunnel_pid" 2>/dev/null || true
  fi
}
trap cleanup EXIT INT TERM

listener() {
  lsof -nP -t -iTCP:"$1" -sTCP:LISTEN 2>/dev/null | head -1 || true
}

wait_for() {
  local url="$1"
  local label="$2"
  local attempt
  for attempt in $(seq 1 90); do
    if curl -fsS "$url" >/dev/null 2>&1; then
      echo "$label is up: $url"
      return 0
    fi
    sleep 1
  done
  echo "$label did not become ready: $url" >&2
  return 1
}

stop_pharmacy() {
  local pid="$1"
  local current="$pid"
  local stop="$pid"
  local cmd
  while [[ -n "$current" && "$current" != 1 ]]; do
    cmd="$(ps -o command= -p "$current" 2>/dev/null || true)"
    if [[ "$cmd" == *"make run"* || "$cmd" == *"spring-boot:run"* || "$cmd" == *"MedmateServerApplication"* ]]; then
      stop="$current"
    fi
    current="$(ps -o ppid= -p "$current" 2>/dev/null | tr -d ' ' || true)"
  done
  echo "Stopping the pharmacy server on port 8080."
  kill "$stop" 2>/dev/null || true
  local attempt
  for attempt in $(seq 1 20); do
    if [[ -z "$(listener 8080)" ]]; then
      return 0
    fi
    sleep 0.5
  done
  echo "Port 8080 is still in use." >&2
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

echo "Opening SSH tunnel to production Postgres on 127.0.0.1:${db_port}."
if [[ -n "$(listener "$db_port")" ]]; then
  echo "Tunnel already listening on ${db_port}."
else
  ssh -N "${ssh_opts[@]}" -L "127.0.0.1:${db_port}:127.0.0.1:5432" "$ssh_host" &
  tunnel_pid=$!
  tunnel_owned=1
  for _ in $(seq 1 20); do
    if [[ -n "$(listener "$db_port")" ]]; then
      break
    fi
    if ! kill -0 "$tunnel_pid" 2>/dev/null; then
      echo "SSH tunnel to ${ssh_host} failed." >&2
      exit 1
    fi
    sleep 0.25
  done
  if [[ -z "$(listener "$db_port")" ]]; then
    echo "SSH tunnel did not open port ${db_port}." >&2
    exit 1
  fi
fi

app_db="$(
  python3 - "$env_file" "$db_port" "$ssh_host" "$local_host" "$local_port" "$local_db" "$local_user" "$local_password" <<'PY'
import re, subprocess, sys
from pathlib import Path

env_path, db_port, ssh_host, local_host, local_port, local_db, local_user, local_password = sys.argv[1:]

def remote_file(path):
    return subprocess.check_output(
        ["ssh", "-T", "-o", "RequestTTY=no", "-o", "BatchMode=yes", ssh_host, "cat", path],
        text=True,
    )

def parse(text):
    values = {}
    for line in text.splitlines():
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        values[key] = value.strip().strip('"').strip("'")
    return values

def database_name(url):
    match = re.match(r"jdbc:postgresql://[^/]+/([^?]+)", url)
    if not match or not re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*", match.group(1)):
        raise SystemExit(f"cannot parse datasource url: {url}")
    return match.group(1)

remote = parse(remote_file("/opt/stack/postgres/apps/medmate_remote.env"))
app = parse(remote_file("/home/medmate/medmate-applications/.secrets/pharmacy_server.env"))
password = remote.get("POSTGRES_PASSWORD")
if not password:
    raise SystemExit("medmate_remote password is missing on the server")

app_db = database_name(app["SPRING_DATASOURCE_URL"])
catalog_db = database_name(app["MEDICINE_DATASOURCE_URL"])
out = {
    "SPRING_DATASOURCE_URL": f"jdbc:postgresql://{local_host}:{local_port}/{local_db}",
    "SPRING_DATASOURCE_USERNAME": local_user,
    "SPRING_DATASOURCE_PASSWORD": local_password,
    "MEDMATE_CATALOG_URL": f"jdbc:postgresql://127.0.0.1:{db_port}/{catalog_db}?sslmode=require",
    "MEDMATE_CATALOG_USERNAME": "medmate_remote",
    "MEDMATE_CATALOG_PASSWORD": password,
    "MEDMATE_CATALOG_MIGRATE": "false",
    "MEDMATE_SMS_API_KEY": app.get("MEDMATE_SMS_API_KEY", ""),
    "MEDMATE_SMS_BASE_URL": app.get("MEDMATE_SMS_BASE_URL", ""),
    "MEDMATE_UPLOADS_BUCKET": app.get("S3_BUCKET", ""),
    "MEDMATE_UPLOADS_PREFIX": app.get("APP_UPLOADS_PREFIX", ""),
    "MEDMATE_UPLOADS_REGION": app.get("S3_REGION", ""),
    "MEDMATE_UPLOADS_ENDPOINT": app.get("S3_ENDPOINT", ""),
    "MEDMATE_UPLOADS_PUBLIC_ENDPOINT": app.get("S3_PUBLIC_ENDPOINT", ""),
    "MEDMATE_UPLOADS_ACCESS_KEY": app.get("S3_ACCESS_KEY", ""),
    "MEDMATE_UPLOADS_SECRET_KEY": app.get("S3_SECRET_KEY", ""),
    "MEDMATE_UPLOADS_FORCE_PATH_STYLE": app.get("S3_FORCE_PATH_STYLE", ""),
}
lines = []
for key, value in out.items():
    if value == "":
        continue
    escaped = value.replace("'", "'\"'\"'")
    lines.append(f"{key}='{escaped}'")
path = Path(env_path)
path.write_text("\n".join(lines) + "\n")
path.chmod(0o600)
print(app_db)
PY
)"
echo "App database stays on local Postgres. Catalog database is production, through the tunnel."

api_pid="$(listener 8080)"
if [[ -n "$api_pid" ]]; then
  cmd="$(ps -o command= -p "$api_pid")"
  if [[ "$cmd" != *"MedmateServerApplication"* ]]; then
    echo "Port 8080 is in use by another process." >&2
    exit 1
  fi
  stop_pharmacy "$api_pid"
fi

require_ident "Local database" "$local_db"
if [[ "$local_db" == "postgres" ]]; then
  echo "The app database cannot be the shared postgres database." >&2
  exit 1
fi

if [[ "$clone" == 1 ]]; then
  require_ident "Production database" "$app_db"
  if [[ "$local_port" != "5433" || "$local_db" != "pharmacy_server" ]]; then
    echo "Clone only replaces pharmacy_server on Podman Postgres at localhost:5433. It does not drop any database." >&2
    exit 1
  fi
  echo "Replacing data inside pharmacy_server on ${local_host}:${local_port}. No database is dropped."
  local_psql -d postgres -c "SELECT 1 FROM pg_database WHERE datname = 'pharmacy_server'" | grep -q 1 \
    || local_psql -d postgres -c "CREATE DATABASE pharmacy_server"
  names_before="$run_dir/clone-databases-before"
  names_after="$run_dir/clone-databases-after"
  database_names >"$names_before"
  local_psql -d postgres -c "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = 'pharmacy_server' AND pid <> pg_backend_pid();"
  local_psql -d pharmacy_server <<'SQL'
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
    | "$docker_bin" exec -i postgres psql -U postgres -d pharmacy_server -v ON_ERROR_STOP=1 --single-transaction >/dev/null
  database_names >"$names_after"
  if ! cmp -s "$names_before" "$names_after"; then
    echo "Clone changed the set of databases on this Postgres. Nothing other than pharmacy_server may change." >&2
    diff -u "$names_before" "$names_after" >&2 || true
    exit 1
  fi
  rm -f "$names_before" "$names_after"
  echo "Local pharmacy_server now matches production ${app_db}. Flyway will apply any newer migrations on startup."
else
  local_psql -d postgres -c "SELECT 1 FROM pg_database WHERE datname = '${local_db}'" | grep -q 1 \
    || local_psql -d postgres -c "CREATE DATABASE ${local_db}"
fi

echo "Starting pharmacy server with the local app database and the production catalog."
(
  set -a
  # shellcheck disable=SC1090
  . "$env_file"
  set +a
  cd "$root/apps/pharmacy_server"
  exec make run
) >"$run_dir/pharmacy_server.log" 2>&1 &
owned_pids+=("$!")
wait_for "http://127.0.0.1:8080/actuator/health" "pharmacy server"

start_web() {
  local name="$1"
  local port="$2"
  local existing
  existing="$(listener "$port")"
  if [[ -n "$existing" ]]; then
    echo "$name is already listening on ${port}."
    return 0
  fi
  if [[ ! -d "$root/apps/$name/node_modules" ]]; then
    echo "Installing $name dependencies."
    (cd "$root/apps/$name" && npm install)
  fi
  echo "Starting $name on ${port}."
  (cd "$root/apps/$name" && exec npm run dev -- --host 127.0.0.1) >"$run_dir/$name.log" 2>&1 &
  owned_pids+=("$!")
  wait_for "http://127.0.0.1:${port}" "$name"
}

start_web admin 3205
start_web partnerconsole 3204

echo
echo "Local apps are running."
echo "  API              http://127.0.0.1:8080"
echo "  Admin            http://127.0.0.1:3205"
echo "  Partner console  http://127.0.0.1:3204"
echo "App database: ${local_host}:${local_port}/${local_db}. Catalog reads and writes use production."
if [[ "$clone" == 1 ]]; then
  echo "Started from a fresh production copy of ${local_db}. Flyway migrates that database only."
else
  echo "Pass --clone to replace the local app database with production before migrating."
fi
if [[ "${#owned_pids[@]}" -eq 0 && "$tunnel_owned" == 0 ]]; then
  exit 0
fi
echo "Press Ctrl-C to stop the processes this script started."
wait
