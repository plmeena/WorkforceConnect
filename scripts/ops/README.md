# Mac mini MVP operations

See [Mac mini + Cloudflare Tunnel deployment runbook](../../docs/deployment/mac-mini-cloudflare-tunnel.md).

- `build-mvp.sh`: verifies and packages the Spring Boot API, then builds the employer portal.
- `start-mvp.sh`: enforces public-hosting auth/environment checks, starts local PostgreSQL and launches the API and portal.
- `stop-mvp.sh`: stops the API and portal processes; PostgreSQL remains running.

The scripts do not create a Cloudflare account/tunnel, configure Okta, install macOS services, or provide production-grade process supervision. Complete the runbook and validate authentication before publishing DNS routes.
