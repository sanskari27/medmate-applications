DROP TABLE IF EXISTS refresh_session;
DROP TABLE IF EXISTS otp_challenge;
DROP TABLE IF EXISTS pin_credential;
DROP TABLE IF EXISTS clinic_membership;
DROP TABLE IF EXISTS clinic;
DROP TABLE IF EXISTS account;

CREATE TABLE account (
    id UUID PRIMARY KEY,
    phone TEXT NOT NULL UNIQUE,
    email TEXT NOT NULL UNIQUE,
    display_name TEXT NOT NULL,
    account_type TEXT NOT NULL,
    role TEXT,
    master_id UUID REFERENCES account (id),
    disabled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT account_type_known CHECK (account_type IN ('admin', 'user')),
    CONSTRAINT account_shape CHECK (
        (account_type = 'admin' AND role IS NULL AND master_id IS NULL)
        OR (
            account_type = 'user'
            AND role IN ('master', 'admin', 'reception', 'nurse', 'lab', 'accounts')
            AND master_id IS NOT NULL
        )
    ),
    CONSTRAINT account_master_self CHECK (role IS DISTINCT FROM 'master' OR master_id = id)
);

CREATE TABLE pin_credential (
    account_id UUID PRIMARY KEY REFERENCES account (id),
    pin_hash TEXT NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE otp_challenge (
    phone TEXT NOT NULL,
    purpose TEXT NOT NULL,
    code_hash TEXT NOT NULL,
    display_name TEXT,
    email TEXT,
    expires_at TIMESTAMPTZ NOT NULL,
    attempts INT NOT NULL,
    PRIMARY KEY (phone, purpose)
);

CREATE TABLE refresh_session (
    token_hash TEXT PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE
);
