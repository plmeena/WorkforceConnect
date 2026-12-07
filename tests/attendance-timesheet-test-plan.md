# Milestone 6 — Attendance and timesheets acceptance test plan

Automated integration tests still need to be implemented and run against PostgreSQL. This plan defines the expected behavior of migration V6 and its APIs.

## Worker attendance

1. Only the worker assigned to a CONFIRMED shift can clock in.
2. Clock-in is accepted from two hours before shift start through the scheduled shift end; earlier or later requests are rejected.
3. A second clock-in for the same assignment is rejected by the unique attendance-to-assignment constraint.
4. Multiple breaks can be recorded sequentially.
5. At most one break can be open for an attendance record.
6. A break can be marked paid or unpaid; only unpaid break minutes are deducted from worked time.
7. Clock-out is rejected while a break is active and is accepted only after clock-in.
8. Clock-out marks the shift assignment COMPLETED and calculates elapsed minutes less unpaid breaks.

## Timesheet submission and review

1. Only the owning worker can submit the timesheet.
2. Only CLOCKED_OUT or REJECTED timesheets can be submitted.
3. Submission queues a notification outbox event and writes an audit event transactionally.
4. Only OWNER, ADMIN or MANAGER can approve/reject; VIEWER and RECRUITER cannot.
5. A timesheet from another tenant cannot be reviewed.
6. A worker can correct clock-in/out instants only while the timesheet is REJECTED, then resubmit; previous review metadata is cleared.
7. Approved timesheets cannot be edited or resubmitted.
8. Worker/assignment mismatch and cross-tenant assignment references are rejected by database constraints.

## Overtime and payroll export

1. A new tenant defaults to 40 weekly hours and 1.5x overtime multiplier.
2. OWNER/ADMIN can configure a weekly threshold from 1 to 168 hours and multiplier from 1.0x to 5.0x.
3. Approval computes regular and overtime minutes using the worker's local Monday–Sunday workweek.
4. Concurrent approvals serialize on the tenant timekeeping-policy row so the weekly threshold calculation cannot race within that tenant.
5. Regular/overtime pay uses the shift's stored hourly rate and currency.
6. Payroll CSV includes APPROVED records only, with worker, shift, time, regular/overtime minutes and pay columns.
7. Payroll export rejects invalid or greater-than-three-month date ranges and requires OWNER/ADMIN.
8. CSV values containing commas, quotes or newlines are escaped correctly.

## Compliance and operational boundaries

- Current overtime is allocated in approval order. Recalculate/reconcile if approvals are processed out of chronological order.
- The current engine does not implement daily overtime, jurisdiction-specific break requirements, premium pay, tip credits, tax withholding, pay-period rules or payroll disbursement.
- Before production payroll use, add jurisdiction-aware wage rules, immutable correction/reversal records, payroll-provider integration and legal review.
- Run Flyway migrations V1–V6 on PostgreSQL with btree_gist available, then run the Maven build and automated integration tests.
