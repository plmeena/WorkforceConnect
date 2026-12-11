# Backend

## Current implementation
Java 25 / Spring Boot modular monolith. The hosted browser portal authenticates through Spring Security OIDC login and a server-side session. Optional API bearer-token validation is separately enabled only when an API JWT issuer and audience are configured; the private ICS feed uses its own token. An explicitly activated `local` profile disables JWT authentication only for isolated local development and supplies a synthetic `local-dev-user`; never activate it in shared, staging or production environments.

### Implemented endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/actuator/health` | Health probe |
| GET | `/api/v1/identity/me` | Resolve authenticated platform identity |
| GET/PUT | `/api/v1/users/me/notification-preferences` | Configure primary notification channel preferences |
| POST | `/api/v1/users/me/push-devices` | Register an SNS push endpoint |
| DELETE | `/api/v1/users/me/push-devices/{deviceId}` | Revoke an SNS push endpoint |
| POST | `/api/v1/workers/me/phone-verification` | Send an SMS phone verification code |
| POST | `/api/v1/workers/me/phone-verification/confirm` | Verify worker phone number |
| POST/DELETE | `/api/v1/workers/me/calendar-feed` | Issue/rotate or revoke private ICS feed token |
| GET | `/api/v1/calendar/{token}` | Read token-protected ICS calendar feed |
| GET/POST | `/api/v1/tenants/{tenantId}/webhooks` | Manage signed webhook subscriptions |
| DELETE | `/api/v1/tenants/{tenantId}/webhooks/{subscriptionId}` | Revoke a webhook subscription |
| GET/POST | `/api/v1/tenants/{tenantId}/integrations` | List/configure supported integration adapters |
| POST | `/api/v1/tenants/{tenantId}/integrations/{integrationId}/payroll-exports` | Create idempotent payroll CSV handoff |
| DELETE | `/api/v1/tenants/{tenantId}/integrations/{integrationId}` | Disconnect an integration |
| GET | `/api/v1/users/me/notification-preferences` | Read notification channel preferences |
| PUT | `/api/v1/users/me/notification-preferences` | Update email, SMS, push and in-app preferences |
| POST | `/api/v1/tenants` | Create tenant; creator becomes OWNER |
| POST | `/api/v1/tenants/{tenantId}/employers` | Create employer |
| POST | `/api/v1/tenants/{tenantId}/employers/{employerId}/locations` | Create employer location |
| GET | `/api/v1/workers/me` | Read own worker profile and marketplace visibility |
| PUT | `/api/v1/workers/me` | Create or update own worker profile |
| GET | `/api/v1/skills` | List active seeded skills |
| GET | `/api/v1/workers/me/skills` | Read own saved skills and verification status |
| PUT | `/api/v1/workers/me/skills` | Replace worker's self-declared skills |
| PUT | `/api/v1/workers/me/marketplace-visibility` | Opt in or out of employer discovery |
| GET | `/api/v1/workers/me/availability/rules` | Read own recurring weekly availability rules |
| POST | `/api/v1/workers/me/availability/rules` | Add recurring weekly availability |
| POST | `/api/v1/workers/me/availability/exceptions` | Add date-specific availability override |
| POST | `/api/v1/tenants/{tenantId}/shift-demands` | Create draft staffing demand |
| POST | `/api/v1/tenants/{tenantId}/shift-demands/{demandId}/publish` | Publish future draft demand |
| GET | `/api/v1/tenants/{tenantId}/shift-demands/{demandId}/matches?limit=50` | Evaluate and rank eligible workers |
| POST | `/api/v1/tenants/{tenantId}/shift-demands/{demandId}/offers` | Create an offer for an eligible worker |
| GET | `/api/v1/workers/me/offers` | List the authenticated worker's offers |
| POST | `/api/v1/workers/me/offers/{offerId}/accept` | Accept an unexpired offer |
| POST | `/api/v1/workers/me/offers/{offerId}/decline` | Decline a pending offer |
| GET | `/api/v1/tenants/{tenantId}/shift-demands/{demandId}/staffing` | View confirmed staffing and pending offers |
| POST | `/api/v1/workers/me/assignments/{assignmentId}/clock-in` | Clock in to a confirmed shift |
| POST | `/api/v1/workers/me/attendance/{attendanceId}/breaks/start` | Start a paid or unpaid break |
| POST | `/api/v1/workers/me/attendance/{attendanceId}/breaks/end` | End the active break |
| POST | `/api/v1/workers/me/attendance/{attendanceId}/clock-out` | Clock out and calculate worked time |
| PUT | `/api/v1/workers/me/attendance/{attendanceId}/correction` | Correct rejected clock-in/out times |
| POST | `/api/v1/workers/me/attendance/{attendanceId}/submit` | Submit timesheet for employer review |
| GET | `/api/v1/tenants/{tenantId}/shift-demands/{demandId}/timesheets` | Review shift attendance and timesheets |
| POST | `/api/v1/tenants/{tenantId}/timesheets/{attendanceId}/review` | Approve or reject a submitted timesheet |
| PUT | `/api/v1/tenants/{tenantId}/timekeeping-policy` | Configure weekly overtime threshold and multiplier |
| GET | `/api/v1/tenants/{tenantId}/payroll/export?from=YYYY-MM-DD&to=YYYY-MM-DD` | Export approved timesheets as CSV |

Worker endpoints operate only on the authenticated user's worker profile. Tenant shift-demand endpoints require an active OWNER, ADMIN, MANAGER or RECRUITER membership. Demand creation verifies that employer and location belong to the tenant and that the supplied time zone matches the location.

### Database migrations

- V1: identity, tenants, employers, locations and worker profiles.
- V2: skills, worker skills, recurring availability, exceptions and shift demand.
- V3: initial retail and restaurant skill taxonomy.
- V4: worker marketplace visibility opt-in and shift assignments with database-enforced active time-overlap protection.
- V5: offer expiry and response metadata, notification outbox and audit lookup index.
- V6: attendance records, break intervals, timesheet review/pay calculations and tenant weekly-overtime policy.
- V7: notification preferences, delivery attempts, outbox leasing/retry metadata, webhook subscriptions, external integration registry and calendar-feed token storage.
- V8: verified worker phone state, SNS push-device endpoints, webhook delivery retry ledger and idempotent external integration job ledger.
- V9: rate-limited worker phone verification challenges with expiration and attempt limits.

Worker skill updates are self-declared; no verification process is implemented. The matching API treats these skills as worker-declared evidence and labels candidates when skills are not verified. Availability is expanded from local wall-clock rules using each rule's IANA time zone. Overnight rules are supported; date-specific UNAVAILABLE exceptions subtract time and AVAILABLE exceptions add time. For daylight-saving transitions, nonexistent local times move forward to the first valid local time and ambiguous times use the earlier offset.

Shift demands are created as DRAFT and can be published as OPEN if their start time is still in the future. The matching endpoint is read-only and requires an active tenant membership with OWNER, ADMIN, MANAGER or RECRUITER role. Workers are excluded from employer discovery unless they explicitly opt in using `PUT /api/v1/workers/me/marketplace-visibility` with `{"visible":true}`; the V4 default is private (`false`). It applies required skill/proficiency, full-shift availability and active-assignment overlap checks before ranking. The deterministic score is capped at 100: base 70, up to 20 for required-skill proficiency, 10 for full-shift availability and up to 10 for optional skills. It returns reason codes and aggregate exclusion counts; it never sends offers or creates assignments.

V4 adds `shift_assignments` and a PostgreSQL exclusion constraint preventing overlapping OFFERED, RESERVED or CONFIRMED assignments for a worker. V5 implements employer-created offers, worker accept/decline, expiry, headcount checks and staffing summaries. Offer creation re-runs deterministic eligibility checks; employers cannot bypass skill, availability or marketplace opt-in rules. Acceptance locks the demand row before checking capacity, and the PostgreSQL exclusion constraint remains the final concurrent double-booking guard. Offer/response events are written transactionally to `notification_outbox`. The dispatcher selects email first when enabled, otherwise verified SMS, otherwise registered push, and records in-app as skipped until an inbox UI exists. SMTP handles email; AWS SNS handles SMS and registered mobile push endpoints. SMS is sent only when `worker_profiles.phone_verified_at` is set by a trusted phone-verification workflow. Push endpoints are registered by the authenticated user and can be revoked. Expired offers transition to EXPIRED when a worker lists offers or an employer creates a new offer for the demand.

### Attendance and payroll workflow

V6 allows the assigned worker to clock in up to two hours before the scheduled start, record multiple paid/unpaid breaks, clock out and submit a timesheet. Clock-out closes the assignment and calculates elapsed minutes less unpaid breaks. The employer OWNER, ADMIN or MANAGER reviews and approves/rejects submitted timesheets. Rejected timesheets can be corrected through resubmission. Approval calculates regular/overtime minutes using the tenant's weekly threshold (default 40 hours) and multiplier (default 1.5x), then persists estimated gross pay using the shift's hourly rate. OWNER/ADMIN can configure the weekly threshold (1–168 hours) and multiplier (1.0–5.0). Approved rows can be exported as CSV for a date range up to three months.

Overtime is currently allocated in approval order across approved shifts within the shift's local Monday–Sunday workweek. This is an operational estimate, not a jurisdiction-aware wage-and-hour compliance engine: daily overtime, state/local rules, special premiums, rounding rules, meal-break compliance, tip credit, payroll tax and pay-period adjustments are not implemented. Payroll CSV is a payroll handoff, not a payment or tax filing.

## Run locally

Requirements: JDK 25, Maven 3.9+ and PostgreSQL.

**Local development:** start the API with the `local` profile. It installs a synthetic authenticated identity named `local-dev-user`, so API calls work without an external identity-provider login. This profile is for an isolated developer machine only; tenant membership and role checks still apply. The first user to create a tenant becomes its OWNER.

```bash
export DATABASE_URL="jdbc:postgresql://localhost:5432/workforceconnect"
export DATABASE_USERNAME="workforceconnect"
export DATABASE_PASSWORD="workforceconnect"
cd backend
SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
```

**Hosted OIDC run:** omit the `local` profile and configure the provider-neutral variables:

```bash
export OIDC_DEFAULT_REGISTRATION_ID=primary
export OIDC_ISSUER_URI="https://accounts.google.com" # Example only; replace with your chosen OIDC issuer
export OIDC_CLIENT_ID="your-oidc-web-client-id"
export OIDC_CLIENT_SECRET="your-oidc-web-client-secret"
export OIDC_CLIENT_AUTH_METHOD=client_secret_basic
export WORKFORCECONNECT_WEB_BASE_URL="http://localhost:3000"
mvn spring-boot:run
```

The portal starts login at `/oauth2/authorization/primary`; Spring Security discovers issuer metadata and handles the callback at `/login/oauth2/code/primary`. To switch to another OIDC provider, change the issuer and client credentials (and register the matching callback); Java and business logic remain unchanged. The portal button label is configurable with `NEXT_PUBLIC_WORKFORCECONNECT_OIDC_PROVIDER_LABEL`. See [provider-neutral OIDC setup](../docs/security/oidc-provider-setup.md).

Flyway applies versioned migrations at startup. Do not use production data or credentials locally. The GitHub Actions backend workflow runs `mvn verify` on Java 25 with PostgreSQL 16 and executes a clean-database migration smoke test through V9.

## Provider-neutral OIDC and native clients

The browser portal uses Spring Security OAuth2 Client with issuer discovery. Spring Boot owns the Authorization Code callback, account resolution and HTTP session. The portal BFF forwards the HttpOnly session cookie and CSRF token to the backend. Account identity is keyed by the OIDC issuer + subject pair; email is profile data only.

The native worker app uses Authorization Code + PKCE and currently expects a JWT access token with the WorkAnyTime API audience. Opaque OAuth access tokens and OIDC ID tokens must not be used as API JWT bearer tokens. A backend token-exchange / first-party API-token flow is required when the chosen native provider does not issue JWT access tokens intended for the WorkAnyTime API.

See [Provider-neutral OIDC setup](../docs/security/oidc-provider-setup.md).

### Remaining provider and production limitations

Payroll currently supports an idempotent CSV handoff adapter; it does not push payroll into ADP, Workday or another payroll provider. `GENERIC_HRIS` is a registry placeholder, not a completed HRIS synchronization adapter. Calendar integration is a revocable, token-protected read-only ICS feed, not Google/Microsoft two-way sync. Never store integration credentials in the database; `secret_reference` must point to a managed secret store.

Healthcare matching remains disabled until credentialing, expiration/revocation checks and privacy controls are implemented.

## Security configuration

- The hosted browser flow requires a configured OIDC provider registration and a server-side session. Optional API JWT validation requires a separately configured API JWT issuer and audience. The `local` profile is an explicit developer-only exception and must never be deployed.
- Browser write requests are checked against an explicit origin allowlist. Set `CORS_ALLOWED_ORIGINS` to the portal origin; wildcard origins are not allowed. Session cookies are HttpOnly, SameSite=Lax and Secure in production.
- The API sends anti-framing, content-type, HSTS and restrictive content-security headers.
- Health and info probes are public; other endpoints require authentication. Tenant-scoped operations must still enforce membership and role checks in the service layer.
- Apply request rate limits, WAF rules, TLS termination, request-size limits and distributed abuse controls at the API gateway/load balancer. These controls are deployment requirements and are not represented as in-process rate limiting.
- Use managed secrets for database, SMTP and integration credentials. Do not commit real environment files, keys, tokens or provider credentials.
