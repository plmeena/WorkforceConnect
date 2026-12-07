# WorkforceConnect relational data model

Migrations: `V1__identity_tenant_employer_worker.sql`, `V2__skills_availability_and_shift_demand.sql`, `V3__seed_initial_retail_and_restaurant_skills.sql`, `V4__shift_assignments_for_matching.sql`, and `V5__shift_offer_lifecycle_and_notification_outbox.sql`, and `V6__attendance_timesheets_and_overtime.sql`.

## Core entities

- `platform_users`: external OIDC identity mapping, keyed by issuer + subject.
- `tenants` and `tenant_memberships`: organization isolation and membership/roles.
- `employer_accounts` and `employer_locations`: employer organizations and physical work locations.
- `worker_profiles`: platform-wide worker identity/profile; `marketplace_visible` is an explicit worker opt-in and defaults to false.
- `skills`: shared skill taxonomy; `worker_skills` records worker-declared or verified proficiency.
- `worker_availability_rules`: recurring weekly wall-clock availability, effective dates and IANA time zone.
- `worker_availability_exceptions`: date-specific availability overrides.
- `shift_demands`: employer staffing demand with location, time window, headcount, pay and lifecycle status.
- `shift_demand_required_skills`: skills and minimum proficiency required by a demand.
- `shift_assignments`: shift offers and worker assignments, including offer expiry/response metadata; a database exclusion constraint prevents overlapping OFFERED, RESERVED or CONFIRMED time ranges.
- `notification_outbox`: transactional durable events awaiting downstream notification delivery.
- `attendance_records`: worker clock-in/out, timesheet state, calculated minutes, approval metadata and estimated pay.
- `attendance_breaks`: individual paid/unpaid break intervals.
- `tenant_timekeeping_policies`: tenant weekly overtime threshold and multiplier.
- `audit_events`: append-oriented audit event storage foundation.

## Modeling decisions

- OIDC issuer + subject is the stable external identity key; email is mutable profile data.
- Worker profiles and skills are platform-wide to support cross-employer marketplace discovery. Tenant-specific employment relationships should be separate when internal workforce support is introduced.
- Skills are initially self-declared. A self-declared skill must not satisfy a future policy that requires verified proficiency or a credential.
- Recurring availability uses local wall-clock times plus an IANA time zone and effective dates. Do not store a recurring rule as a fixed UTC offset; daylight-saving changes require time-zone-aware evaluation.
- Overnight recurring intervals are represented when end time is earlier than start time. Matching must expand them into concrete instants using the rule's time zone.
- Date-specific UNAVAILABLE exceptions subtract from recurring availability; AVAILABLE exceptions add intervals. If exception intervals overlap, UNAVAILABLE currently takes precedence because blocks are subtracted after additions.
- Matching resolves daylight-saving gaps by moving the local time to the first valid time after the gap; ambiguous local times use the earlier offset. These policies require boundary-focused tests.
- Shift demand stores absolute start/end instants and the location's IANA time zone. Validate that the time zone agrees with the selected location in the application service.
- Shift demand is tenant-scoped and composite foreign keys ensure the employer and location belong to that same tenant.
- Workers are not discoverable by employers until they explicitly opt in; marketplace visibility defaults to false.
- Matching is deterministic and employer-controlled: hard skill, full-shift availability and active-assignment overlap checks precede ranking. It does not create offers or assignments.
- `shift_assignments` uses a PostgreSQL GiST exclusion constraint to prevent concurrent active time overlaps per worker. V5 offer acceptance locks the demand row and checks confirmed headcount before confirming; the exclusion constraint remains the final double-booking guard.
- Offers expire after 24 hours. Expired offers transition to EXPIRED when the worker lists offers or an employer creates a new offer for that demand; a scheduled expiry worker is not yet implemented.
- Attendance records are tied to both tenant/assignment and assignment/worker composite keys to prevent cross-tenant or worker mismatch. One attendance record is allowed per assignment. Breaks are stored as intervals, with at most one open break per attendance record.
- V6 defaults weekly overtime to 40 hours at 1.5x. Approval calculates overtime in approval order across approved shifts within the local Monday–Sunday week. The tenant policy row is locked during approval to serialize concurrent calculations. This is a payroll estimate and does not implement jurisdiction-specific daily overtime or other wage rules.
- Approved timesheets retain the hourly rate and calculated regular/overtime pay from the shift demand. Payroll CSV includes approved records only; it does not execute payroll.
- Offer and response events are written to `notification_outbox` in the same transaction as the lifecycle change. A separate delivery worker/provider integration is still required.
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
  SHIFT_DEMANDS ||--o{ SHIFT_ASSIGNMENTS : fills
  SHIFT_ASSIGNMENTS ||--o| ATTENDANCE_RECORDS : timekeeps
  ATTENDANCE_RECORDS ||--o{ ATTENDANCE_BREAKS : records
  TENANTS ||--o| TENANT_TIMEKEEPING_POLICIES : configures
  PLATFORM_USERS ||--o{ NOTIFICATION_OUTBOX : receives
  WORKER_PROFILES ||--o{ SHIFT_ASSIGNMENTS : accepts
  SKILLS ||--o{ SHIFT_DEMAND_REQUIRED_SKILLS : qualifies
```
