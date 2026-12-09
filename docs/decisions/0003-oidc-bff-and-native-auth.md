# ADR 0003: Spring-managed OIDC authentication for web and native clients

- Status: Accepted; browser implementation uses Spring Security OAuth2 Client
- Date: 2026-12-09

## Context

WorkAnyTime needs an open-source authentication integration that does not depend on Okta. The web application uses one URL and renders employer, worker or platform-administrator workspaces according to database-backed roles. Google is the initial hosted identity provider; the application should remain compatible with other OIDC providers.

## Decision

### Employer / worker web portal

- Spring Boot and Spring Security own the OIDC Authorization Code login flow and server-side HTTP session.
- Google is the initial OIDC provider, configured through Spring Boot's OAuth2 Client registration.
- The callback is handled by Spring Security at `/login/oauth2/code/google`.
- The backend creates or resolves the WorkAnyTime account using the OIDC issuer + subject pair. Email is profile data, never the stable account key.
- The session cookie is HTTP-only, Secure in production, SameSite=Lax and shared with the portal/API subdomains using the `.workanytime.org` cookie domain.
- The Next.js portal uses a same-origin backend-for-frontend (BFF). The BFF forwards the browser's session cookie server-to-server; provider tokens are never exposed to browser JavaScript.
- Logout is performed by Spring Security and invalidates the server-side session.
- The Next.js NextAuth dependency is retained only for the isolated local-development shortcut; it is not the production identity integration.

### Native worker application

- Native applications must use Authorization Code + PKCE with a public/native client and platform secure storage.
- Never embed a client secret in a mobile binary.
- The existing native starter expects a JWT access token with a configured API issuer and audience. Google OAuth access tokens are opaque and cannot be validated by the current JWT resource-server configuration.
- Google native sign-in therefore requires a future backend token-exchange / first-party API-token flow before it can be enabled for the worker app. Do not send Google ID tokens as API access tokens.
- Other OIDC providers can be used for native API access only when they issue JWT access tokens intended for the WorkAnyTime API and their issuer/audience are configured.

### Authorization

Authentication establishes identity only. Tenant membership, employer roles, worker ownership, hard eligibility rules and all business authorization remain enforced by the Spring Boot API and PostgreSQL. The UI and BFF must not make assignment or credential decisions.

## Consequences and remaining work

- Google web sign-in requires a Google OAuth web client, its client ID/secret, and exact callback registration.
- Production must use HTTPS and set the session cookie domain to `.workanytime.org`.
- The browser session uses the Spring Boot servlet session; production requires a durable/shared session store before horizontal scaling beyond one backend instance.
- Native token exchange, refresh-token rotation/revocation and native end-to-end tests remain future work.
- Add live provider tests for login, logout, expired sessions, revoked users, tenant isolation and session fixation protections.
