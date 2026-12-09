CREATE TABLE platform_admins (
    user_id UUID PRIMARY KEY REFERENCES platform_users(id) ON DELETE RESTRICT,
    granted_by UUID REFERENCES platform_users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- The synthetic identity is provisioned only for the isolated local Spring profile.
INSERT INTO platform_users (oidc_issuer, oidc_subject, email, display_name)
VALUES ('unknown', 'local-dev-user', 'local-dev@workforceconnect.test', 'Local Developer')
ON CONFLICT (oidc_issuer, oidc_subject) DO NOTHING;

INSERT INTO platform_admins (user_id)
SELECT id FROM platform_users
WHERE oidc_issuer = 'unknown' AND oidc_subject = 'local-dev-user'
ON CONFLICT (user_id) DO NOTHING;

CREATE INDEX ix_platform_admins_created_at ON platform_admins(created_at DESC);
