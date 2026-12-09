# WorkAnyTime public website deployment

## Scope

The public marketing site lives at `frontend/marketing-site` and builds to a static `out/` directory. It is separate from the employer portal, worker app and WorkforceConnect APIs.

## Recommended first deployment: AWS Amplify Hosting

1. In AWS Amplify, create a new app and connect the `plmeena/WorkforceConnect` GitHub repository.
2. Select branch `main`.
3. Set the app root to `frontend/marketing-site`.
4. Set the build command to `npm ci && npm run build` and artifact directory to `out`.
5. Use Node.js 22 for the build environment.
6. Configure the optional public environment variables:
   - `NEXT_PUBLIC_EMPLOYER_PORTAL_URL=https://app.workanytime.org`
   - `NEXT_PUBLIC_WORKER_APP_URL=https://worker.workanytime.org`
7. Deploy and verify the generated Amplify URL before adding the custom domain.

The repository contains a static export configuration; no Next.js server runtime is required for this site.

## Cloudflare custom domain

After the Amplify app is deployed:

1. In Amplify, open **Hosting → Custom domains** and add `workanytime.org` and `www.workanytime.org`.
2. Complete the domain ownership verification. Amplify will show the exact DNS records needed for certificate validation and routing.
3. In Cloudflare, open the `workanytime.org` zone → **DNS → Records**.
4. Add the records exactly as Amplify displays them. Do not substitute an IP address or guess a CloudFront hostname.
5. Keep records DNS-only (grey cloud) while validating the domain and issuing the certificate, unless AWS instructions for the current setup explicitly say otherwise.
6. Wait for Amplify to report the custom domain as available, then verify HTTPS for both hostnames and choose the canonical redirect behavior.
7. Test apex and www, HTTP-to-HTTPS redirection, certificate validity, page assets and mobile layout.

Do not delete existing MX, TXT, SPF, DKIM, DMARC or other unrelated DNS records. Preserve email and domain-verification records.

## Related subdomains are separate deployments

| Hostname | Required deployment |
|---|---|
| `workanytime.org`, `www.workanytime.org` | This static marketing site |
| `app.workanytime.org` | Next.js employer portal, including OIDC/BFF configuration |
| `worker.workanytime.org` | Worker experience deployment |
| `api.workanytime.org` | API ingress / load balancer / API gateway |
| `docs.workanytime.org` | Documentation hosting, if adopted |

Do not point all subdomains at the marketing site. Each hostname needs its own hosting target, TLS and application configuration.

## Go-live checklist

- [ ] Amplify build and deployment succeed from `main`
- [ ] Apex and www custom domains validate and serve HTTPS
- [ ] Canonical redirect is verified
- [ ] Employer and worker CTA URLs point to deployed applications
- [ ] Privacy policy, terms, support contact and legal entity details are reviewed and published before public launch
- [ ] Analytics and consent behavior are reviewed before enabling tracking
- [ ] Accessibility, mobile layout, metadata and link checks are complete
- [ ] Monitoring and rollback procedure are documented

## Security notes

Only public, non-secret URLs belong in `NEXT_PUBLIC_*` variables. Never put API credentials, Okta client secrets, AWS keys or session secrets in the marketing-site build environment.
