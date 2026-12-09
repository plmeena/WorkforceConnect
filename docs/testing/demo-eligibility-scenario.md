# Demo eligibility test data

This scenario creates four synthetic worker profiles in the local PostgreSQL database so the employer portal can exercise deterministic matching. It does not create an employer, tenant, location, or shift; create those in the employer portal so the test follows the actual UI workflow.

## 1. Load demo workers

From the repository root, with the local PostgreSQL container running:

```bash
docker compose -f infrastructure/docker-compose.yml exec -T postgres \
  psql -U workforceconnect -d workforceconnect \
  < scripts/dev/seed-demo-workers.sql
```

The script is safe to rerun. It only resets skills and recurring availability belonging to the four synthetic identities under OIDC issuer `urn:workforceconnect:demo`. Do not run this against production or shared environments.

The synthetic users are database fixtures for matching only. They do not have Okta accounts and cannot sign in to the worker mobile app.

## 2. Create the shift in the employer portal

Sign in to the employer portal using local developer authentication. Create or select your organization and an active location in the `America/Chicago` timezone.

Create a shift with these values:

| Field | Value |
|---|---|
| Role title | Restaurant Server |
| Description | Friday dinner service; greet guests, take orders and support table service |
| Date | Any future Friday |
| Start | 4:00 PM |
| End | 10:00 PM |
| Time zone | America/Chicago |
| Headcount | 3 |
| Hourly pay | 18.00 |
| Currency | USD |
| Required skill | SERVER |
| Minimum proficiency | INTERMEDIATE |
| Optional skill | CUSTOMER_SERVICE |
| Optional minimum proficiency | INTERMEDIATE |

Save the demand, then publish it. The matching API only evaluates demands in OPEN status. Use a future Friday because the seeded weekly availability is Friday-specific.

## 3. Expected worker data and matching results

All four demo workers are active and opted into marketplace visibility.

| Worker | SERVER | CUSTOMER_SERVICE | Friday availability | Expected result |
|---|---|---|---|---|
| Ava Garcia | ADVANCED | ADVANCED | 3 PM–11 PM | Eligible |
| Noah Patel | INTERMEDIATE | INTERMEDIATE | 4 PM–10 PM | Eligible |
| Mia Chen | BEGINNER | ADVANCED | 3 PM–11 PM | Excluded: insufficient SERVER proficiency |
| Liam Brooks | EXPERT | INTERMEDIATE | 4 PM–8 PM | Excluded: not available for the full shift |

Expected outcome for the shift above:
- Evaluated workers: 4
- Eligible workers: 2
- Ava and Noah appear in ranked recommendations.
- Mia is excluded by the required-skill proficiency rule.
- Liam is excluded by the full-shift availability rule.
- No offers or assignments are created by matching.

Scores under the current scoring formula should be approximately Ava 97 and Noah 92. Both have one required skill and one matching optional skill; scores are capped at 100.

## 4. Run the test in the UI

1. Open the shift details after publishing.
2. Select **Find matches** / **View matches**.
3. Confirm two eligible candidates are returned.
4. Confirm the exclusion summary includes insufficient proficiency and unavailable-for-full-shift reasons.
5. Send an offer to one candidate only if you want to test the offer lifecycle separately. Matching itself does not assign workers.

## 5. Troubleshooting

- **No candidates:** confirm the shift is OPEN, starts in the future, and uses `America/Chicago`.
- **No eligible workers:** confirm the shift is on Friday and the skill code is `SERVER` with minimum `INTERMEDIATE`.
- **Worker count is zero:** confirm the SQL ran against the same PostgreSQL database used by the backend.
- **Skill missing:** check that Flyway applied V3 and the `SERVER` and `CUSTOMER_SERVICE` skill codes exist.
- **Local auth:** run the backend with `SPRING_PROFILES_ACTIVE=local` and enable both local-auth flags in the employer portal's `.env.local`.

The fixtures use self-declared skills. They demonstrate the current matching behavior; they do not represent verified certifications or proof of work authorization.
