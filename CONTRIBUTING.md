# Contributing

## Principles
- Make small, reviewable changes aligned to a domain boundary.
- Keep business rules deterministic, explicit, testable and observable.
- Treat API and event schemas as versioned contracts.
- Add tests for authorization, state transitions and failure paths.
- Never commit credentials, secrets or real personal data.
- Document material architecture decisions as ADRs.

## Workflow
1. Create a branch from `main`.
2. Describe the problem and acceptance criteria in an issue.
3. Implement the smallest end-to-end change.
4. Run relevant unit, integration and contract tests.
5. Update API/event docs and operational notes.
6. Open a pull request with test evidence, risks and rollout notes.

Pin tool versions and publish executable commands as the first runnable services are introduced.
