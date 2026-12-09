#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ENV_FILE="$ROOT_DIR/.env.mini"
RUN_DIR="$ROOT_DIR/.run"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Missing .env.mini. Copy .env.mini.example to .env.mini and configure secrets first." >&2
  exit 1
fi

set -a
# .env.mini is a trusted shell-style KEY=value file created by the operator.
# shellcheck disable=SC1090
source "$ENV_FILE"
set +a

fail() { echo "SECURITY CHECK FAILED: $*" >&2; exit 1; }
[[ "${WORKFORCECONNECT_LOCAL_AUTH_BYPASS:-false}" == "false" ]] || fail "WORKFORCECONNECT_LOCAL_AUTH_BYPASS must be false."
[[ "${NEXT_PUBLIC_WORKFORCECONNECT_LOCAL_AUTH_BYPASS:-false}" == "false" ]] || fail "NEXT_PUBLIC_WORKFORCECONNECT_LOCAL_AUTH_BYPASS must be false."
[[ "${SPRING_PROFILES_ACTIVE:-}" != *local* ]] || fail "SPRING_PROFILES_ACTIVE must not include local."
[[ -n "${OIDC_ISSUER_URI:-}" && "$OIDC_ISSUER_URI" != *YOUR_OKTA_DOMAIN* ]] || fail "Set a real OIDC_ISSUER_URI."
[[ -n "${OIDC_ISSUER_URL:-}" && "$OIDC_ISSUER_URL" != *YOUR_OKTA_DOMAIN* ]] || fail "Set a real OIDC_ISSUER_URL."
[[ -n "${OIDC_CLIENT_ID:-}" && "$OIDC_CLIENT_ID" != REPLACE_* ]] || fail "Set OIDC_CLIENT_ID."
[[ -n "${OIDC_CLIENT_SECRET:-}" && "$OIDC_CLIENT_SECRET" != REPLACE_* ]] || fail "Set OIDC_CLIENT_SECRET."
[[ -n "${NEXTAUTH_SECRET:-}" && "$NEXTAUTH_SECRET" != REPLACE_* ]] || fail "Set NEXTAUTH_SECRET."
[[ -n "${DATABASE_PASSWORD:-}" && "$DATABASE_PASSWORD" != REPLACE_* && "$DATABASE_PASSWORD" != workforceconnect ]] || fail "Set a unique DATABASE_PASSWORD."
[[ "${NEXTAUTH_URL:-}" == "https://app.workanytime.org" ]] || fail "NEXTAUTH_URL must be https://app.workanytime.org."
[[ "${WORKFORCECONNECT_API_BASE_URL:-}" == "http://127.0.0.1:8080" ]] || fail "WORKFORCECONNECT_API_BASE_URL must target loopback."

JAR="$ROOT_DIR/backend/target/workforceconnect-backend-0.1.0-SNAPSHOT.jar"
PORTAL_DIR="$ROOT_DIR/frontend/employer-portal"
[[ -f "$JAR" ]] || fail "Backend JAR missing. Run ./scripts/ops/build-mvp.sh first."
[[ -d "$PORTAL_DIR/.next" ]] || fail "Portal build missing. Run ./scripts/ops/build-mvp.sh first."
[[ -d "$PORTAL_DIR/node_modules" ]] || fail "Portal dependencies missing. Run npm ci in frontend/employer-portal."

mkdir -p "$RUN_DIR"
cd "$ROOT_DIR"

echo "Starting local PostgreSQL (loopback-only port binding)..."
docker compose -f infrastructure/docker-compose.yml up -d --wait postgres

is_running() { [[ -f "$1" ]] && kill -0 "$(cat "$1")" 2>/dev/null; }
if is_running "$RUN_DIR/backend.pid" || is_running "$RUN_DIR/portal.pid"; then
  echo "One or more services already appear to be running. Run ./scripts/ops/stop-mvp.sh first." >&2
  exit 1
fi

echo "Starting Spring Boot API with profile: ${SPRING_PROFILES_ACTIVE}"
(
  cd "$ROOT_DIR/backend"
  nohup java -jar "$JAR" > "$RUN_DIR/backend.log" 2>&1 &
  echo $! > "$RUN_DIR/backend.pid"
)

echo "Starting employer portal..."
(
  cd "$PORTAL_DIR"
  nohup npm run start -- --hostname 127.0.0.1 --port 3000 > "$RUN_DIR/employer-portal.log" 2>&1 &
  echo $! > "$RUN_DIR/portal.pid"
)

echo "Waiting for local health checks..."
for attempt in {1..60}; do
  api_ok=0
  portal_ok=0
  curl -fsS http://127.0.0.1:8080/actuator/health >/dev/null 2>&1 && api_ok=1
  curl -fsS http://127.0.0.1:3000/ >/dev/null 2>&1 && portal_ok=1
  if [[ "$api_ok" == "1" && "$portal_ok" == "1" ]]; then
    echo "MVP services are ready."
    echo "Portal: http://127.0.0.1:3000"
    echo "API health: http://127.0.0.1:8080/actuator/health"
    echo "Logs: $RUN_DIR/"
    exit 0
  fi
  sleep 2
done

echo "A service did not become healthy. Review logs under $RUN_DIR/." >&2
exit 1
