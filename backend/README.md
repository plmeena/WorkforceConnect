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
| POST | `/api/v1/workers/me/availability/rules` | Add recurring weekly availability |
| POST | `/api/v1/workers/me/availability/exceptions` | Add date-specific availability override |
| POST | `/api/v1/tenants/{tenantId}/shift-demands` | Create draft staffing demand |
| POST | `/api/v1/tenants/{tenantId}/shift-demands/{demandId}/publish` | Publish future draft demand |

Worker endpoints operate only on the authenticated user's worker profile. Tenant shift-demand endpoints require an active OWNER, ADMIN, MANAGER or RECRUITER membership. Demand creation verifies that employer and location belong to the tenant and that the supplied time zone matches the location.

### Database migrations

- V1: identity, tenants, employers, locations and worker profiles.
- V2: skills, worker skills, recurring availability, exceptions and shift demand.
- V3: initial retail and restaurant skill taxonomy.

Worker skill updates are self-declared; no verification process is implemented. Availability is stored as local wall-clock intervals and IANA time zones. Overnight intervals are supported in storage, but recurring schedule expansion, exception precedence and daylight-saving edge cases are not yet part of a matching engine.

Shift demands are created as DRAFT and can be published as OPEN if their start time is still in the future. Shift offers, assignments, attendance and matching are not yet implemented.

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

Add integration tests, audit-event writes, fine-grained permissions, rate limiting, CORS policy, secrets management, availability conflict/overlap validation, schedule expansion with daylight-saving tests, skill verification workflows and operational monitoring. Healthcare matching remains disabled until credentialing, expiration/revocation checks and privacy controls are implemented.
