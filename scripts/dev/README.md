# macOS development setup

This bootstrap supports the WorkforceConnect Java 25/Spring Boot API, Next.js employer portal, Expo worker app, PostgreSQL and Google OIDC development configuration.

## Requirements

- macOS 13 or later (Apple Silicon or Intel)
- Git checkout of this repository
- Xcode Command Line Tools
- Homebrew
- Java 25 and Maven
- Node.js 22 and npm
- Docker Desktop
- Optional Google Cloud project and OAuth Web client for hosted browser sign-in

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

## Google OIDC configuration

The script copies example files only when the target does not already exist:

- `frontend/employer-portal/.env.local`
- `frontend/worker-mobile/.env`
- `backend/.env`

It never overwrites an existing local environment file and does not create Google OAuth clients or credentials.

For hosted browser sign-in, create a Google OAuth client of type **Web application** and register the exact callback URI `http://localhost:8080/login/oauth2/code/google`. Keep the client ID and secret in `backend/.env` only; Spring Boot handles the OIDC callback and session. See [Google OIDC with Spring Security](../../docs/security/google-oidc-spring-security-setup.md).

For everyday local development, no Google account/client is required: use the explicit local profile and local portal bypass described below. The worker native app currently needs a provider that issues JWT API access tokens; Google native sign-in awaits the backend token-exchange implementation.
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
export DATABASE_URL="jdbc:postgresql://localhost:5432/workforceconnect"
export DATABASE_USERNAME="workforceconnect"
export DATABASE_PASSWORD="workforceconnect"
export CORS_ALLOWED_ORIGINS="http://localhost:3000"
cd backend
mvn spring-boot:run
```

The API starts at `http://localhost:8080`. Flyway runs the database migrations on startup. The API uses the Spring Security browser session for portal requests. Optional bearer-token validation is enabled only when a separate JWT issuer/audience is configured for native/API clients.

### 3. Start employer portal

In a new terminal:

```bash
cd frontend/employer-portal
npm run dev
```

Open `http://localhost:3000`. Ensure `WORKFORCECONNECT_API_BASE_URL` is configured in `.env.local`. Google client credentials belong only in the backend environment; Next.js does not manage provider tokens.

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


## Git and GitHub setup

Git is included with Xcode Command Line Tools. Verify it is available:

\`\`\`bash
git --version
xcode-select --install
\`\`\`

Set your commit identity (use the name and email associated with your GitHub account):

\`\`\`bash
git config --global user.name "Your Name"
git config --global user.email "you@example.com"
git config --global init.defaultBranch main
git config --global pull.ff only
git config --global fetch.prune true
\`\`\`

Check with \`git config --global --list\`. If you use multiple Git identities, configure name/email per repository instead.

### Authenticate with GitHub

Recommended: GitHub CLI with browser-based authentication:

\`\`\`bash
brew install gh
gh auth login
gh auth status
git remote -v
\`\`\`

Choose **GitHub.com**, **HTTPS** (or SSH if you have configured a key), and browser authentication.

For SSH instead, create a key and add its public key to GitHub under **Settings → SSH and GPG keys**:

\`\`\`bash
ssh-keygen -t ed25519 -C "you@example.com"
eval "$(ssh-agent -s)"
ssh-add --apple-use-keychain ~/.ssh/id_ed25519
pbcopy < ~/.ssh/id_ed25519.pub
ssh -T git@github.com
\`\`\`

Never share or commit the private key. To switch this repository to SSH after adding the key:

\`\`\`bash
git remote set-url origin git@github.com:plmeena/WorkforceConnect.git
\`\`\`

### Everyday repository workflow

\`\`\`bash
git status
git switch -c feature/your-change
# edit and test
git add .
git diff --cached
git commit -m "Describe the change"
git push -u origin feature/your-change
\`\`\`

Open a pull request on GitHub, review CI checks, and merge only after required checks pass. Never commit \`.env\` files, credentials, local databases, build output or personal data. Review staged changes before every commit.

## Visual Studio Code setup

Install Visual Studio Code using Homebrew:

\`\`\`bash
brew install --cask visual-studio-code
\`\`\`

Or use [the official Visual Studio Code download page](https://code.visualstudio.com/). Open the repository root:

\`\`\`bash
code .
\`\`\`

If \`code\` is not found, open VS Code, press \`Cmd+Shift+P\`, run **Shell Command: Install 'code' command in PATH**, then restart Terminal.

### Recommended extensions

Install from Extensions (\`Cmd+Shift+X\`) or the command line:

\`\`\`bash
code --install-extension vscjava.vscode-java-pack
code --install-extension vmware.vscode-spring-boot
code --install-extension redhat.vscode-yaml
code --install-extension esbenp.prettier-vscode
code --install-extension dbaeumer.vscode-eslint
code --install-extension ms-azuretools.vscode-docker
code --install-extension eamodio.gitlens
code --install-extension ms-python.python
code --install-extension ms-python.vscode-pylance
code --install-extension yzhang.markdown-all-in-one
\`\`\`

These cover Java/Maven/Spring, TypeScript formatting and linting, Docker, Python, YAML and Markdown. Install extensions from the official Marketplace and review publisher trust.

### Configure Java 25

Confirm the JDK selected by your shell:

\`\`\`bash
java -version
/usr/libexec/java_home -V
\`\`\`

If VS Code does not detect Java 25, open Settings (\`Cmd+,\`), search for **Java: Configure Runtime**, and select the installed JDK 25. You can also set this in your shell profile:

\`\`\`bash
export JAVA_HOME="$(brew --prefix openjdk@25)"
export PATH="$JAVA_HOME/bin:$PATH"
\`\`\`

Restart VS Code after changing the shell profile. Open the repository root and allow the Java language server to import the Maven project before debugging.

### Optional workspace settings

Create \`.vscode/settings.json\` at the repository root if you want these settings:

\`\`\`json
{
  "editor.formatOnSave": true,
  "editor.codeActionsOnSave": {
    "source.fixAll.eslint": "explicit"
  },
  "files.insertFinalNewline": true,
  "files.trimTrailingWhitespace": true,
  "java.configuration.updateBuildConfiguration": "automatic",
  "java.configuration.runtimes": [
    {
      "name": "JavaSE-25",
      "path": "\${env:JAVA_HOME}",
      "default": true
    }
  ],
  "files.exclude": {
    "**/node_modules": true,
    "**/target": true,
    "**/.next": true
  }
}
\`\`\`

The Java runtime path assumes \`JAVA_HOME\` points to JDK 25. Treat workspace settings as optional; do not commit personal preferences unless the team agrees to maintain them.

### Integrated terminal and Source Control

Open the integrated terminal with \`Ctrl+\`\` (Control + backtick). Use separate terminal tabs for PostgreSQL, backend, employer portal and Expo so logs remain visible. Use the Source Control view to inspect diffs, stage selected files and commit. Do not stage environment files or secrets.

## Local development without an external identity provider

For a local-only workflow, the backend and employer portal can run with a synthetic developer identity. No Google Cloud OAuth client or client secret is needed for these two components.

1. In `backend`, start the API using the explicit local profile:

   ```bash
   cd backend
   SPRING_PROFILES_ACTIVE=local mvn spring-boot:run
   ```

2. In `frontend/employer-portal/.env.local`, set both flags to `true` and keep a local NextAuth secret:

   ```dotenv
   WORKFORCECONNECT_LOCAL_AUTH_BYPASS=true
   NEXT_PUBLIC_WORKFORCECONNECT_LOCAL_AUTH_BYPASS=true
   NEXTAUTH_URL=http://localhost:3000
   NEXTAUTH_SECRET=replace-with-a-long-random-local-secret
   WORKFORCECONNECT_API_BASE_URL=http://localhost:8080
   ```

   Generate a secret with `openssl rand -base64 32`. Restart the Next.js development server after changing environment variables.

3. Start the portal:

   ```bash
   cd frontend/employer-portal
   npm run dev
   ```

4. Open `http://localhost:3000` and choose **Continue as local developer**.

The backend and portal use the fixed synthetic identity `local-dev-user`. The first tenant created under this identity is owned by that user. Tenant membership and role checks remain active; this is not a tenant authorization bypass.

**Security boundary:** the backend bypass is activated only by `SPRING_PROFILES_ACTIVE=local`. The portal bypass requires both environment flags and is blocked when `NODE_ENV=production`. Never expose this mode to a network, shared development environment, staging or production. Do not commit `.env.local`. The worker mobile app still requires a native OIDC provider that issues JWT API access tokens; this local shortcut currently covers the backend and employer web portal only.

To use hosted Google sign-in, unset `SPRING_PROFILES_ACTIVE`, configure the Google web client credentials and exact callback URI in the backend environment, and set both portal bypass flags to `false` (or remove them), then restart the API and portal.

## Troubleshooting

- **Java not found / wrong Java:** confirm `java -version` reports 25. On Apple Silicon Homebrew normally uses `/opt/homebrew`; Intel normally uses `/usr/local`. Restart Terminal after installing Java.
- **Docker daemon unavailable:** open Docker Desktop and wait for it to finish starting.
- **Port already in use:** stop the other process using 5432, 8080 or 3000, or adjust local configuration.
- **Google redirect mismatch:** confirm the exact callback URI `http://localhost:8080/login/oauth2/code/google` is registered for the Google Web client and matches `OIDC_REDIRECT_URI`.
- **Google invalid client:** verify `GOOGLE_OIDC_CLIENT_ID` and `GOOGLE_OIDC_CLIENT_SECRET` are set on the backend only.
- **Mobile cannot reach API:** physical devices cannot use the Mac's `localhost`; use the Mac's LAN IP and check firewall/network access.

The script is idempotent for local env files: it does not overwrite files that already exist. It installs software only when explicitly run with `--install`. It does not change macOS security settings, install Xcode itself, provision Google OAuth clients, create AWS resources or deploy the application.
