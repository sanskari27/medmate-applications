CREATE TABLE device_push_token (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    audience TEXT NOT NULL,
    platform TEXT NOT NULL,
    token TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT device_push_token_audience CHECK (audience IN ('CUSTOMER', 'RIDER')),
    CONSTRAINT device_push_token_platform CHECK (platform IN ('IOS', 'ANDROID')),
    CONSTRAINT device_push_token_token_unique UNIQUE (token)
);

CREATE INDEX device_push_token_account ON device_push_token (account_id, audience);
