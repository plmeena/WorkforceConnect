# Backend

## Current implementation

Java 25 / Spring Boot modular monolith. All application endpoints require an OIDC JWT; set `OIDC_ISSUER_URI` to the issuer URL for your identity provider.

### Implemented endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/actuator/health` | Health probe |
| GET | `/api/v1/identity/me` | Resolve authenticated platform identity |
| POST | `/api/v1/tenants` | Create tenant; creator becomes OWNER |
| POST | `/api/v1/tenants/{tenantId}/employers` | Create employer |
| POST | `/api/v1/tenants/{tenantId}/employers/{employerId}/locations` | Create employer location |
| PUT | `/api/v1/workers/me` | Create or update own worker profile |
| GET | `/api/v1/skills` | List active seeded skills |
| PUT | `/api/v1/workers/me/skills` | Replace worker's self-declared skills |
| PUT | `/api/v1/workers/me/marketplace-visibility` | Opt in or out of employer discovery |
| POST | `/api/v1/workers/me/availability/rules` | Add recurring weekly availability |
| POST | `/api/v1/workers/me/availability/exceptions` | Add date-specific availability override |
| POST | `/api/v1/tenants/{tenantId}/shift-demands` | Create draft staffing demand |
| POST | `/api/v1/tenants/{tenantId}/shift-demands/{demandId}/publish` | Publish future draft demand |
| GET | `/api/v1/tenants/{tenantId}/shift-demands/{demandId}/matches?limit=50` | Evaluate and rank eligible workers |

Worker endpoints operate only on the authenticated user's worker profile. Tenant shift-demand endpoints require an active OWNER, ADMIN, MANAGER or RECRUITER membership. Demand creation verifies that employer and location belong to the tenant and that the supplied time zone matches the location.

### Database migrations

- V1: identity, tenants, employers, locations and worker profiles.
- V2: skills, worker skills, recurring availability, exceptions and shift demand.
- V3: initial retail and restaurant skill taxonomy.
- V4: worker marketplace visibility opt-in and shift assignments with database-enforced active time-overlap protection.

Worker skill updates are self-declared; no verification process is implemented. The matching API treats these skills as worker-declared evidence and labels candidates when skills are not verified. Availability is expanded from local wall-clock rules using each rule's IANA time zone. Overnight rules are supported; date-specific UNAVAILABLE exceptions subtract time and AVAILABLE exceptions add time. For daylight-saving transitions, nonexistent local times move forward to the first valid local time and ambiguous times use the earlier offset.

Shift demands are created as DRAFT and can be published as OPEN if their start time is still in the future. The matching endpoint is read-only and requires an active tenant membership with OWNER, ADMIN, MANAGER or RECRUITER role. Workers are excluded from employer discovery unless they explicitly opt in using `PUT /api/v1/workers/me/marketplace-visibility` with `{"visible":true}`; the V4 default is private (`false`). It applies required skill/proficiency, full-shift availability and active-assignment overlap checks before ranking. The deterministic score is capped at 100: base 70, up to 20 for required-skill proficiency, 10 for full-shift availability and up to 10 for optional skills. It returns reason codes and aggregate exclusion counts; it never sends offers or creates assignments.

V4 adds `shift_assignments` and a PostgreSQL exclusion constraint preventing overlapping OFFERED, RESERVED or CONFIRMED assignments for a worker. Assignment creation/offer workflows are not implemented yet; the table supports matching conflict checks and the next lifecycle milestone.

## Run locally

Requirements: JDK 25, Maven 3.9+, Docker and an OIDC provider.

Start PostgreSQL from the repository root:

```bash
docker compose -f infrastructure/docker-compose.yml up -d postgres
```

Configure environment variables and start the application:

```bash
export OIDC_ISSUER_URI="https://your-identity-provider.example/issuer"
export DATABASE_URL="jdbc:postgresql://localhost:5432/workforceconnect"
export DATABASE_USERNAME="workforceconnect"
export DATABASE_PASSWORD="workforceconnect"
cd backend
mvn spring-boot:run
```

Flyway applies versioned migrations at startup. Do not use production data or credentials locally.

## Production hardening still required

Add integration tests (especially availability interval union/subtraction and daylight-saving boundaries), audit-event writes, fine-grained permissions, rate limiting, CORS policy, secrets management, skill verification workflows and operational monitoring. Assignment creation must use the V4 exclusion constraint and enforce demand headcount. Healthcare matching remains disabled until credentialing, expiration/revocation checks and privacy controls are implemented.
