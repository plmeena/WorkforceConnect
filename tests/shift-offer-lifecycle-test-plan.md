# Milestone 5 — Shift offer lifecycle test plan

This is the acceptance-test checklist for the V5 offer and assignment lifecycle. These scenarios still need automated integration coverage against PostgreSQL; the repository has not yet run the Maven build or Flyway migrations.

## Employer offer creation

1. An active OWNER, ADMIN, MANAGER or RECRUITER can offer an OPEN future shift to a worker returned by the matching endpoint.
2. VIEWER and non-members receive 403.
3. A worker who has not opted into marketplace discovery cannot be offered a shift.
4. A worker missing a required skill, below required proficiency, unavailable for any part of the shift, or already assigned to an overlapping shift is rejected.
5. A closed, filled, cancelled, draft or past shift cannot receive a new offer.
6. An offer cannot exceed available capacity after counting unexpired offers and confirmed assignments.
7. A second offer for the same worker and shift is rejected by the unique assignment constraint.
8. An overlapping active assignment for another shift is rejected by the PostgreSQL GiST exclusion constraint.

## Worker response

1. A worker can list only their own offers.
2. A worker cannot read, accept or decline another worker's offer.
3. A pending offer can be accepted once; acceptance copies the demand's time window and confirms the existing assignment row.
4. A pending offer can be declined once; declining creates no confirmed staffing.
5. An expired offer transitions to EXPIRED and cannot be accepted.
6. If another worker fills the last position first, a later acceptance transitions to EXPIRED and cannot exceed headcount.
7. Concurrent acceptances for the final position serialize on the shift-demand row; at most one can confirm.
8. A confirmed assignment continues to participate in the database overlap exclusion constraint.

## Staffing, audit and outbox

1. Staffing summary reports demand headcount, confirmed count, open slots and unexpired pending-offer count.
2. Offer creation and worker acceptance/decline write audit events in the same transaction as the state change.
3. Offer and response events create notification outbox rows in the same transaction.
4. A rollback leaves neither a partial assignment state change nor an orphaned outbox event.
5. No test should assume email, SMS or push delivery; V5 only persists outbox events.

## Operational follow-up

- Run `mvn test` and `mvn verify` with JDK 25 and PostgreSQL.
- Apply Flyway migrations V1–V5 to an empty PostgreSQL database with `btree_gist` available.
- Add automated concurrent-transaction tests for headcount and overlap protection.
- Implement and test an outbox dispatcher with retry, idempotency and dead-letter handling before enabling external notifications.
