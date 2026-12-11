# ADR 0003: Provider-independent OIDC authentication for web and native clients

- Status: Accepted; provider-neutral browser implementation implemented, with expanded validation coverage in progress
- Date: 2026-12-09

## Context

WorkAnyTime requires open-source authentication without coupling the product to Okta, Google, or another vendor. The same portal serves employer, worker and platform-administrator workspaces, selected by WorkAnyTime roles stored in PostgreSQL.

## Decision

### Browser authentication

- Spring Boot and Spring Security own OIDC Authorization Code login, callback processing and the server-side HTTP session.
- OIDC providers are configured as named registrations under `workforceconnect.security.oidc.providers`. Each registration is discovered from its issuer metadata; provider authorization, token and JWKS endpoints are not hardcoded.
- `OIDC_DEFAULT_REGISTRATION_ID` selects the default registration. The portal uses the matching `WORKFORCECONNECT_OIDC_REGISTRATION_ID` to start login. Provider changes do not change business code.
- The default registration is named `primary`, not after a vendor. It can point to Google, Okta, Keycloak, Microsoft Entra ID, Auth0 or another standards-compliant OIDC issuer.
- Spring Security owns callback handling at `/login/oauth2/code/{registrationId}`.
- WorkAnyTime identifies an external identity by the exact OIDC issuer + subject pair. Email is profile data and is never used to automatically merge accounts.
- The session cookie is HttpOnly, Secure in production, SameSite=Lax and shared with portal/API subdomains through the `.workanytime.org` cookie domain.
- The Next.js portal is a same-origin BFF. It forwards the session cookie and CSRF token server-to-server; provider tokens are not exposed to browser JavaScript.
- Spring Security CSRF protection is enabled for session-authenticated state-changing requests. The BFF obtains a CSRF token and forwards it with mutations and logout.
- Logout invalidates the Spring-managed session.

### API and native clients

- Browser session authentication is separate from API bearer-token validation.
- Optional API JWT validation uses `API_JWT_ISSUER_URI` and `API_JWT_AUDIENCE`; these must describe an issuer that actually issues JWT access tokens for the WorkAnyTime API.
- Native apps use Authorization Code + PKCE with a public client and platform secure storage. Never embed a client secret in a mobile binary.
- Opaque OAuth access tokens and OIDC ID tokens must not be sent as API JWT bearer tokens. If a selected provider does not issue WorkAnyTime-audience JWT access tokens, implement a first-party token exchange before enabling native API access.

### Authorization

Authentication establishes identity only. Employer, worker and platform-admin roles, tenant membership, ownership, hard eligibility rules and business authorization remain enforced by Spring Boot and PostgreSQL. Frontend role selection is never authorization evidence.

## Provider switch and account continuity

Changing the default OIDC issuer is configuration-only from the application-code perspective. However, a provider switch changes the issuer/subject pair. WorkAnyTime must not silently merge accounts based only on matching email addresses. Existing users need an explicit identity-linking or controlled migration process before changing their provider if their existing employer/worker data must remain attached to the same internal account.

## Consequences and remaining work

- A provider registration needs its issuer URI, client ID, client secret and scopes; secrets remain backend-only.
- Add or remove registrations in configuration and select the desired default registration ID. Register the matching callback URI with each provider.
- Production uses HTTPS, forwarded-header handling and a Secure session cookie scoped to `.workanytime.org`.
- The current session store is the servlet container; use a durable/shared Spring Session store before horizontal scaling.
- The native worker app still needs a first-party API token exchange if its selected provider cannot issue WorkAnyTime API JWTs.
- Add explicit account-linking/migration UX before enabling a multi-provider sign-in experience for existing users.
- Keep live tests for login, logout, expired/revoked sessions, CSRF rejection, provider callback validation, tenant isolation and session fixation protections.
