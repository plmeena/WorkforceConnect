-- Assignment reservations are the source of truth for double-booking checks.
-- btree_gist enables a worker + time-range exclusion constraint.
CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE shift_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    shift_demand_id UUID NOT NULL REFERENCES shift_demands(id) ON DELETE CASCADE,
    worker_id UUID NOT NULL REFERENCES worker_profiles(id),
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'CONFIRMED'
        CHECK (status IN ('OFFERED', 'RESERVED', 'CONFIRMED', 'CANCELLED', 'DECLINED', 'COMPLETED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_shift_assignment_time CHECK (ends_at > starts_at),
    CONSTRAINT uq_shift_assignment_worker_demand UNIQUE (shift_demand_id, worker_id),
    CONSTRAINT ex_worker_assignment_no_overlap EXCLUDE USING gist (
        worker_id WITH =,
        tstzrange(starts_at, ends_at, '[)') WITH &&
    ) WHERE (status IN ('OFFERED', 'RESERVED', 'CONFIRMED'))
);
CREATE INDEX ix_shift_assignments_demand_status ON shift_assignments(shift_demand_id, status);
CREATE INDEX ix_shift_assignments_worker_time ON shift_assignments(worker_id, starts_at, ends_at);
