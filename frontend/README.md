# Employer portal

The employer web experience is in `employer-portal/`:

- Next.js 15, React 19 and TypeScript.
- Employer workflows: create tenant, employer account and location; create/publish shift demand; load deterministic matches; send offers.
- Worker web workspace: maintain profile, skills, availability, marketplace visibility and shift-offer responses.
- Employer staffing snapshot: confirmed headcount, open slots and pending offers for the selected demand.
- Monthly calendar: visualizes shifts created in the current browser session. A tenant-scoped demand-list API is still needed for persisted calendar hydration.
- IANA timezone-aware shift time conversion.

## Server-side OIDC sign-in

The portal uses NextAuth v4 with a configurable OIDC provider, Authorization Code + PKCE, state validation and an encrypted, HTTP-only session cookie. The browser does not receive provider access or refresh tokens. Authenticated API calls pass through a same-origin Next.js backend-for-frontend route, which attaches the access token server-side.

1. Copy `.env.example` to `.env.local`.
2. Set `NEXTAUTH_URL`, a high-entropy `NEXTAUTH_SECRET`, `OIDC_ISSUER_URL`, `OIDC_CLIENT_ID`, `OIDC_CLIENT_SECRET` and `WORKFORCECONNECT_API_BASE_URL`.
3. Register the callback URL `https://your-portal.example.com/api/auth/callback/workforceconnect` with the identity provider. For local development use `http://localhost:3000/api/auth/callback/workforceconnect`.
4. Configure the backend `OIDC_ISSUER_URI` to the same issuer and allow the portal origin in `CORS_ALLOWED_ORIGINS` only if browser-to-API calls are separately required. The BFF itself calls the API server-to-server.
5. Run `npm install` and `npm run dev`.

Never expose `OIDC_CLIENT_SECRET`, `NEXTAUTH_SECRET` or the API base URL as `NEXT_PUBLIC_*`. Configure HTTPS in production. The BFF rejects cross-origin state-changing requests. The backend remains the final authority for tenant and role checks.

**Session limitation:** the current BFF rejects an expired access token and asks the user to sign in again; provider-specific refresh-token rotation is not yet implemented. Configure short session lifetimes and production cookie/security settings with the identity provider.

## Browser tests

Run `npm run test:e2e` after a production build. Playwright covers the portal shell, workspace navigation, dashboard/calendar rendering and unauthenticated API-proxy denial.

The browser tests use a mocked unauthenticated session; they do not replace end-to-end testing against a real identity provider.
