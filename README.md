# WorkAnyTime

**WorkAnyTime is the brand. WorkforceConnect is the product platform.**

WorkAnyTime (WAT), powered by WorkforceConnect, connects organizations that need hourly coverage with people who have the skills, qualifications and availability to fill shifts. Use the public brand spelling **WorkAnyTime**; use **WAT** only in compact UI contexts. Keep WorkforceConnect as the repository, product platform, API and engineering identity. Initial focus: retail and restaurants. Healthcare expansion requires separate credentialing, privacy and regulatory readiness.

## Product capabilities
- Employer organizations, locations, roles and staffing demand
- Worker profiles, skills, qualifications, preferences and availability
- Eligibility-aware matching, shift offers and acceptance
- Shift lifecycle, attendance, timesheets and notifications
- Multi-tenant APIs, audit trails, dashboards and integrations
- AI-assisted forecasting and scheduling optimization with deterministic policy enforcement

## Initial technology baseline

| Area | Technology |
|---|---|
| Employer web | React, Next.js, TypeScript |
| Worker mobile | React Native, TypeScript |
| Core APIs | Java 25, Spring Boot |
| Reactive workloads | Spring WebFlux where justified |
| Optimization | Python, OR-Tools |
| Data | PostgreSQL; Redis when justified |
| Messaging | AWS SQS/SNS initially; evaluate MSK/Kafka later |
| Cloud | AWS ECS Fargate, S3, API Gateway/ALB |
| Infrastructure | Terraform, Docker |
| Observability | OpenTelemetry, CloudWatch |
| CI/CD | GitHub Actions |

## Repository map
- `frontend/marketing-site/` — public WorkAnyTime website (Next.js static export)
- `frontend/employer-portal/` — Next.js employer and platform-admin portal
- `frontend/worker-mobile/` — Expo/React Native worker app
- `backend/` — domain-oriented Java services
- `ai/` — matching, forecasting and optimization
- `docs/` — product requirements, architecture, APIs and ADRs
- `database/` — schema and migrations
- `event-schemas/` — versioned event contracts
- `infrastructure/` — AWS and Terraform
- `tests/` — integration and end-to-end strategy

## Engineering principles
1. Enforce hard eligibility constraints deterministically; AI cannot bypass them.
2. Keep employee-owned workforce scheduling distinct from external marketplace labor.
3. Use tenant isolation, least privilege, audit trails and privacy-by-design.
4. Version APIs and events; use idempotent consumers and transactional outbox.
5. Use synthetic data outside production; never commit secrets or personal data.

## Local development

- [macOS development environment setup](scripts/dev/README.md) — bootstrap Java 25, Node.js, Docker, PostgreSQL, Git/GitHub, VS Code and local provider-neutral OIDC configuration.
- [Public WorkAnyTime website](frontend/marketing-site/README.md) — local development and static build.
- [Public website deployment guide](docs/deployment/workanytime-public-site.md) — AWS Amplify Hosting and Cloudflare custom-domain steps.

## Mac mini MVP hosting

- [Mac mini + Cloudflare Tunnel runbook](docs/deployment/mac-mini-cloudflare-tunnel.md) — secure public access to the employer portal and API while keeping PostgreSQL private.
- [MVP operations scripts](scripts/ops/README.md) — build, start and stop the local application services.

## Brand

- [WorkAnyTime brand guidelines](docs/brand/workanytime-brand-guidelines.md) — customer-facing naming, WAT abbreviation and domain plan.

## Start here
1. [Product overview](docs/requirements/product-overview.md)
2. [Architecture](docs/architecture/overview.md)
3. [OpenAPI starter](docs/api/openapi.yaml)
4. [Delivery plan](docs/roadmap/initial-delivery-plan.md)
5. [Contribution guide](CONTRIBUTING.md)

**Status:** Backend vertical slices through notifications/integrations are implemented. The public WorkAnyTime marketing site is a separate Next.js static-export app. The employer/worker portal, server-side OIDC/BFF integration, staffing snapshot, initial shift calendar, Expo worker mobile starter and Playwright browser tests are committed. The unified web portal uses Spring Security OAuth2 Client with provider-neutral OIDC discovery and a server-side session. Provider registration, issuer, client credentials and scopes are configuration; no provider-specific business logic is required. The native worker app still needs a first-party API token-exchange flow when its identity provider does not issue WorkAnyTime API JWTs. No license has been selected; all rights reserved by default.
