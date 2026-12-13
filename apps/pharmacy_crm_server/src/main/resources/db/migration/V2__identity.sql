CREATE TABLE account (
    id UUID PRIMARY KEY,
    phone VARCHAR(20) NOT NULL,
    account_type VARCHAR(20) NOT NULL,
    display_name VARCHAR(80),
    disabled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT account_phone_type UNIQUE (phone, account_type),
    CONSTRAINT account_type_known CHECK (account_type IN ('admin', 'pharmacy', 'customer', 'rider', 'staff'))
);

CREATE UNIQUE INDEX account_platform_phone_uq ON account (phone)
    WHERE account_type IN ('admin', 'staff');

CREATE TABLE pharmacy (
    id UUID PRIMARY KEY,
    owner_account_id UUID NOT NULL UNIQUE REFERENCES account (id),
    verification_status VARCHAR(32) NOT NULL,
    rejection_stage VARCHAR(32),
    rejection_comment VARCHAR(2000),
    name VARCHAR(160),
    tagline VARCHAR(160),
    email VARCHAR(160),
    address VARCHAR(300),
    city VARCHAR(80),
    state VARCHAR(80),
    pincode VARCHAR(6),
    business_types VARCHAR(2000) NOT NULL DEFAULT '[]',
    industry VARCHAR(80),
    registration_type VARCHAR(40),
    pharmacy_type VARCHAR(20),
    gstin VARCHAR(15),
    pan VARCHAR(10),
    drug_licence_no VARCHAR(40),
    fssai_no VARCHAR(40),
    trade_licence_no VARCHAR(40),
    enable_tds BOOLEAN NOT NULL DEFAULT FALSE,
    enable_tcs BOOLEAN NOT NULL DEFAULT FALSE,
    pharmacist_name VARCHAR(160),
    invoice_prefix VARCHAR(16),
    terms VARCHAR(4000),
    accept_online_orders BOOLEAN NOT NULL DEFAULT FALSE,
    self_order_kiosk BOOLEAN NOT NULL DEFAULT FALSE,
    e_invoicing BOOLEAN NOT NULL DEFAULT FALSE,
    loose_selling BOOLEAN NOT NULL DEFAULT FALSE,
    low_stock_alerts BOOLEAN NOT NULL DEFAULT TRUE,
    submitted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    extra_details VARCHAR(8000) NOT NULL DEFAULT '[]',
    invoice_template VARCHAR(16) NOT NULL DEFAULT 'classic',
    invoice_accent VARCHAR(7) NOT NULL DEFAULT '#1B3D29',
    invoice_title VARCHAR(80) NOT NULL DEFAULT 'TAX INVOICE',
    invoice_signatory VARCHAR(80) NOT NULL DEFAULT 'Authorised signatory',
    invoice_bank_line VARCHAR(160) NOT NULL DEFAULT '',
    invoice_show_logo BOOLEAN NOT NULL DEFAULT TRUE,
    invoice_show_stamp BOOLEAN NOT NULL DEFAULT FALSE,
    invoice_show_bank BOOLEAN NOT NULL DEFAULT FALSE,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    CONSTRAINT pharmacy_status_known CHECK (
        verification_status IN ('incomplete', 'pending_compliance', 'pending_admin', 'approved', 'rejected')
    ),
    CONSTRAINT pharmacy_low_stock CHECK (low_stock_alerts),
    CONSTRAINT pharmacy_pin CHECK (
        (latitude IS NULL AND longitude IS NULL)
        OR (latitude IS NOT NULL AND longitude IS NOT NULL)
    ),
    CONSTRAINT pharmacy_latitude CHECK (latitude IS NULL OR (latitude >= -90 AND latitude <= 90)),
    CONSTRAINT pharmacy_longitude CHECK (longitude IS NULL OR (longitude >= -180 AND longitude <= 180))
);

CREATE TABLE pharmacy_document (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id),
    slot VARCHAR(40) NOT NULL,
    object_key VARCHAR(240) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    CONSTRAINT pharmacy_document_slot UNIQUE (pharmacy_id, slot)
);

CREATE TABLE pharmacy_membership (
    account_id UUID PRIMARY KEY REFERENCES account (id),
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id)
);

CREATE TABLE staff_subtype (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    subtype VARCHAR(32) NOT NULL,
    CONSTRAINT staff_subtype_once UNIQUE (account_id, subtype)
);

CREATE TABLE pharmacy_permission (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    permission_key VARCHAR(64) NOT NULL,
    CONSTRAINT pharmacy_permission_once UNIQUE (account_id, permission_key)
);

CREATE TABLE pin_credential (
    account_id UUID PRIMARY KEY REFERENCES account (id),
    pin_hash VARCHAR(100) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    failed_attempts INTEGER NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    CONSTRAINT pin_failures_non_negative CHECK (failed_attempts >= 0)
);

CREATE TABLE otp_challenge (
    id UUID PRIMARY KEY,
    phone VARCHAR(20) NOT NULL,
    account_type VARCHAR(20) NOT NULL,
    purpose VARCHAR(20) NOT NULL,
    code_hash VARCHAR(100) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    attempts INTEGER NOT NULL,
    CONSTRAINT otp_challenge_once UNIQUE (phone, account_type, purpose),
    CONSTRAINT otp_attempts_non_negative CHECK (attempts >= 0)
);

CREATE TABLE otp_dispatch (
    scope_key VARCHAR(80) PRIMARY KEY,
    window_started TIMESTAMPTZ NOT NULL,
    send_count INTEGER NOT NULL,
    CONSTRAINT otp_dispatch_count CHECK (send_count >= 0)
);

CREATE TABLE refresh_session (
    token_hash VARCHAR(64) PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE INDEX refresh_session_account_idx ON refresh_session (account_id);

CREATE TABLE review_decision (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id),
    stage VARCHAR(32) NOT NULL,
    decision VARCHAR(16) NOT NULL,
    comment VARCHAR(2000),
    actor_account_id UUID NOT NULL REFERENCES account (id),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX review_decision_pharmacy_idx ON review_decision (pharmacy_id);

CREATE TABLE pharmacy_block_request (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id),
    reason VARCHAR(2000) NOT NULL,
    status VARCHAR(16) NOT NULL,
    requested_by UUID NOT NULL REFERENCES account (id),
    requested_at TIMESTAMPTZ NOT NULL,
    decided_by UUID REFERENCES account (id),
    decided_at TIMESTAMPTZ,
    CONSTRAINT block_request_status CHECK (status IN ('open', 'approve', 'reject'))
);

CREATE UNIQUE INDEX pharmacy_block_request_one_open
    ON pharmacy_block_request (pharmacy_id)
    WHERE status = 'open';

CREATE TABLE pharmacy_hours (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    day VARCHAR(16) NOT NULL,
    closed BOOLEAN NOT NULL,
    opens_at VARCHAR(5),
    closes_at VARCHAR(5),
    CONSTRAINT pharmacy_hours_once UNIQUE (pharmacy_id, day),
    CONSTRAINT pharmacy_hours_day CHECK (
        day IN ('monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday', 'sunday')
    ),
    CONSTRAINT pharmacy_hours_window CHECK (
        (closed AND opens_at IS NULL AND closes_at IS NULL)
        OR (NOT closed AND opens_at IS NOT NULL AND closes_at IS NOT NULL)
    )
);
