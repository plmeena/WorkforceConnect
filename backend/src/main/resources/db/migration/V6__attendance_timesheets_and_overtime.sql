ALTER TABLE shift_assignments ADD CONSTRAINT uq_shift_assignment_tenant_id UNIQUE (tenant_id, id);
ALTER TABLE shift_assignments ADD CONSTRAINT uq_shift_assignment_id_worker UNIQUE (id, worker_id);

CREATE TABLE tenant_timekeeping_policies (
    tenant_id UUID PRIMARY KEY REFERENCES tenants(id) ON DELETE CASCADE,
    weekly_overtime_threshold_minutes INTEGER NOT NULL DEFAULT 2400
        CHECK (weekly_overtime_threshold_minutes BETWEEN 1 AND 10080),
    overtime_multiplier NUMERIC(4,2) NOT NULL DEFAULT 1.50
        CHECK (overtime_multiplier >= 1.00 AND overtime_multiplier <= 5.00),
    updated_by UUID REFERENCES platform_users(id),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE attendance_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    shift_assignment_id UUID NOT NULL UNIQUE REFERENCES shift_assignments(id),
    worker_id UUID NOT NULL REFERENCES worker_profiles(id),
    clocked_in_at TIMESTAMPTZ NOT NULL,
    clocked_out_at TIMESTAMPTZ,
    status VARCHAR(20) NOT NULL DEFAULT 'CLOCKED_IN'
        CHECK (status IN ('CLOCKED_IN', 'ON_BREAK', 'CLOCKED_OUT', 'SUBMITTED', 'APPROVED', 'REJECTED')),
    total_break_minutes INTEGER NOT NULL DEFAULT 0 CHECK (total_break_minutes >= 0),
    worked_minutes INTEGER CHECK (worked_minutes IS NULL OR worked_minutes >= 0),
    regular_minutes INTEGER CHECK (regular_minutes IS NULL OR regular_minutes >= 0),
    overtime_minutes INTEGER CHECK (overtime_minutes IS NULL OR overtime_minutes >= 0),
    hourly_rate NUMERIC(10,2),
    regular_pay NUMERIC(12,2),
    overtime_pay NUMERIC(12,2),
    total_pay NUMERIC(12,2),
    currency_code CHAR(3),
    worker_submitted_at TIMESTAMPTZ,
    employer_reviewed_at TIMESTAMPTZ,
    reviewed_by UUID REFERENCES platform_users(id),
    review_note VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_attendance_tenant_assignment
        FOREIGN KEY (tenant_id, shift_assignment_id)
        REFERENCES shift_assignments(tenant_id, id),
    CONSTRAINT fk_attendance_assignment_worker
        FOREIGN KEY (shift_assignment_id, worker_id)
        REFERENCES shift_assignments(id, worker_id),
    CONSTRAINT ck_attendance_clock_order
        CHECK (clocked_out_at IS NULL OR clocked_out_at > clocked_in_at),
    CONSTRAINT ck_attendance_pay_currency
        CHECK (total_pay IS NULL OR currency_code ~ '^[A-Z]{3}$')
);
CREATE INDEX ix_attendance_tenant_status ON attendance_records(tenant_id, status, created_at);
CREATE INDEX ix_attendance_worker_time ON attendance_records(worker_id, clocked_in_at DESC);

CREATE TABLE attendance_breaks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    attendance_record_id UUID NOT NULL REFERENCES attendance_records(id) ON DELETE CASCADE,
    started_at TIMESTAMPTZ NOT NULL,
    ended_at TIMESTAMPTZ,
    unpaid BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_attendance_break_order CHECK (ended_at IS NULL OR ended_at > started_at)
);
CREATE INDEX ix_attendance_breaks_record ON attendance_breaks(attendance_record_id, started_at);
CREATE UNIQUE INDEX uq_attendance_one_open_break
    ON attendance_breaks(attendance_record_id) WHERE ended_at IS NULL;

CREATE INDEX ix_attendance_payroll_export
    ON attendance_records(tenant_id, status, clocked_out_at)
    WHERE status = 'APPROVED';
