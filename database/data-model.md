# Initial relational data model

Migration: `V1__identity_tenant_employer_worker.sql`

## Entities

- `platform_users`: external OIDC identity mapping, keyed by issuer + subject.
- `tenants`: organization-level isolation boundary.
- `tenant_memberships`: user-to-tenant relationship and initial role.
- `employer_accounts`: legal/display identity of an employer inside a tenant.
- `employer_locations`: physical work locations with IANA time zone.
- `worker_profiles`: platform-wide worker profile linked to a platform identity.
- `audit_events`: append-oriented audit event storage foundation.

## Relationship sketch

```mermaid
erDiagram
  PLATFORM_USERS ||--o{ TENANT_MEMBERSHIPS : belongs_to
  TENANTS ||--o{ TENANT_MEMBERSHIPS : has
  TENANTS ||--o{ EMPLOYER_ACCOUNTS : owns
  EMPLOYER_ACCOUNTS ||--o{ EMPLOYER_LOCATIONS : operates
  PLATFORM_USERS ||--o| WORKER_PROFILES : has
  TENANTS ||--o{ AUDIT_EVENTS : scopes
  PLATFORM_USERS ||--o{ AUDIT_EVENTS : acts
```

## Modeling notes

- OIDC issuer + subject is the stable external identity key; email is mutable profile data.
- Tenant ownership is explicit through membership rows. Client-supplied tenant IDs are never trusted without membership verification.
- Worker profiles are platform-wide so a worker can discover opportunities across participating employers. Tenant-specific employment relationships should be modeled separately when internal workforce support is introduced.
- Location time zones use IANA identifiers, not fixed UTC offsets, so daylight-saving transitions can be handled correctly.
- Audit event storage is present, but automatic event writes and retention controls are still pending.
- The schema is an MVP baseline. Add worker skills, qualifications, availability, demand, shift, offer, assignment and attendance tables in subsequent migrations.
