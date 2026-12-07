# Backend

## Current implementation

Java 25 / Spring Boot modular-monolith foundation with Identity, Tenant, Employer and Worker domain packages.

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

Tenant-scoped employer operations verify active membership. Identity is keyed by OIDC issuer and subject, not email.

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

This is an initial API foundation, not a complete identity lifecycle. Before production use, implement invitation and account recovery workflows, fine-grained role/permission checks, audit-event writes, rate limiting, CORS policy, secrets management, integration tests and production identity-provider configuration. The current tenant membership check establishes membership but does not yet authorize individual tenant roles per operation.
