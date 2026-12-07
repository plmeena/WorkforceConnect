# ADR 0002: Deterministic Eligibility, AI-Assisted Ranking

- Status: Proposed
- Date: 2026-12-06

## Context
Matching has legal, safety, fairness and trust implications. Model output may be incomplete, biased or non-deterministic.

## Decision
Hard eligibility constraints are deterministic, testable policy rules. AI may assist ranking, explanations, forecasting and schedule suggestions only after eligibility filtering. Assignments remain governed by explicit user actions and configured approval workflows.

## Consequences
- Candidate results include eligibility outcomes and reason codes.
- Track model version and input provenance appropriately.
- Do not use protected or sensitive characteristics as ranking shortcuts.
- Monitor quality, drift and disparate impact.
- Provide override, appeal and audit workflows where appropriate.
