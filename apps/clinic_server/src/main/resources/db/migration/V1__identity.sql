CREATE TABLE account (
    id UUID PRIMARY KEY,
    phone TEXT NOT NULL,
    account_type TEXT NOT NULL,
    display_name TEXT,
    disabled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT account_phone_type UNIQUE (phone, account_type)
);

CREATE TABLE clinic (
    id UUID PRIMARY KEY,
    owner_account_id UUID NOT NULL UNIQUE REFERENCES account (id),
    verification_status TEXT NOT NULL,
    name TEXT,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE clinic_membership (
    account_id UUID PRIMARY KEY REFERENCES account (id),
    clinic_id UUID NOT NULL REFERENCES clinic (id)
);

CREATE TABLE pin_credential (
    account_id UUID PRIMARY KEY REFERENCES account (id),
    pin_hash TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE otp_challenge (
    phone TEXT NOT NULL,
    account_type TEXT NOT NULL,
    purpose TEXT NOT NULL,
    code_hash TEXT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    attempts INT NOT NULL,
    PRIMARY KEY (phone, account_type, purpose)
);

CREATE TABLE refresh_session (
    token_hash TEXT PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE
);
