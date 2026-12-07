-- Permit a declined or expired worker to receive a later offer while keeping
-- at most one active offer/assignment for the same worker and shift.
ALTER TABLE shift_assignments DROP CONSTRAINT uq_shift_assignment_worker_demand;
CREATE UNIQUE INDEX uq_shift_assignment_active_worker_demand
    ON shift_assignments(shift_demand_id, worker_id)
    WHERE status IN ('OFFERED', 'RESERVED', 'CONFIRMED');

ALTER TABLE shift_assignments DROP CONSTRAINT shift_assignments_status_check;
ALTER TABLE shift_assignments ADD CONSTRAINT shift_assignments_status_check
    CHECK (status IN ('OFFERED', 'RESERVED', 'CONFIRMED', 'CANCELLED', 'DECLINED', 'COMPLETED', 'EXPIRED'));

ALTER TABLE shift_assignments
    ADD COLUMN offered_by UUID REFERENCES platform_users(id),
    ADD COLUMN offer_expires_at TIMESTAMPTZ,
    ADD COLUMN responded_at TIMESTAMPTZ,
    ADD COLUMN worker_note VARCHAR(500);

ALTER TABLE shift_assignments
    ADD CONSTRAINT ck_shift_offer_expiry
    CHECK (status <> 'OFFERED' OR offer_expires_at IS NOT NULL);

CREATE INDEX ix_shift_assignments_worker_offer
    ON shift_assignments(worker_id, status, offer_expires_at);

CREATE TABLE notification_outbox (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID REFERENCES tenants(id),
    recipient_user_id UUID NOT NULL REFERENCES platform_users(id),
    event_type VARCHAR(100) NOT NULL,
    aggregate_type VARCHAR(100) NOT NULL,
    aggregate_id UUID NOT NULL,
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'PROCESSING', 'SENT', 'FAILED')),
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    available_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    processed_at TIMESTAMPTZ
);
CREATE INDEX ix_notification_outbox_pending
    ON notification_outbox(status, available_at, created_at)
    WHERE status IN ('PENDING', 'FAILED');

CREATE INDEX ix_audit_events_tenant_action_time
    ON audit_events(tenant_id, action, occurred_at DESC);
