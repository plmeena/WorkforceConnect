# Okta identity-provider setup

This guide configures WorkforceConnect with Okta for employer web sign-in, worker native sign-in and API access-token validation.

## 1. Okta prerequisites

Use an Okta organization with **API Access Management** enabled so you can create a custom authorization server. The examples below use the default custom authorization server:

- Issuer: `https://{yourOktaDomain}/oauth2/default`
- API audience: `api://default`

Replace `{yourOktaDomain}` with the exact Okta domain shown in your Admin Console. If your organization uses a custom authorization server or custom audience, use those exact values consistently in every app and the backend.

Do not use the Okta organization authorization server issuer (`https://{yourOktaDomain}`) for this API. WorkforceConnect validates access-token audience and requires an access token intended for its API.

## 2. Configure the authorization server

In the Okta Admin Console:

1. Open **Security → API → Authorization Servers**.
2. Select the `default` authorization server, or create a dedicated authorization server for WorkforceConnect.
3. Set/confirm the audience as `api://default` (or your chosen API audience).
4. Confirm the issuer URL. It must end in `/oauth2/default` for the default server.
5. Define access policies and rules that allow the WorkforceConnect web and native clients to obtain access tokens for the API.
6. Keep token lifetimes appropriate to your security policy. Do not put sensitive workforce data in ID-token profile claims.

The API checks the token signature, issuer, standard time claims and exact configured audience. Authorization-server policies should also constrain which clients and users can obtain tokens.

## 3. Create the employer web client

Create an **OIDC Web Application** integration in Okta.

- Sign-in method: OIDC
- Application type: Web Application
- Grant type: Authorization Code (PKCE is used by the OIDC client)
- Client authentication: client secret
- Sign-in redirect URI for local development: `http://localhost:3000/api/auth/callback/workforceconnect`
- Sign-in redirect URI for production: `https://{your-portal-domain}/api/auth/callback/workforceconnect`
- Sign-out redirect URI: use the portal's approved post-logout URL if/when provider logout is enabled.

Assign only the appropriate users/groups to the application. Copy the client ID and client secret into the server-side deployment secret store.

Configure `frontend/employer-portal/.env.local` from `.env.example`:

```dotenv
NEXTAUTH_URL=http://localhost:3000
NEXTAUTH_SECRET=<generate-a-long-random-secret>
OIDC_ISSUER_URL=https://{yourOktaDomain}/oauth2/default
OIDC_CLIENT_ID=<web-client-id>
OIDC_CLIENT_SECRET=<web-client-secret>
OIDC_AUDIENCE=api://default
WORKFORCECONNECT_API_BASE_URL=http://localhost:8080
```

The callback path is determined by the provider ID `workforceconnect` in the NextAuth configuration. Never commit `.env.local`, client secrets or production credentials.

## 4. Create the worker mobile client

Create a separate **OIDC Native Application** integration.

- Application type: Native Application
- Grant type: Authorization Code
- Require PKCE (S256)
- Client authentication: None / public client
- Do not create or distribute a client secret.
- Add the exact custom-scheme redirect URI produced by the Expo app's `AuthSession.makeRedirectUri({ scheme: "workforceconnect" })` configuration. The URI must match exactly on both sides.
- Assign the intended worker population and apply appropriate sign-on policies.

Configure `frontend/worker-mobile/.env` from its `.env.example`:

```dotenv
EXPO_PUBLIC_OIDC_ISSUER=https://{yourOktaDomain}/oauth2/default
EXPO_PUBLIC_OIDC_CLIENT_ID=<native-client-id>
EXPO_PUBLIC_OIDC_AUDIENCE=api://default
EXPO_PUBLIC_API_BASE_URL=http://localhost:8080
```

Expo public variables are bundled into the app; they must contain only public configuration such as issuer, client ID and API URL. Never add a client secret. The app stores its access token in platform secure storage. Refresh-token rotation and remote token revocation are not yet implemented in the mobile starter.

## 5. Configure the backend

Set these server-side environment variables:

```bash
OIDC_ISSUER_URI="https://{yourOktaDomain}/oauth2/default"
OIDC_AUDIENCE="api://default"
```

For ECS/Fargate, inject them through task-definition environment/secrets configuration. The issuer and audience are not secrets; database passwords and other credentials must be stored in AWS Secrets Manager or an equivalent secret manager.

The Spring Security resource server validates JWT signature using Okta's published JWKS, issuer, expiration/not-before timestamps and audience. A token with a valid signature but the wrong audience is rejected. Do not disable audience validation to make a client work; correct the authorization-server audience and app configuration instead.

## 6. Local verification checklist

1. Start the backend with `OIDC_ISSUER_URI` and `OIDC_AUDIENCE` configured.
2. Start the employer portal with its web-client settings and visit `http://localhost:3000`.
3. Confirm Okta redirects back to `/api/auth/callback/workforceconnect` and the portal session is established.
4. Start the Expo app with the native-client settings and test sign-in on a development build/device.
5. Confirm the app returns to the configured `workforceconnect` URI and stores the access token using SecureStore.
6. Call `GET /api/v1/identity/me` with an access token issued by the WorkforceConnect custom authorization server.
7. Confirm the API rejects a token from a different issuer or with a different `aud` claim.
8. Confirm tenant membership and role checks still restrict tenant-scoped operations; successful authentication alone does not grant tenant access.

## 7. Production hardening

- Use separate Okta apps and credentials for development, staging and production.
- Use a dedicated authorization server/audience for WorkforceConnect in production where appropriate.
- Apply MFA and adaptive sign-on policies to employer administrators and privileged roles.
- Use least-privilege Okta group assignments and review app assignments regularly.
- Store web client secrets in a managed secret store; rotate them using a controlled deployment.
- Register only exact HTTPS production callback URLs and the exact native redirect URI; remove obsolete redirect URIs.
- Monitor Okta System Log events, authentication failures, suspicious sign-in activity and client-secret changes.
- Establish a tested account recovery and emergency administrator process.
- Do not treat Okta groups as a replacement for WorkforceConnect tenant membership/role authorization.
- Before production, add end-to-end tests for login, logout, expired sessions, revoked users, tenant isolation and audience rejection.

## Current implementation boundaries

The employer portal already has generic OIDC Authorization Code + PKCE using issuer discovery, server-side session cookies and a backend-for-frontend proxy. The worker app already uses OIDC discovery, Authorization Code + PKCE and SecureStore. The API now validates issuer and audience. Okta tenant provisioning, app creation, user/group assignment, production secrets, and live sign-in tests require access to your Okta Admin Console and deployment environment.
