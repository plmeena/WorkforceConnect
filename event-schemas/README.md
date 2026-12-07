# Event Schemas

Version asynchronous event contracts here. Initial candidates:
- employer.location.created.v1
- worker.profile.updated.v1
- worker.availability.changed.v1
- demand.shift_published.v1
- matching.recommendations_generated.v1
- shift.offer_sent.v1
- shift.offer_accepted.v1
- shift.assignment_confirmed.v1
- shift.cancelled.v1
- attendance.recorded.v1

Include event ID, tenant ID, aggregate ID, occurred-at timestamp, correlation ID and schema version. Define compatibility rules; consumers must be idempotent.
