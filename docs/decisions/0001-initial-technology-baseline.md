# ADR 0001: Initial Technology Baseline

- Status: Proposed
- Date: 2026-12-06

## Context
The platform needs enterprise APIs, web/mobile experiences, constrained scheduling, AWS deployment and a practical MVP-to-scale path.

## Decision
- Java 25 and Spring Boot for core APIs.
- Spring WebFlux only where non-blocking I/O offers a demonstrated benefit.
- Python for optimization, forecasting and ML.
- React/Next.js for employer web; React Native for worker mobile.
- PostgreSQL as transactional system of record.
- SQS/SNS initially; evaluate MSK/Kafka as needs mature.
- AWS ECS Fargate, S3, managed database, secrets and CloudWatch/OpenTelemetry.
- Terraform and GitHub Actions.

## Consequences
Favor delivery speed and operational simplicity. Pin versions during implementation and preserve domain boundaries and event contracts for future evolution.
