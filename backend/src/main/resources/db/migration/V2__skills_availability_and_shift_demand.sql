-- Skills are platform-wide so workers can reuse their profiles across employers.
CREATE TABLE skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    category VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'RETIRED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE worker_skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    worker_id UUID NOT NULL REFERENCES worker_profiles(id) ON DELETE CASCADE,
    skill_id UUID NOT NULL REFERENCES skills(id),
    proficiency VARCHAR(20) NOT NULL DEFAULT 'UNSPECIFIED'
        CHECK (proficiency IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT', 'UNSPECIFIED')),
    verification_status VARCHAR(20) NOT NULL DEFAULT 'SELF_DECLARED'
        CHECK (verification_status IN ('SELF_DECLARED', 'PENDING', 'VERIFIED', 'REJECTED', 'EXPIRED')),
    verified_at TIMESTAMPTZ,
    evidence_reference VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_worker_skill UNIQUE (worker_id, skill_id)
);
CREATE INDEX ix_worker_skills_skill_status ON worker_skills(skill_id, verification_status, worker_id);

-- Weekly rules represent wall-clock availability in the worker's IANA time zone.
-- ISO weekday: Monday=1 ... Sunday=7. Overnight windows are represented by end_time <= start_time.
CREATE TABLE worker_availability_rules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    worker_id UUID NOT NULL REFERENCES worker_profiles(id) ON DELETE CASCADE,
    iso_weekday SMALLINT NOT NULL CHECK (iso_weekday BETWEEN 1 AND 7),
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    timezone VARCHAR(80) NOT NULL,
    effective_from DATE NOT NULL,
    effective_until DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_availability_rule_nonzero CHECK (start_time <> end_time),
    CONSTRAINT ck_availability_effective_dates CHECK (effective_until IS NULL OR effective_until >= effective_from)
);
CREATE INDEX ix_availability_rules_worker_day ON worker_availability_rules(worker_id, status, iso_weekday, effective_from);

-- Exceptions override recurring rules for a local calendar date (e.g. unavailable or extra availability).
CREATE TABLE worker_availability_exceptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    worker_id UUID NOT NULL REFERENCES worker_profiles(id) ON DELETE CASCADE,
    local_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    timezone VARCHAR(80) NOT NULL,
    exception_type VARCHAR(20) NOT NULL CHECK (exception_type IN ('UNAVAILABLE', 'AVAILABLE')),
    note VARCHAR(300),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_availability_exception_nonzero CHECK (start_time <> end_time)
);
CREATE INDEX ix_availability_exceptions_worker_date ON worker_availability_exceptions(worker_id, local_date);

-- Demand belongs to a tenant and is anchored to an employer location.
ALTER TABLE employer_accounts ADD CONSTRAINT uq_employer_tenant_id UNIQUE (tenant_id, id);
ALTER TABLE employer_locations ADD CONSTRAINT uq_location_tenant_id UNIQUE (tenant_id, id);
ALTER TABLE employer_locations ADD CONSTRAINT fk_location_employer_tenant
    FOREIGN KEY (tenant_id, employer_id) REFERENCES employer_accounts(tenant_id, id);

CREATE TABLE shift_demands (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    employer_id UUID NOT NULL,
    location_id UUID NOT NULL,
    role_title VARCHAR(160) NOT NULL,
    description VARCHAR(1000),
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    timezone VARCHAR(80) NOT NULL,
    headcount INTEGER NOT NULL CHECK (headcount BETWEEN 1 AND 500),
    hourly_pay_amount NUMERIC(10,2) CHECK (hourly_pay_amount IS NULL OR hourly_pay_amount >= 0),
    currency_code CHAR(3),
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'OPEN', 'CANCELLED', 'FILLED', 'EXPIRED')),
    created_by UUID NOT NULL REFERENCES platform_users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_shift_employer_tenant FOREIGN KEY (tenant_id, employer_id)
        REFERENCES employer_accounts(tenant_id, id),
    CONSTRAINT fk_shift_location_tenant FOREIGN KEY (tenant_id, location_id)
        REFERENCES employer_locations(tenant_id, id),
    CONSTRAINT ck_shift_time_window CHECK (ends_at > starts_at),
    CONSTRAINT ck_shift_pay_currency CHECK (
        (hourly_pay_amount IS NULL AND currency_code IS NULL) OR
        (hourly_pay_amount IS NOT NULL AND currency_code ~ '^[A-Z]{3}$')
    )
);
CREATE INDEX ix_shift_demands_tenant_status_start ON shift_demands(tenant_id, status, starts_at);
CREATE INDEX ix_shift_demands_location_start ON shift_demands(location_id, starts_at);

CREATE TABLE shift_demand_required_skills (
    shift_demand_id UUID NOT NULL REFERENCES shift_demands(id) ON DELETE CASCADE,
    skill_id UUID NOT NULL REFERENCES skills(id),
    minimum_proficiency VARCHAR(20) NOT NULL DEFAULT 'UNSPECIFIED'
        CHECK (minimum_proficiency IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT', 'UNSPECIFIED')),
    required BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (shift_demand_id, skill_id)
);
CREATE INDEX ix_shift_required_skills_skill ON shift_demand_required_skills(skill_id, shift_demand_id);
