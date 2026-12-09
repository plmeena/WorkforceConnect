# Platform administrator access

Platform administration is separate from tenant membership. An OWNER or ADMIN inside a tenant is not a platform administrator.

## Local development

Migration V10 provisions the synthetic `local-dev-user` identity in `platform_admins`. It is only usable with the isolated Spring `local` profile and the local portal auth bypass. Never use local auth outside a developer workstation.

## OIDC environments

Provision the administrator's already-authenticated `platform_users.id` explicitly through a controlled database migration/change process:

```sql
INSERT INTO platform_admins (user_id, granted_by)
SELECT target.id, grantor.id
FROM platform_users target
LEFT JOIN platform_users grantor ON grantor.email = 'security-operator@example.com'
WHERE target.email = 'admin@example.com'
ON CONFLICT (user_id) DO NOTHING;
```

Replace both example addresses with verified, existing platform-user email addresses. Restrict this operation to the security/database provisioning process. To revoke access:

```sql
DELETE FROM platform_admins
WHERE user_id = (SELECT id FROM platform_users WHERE email = 'admin@example.com');
```

All `/api/v1/admin/**` endpoints check this registry on the server. Hiding the admin navigation item is not an authorization control.

## Scope and lifecycle

The admin API provides cross-tenant read access to organizations, employers, locations, workers and shift demands. It supports tenant creation, record updates, and soft deletion/status changes. Records are not physically deleted, preserving assignments, timesheets, audit history and referential integrity. Worker creation is intentionally performed through the identity-provider invitation/onboarding flow; the admin API manages provisioned worker profiles rather than fabricating login identities.
