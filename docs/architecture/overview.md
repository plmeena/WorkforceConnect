# Architecture Overview

## Style
API-first, domain-oriented architecture with independently deployable services introduced incrementally. Start with clear modules; extract services when ownership, scaling, deployment or isolation needs justify it.

## Logical layers
- Experience: employer web and worker mobile.
- Edge/identity: gateway, authentication, authorization and rate limits.
- Core domain: tenant, employer, worker, skills, availability, demand, matching, scheduling, attendance and notifications.
- Intelligence: forecasting, ranking and constrained scheduling optimization.
- Platform: persistence, messaging, storage, observability, secrets and delivery automation.

## Domain boundaries
| Domain | Responsibility |
|---|---|
| Identity & access | Authentication integration, users, roles, authorization |
| Tenant | Organizations, tenant configuration and isolation context |
| Employer | Employer accounts, locations, roles and policies |
| Worker | Worker profile, preferences and status |
| Skills | Skill taxonomy, worker skills and evidence |
| Availability | Recurring rules, exceptions and time zones |
| Demand | Staffing requests and shift requirements |
| Matching | Hard eligibility filters, ranking and explanations |
| Scheduling | Offers, assignments, conflicts and shift state |
| Attendance | Check-in/out, adjustments and timesheets |
| Notification | Email, SMS, push and in-app delivery |
| Billing | Subscription and marketplace fees when monetization is enabled |

## Notifications and integrations\nNotification events are written to the transactional outbox. The scheduled dispatcher claims work in bounded batches, records attempts, retries with bounded exponential backoff and recovers stale processing claims. SMTP email is the first concrete channel; SMS and push require provider adapters and verified contact/device enrollment. User channel preferences are stored separately from event creation. Integration credentials belong in a managed secret store and database rows hold references only. Webhook delivery must add HTTPS-only targets, DNS/IP validation against SSRF, signed payloads, delivery retries and replay protection before production enablement. Payroll/HRIS/calendar providers are adapter boundaries; CSV remains the supported payroll handoff until a provider adapter is certified.\n\n## Communication
REST/JSON for user-facing commands and queries. Events for asynchronous lifecycle work. Use transactional outbox, idempotent consumers, bounded retries, dead-letter handling, schema compatibility and correlation IDs.

## Matching pipeline
1. Retrieve demand and candidate pool.
2. Apply deterministic hard constraints: active status, required skills/credentials, time overlap, location and applicable policy restrictions.
3. Exclude conflicts and unavailable workers.
4. Rank eligible candidates using transparent configurable factors.
5. Return reason codes and provenance.
6. Authorized employer/worker actions determine assignment.

AI may assist ranking and explanations but cannot override hard constraints or make unreviewable assignments.

## Tenancy and security
Tenant context comes from authenticated identity and server-side membership, not a trusted client tenant ID. Every tenant-owned record carries tenant scope. Enforce authorization at API and domain layers, audit sensitive access, and separate marketplace workers from an employer's own employees.

## Initial deployment target
AWS ECS Fargate, PostgreSQL-compatible managed database, SQS/SNS, S3, managed secrets, CloudWatch and OpenTelemetry. Evaluate MSK/Kafka when throughput, replay or stream-processing requirements justify its operational cost.

## Resilience
Timeouts, bounded retries with jitter, circuit breakers, idempotency keys, health/readiness checks, graceful shutdown, structured logs with PII minimization, queue-age and workflow metrics, backup/restore tests and runbooks.

## Healthcare readiness gate
Healthcare is not enabled by a sector flag alone. It requires validated credentialing, jurisdiction-specific rules, privacy/security assessment, auditable evidence handling and review of applicable regulatory obligations.
