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
