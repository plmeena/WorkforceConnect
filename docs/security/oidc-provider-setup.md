# Provider-neutral OIDC setup with Spring Security

WorkAnyTime uses Spring Security OAuth2 Client (open source) for browser authentication. Spring Boot owns provider discovery, Authorization Code login, callback validation and the server-side session. The Next.js portal knows only the configured registration ID; it does not implement provider-specific flows or hold provider tokens.

## Provider configuration

The default registration is named `primary`. Configure the issuer and confidential web-client credentials on the backend:

```dotenv
OIDC_DEFAULT_REGISTRATION_ID=primary
OIDC_ISSUER_URI=https://accounts.google.com
OIDC_CLIENT_ID=<web-client-id>
OIDC_CLIENT_SECRET=<web-client-secret>
OIDC_CLIENT_NAME=WorkAnyTime Sign-in
OIDC_CLIENT_AUTH_METHOD=client_secret_basic
OIDC_SCOPES=openid,profile,email
WORKFORCECONNECT_WEB_BASE_URL=http://localhost:3000
```

This example uses Google's issuer, but the same application code supports any standards-compliant OIDC issuer with discovery metadata and a compatible confidential Authorization Code client. To switch providers, change only `OIDC_ISSUER_URI`, `OIDC_CLIENT_ID`, `OIDC_CLIENT_SECRET` (and the display label); keep `OIDC_DEFAULT_REGISTRATION_ID=primary` and the portal registration ID unchanged. For example, replace those values with the issuer and web-client values from Okta, Keycloak, Microsoft Entra ID or Auth0. Do not use a provider-specific authorization/token endpoint; use the issuer URI published by the provider. No Java code or business logic changes are required.

The backend resolves OIDC discovery metadata to obtain authorization, token, user-info and JWKS endpoints. It validates the OIDC response through Spring Security. Provider client secrets must remain in the backend environment or secret manager; never put them in Next.js public variables, a mobile app, or Git.

## Callback URI

The callback pattern is:

```text
{public-api-base}/login/oauth2/code/{registration-id}
```

With registration ID `primary`:

- Local: `http://localhost:8080/login/oauth2/code/primary`
- Production: `https://api.workanytime.org/login/oauth2/code/primary`

Register the exact callback URI with the identity provider. The backend uses forwarded headers so the public HTTPS callback is reconstructed correctly behind Cloudflare Tunnel.

## Backend and portal settings

Backend:

```dotenv
OIDC_DEFAULT_REGISTRATION_ID=primary
OIDC_ISSUER_URI=<provider-issuer-uri>
OIDC_CLIENT_ID=<confidential-web-client-id>
OIDC_CLIENT_SECRET=<confidential-web-client-secret>
OIDC_CLIENT_AUTH_METHOD=client_secret_basic
OIDC_SCOPES=openid,profile,email
WORKFORCECONNECT_WEB_BASE_URL=https://app.workanytime.org
SESSION_COOKIE_SECURE=true
SERVER_SERVLET_SESSION_COOKIE_DOMAIN=.workanytime.org
CORS_ALLOWED_ORIGINS=https://app.workanytime.org
```

Portal:

```dotenv
WORKFORCECONNECT_API_BASE_URL=http://127.0.0.1:8080
WORKFORCECONNECT_PUBLIC_API_URL=https://api.workanytime.org
WORKFORCECONNECT_OIDC_REGISTRATION_ID=primary
```

The portal registration ID must match the backend's `OIDC_DEFAULT_REGISTRATION_ID`. The portal button label is display-only and can be set with `NEXT_PUBLIC_WORKFORCECONNECT_OIDC_PROVIDER_LABEL`; it does not select or validate a provider. The BFF forwards the HttpOnly session cookie and CSRF header server-to-server. Provider tokens are never exposed to browser JavaScript.

## Supporting more than one provider

The backend binds a map of provider registrations from `workforceconnect.security.oidc.providers`. To enable a second provider, add another entry in `backend/src/main/resources/application.yml` and provide its secrets through environment variables. For example:

```yaml
workforceconnect:
  security:
    oidc:
      default-registration-id: ${OIDC_DEFAULT_REGISTRATION_ID:primary}
      providers:
        primary:
          issuer-uri: ${OIDC_ISSUER_URI:}
          client-id: ${OIDC_CLIENT_ID:}
          client-secret: ${OIDC_CLIENT_SECRET:}
          client-name: ${OIDC_CLIENT_NAME:Primary sign-in}
          scopes: ${OIDC_SCOPES:openid,profile,email}
        corporate:
          issuer-uri: ${OIDC_CORPORATE_ISSUER_URI:}
          client-id: ${OIDC_CORPORATE_CLIENT_ID:}
          client-secret: ${OIDC_CORPORATE_CLIENT_SECRET:}
          client-name: Corporate sign-in
          scopes: ${OIDC_CORPORATE_SCOPES:openid,profile,email}
```

Only add a registration when all its issuer/client settings are supplied. Set `OIDC_DEFAULT_REGISTRATION_ID=corporate` and `WORKFORCECONNECT_OIDC_REGISTRATION_ID=corporate` to make it the default. Register the corresponding callback `/login/oauth2/code/corporate` with that provider. No Java or frontend business-logic changes are needed.

## Identity, account continuity and authorization

WorkAnyTime identifies an external account by the exact OIDC `issuer + subject` pair. Email is profile data, not a trusted account-linking key. The app never automatically merges accounts because two providers return the same email.

A provider switch changes the issuer/subject pair. Before switching an existing live user base, implement an explicit account-linking or controlled migration process so existing employer memberships, worker profiles and audit history remain attached to the same internal WorkAnyTime user. Do not delete or recreate user rows as a shortcut.

WorkAnyTime roles remain in PostgreSQL:

- `PLATFORM_ADMIN`
- `EMPLOYER`
- `WORKER`

Authentication proves identity; Spring Boot continues to enforce tenant isolation and all business authorization.

## Native worker app and API JWTs

Browser OIDC sessions and API bearer tokens are separate. Optional API JWT validation uses `API_JWT_ISSUER_URI` and `API_JWT_AUDIENCE`; configure these only when the issuer actually issues JWT access tokens for the WorkAnyTime API.

Native clients must use Authorization Code + PKCE and secure platform storage. Opaque OAuth access tokens and OIDC ID tokens must not be used as API JWT bearer tokens. If a provider does not issue WorkAnyTime-audience JWT access tokens, implement a first-party API token exchange before enabling native API access. Never embed a client secret in the mobile binary.

## Production checklist

- Use HTTPS for portal and API hostnames.
- Set `SESSION_COOKIE_SECURE=true` and `SERVER_SERVLET_SESSION_COOKIE_DOMAIN=.workanytime.org`.
- Keep provider secrets on the backend only.
- Configure the same registration ID in the portal and backend; provider brand names must never be used as application logic or role identifiers.
- Before changing issuers for existing users, plan account linking/migration because the external issuer + subject pair changes.
- Keep the local Spring profile and both local auth bypass flags disabled on any public host.
- Use a durable/shared Spring Session store before horizontally scaling the backend.
- Keep CSRF protection enabled for all session-authenticated state-changing requests.
- Test login, logout, callback validation, expired/revoked sessions, CSRF rejection and tenant isolation with each configured provider.
