CREATE TABLE platform_admins (
    user_id UUID PRIMARY KEY REFERENCES platform_users(id) ON DELETE RESTRICT,
    granted_by UUID REFERENCES platform_users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ix_platform_admins_created_at ON platform_admins(created_at DESC);
