# Backend

## Current implementation

Java 25 / Spring Boot modular-monolith foundation with Identity, Tenant, Employer and Worker profile APIs.

### Implemented endpoints

All application endpoints require an OIDC JWT. Set `OIDC_ISSUER_URI` to the issuer URL for your identity provider.

| Method | Path | Purpose |
|---|---|---|
| GET | `/actuator/health` | Health probe |
| GET | `/api/v1/identity/me` | Resolve authenticated platform identity |
| POST | `/api/v1/tenants` | Create tenant; creator becomes OWNER |
| POST | `/api/v1/tenants/{tenantId}/employers` | Create employer under tenant |
| POST | `/api/v1/tenants/{tenantId}/employers/{employerId}/locations` | Create employer location |
| PUT | `/api/v1/workers/me` | Create or update own worker profile |

### Domain schema added in V2

The next domain slice adds relational storage for:
- Shared skill taxonomy and worker skill declarations/verification status.
- Weekly recurring availability in local wall-clock time with IANA time zone and effective dates.
- Date-specific availability exceptions.
- Tenant-scoped employer shift demand, pay, headcount and required skills.

These are **database foundations only** in this commit. CRUD APIs, service-layer validation, availability expansion, exception precedence, demand publication and matching are not yet implemented.

## Run locally

Requirements: JDK 25, Maven 3.9+, Docker, and an OIDC provider.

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

## Security and remaining work

Tenant-scoped demand APIs must verify active membership and allowed roles. Before production use, implement fine-grained permissions, automatic audit writes, rate limiting, CORS policy, secrets management, integration tests and production identity-provider configuration. Healthcare matching requires credentialing and privacy controls beyond this MVP schema.
