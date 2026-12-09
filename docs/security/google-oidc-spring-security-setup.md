# Google OIDC with Spring Security

WorkAnyTime uses the open-source Spring Security OAuth2 Client for browser sign-in. Google is the initial identity provider. The Next.js portal does not hold provider tokens; Spring Boot owns the OIDC callback and server-side session.

## 1. Create a Google OAuth web client

In Google Cloud Console:

1. Select or create a Google Cloud project.
2. Configure the OAuth consent screen / Google Auth Platform branding and audience.
3. Create an OAuth client ID of type **Web application**.
4. Add the authorized redirect URI:
   - Local: `http://localhost:8080/login/oauth2/code/google`
   - Production: `https://api.workanytime.org/login/oauth2/code/google`
5. Add the authorized JavaScript origin only if Google Console requires it for the selected consent configuration; the OAuth callback itself is on the API host.
6. Copy the client ID and client secret into the backend environment. Never put the client secret in Next.js public variables, the mobile app, or Git.

Google's issuer discovery URL is `https://accounts.google.com`; Spring Security obtains authorization, token and JWKS endpoints from OIDC discovery.

## 2. Configure the backend

Set these environment variables on the Spring Boot process:

```dotenv
GOOGLE_OIDC_CLIENT_ID=<Google web client ID>
GOOGLE_OIDC_CLIENT_SECRET=<Google web client secret>
OIDC_REDIRECT_URI=http://localhost:8080/login/oauth2/code/google
WORKFORCECONNECT_WEB_BASE_URL=http://localhost:3000
SESSION_COOKIE_SECURE=false
```

For the public Mac mini MVP:

```dotenv
GOOGLE_OIDC_CLIENT_ID=<Google web client ID>
GOOGLE_OIDC_CLIENT_SECRET=<Google web client secret>
OIDC_REDIRECT_URI=https://api.workanytime.org/login/oauth2/code/google
WORKFORCECONNECT_WEB_BASE_URL=https://app.workanytime.org
SESSION_COOKIE_SECURE=true
SERVER_SERVLET_SESSION_COOKIE_DOMAIN=.workanytime.org
CORS_ALLOWED_ORIGINS=https://app.workanytime.org
```

Keep secrets in the local environment or a secret manager; do not commit them. Configure the Mac mini backend to use a non-local Spring profile. The `local` profile deliberately bypasses authentication and must never be exposed through Cloudflare Tunnel.

## 3. Configure the portal

Set:

```dotenv
WORKFORCECONNECT_API_BASE_URL=http://localhost:8080
```

Production:

```dotenv
WORKFORCECONNECT_API_BASE_URL=https://api.workanytime.org
```

The portal redirects users to `/oauth2/authorization/google` on the backend. Spring Security handles the callback and creates the `WATSESSION` HttpOnly cookie. The cookie is shared across `app.workanytime.org` and `api.workanytime.org`; the Next.js BFF forwards it to the backend server-side. Browser JavaScript never receives provider tokens or the session cookie value.

## 4. Identity and roles

The API identifies accounts using the stable OIDC `issuer + subject` pair. Email is treated as a profile attribute, not a unique identity key. The existing `GET /api/v1/identity/me` endpoint continues to resolve WorkAnyTime roles from PostgreSQL:

- `PLATFORM_ADMIN`
- `EMPLOYER`
- `WORKER`

The frontend uses these roles to select the correct workspace. Every business API still enforces authorization and tenant isolation on the backend.

## 5. Native worker app and other providers

The native worker starter uses Authorization Code + PKCE and currently expects a JWT access token targeted at the WorkAnyTime API. Google's OAuth access tokens are opaque and Google ID tokens are for client authentication; neither should be treated as an API JWT bearer token. A backend token-exchange / first-party API-token flow is required before Google native sign-in can be enabled.

A different OIDC provider can be used for native API access if it issues JWT access tokens with the correct WorkAnyTime API audience. Configure its issuer and audience using `OIDC_ISSUER_URI` and `OIDC_AUDIENCE`. This optional API JWT configuration is separate from Google web login.

## 6. Production checklist

- Use HTTPS for both app and API hostnames.
- Set `SESSION_COOKIE_SECURE=true` and `SERVER_SERVLET_SESSION_COOKIE_DOMAIN=.workanytime.org`.
- Register only the exact production callback URI.
- Keep Google client credentials on the backend only.
- Keep `SPRING_PROFILES_ACTIVE=local` and both local auth bypass flags disabled on any public host.
- Use a persistent/shared Spring Session store before scaling the backend to multiple instances.
- Add rate limiting, monitoring, backup/recovery and real-provider login/logout tests.
- Enforce MFA for privileged Google accounts through the organization's Google identity policy where available.
- Do not use Google email addresses or frontend role selections as authorization evidence.
