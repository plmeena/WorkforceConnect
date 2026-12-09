#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT_DIR"

command -v java >/dev/null || { echo "Java is required (see docs/deployment/mac-mini-cloudflare-tunnel.md)." >&2; exit 1; }
command -v mvn >/dev/null || { echo "Maven is required." >&2; exit 1; }
command -v npm >/dev/null || { echo "Node.js/npm is required." >&2; exit 1; }

echo "Building Spring Boot API..."
(cd backend && mvn clean verify)

echo "Building Next.js employer portal..."
(cd frontend/employer-portal && npm ci && npm run build)

echo "Build complete. Start services with ./scripts/ops/start-mvp.sh"
