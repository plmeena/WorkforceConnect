# Local assume-role testing

The platform admin workspace includes a **local-only** assume-role helper for manual UI testing against existing employer and worker accounts.

## Enable it

In `frontend/employer-portal/.env.local`:

```dotenv
WORKFORCECONNECT_LOCAL_AUTH_BYPASS=true
NEXT_PUBLIC_WORKFORCECONNECT_LOCAL_AUTH_BYPASS=true
WORKFORCECONNECT_API_BASE_URL=http://localhost:8080
```

Run the backend with the local profile:

```bash
cd backend
SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
```

Run the employer portal:

```bash
cd frontend/employer-portal
npm run dev
```

Both local bypass flags must be enabled on the portal. Restart the portal after changing environment variables.

## Use it

1. Sign in with **Continue as local developer**.
2. Open **Platform admin**.
3. Choose **Assume role**.
4. Select an active **EMPLOYER** membership or **WORKER** profile.
5. The portal switches to the selected existing platform user and reloads the app.
6. The portal automatically opens the matching workspace and loads persisted records:
   - Employer: organization, employer accounts, locations, shift demands, required skills, pay, shift times, staffing counts and pending offers.
   - Worker: profile fields, registered skills, recurring availability, shift assignments, attendance and timesheet summaries, plus shift offers.
7. Shift details are shown in the workspace. Employer shift cards can refresh staffing for a selected shift; worker shift cards show assignment and attendance status.
8. A persistent **LOCAL TEST MODE** banner identifies the assumed account. Select **Stop assuming role** to return to the local administrator.

The assume-role cookie is HTTP-only, SameSite strict, and expires after 30 minutes. The backend accepts the identity header only under the Spring `local` profile and only for an existing ACTIVE platform user. The helper lists only active users with active tenant memberships or active worker profiles.

## Important safety boundary

This is a development convenience, **not production impersonation**. The portal route is disabled in production, and the backend identity-header behavior exists only in the `local` Spring profile. Do not expose a local-profile backend to a shared network or use it with production data. It does not bypass tenant membership checks: employer API calls still require the selected user's actual role, and worker API calls still require that user's worker profile.

The local helper changes the identity for all tabs using the same browser cookie. Stop assuming the role when finished. If the assumed account has no access to a particular page, that is expected and reflects its actual permissions.


## Workspace APIs used by assumed sessions

- `GET /api/v1/tenants/{tenantId}/shift-demands/workspace` — tenant-scoped employer data and shift detail cards; requires an active tenant role.
- `GET /api/v1/workers/me/assignments` — the selected worker's assignments, shift details and attendance/timesheet summary.
- Existing worker profile, skills, availability and offers endpoints hydrate the rest of the worker workspace.

The employer and worker tabs are locked to the selected assumed context until the session is stopped. These APIs use the same authorization checks as ordinary user requests; the admin role is not carried into the assumed session.
