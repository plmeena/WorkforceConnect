#!/usr/bin/env bash
set -Eeuo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
INSTALL=false
PREPARE=true
START_DB=false
INSTALL_DEPS=true

usage() {
  cat <<'USAGE'
WorkforceConnect macOS development bootstrap

Usage:
  ./scripts/dev/setup-macos.sh [options]

Options:
  --install       Install Homebrew (if missing) and development tools.
  --no-install    Do not install tools; only validate the local machine.
  --no-deps       Skip npm dependency installation.
  --start-db      Start the local PostgreSQL container with Docker Compose.
  --help          Show this help.

Default behavior validates prerequisites, creates missing local environment
files from committed examples, and installs frontend npm dependencies.
No external OIDC clients, users, secrets, cloud resources, or production settings are created.
USAGE
}

log() { printf '\n[workforceconnect] %s\n' "$*"; }
warn() { printf '[warning] %s\n' "$*" >&2; }
fail() { printf '[error] %s\n' "$*" >&2; exit 1; }
command_exists() { command -v "$1" >/dev/null 2>&1; }

while (($#)); do
  case "$1" in
    --install) INSTALL=true ;;
    --no-install) INSTALL=false ;;
    --no-deps) INSTALL_DEPS=false ;;
    --start-db) START_DB=true ;;
    --help|-h) usage; exit 0 ;;
    *) fail "Unknown option: $1 (use --help)" ;;
  esac
  shift
done

[[ "$(uname -s)" == "Darwin" ]] || fail "This script supports macOS only."
[[ -d "$ROOT_DIR/backend" && -d "$ROOT_DIR/frontend" ]] || fail "Run this script from a WorkforceConnect checkout."

ARCH="$(uname -m)"
log "Detected macOS on $ARCH"

if ! command_exists xcode-select || ! xcode-select -p >/dev/null 2>&1; then
  if [[ "$INSTALL" == true ]]; then
    log "Installing Xcode Command Line Tools (macOS may display an installation dialog)."
    xcode-select --install || true
    fail "Complete the Xcode Command Line Tools installation, then rerun this script."
  else
    fail "Xcode Command Line Tools are required. Run: xcode-select --install"
  fi
fi

if ! command_exists brew; then
  [[ "$INSTALL" == true ]] || fail "Homebrew is required. Install it from https://brew.sh or rerun with --install."
  log "Installing Homebrew. This may request your macOS administrator password."
  /bin/bash -c "$(curl -fsSL https://raw.githubusercontent.com/Homebrew/install/HEAD/install.sh)"
  if [[ -x /opt/homebrew/bin/brew ]]; then
    eval "$(/opt/homebrew/bin/brew shellenv)"
  elif [[ -x /usr/local/bin/brew ]]; then
    eval "$(/usr/local/bin/brew shellenv)"
  fi
fi

if [[ "$INSTALL" == true ]]; then
  log "Installing Java 25, Maven, Node.js 22, Watchman, Python and Docker Desktop."
  brew update
  brew install openjdk@25 maven node@22 watchman python@3.12
  brew install --cask docker
fi

command_exists brew || fail "Homebrew is not available in this shell."
BREW_PREFIX="$(brew --prefix)"
NODE22_PREFIX="$(brew --prefix node@22 2>/dev/null || true)"
if [[ -n "$NODE22_PREFIX" && -d "$NODE22_PREFIX/bin" ]]; then
  export PATH="$NODE22_PREFIX/bin:$PATH"
fi
if [[ -d "$BREW_PREFIX/opt/openjdk@25/bin" ]]; then
  export PATH="$BREW_PREFIX/opt/openjdk@25/bin:$PATH"
  export JAVA_HOME="$BREW_PREFIX/opt/openjdk@25"
fi

missing=()
for tool in git java mvn node npm python3 docker; do
  command_exists "$tool" || missing+=("$tool")
done
if (("${#missing[@]}" > 0)); then
  warn "Missing tools: ${missing[*]}"
  warn "Run ./scripts/dev/setup-macos.sh --install to install supported versions."
fi

if command_exists java; then java -version 2>&1 | head -n 1; fi
if command_exists mvn; then mvn -version 2>&1 | head -n 2; fi
if command_exists node; then node --version; fi
if command_exists npm; then npm --version; fi
if command_exists python3; then python3 --version; fi
if command_exists docker; then docker --version; fi

copy_env_if_missing() {
  local example="$1"
  local target="$2"
  if [[ -f "$target" ]]; then
    log "Keeping existing $target"
  elif [[ -f "$example" ]]; then
    cp "$example" "$target"
    log "Created $target from example; edit it with your local OIDC / app values."
  else
    warn "No template found at $example; skipped $target"
  fi
}

if [[ "$PREPARE" == true ]]; then
  copy_env_if_missing "$ROOT_DIR/frontend/employer-portal/.env.example" "$ROOT_DIR/frontend/employer-portal/.env.local"
  copy_env_if_missing "$ROOT_DIR/frontend/worker-mobile/.env.example" "$ROOT_DIR/frontend/worker-mobile/.env"
  if [[ ! -f "$ROOT_DIR/backend/.env" ]]; then
    cat > "$ROOT_DIR/backend/.env" <<'ENV'
# Hosted browser sign-in only; local-profile development does not need provider credentials.
OIDC_DEFAULT_REGISTRATION_ID=primary
OIDC_ISSUER_URI=
OIDC_CLIENT_ID=
OIDC_CLIENT_SECRET=
WORKFORCECONNECT_WEB_BASE_URL=http://localhost:3000
SESSION_COOKIE_SECURE=false
# Optional API JWT issuer is independent from browser login.
# Optional API JWT settings are unset for local browser-session development.
DATABASE_URL=jdbc:postgresql://localhost:5432/workforceconnect
DATABASE_USERNAME=workforceconnect
DATABASE_PASSWORD=workforceconnect
CORS_ALLOWED_ORIGINS=http://localhost:3000
ENV
    log "Created backend/.env with local database and generic OIDC placeholders."
  else
    log "Keeping existing backend/.env"
  fi
fi

if [[ "$INSTALL_DEPS" == true ]]; then
  for app in employer-portal worker-mobile; do
    app_dir="$ROOT_DIR/frontend/$app"
    if [[ -f "$app_dir/package.json" ]]; then
      if command_exists npm; then
        log "Installing npm dependencies for $app"
        (cd "$app_dir" && npm install)
      else
        warn "npm is missing; skipped $app dependency installation."
      fi
    fi
  done
fi

if [[ "$START_DB" == true ]]; then
  command_exists docker || fail "Docker CLI is missing. Install Docker Desktop or run with --install."
  if ! docker info >/dev/null 2>&1; then
    warn "Docker Desktop is not running. Open Docker Desktop, wait until it is ready, then run:"
    printf '  docker compose -f infrastructure/docker-compose.yml up -d postgres\n'
  else
    (cd "$ROOT_DIR" && docker compose -f infrastructure/docker-compose.yml up -d postgres)
  fi
fi

cat <<'NEXT'

Setup checks finished.

Next steps:
  1. For local development, start the backend with SPRING_PROFILES_ACTIVE=local.
  2. Start PostgreSQL: docker compose -f infrastructure/docker-compose.yml up -d postgres
  3. Start API: cd backend && SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
  4. Start employer portal: cd frontend/employer-portal && npm run dev
  5. For hosted web sign-in, configure OIDC_ISSUER_URI, OIDC_CLIENT_ID and OIDC_CLIENT_SECRET in backend/.env.
  6. The worker mobile starter requires a JWT API token provider; native token exchange is a follow-up.

Local API: http://localhost:8080
Employer portal: http://localhost:3000

The mobile app must use a reachable API URL (not localhost when testing on a
physical phone); use your Mac's LAN IP and ensure macOS firewall/network rules allow it.
OIDC callback URI must exactly match the one registered with the configured identity provider.
NEXT
