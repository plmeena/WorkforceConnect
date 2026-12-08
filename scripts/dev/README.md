# macOS development setup

This bootstrap supports the WorkforceConnect Java 25/Spring Boot API, Next.js employer portal, Expo worker app, PostgreSQL and Okta OIDC development configuration.

## Requirements

- macOS 13 or later (Apple Silicon or Intel)
- Git checkout of this repository
- Xcode Command Line Tools
- Homebrew
- Java 25 and Maven
- Node.js 22 and npm
- Docker Desktop
- An Okta organization with a custom authorization server and two OIDC applications (Web and Native)

## One-command setup

From the repository root:

```bash
chmod +x scripts/dev/setup-macos.sh
./scripts/dev/setup-macos.sh --install
```

The `--install` option installs Homebrew if needed, then Java 25, Maven, Node.js 22, Watchman, Python 3.12 and Docker Desktop. Homebrew/Xcode/Docker installation may require administrator approval or a macOS dialog. Reopen Terminal after Xcode tools finish installing, then rerun the script if requested.

Without `--install`, the script validates installed tools and prepares local configuration files. By default it installs npm dependencies for both frontend applications. Use `--no-deps` to skip npm installation.

Start the local PostgreSQL container as part of setup with:

```bash
./scripts/dev/setup-macos.sh --start-db
```

If Docker Desktop is not running, launch it and run the printed Docker Compose command.

## Okta configuration

The script copies example files only when the target does not already exist:

- `frontend/employer-portal/.env.local`
- `frontend/worker-mobile/.env`
- `backend/.env`

It never overwrites an existing local environment file and does not create Okta applications or credentials.

Configure the same custom authorization server issuer and API audience for all clients. For the default Okta authorization server, the usual values are:

- Issuer: `https://{yourOktaDomain}/oauth2/default`
- Audience: `api://default`

Use the Web Application client ID and secret only in the employer portal server environment. Use the Native Application client ID in the mobile app; a native app is a public client and must not have a client secret. Do not commit local env files or paste secrets into source control.

See [Okta identity-provider setup](../../docs/security/okta-identity-provider-setup.md) for redirect URIs, grants, PKCE, issuer/audience and production guidance.

## Start the stack

### 1. Start Docker Desktop and PostgreSQL

```bash
docker compose -f infrastructure/docker-compose.yml up -d postgres
docker compose -f infrastructure/docker-compose.yml ps
```

Database defaults are local-only: database `workforceconnect`, user `workforceconnect`, password `workforceconnect`, port `5432`.

### 2. Start the backend

Export the values from `backend/.env` (or configure them in your IDE/run configuration). At minimum:

```bash
export OIDC_ISSUER_URI="https://{yourOktaDomain}/oauth2/default"
export OIDC_AUDIENCE="api://default"
export DATABASE_URL="jdbc:postgresql://localhost:5432/workforceconnect"
export DATABASE_USERNAME="workforceconnect"
export DATABASE_PASSWORD="workforceconnect"
export CORS_ALLOWED_ORIGINS="http://localhost:3000"
cd backend
mvn spring-boot:run
```

The API starts at `http://localhost:8080`. Flyway runs the database migrations on startup. The API requires a valid Okta access token for protected endpoints.

### 3. Start employer portal

In a new terminal:

```bash
cd frontend/employer-portal
npm run dev
```

Open `http://localhost:3000`. Ensure `NEXTAUTH_URL`, `NEXTAUTH_SECRET`, issuer, web client ID/secret, audience and backend URL are configured in `.env.local`.

### 4. Start worker mobile app

In another terminal:

```bash
cd frontend/worker-mobile
npx expo start
```

Use an iOS simulator or a physical device with Expo Go/development build as supported by the project's native dependencies. For a physical device, set `EXPO_PUBLIC_API_BASE_URL` to your Mac's LAN IP (for example `http://192.168.1.20:8080`), not `localhost`. Keep the Mac and phone on a trusted network.

## Useful commands

```bash
# Backend
cd backend && mvn -q test

# Employer portal
cd frontend/employer-portal && npm run build

# Worker mobile type check and web export
cd frontend/worker-mobile && npm run typecheck
cd frontend/worker-mobile && npm run build:web

# Database logs and stop
docker compose -f infrastructure/docker-compose.yml logs -f postgres
docker compose -f infrastructure/docker-compose.yml down
```

## Troubleshooting

- **Java not found / wrong Java:** confirm `java -version` reports 25. On Apple Silicon Homebrew normally uses `/opt/homebrew`; Intel normally uses `/usr/local`. Restart Terminal after installing Java.
- **Docker daemon unavailable:** open Docker Desktop and wait for it to finish starting.
- **Port already in use:** stop the other process using 5432, 8080 or 3000, or adjust local configuration.
- **Okta invalid issuer/audience:** use the custom authorization server issuer (typically ends in `/oauth2/default`) and make `OIDC_AUDIENCE` exactly match the access token's `aud` claim.
- **Okta redirect mismatch:** copy the exact callback/redirect URI from the Okta setup guide into the relevant app integration.
- **Mobile cannot reach API:** physical devices cannot use the Mac's `localhost`; use the Mac's LAN IP and check firewall/network access.

The script is idempotent for local env files: it does not overwrite files that already exist. It installs software only when explicitly run with `--install`. It does not change macOS security settings, install Xcode itself, provision Okta, create AWS resources or deploy the application.
