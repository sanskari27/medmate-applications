-- One device token per account and platform. Audience is the app that registered it.
CREATE TABLE device_push_token (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    audience TEXT NOT NULL,
    platform TEXT NOT NULL,
    token TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT device_push_audience CHECK (audience IN ('CUSTOMER', 'RIDER')),
    CONSTRAINT device_push_platform CHECK (platform IN ('IOS', 'ANDROID')),
    CONSTRAINT device_push_token_shape CHECK (
        char_length(token) BETWEEN 20 AND 4096
        AND token !~ '[[:space:]]'
    ),
    CONSTRAINT device_push_account_platform UNIQUE (account_id, platform)
);
