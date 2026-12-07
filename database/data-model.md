# WorkforceConnect relational data model

Migrations: `V1__identity_tenant_employer_worker.sql`, `V2__skills_availability_and_shift_demand.sql`.

## Core entities

- `platform_users`: external OIDC identity mapping, keyed by issuer + subject.
- `tenants` and `tenant_memberships`: organization isolation and membership/roles.
- `employer_accounts` and `employer_locations`: employer organizations and physical work locations.
- `worker_profiles`: platform-wide worker identity/profile.
- `skills`: shared skill taxonomy; `worker_skills` records worker-declared or verified proficiency.
- `worker_availability_rules`: recurring weekly wall-clock availability, effective dates and IANA time zone.
- `worker_availability_exceptions`: date-specific availability overrides.
- `shift_demands`: employer staffing demand with location, time window, headcount, pay and lifecycle status.
- `shift_demand_required_skills`: skills and minimum proficiency required by a demand.
- `audit_events`: append-oriented audit event storage foundation.

## Modeling decisions

- OIDC issuer + subject is the stable external identity key; email is mutable profile data.
- Worker profiles and skills are platform-wide to support cross-employer marketplace discovery. Tenant-specific employment relationships should be separate when internal workforce support is introduced.
- Skills are initially self-declared. A self-declared skill must not satisfy a future policy that requires verified proficiency or a credential.
- Recurring availability uses local wall-clock times plus an IANA time zone and effective dates. Do not store a recurring rule as a fixed UTC offset; daylight-saving changes require time-zone-aware evaluation.
- Overnight recurring intervals are represented when end time is earlier than start time. Matching must expand them into concrete instants using the rule's time zone.
- Date-specific exceptions override recurring availability for overlapping intervals. The matching service must define and test precedence, including daylight-saving gaps and overlaps.
- Shift demand stores absolute start/end instants and the location's IANA time zone. Validate that the time zone agrees with the selected location in the application service.
- Shift demand is tenant-scoped and composite foreign keys ensure the employer and location belong to that same tenant.
- This migration defines storage only. API services, availability expansion, exception precedence, publication workflows, audit writes and integration tests remain to be implemented.
- Healthcare roles will require a separate credential model, expiration/revocation checks and privacy controls before healthcare matching is enabled.

## Relationship sketch

```mermaid
erDiagram
  PLATFORM_USERS ||--o| WORKER_PROFILES : has
  WORKER_PROFILES ||--o{ WORKER_SKILLS : declares
  SKILLS ||--o{ WORKER_SKILLS : classifies
  WORKER_PROFILES ||--o{ WORKER_AVAILABILITY_RULES : sets
  WORKER_PROFILES ||--o{ WORKER_AVAILABILITY_EXCEPTIONS : overrides
  TENANTS ||--o{ EMPLOYER_ACCOUNTS : owns
  EMPLOYER_ACCOUNTS ||--o{ EMPLOYER_LOCATIONS : operates
  TENANTS ||--o{ SHIFT_DEMANDS : scopes
  SHIFT_DEMANDS ||--o{ SHIFT_DEMAND_REQUIRED_SKILLS : requires
  SKILLS ||--o{ SHIFT_DEMAND_REQUIRED_SKILLS : qualifies
```
