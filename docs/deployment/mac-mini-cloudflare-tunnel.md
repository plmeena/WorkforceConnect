# Mac mini MVP hosting with Cloudflare Tunnel

This runbook hosts the WorkforceConnect employer portal and Spring Boot API on a private Mac mini while publishing only HTTPS hostnames through Cloudflare Tunnel. The public WorkAnyTime marketing site remains on AWS Amplify.

## Target topology

| Public hostname | Origin on the Mac mini | Purpose |
|---|---|---|
| `https://workanytime.org` | AWS Amplify / CloudFront | Existing marketing site; do not change |
| `https://app.workanytime.org` | `http://127.0.0.1:3000` | Unified WorkAnyTime web application; employer, worker and platform-admin views are selected from authenticated roles |
| `https://api.workanytime.org` | `http://127.0.0.1:8080` | API for native worker clients and approved integrations |

PostgreSQL remains local at `127.0.0.1:5432`. Do not create a public hostname or tunnel route for the database. The Next.js server-side BFF calls the API over loopback using `WORKFORCECONNECT_API_BASE_URL=http://127.0.0.1:8080`. The same web application URL serves employer, worker and platform-admin workspaces. The authenticated identity endpoint returns active roles and tenant memberships for UI routing; backend authorization remains authoritative for every operation.

Cloudflare Tunnel makes outbound connections from the Mac mini; it does not require router port forwarding or a public IP. Tunnel connectivity is not user authentication. Spring Security OIDC and the application's authorization checks remain mandatory.

## 0. Public exposure gate — do not skip

**Do not publish the tunnel until every item below is true.**

- [ ] An OIDC Web client is provisioned, its production callback is registered, and live sign-in has been tested.
- [ ] The employer portal's `WORKFORCECONNECT_LOCAL_AUTH_BYPASS` and `NEXT_PUBLIC_WORKFORCECONNECT_LOCAL_AUTH_BYPASS` are explicitly `false`.
- [ ] Backend is not started with the `local` Spring profile. Use `SPRING_PROFILES_ACTIVE=prod` (or another non-local profile).
- [ ] OIDC issuer, client credentials, registration ID and web base URL are configured on the backend. Session cookies use Secure + HttpOnly + SameSite=Lax and the `.workanytime.org` domain.
- [ ] A real, non-default database password is configured. The database is bound to loopback only.
- [ ] Platform-admin accounts are provisioned intentionally; local assume-role / synthetic local identity is not available in this configuration.
- [ ] Tenant isolation and authorization tests have passed against the non-local security profile.
- [ ] Encrypted backups exist outside this Mac mini and a restore has been tested.
- [ ] No secrets, tunnel credentials, production data or customer personal data are committed to Git.

The repository's `local` Spring profile disables JWT validation and supplies a synthetic identity. It is for isolated development only. Never expose it through a public tunnel. If the OIDC provider is not yet ready, keep the portal private and continue local development; do not substitute the local bypass.

## 1. Prepare the Mac mini

Install and verify:
- Git
- Java 25 (matching `backend/pom.xml`)
- Maven 3.9+
- Node.js 20+ and npm
- Docker Desktop with Docker Compose v2
- Cloudflared

Example Homebrew installs:

```bash
brew install git openjdk@25 maven node cloudflared
```

Install Docker Desktop separately if it is not already installed. Confirm:

```bash
java -version
mvn -version
node --version
npm --version
docker compose version
cloudflared --version
```

Clone/update the repository:

```bash
git clone https://github.com/plmeena/WorkforceConnect.git
cd WorkforceConnect
git pull origin main
chmod +x scripts/ops/*.sh
```

Use Ethernet if possible. Configure macOS not to sleep while the host is powered and on AC power. Keep automatic security updates enabled. A small UPS is recommended.

## 2. Configure private runtime environment

Create a private runtime environment file from the template:

```bash
cp .env.mini.example .env.mini
chmod 600 .env.mini
```

Edit `.env.mini` and replace every placeholder. Do not commit this file.

Required identity settings:
- `OIDC_DEFAULT_REGISTRATION_ID=primary`.
- `OIDC_ISSUER_URI`, `OIDC_CLIENT_ID`, `OIDC_CLIENT_SECRET`, `OIDC_SCOPES`: chosen provider's issuer and confidential web client; backend only.
- Callback URI is `https://api.workanytime.org/login/oauth2/code/primary`.
- `WORKFORCECONNECT_WEB_BASE_URL=https://app.workanytime.org`.
- `SESSION_COOKIE_SECURE=true`.
- `SERVER_SERVLET_SESSION_COOKIE_DOMAIN=.workanytime.org`.
- `WORKFORCECONNECT_API_BASE_URL=http://127.0.0.1:8080` for the portal BFF.
- `WORKFORCECONNECT_PUBLIC_API_URL=https://api.workanytime.org` for the browser login redirect.
- `WORKFORCECONNECT_OIDC_REGISTRATION_ID=primary` (must match backend default registration).
- Both local auth bypass flags must remain `false`.
- `NEXTAUTH_SECRET` remains a unique random secret for the local-only NextAuth shortcut; it is not a production identity-provider secret.

In the chosen identity provider's client configuration, register this exact authorized redirect URI:

`https://api.workanytime.org/login/oauth2/code/primary`

Spring Security handles the OIDC callback and stores the browser session in the `WATSESSION` cookie. The cookie is HttpOnly and shared by the `app` and `api` subdomains. The Next.js BFF forwards it server-side; provider tokens are not exposed to browser JavaScript. Do not configure provider client secrets in Next.js or mobile environment variables.
Database:
- Set a strong unique `DATABASE_PASSWORD`.
- Keep `DATABASE_URL=jdbc:postgresql://127.0.0.1:5432/workforceconnect`.
- Do not reuse the sample development password from Docker Compose.

## 3. Build and start the application

From the repository root:

```bash
./scripts/ops/build-mvp.sh
./scripts/ops/start-mvp.sh
```

The scripts build the backend and employer portal, start PostgreSQL, then launch the API and portal with logs and PID files under the ignored `.run/` directory.

Useful local checks:

```bash
curl -fsS http://127.0.0.1:8080/actuator/health
curl -I http://127.0.0.1:3000
```

Logs:
- `.run/backend.log`
- `.run/employer-portal.log`

Stop app processes:

```bash
./scripts/ops/stop-mvp.sh
```

PostgreSQL remains running in Docker. Stop it separately only when needed:

```bash
docker compose -f infrastructure/docker-compose.yml stop postgres
```

## 4. Create a named Cloudflare Tunnel

In Cloudflare Zero Trust:
1. Open **Networks → Tunnels** (menu labels may vary).
2. Create a **named Cloudflared tunnel**, e.g. `workanytime-mac-mini`.
3. Select macOS and follow Cloudflare's current install/authentication instructions.
4. For a locally managed tunnel, authenticate the CLI and create the tunnel:

```bash
cloudflared tunnel login
cloudflared tunnel create workanytime-mac-mini
cloudflared tunnel list
```

5. Copy `infrastructure/cloudflared/config.yml.example` to `~/.cloudflared/config.yml`.
6. Replace the tunnel UUID and credentials file path with the exact values created on this Mac.
7. Route only the two application hostnames:

```bash
cloudflared tunnel route dns workanytime-mac-mini app.workanytime.org
cloudflared tunnel route dns workanytime-mac-mini api.workanytime.org
```

Do not modify the apex `workanytime.org` or existing `www` records. They remain managed by the existing Amplify setup.

8. Start the tunnel in a terminal for the first validation:

```bash
cloudflared tunnel --config ~/.cloudflared/config.yml run
```

Keep that terminal open during validation. Once confirmed, install cloudflared as a macOS service using Cloudflare's current macOS service instructions, or configure a LaunchDaemon. Do not store a tunnel token or credentials JSON in this repository.

## 5. Validate from outside the home network

With the application and tunnel running, use an iPhone with Wi-Fi disabled (cellular) or another external network:

```bash
curl -I https://app.workanytime.org
curl -i https://api.workanytime.org/actuator/health
```

Then:
- Sign in through the configured OIDC provider at `https://app.workanytime.org` and verify the correct employer, worker or platform-admin view appears for the account's active roles.
- Confirm employer and admin permissions are correct.
- Confirm unauthenticated API calls to protected endpoints return 401/403 and browser write requests from untrusted origins are rejected.
- Confirm a tenant cannot read or mutate another tenant's data.
- Confirm local assume-role endpoints and synthetic local identity cannot be used.
- Confirm database port 5432 is not reachable from the internet.
- Confirm the existing marketing site still works at `https://workanytime.org`.

The API health endpoint is intentionally public for uptime checks; it must not expose sensitive environment/configuration data. Browser business API requests must require the Spring Security session; separately configured native/API clients may use JWT access tokens issued for the WorkAnyTime API. The calendar subscription route `/api/v1/calendar/{token}` is an intentional exception: its high-entropy URL is a bearer credential granting read-only access to that worker's shifts. Treat the URL as a password, do not publish it in logs or tickets, and revoke/regenerate it if disclosed.

## 6. Operations and recovery

- Keep the Mac mini on AC power and Ethernet; disable automatic sleep while hosting.
- Configure Docker Desktop to start at login.
- Configure backend, portal and tunnel services to restart after a crash/reboot. The supplied scripts are manual process starters, not yet a managed launchd deployment.
- Monitor logs and disk space. Rotate logs before they grow excessively.
- Back up PostgreSQL to encrypted off-device storage on a schedule; test restore.
- Apply macOS, Docker, Java, Node and application security updates.
- If the Mac or home internet is offline, the public app will be unavailable. This is an MVP pilot topology, not high availability.
- Do not expose ports 3000, 8080 or 5432 directly through router port forwarding.
- Do not expose database, actuator metrics, debug endpoints, development tools or local admin utilities through the tunnel.

## 7. Cost and scale boundaries

This keeps application compute and PostgreSQL on the Mac mini rather than adding ECS, RDS, NAT Gateway or a load balancer. Cloudflare Tunnel is available on Cloudflare plans, but account-specific Access, WAF and rate-limit features may have separate plan/seat constraints. AWS Amplify usage for the existing marketing site can still incur charges; monitor it separately and keep the AWS budget alert at the desired monthly threshold.

Move to managed hosting when the pilot needs reliable uptime, concurrent load beyond the Mac's capacity, disaster recovery, or formal production/compliance controls. Healthcare workflows require a separate security, privacy and regulatory review before onboarding real patient or workforce health data.

## References

- Provider-neutral OIDC setup: `../security/oidc-provider-setup.md`
- Cloudflare Tunnel: https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/
- Tunnel configuration: https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/configure-tunnels/local-management/configuration-file/
