# Frontend

## Employer portal

The first runnable frontend vertical slice lives in `employer-portal/`:

- Next.js 15, React 19 and TypeScript.
- Employer workspace: create tenant, employer account and location; create/publish shift demand; load deterministic matches; send worker offers.
- Worker workspace: maintain profile, select skills, add weekly availability, opt in/out of marketplace visibility, and accept/decline offers.
- API client sends OIDC bearer tokens to the Spring Boot API and surfaces API errors.
- Shift local date/time inputs are converted using the selected IANA time zone before being sent as instants.
- Responsive layouts for desktop and mobile browser widths.

### Run locally

Requirements: Node.js 22+ and a running WorkforceConnect backend with an OIDC issuer.

```bash
cd frontend/employer-portal
cp .env.example .env.local
npm install
npm run dev
```

Open http://localhost:3000. Configure `NEXT_PUBLIC_API_BASE_URL` in `.env.local`, then configure backend `CORS_ALLOWED_ORIGINS` to include the portal origin (for local development, `http://localhost:3000`). Sign in with an OIDC provider outside the portal for now and paste the resulting access token into the development connection panel. The token is held in browser session storage only.

### Authentication and production requirements

Manual bearer-token entry is a development bridge, not a production login experience. Before deployment, integrate the selected OIDC provider using Authorization Code with PKCE, secure session cookies or a backend-for-frontend, CSRF protection, logout/session expiry, and role-aware navigation. Never put client secrets in the browser. Tenant membership and authorization remain enforced by the backend.

### Current scope

The worker workspace is a responsive web experience in this first frontend increment. A separate React Native worker application, automated browser tests, and production OIDC sign-in are subsequent work. The UI does not bypass backend matching, eligibility, role or tenant controls.
