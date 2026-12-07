-- Milestone 7 completion: verified delivery endpoints, webhook delivery ledger and integration jobs.
ALTER TABLE worker_profiles ADD COLUMN phone_verified_at TIMESTAMPTZ;

CREATE TABLE push_device_endpoints (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES platform_users(id) ON DELETE CASCADE,
    provider VARCHAR(30) NOT NULL CHECK (provider IN ('AWS_SNS')),
    endpoint_arn VARCHAR(500) NOT NULL UNIQUE,
    device_label VARCHAR(120),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','DISABLED','REVOKED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_push_device_user ON push_device_endpoints(user_id,status);

CREATE TABLE webhook_delivery_attempts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    subscription_id UUID NOT NULL REFERENCES webhook_subscriptions(id) ON DELETE CASCADE,
    outbox_id UUID NOT NULL REFERENCES notification_outbox(id) ON DELETE CASCADE,
    status VARCHAR(20) NOT NULL CHECK (status IN ('SUCCEEDED','FAILED','SKIPPED')),
    http_status INTEGER,
    error_message VARCHAR(2000),
    attempted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(subscription_id,outbox_id)
);
CREATE INDEX ix_webhook_delivery_pending ON webhook_delivery_attempts(subscription_id,attempted_at DESC);

CREATE TABLE integration_jobs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    integration_id UUID NOT NULL REFERENCES external_integrations(id) ON DELETE CASCADE,
    job_type VARCHAR(40) NOT NULL CHECK (job_type IN ('PAYROLL_EXPORT','HRIS_IMPORT','CALENDAR_SYNC')),
    status VARCHAR(20) NOT NULL DEFAULT 'QUEUED' CHECK (status IN ('QUEUED','RUNNING','SUCCEEDED','FAILED')),
    idempotency_key VARCHAR(200) NOT NULL,
    request_metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    result_metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    last_error VARCHAR(2000),
    created_by UUID NOT NULL REFERENCES platform_users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at TIMESTAMPTZ,
    UNIQUE(integration_id,idempotency_key)
);
CREATE INDEX ix_integration_jobs_tenant ON integration_jobs(tenant_id,created_at DESC);

ALTER TABLE webhook_delivery_attempts
    ADD COLUMN attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    ADD COLUMN next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now();
CREATE INDEX ix_webhook_delivery_retry ON webhook_delivery_attempts(status,next_attempt_at)
    WHERE status='FAILED';

ALTER TABLE webhook_delivery_attempts DROP CONSTRAINT webhook_delivery_attempts_status_check;
ALTER TABLE webhook_delivery_attempts ADD CONSTRAINT webhook_delivery_attempts_status_check
    CHECK (status IN ('PROCESSING','SUCCEEDED','FAILED','SKIPPED'));
