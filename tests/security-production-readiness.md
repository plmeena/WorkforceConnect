# Milestone 8 – Security and production-readiness acceptance matrix

Use synthetic tenants, workers, employers and credentials only.

## Authentication and authorization
- [ ] OIDC login succeeds using issuer discovery with Google, Okta, Microsoft Entra ID, Keycloak or Auth0 configuration; no provider-specific Java changes are required.
- [ ] A provider switch updates issuer/client configuration and callback registration only; the portal registration ID and backend default registration ID match.
- [ ] Invalid issuer metadata, callback state/nonce mismatch, invalid signature and expired ID token are rejected.
- [ ] Login creates an HttpOnly, SameSite=Lax session cookie; Secure and domain attributes are correct in production.
- [ ] Logout invalidates the server-side session and clears the browser cookie.
- [ ] Session-authenticated POST/PUT/PATCH/DELETE requests without a valid CSRF token receive 403; valid BFF-forwarded CSRF tokens succeed.
- [ ] Matching email from a second issuer does not auto-link or merge an existing platform account.
- [ ] Missing, malformed, expired and wrong-issuer JWTs receive 401.
- [ ] A valid token resolves exactly one platform identity using issuer + subject.
- [ ] A tenant member cannot read or mutate another tenant's records.
- [ ] VIEWER cannot publish demand, create offers, review timesheets or change policy.
- [ ] Worker endpoints only expose records owned by the authenticated worker.
- [ ] OPTIONS preflight succeeds only for explicitly configured browser origins.
- [ ] CORS is denied by default; no wildcard origin or credentialed cross-origin access.
- [ ] HSTS, anti-framing, content-type and restrictive CSP headers are present.

## Data integrity and concurrency
- [ ] Clean PostgreSQL migration applies from V1 through V7.
- [ ] Flyway validation detects modified or missing applied migrations.
- [ ] Concurrent offer acceptance cannot exceed demand headcount.
- [ ] A worker cannot receive overlapping active assignments.
- [ ] A timesheet rejection creates exactly one notification outbox event.
- [ ] Concurrent outbox pollers do not claim the same event.
- [ ] Stale PROCESSING notifications are reclaimed; retry attempts stop at configured maximum.

## Notifications and integrations
- [ ] SMTP delivery records success/failure/skipped outcomes.
- [ ] Disabled email preference suppresses delivery.
- [ ] Provider outages retry with bounded backoff and no unbounded queue growth.
- [ ] SMS/push are not enabled until verified phone/device registration and adapters exist.
- [ ] Webhook execution is blocked until HTTPS, DNS/IP SSRF checks, HMAC signing, replay defense and delivery retries are implemented.
- [ ] Provider credentials are stored in a managed secret store, never plaintext database configuration.

## Operations and release
- [ ] API gateway enforces rate limits, request-size limits, TLS and WAF policy.
- [ ] Logs contain correlation IDs and omit tokens, passwords, PII and payment data.
- [ ] Metrics/alerts cover API errors, DB pool saturation, outbox age, retry exhaustion and failed migrations.
- [ ] Backup/restore and point-in-time recovery are rehearsed.
- [ ] Rollback and forward-only database migration procedures are documented.
- [ ] Load and soak tests meet agreed latency/error SLOs.

## Release gate
A production release is blocked until all applicable checks above pass in a controlled staging environment and a security review approves the tenant-isolation and integration threat model.
