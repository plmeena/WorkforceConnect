# WorkAnyTime public website

This is the customer-facing, statically exported marketing site for **WorkAnyTime**, powered by the WorkforceConnect platform. It is intentionally separate from the authenticated employer portal and worker mobile app.

## Local development

Requires Node.js 22 or later.

```bash
cd frontend/marketing-site
npm install
npm run dev
```

Open http://localhost:3000.

## Build

```bash
npm run build
```

Next.js exports a static site into `out/` (`output: "export"`). The output can be hosted on AWS Amplify Hosting, S3 + CloudFront, or another static hosting provider.

## Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `NEXT_PUBLIC_EMPLOYER_PORTAL_URL` | `https://app.workanytime.org` | Employer sign-in destination |
| `NEXT_PUBLIC_WORKER_APP_URL` | `https://worker.workanytime.org` | Worker experience destination |

These are public URLs, not secrets. Set them to deployed destinations before launch. Until those subdomains are deployed, the CTAs are placeholders and should not be advertised as live services.

## Production hosting recommendation

Use AWS Amplify Hosting for the static export initially. Connect the GitHub repository and set the app root to `frontend/marketing-site`.

- Build command: `npm ci && npm run build`
- Output directory: `out`
- Node version: 22
- Custom domain: `workanytime.org` and `www.workanytime.org`

Amplify supplies the exact DNS verification and target records after the custom domain is added. Add those values in Cloudflare; do not guess the target hostname. During certificate/domain validation, keep the records DNS-only (proxy disabled) until Amplify reports the domain as available. Then follow the provider's current recommendation for proxying and caching.

## Deployment boundaries

This app only deploys the public marketing site. It does not deploy the employer portal, APIs or worker application, create AWS resources, configure Cloudflare DNS, or provision Okta. Those components require separate hosting targets, secrets, callback URLs and health checks.
