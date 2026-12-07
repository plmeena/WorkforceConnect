-- Milestone 7: notification delivery controls, durable attempts and integration registry.
ALTER TABLE notification_outbox
    ADD COLUMN locked_at TIMESTAMPTZ,
    ADD COLUMN last_error VARCHAR(2000),
    ADD COLUMN deduplication_key VARCHAR(200),
    ADD COLUMN channel VARCHAR(20) NOT NULL DEFAULT 'EMAIL'
        CHECK (channel IN ('EMAIL','SMS','PUSH','IN_APP')),
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();
CREATE UNIQUE INDEX uq_notification_outbox_dedupe
    ON notification_outbox(deduplication_key) WHERE deduplication_key IS NOT NULL;
CREATE INDEX ix_notification_outbox_claim
    ON notification_outbox(available_at, created_at)
    WHERE status IN ('PENDING','FAILED');

CREATE TABLE user_notification_preferences (
    user_id UUID PRIMARY KEY REFERENCES platform_users(id) ON DELETE CASCADE,
    email_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    sms_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    push_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    in_app_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    quiet_hours_start TIME,
    quiet_hours_end TIME,
    timezone VARCHAR(100) NOT NULL DEFAULT 'UTC',
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_notification_quiet_hours_pair
        CHECK ((quiet_hours_start IS NULL) = (quiet_hours_end IS NULL))
);

CREATE TABLE notification_delivery_attempts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    outbox_id UUID NOT NULL REFERENCES notification_outbox(id) ON DELETE CASCADE,
    channel VARCHAR(20) NOT NULL CHECK (channel IN ('EMAIL','SMS','PUSH','IN_APP','WEBHOOK')),
    provider VARCHAR(80) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('SUCCEEDED','FAILED','SKIPPED')),
    provider_message_id VARCHAR(300),
    error_message VARCHAR(2000),
    attempted_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_notification_attempts_outbox ON notification_delivery_attempts(outbox_id, attempted_at DESC);

CREATE TABLE webhook_subscriptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    target_url TEXT NOT NULL,
    secret_hash VARCHAR(128) NOT NULL,
    secret_value TEXT NOT NULL,
    event_types TEXT[] NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','PAUSED','REVOKED')),
    created_by UUID NOT NULL REFERENCES platform_users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_webhook_https CHECK (target_url LIKE 'https://%')
);
CREATE INDEX ix_webhook_subscriptions_tenant ON webhook_subscriptions(tenant_id, status);

CREATE TABLE external_integrations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    integration_type VARCHAR(40) NOT NULL
        CHECK (integration_type IN ('PAYROLL','HRIS','CALENDAR')),
    provider_code VARCHAR(80) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'CONFIGURED'
        CHECK (status IN ('CONFIGURED','ACTIVE','PAUSED','DISCONNECTED')),
    configuration JSONB NOT NULL DEFAULT '{}'::jsonb,
    secret_reference VARCHAR(500),
    created_by UUID NOT NULL REFERENCES platform_users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (tenant_id, integration_type, provider_code)
);
CREATE INDEX ix_external_integrations_tenant ON external_integrations(tenant_id, integration_type, status);

CREATE TABLE calendar_feed_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    worker_id UUID NOT NULL REFERENCES worker_profiles(id) ON DELETE CASCADE,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    token_value TEXT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE','REVOKED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_accessed_at TIMESTAMPTZ
);
CREATE UNIQUE INDEX uq_calendar_feed_worker_active ON calendar_feed_tokens(worker_id) WHERE status='ACTIVE';

-- Existing events retain their transactional enqueue semantics. A stale PROCESSING
-- row can be reclaimed after a process crash; attempts are bounded by the dispatcher.
