#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
ENV_FILE="$ROOT_DIR/.env.mini"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Missing .env.mini. Copy .env.mini.example to .env.mini and configure Okta before building." >&2
  exit 1
fi

set -a
# .env.mini is a trusted shell-style KEY=value file created by the operator.
# shellcheck disable=SC1090
source "$ENV_FILE"
set +a

[[ "${WORKFORCECONNECT_LOCAL_AUTH_BYPASS:-false}" == "false" ]] || { echo "Local auth bypass must be false." >&2; exit 1; }
[[ "${NEXT_PUBLIC_WORKFORCECONNECT_LOCAL_AUTH_BYPASS:-false}" == "false" ]] || { echo "Public local auth bypass must be false." >&2; exit 1; }
[[ "${SPRING_PROFILES_ACTIVE:-}" != *local* ]] || { echo "Do not build a public deployment with the local Spring profile." >&2; exit 1; }
[[ -n "${OIDC_ISSUER_URI:-}" && "$OIDC_ISSUER_URI" != *YOUR_OKTA_DOMAIN* ]] || { echo "Configure OIDC_ISSUER_URI in .env.mini." >&2; exit 1; }
[[ -n "${OIDC_ISSUER_URL:-}" && "$OIDC_ISSUER_URL" != *YOUR_OKTA_DOMAIN* ]] || { echo "Configure OIDC_ISSUER_URL in .env.mini." >&2; exit 1; }
[[ -n "${OIDC_CLIENT_ID:-}" && "$OIDC_CLIENT_ID" != REPLACE_* ]] || { echo "Configure OIDC_CLIENT_ID in .env.mini." >&2; exit 1; }
[[ -n "${OIDC_CLIENT_SECRET:-}" && "$OIDC_CLIENT_SECRET" != REPLACE_* ]] || { echo "Configure OIDC_CLIENT_SECRET in .env.mini." >&2; exit 1; }
[[ -n "${NEXTAUTH_SECRET:-}" && "$NEXTAUTH_SECRET" != REPLACE_* ]] || { echo "Configure NEXTAUTH_SECRET in .env.mini." >&2; exit 1; }

cd "$ROOT_DIR"
command -v java >/dev/null || { echo "Java is required (see docs/deployment/mac-mini-cloudflare-tunnel.md)." >&2; exit 1; }
command -v mvn >/dev/null || { echo "Maven is required." >&2; exit 1; }
command -v npm >/dev/null || { echo "Node.js/npm is required." >&2; exit 1; }

echo "Building Spring Boot API..."
(cd backend && mvn clean verify)

echo "Building Next.js employer portal with the configured production OIDC environment..."
(cd frontend/employer-portal && npm ci && npm run build)

echo "Build complete. Start services with ./scripts/ops/start-mvp.sh"
