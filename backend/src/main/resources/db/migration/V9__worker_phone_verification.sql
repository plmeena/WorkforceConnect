CREATE TABLE worker_phone_verification_challenges (
    worker_id UUID PRIMARY KEY REFERENCES worker_profiles(id) ON DELETE CASCADE,
    phone_e164 VARCHAR(20) NOT NULL,
    code_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 5),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    consumed_at TIMESTAMPTZ
);
