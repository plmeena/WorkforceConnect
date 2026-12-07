# ADR 0003: OIDC authentication for web and native clients

- Status: Accepted as the initial authentication integration pattern
- Date: 2026-12-07

## Context

The first responsive web vertical slice used a manually pasted bearer token. That was suitable only as a temporary developer bridge and was not an acceptable production sign-in experience. The worker application is a native public client and must not embed a client secret.

## Decision

### Employer web portal

- Use OIDC Authorization Code flow with PKCE and state validation through a server-side NextAuth OIDC provider.
- Keep the confidential web client secret and API base URL on the server.
- Store the session in an encrypted, HTTP-only, same-site cookie.
- Keep provider access tokens out of browser JavaScript.
- Route web API calls through a same-origin backend-for-frontend (BFF), which attaches the bearer token server-side.
- Reject cross-origin state-changing BFF requests and disable caching for authenticated API responses.

### Worker mobile app

- Register a separate OIDC public/native client.
- Use Authorization Code + PKCE with the native redirect URI.
- Store access tokens in platform secure storage.
- Never ship a client secret in the app binary.

### Authorization

Authentication establishes identity only. Tenant membership, employer roles, worker ownership, hard eligibility rules and all business authorization remain enforced by the Spring Boot API. The UI and BFF must not make assignment or credential decisions.

## Consequences and remaining work

- The OIDC issuer and client configuration are deployment-specific; no identity provider is hard-coded.
- The current web BFF rejects expired access tokens and requires sign-in again; provider-specific refresh-token rotation is not implemented.
- Native refresh-token rotation and revocation remain to be implemented according to the selected provider's native-client policy.
- Production deployment still requires HTTPS, managed secrets, callback URI registration, rate limiting, security review and real-provider end-to-end tests.
- Browser tests mock an unauthenticated session; they do not prove real identity-provider interoperability.
