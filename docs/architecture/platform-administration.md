# Platform administration

WorkforceConnect includes a separate Platform Admin workspace at the employer portal navigation level.

## Capabilities

- Cross-tenant overview counts for organizations, employers, locations, workers and shift demands.
- Searchable directories for organizations, employer accounts, work locations, worker profiles and shift demands.
- Create organizations, employer accounts, locations and worker profiles linked to an existing platform identity.
- Edit organization/employer/location/worker profile details.
- Suspend, reactivate, close, pause or soft-delete supported records.
- Read access to shift-demand details across tenants.

Worker provisioning requires an existing `platform_users` identity created by the configured identity provider. The admin interface accepts that platform user UUID and creates/updates the associated worker profile. It does not create an identity-provider account or send an invitation.

Shift demand creation and scheduling remain in the employer workflow; the admin workspace provides cross-tenant visibility for shift demands. All record deactivation is a soft status change to preserve timesheets, assignments, payroll exports and audit history.

## API

All endpoints are under `/api/v1/admin` and require a matching row in `platform_admins`:

- `GET /overview`
- `GET /tenants`, `GET /employers`, `GET /locations`, `GET /workers`, `GET /shifts`
- `POST /tenants`
- `POST /tenants/{tenantId}/employers`
- `POST /tenants/{tenantId}/employers/{employerId}/locations`
- `POST /workers` (existing `platform_users.id` required)
- `PATCH /tenants/{id}`, `PATCH /employers/{id}`, `PATCH /locations/{id}`, `PATCH /workers/{id}`
- `DELETE` on the same resource paths performs a soft deactivation/status transition.

Administrative writes add an entry to `audit_events`. Platform admin authorization is independent of tenant OWNER/ADMIN membership.

See [platform admin bootstrap](../security/platform-admin-bootstrap.md) for controlled OIDC administrator provisioning.

## Drill-down workspaces

Directory rows expose an **Open** action. The detail workspace keeps a compact breadcrumb and presents related records in contextual sections:

- Organization: employer accounts, locations, shift demand and platform counts.
- Employer: locations and shift demand.
- Location: scheduled demand and assignment counts.
- Worker: identity/contact profile, skills and verification, recurring availability, date-specific exceptions, assignment history and timesheet/attendance summaries.
- Shift demand: required skills, worker offers/assignments and timesheet/attendance summaries.

Related employer, location, shift and worker rows link to their own detail workspace. For worker assignments, the linked shift demand opens directly; for shift assignments, the linked worker profile opens directly.

Detail APIs (all platform-admin-only):

- `GET /tenants/{id}/workspace`
- `GET /employers/{id}/workspace`
- `GET /locations/{id}/workspace`
- `GET /workers/{id}/workspace`
- `GET /shifts/{id}/workspace`

The workspace is read-only for operational history. Existing admin lifecycle controls remain in the directory; assignment, attendance and timesheet mutations continue through their established employer/worker workflows.
