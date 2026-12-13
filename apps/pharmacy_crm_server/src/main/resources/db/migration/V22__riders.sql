-- Rider profile, documents, presence, and wallet. Presence and the last fix are rows.
CREATE TABLE rider_profile (
    account_id UUID PRIMARY KEY REFERENCES account (id) ON DELETE CASCADE,
    partner_type TEXT,
    name TEXT,
    whatsapp_number TEXT,
    email TEXT,
    aadhaar_number TEXT,
    pan_number TEXT,
    driving_licence_number TEXT,
    registration_certificate_number TEXT,
    date_of_birth DATE,
    emergency_phone TEXT,
    referral_code TEXT,
    police_consent BOOLEAN NOT NULL DEFAULT FALSE,
    payout_kind TEXT,
    account_holder TEXT,
    account_number TEXT,
    ifsc TEXT,
    upi_id TEXT,
    payout_accepted BOOLEAN NOT NULL DEFAULT FALSE,
    verification_status TEXT NOT NULL DEFAULT 'incomplete',
    online BOOLEAN NOT NULL DEFAULT FALSE,
    submitted_at TIMESTAMPTZ,
    reviewed_at TIMESTAMPTZ,
    review_comment TEXT,
    reviewer_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_profile_partner CHECK (
        partner_type IS NULL OR partner_type IN ('DELIVERY_PARTNER', 'MEDMATE_EMPLOYEE')
    ),
    CONSTRAINT rider_profile_payout CHECK (payout_kind IS NULL OR payout_kind IN ('bank', 'upi')),
    CONSTRAINT rider_profile_status CHECK (
        verification_status IN ('incomplete', 'pending', 'approved', 'rejected')
    ),
    CONSTRAINT rider_profile_comment CHECK (
        review_comment IS NULL OR char_length(review_comment) <= 2000
    )
);

CREATE INDEX rider_profile_online ON rider_profile (account_id) WHERE online;

CREATE TABLE rider_document (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES rider_profile (account_id) ON DELETE CASCADE,
    slot TEXT NOT NULL,
    object_key TEXT NOT NULL,
    content_type TEXT NOT NULL,
    file_name TEXT NOT NULL,
    CONSTRAINT rider_document_slot_once UNIQUE (account_id, slot),
    CONSTRAINT rider_document_slot CHECK (
        slot IN (
            'aadhaar', 'pan', 'driving_licence', 'registration_certificate', 'insurance'
        )
    )
);

CREATE TABLE rider_photo (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES rider_profile (account_id) ON DELETE CASCADE,
    object_key TEXT NOT NULL,
    content_type TEXT NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_photo_latitude CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT rider_photo_longitude CHECK (longitude BETWEEN -180 AND 180)
);

CREATE TABLE rider_location (
    account_id UUID PRIMARY KEY REFERENCES rider_profile (account_id) ON DELETE CASCADE,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    accuracy DOUBLE PRECISION,
    speed DOUBLE PRECISION,
    heading DOUBLE PRECISION,
    recorded_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_location_latitude CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT rider_location_longitude CHECK (longitude BETWEEN -180 AND 180)
);

CREATE TABLE rider_work_rates (
    id SMALLINT PRIMARY KEY,
    per_order_rupees INTEGER,
    per_km_rupees INTEGER,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_work_rates_one CHECK (id = 1),
    CONSTRAINT rider_work_rates_order CHECK (
        per_order_rupees IS NULL OR per_order_rupees BETWEEN 0 AND 100000
    ),
    CONSTRAINT rider_work_rates_km CHECK (
        per_km_rupees IS NULL OR per_km_rupees BETWEEN 0 AND 100000
    )
);

CREATE TABLE rider_daily_bonus_stage (
    order_count INTEGER PRIMARY KEY,
    bonus_rupees INTEGER NOT NULL,
    CONSTRAINT rider_bonus_count CHECK (order_count BETWEEN 1 AND 10000),
    CONSTRAINT rider_bonus_rupees CHECK (bonus_rupees BETWEEN 0 AND 100000)
);

CREATE TABLE rider_wallet (
    account_id UUID PRIMARY KEY REFERENCES account (id) ON DELETE CASCADE,
    balance INTEGER NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_wallet_balance CHECK (balance >= 0)
);

CREATE TABLE rider_cashout (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    amount INTEGER NOT NULL,
    status TEXT NOT NULL,
    payout_kind TEXT NOT NULL,
    account_holder TEXT,
    account_number TEXT,
    ifsc TEXT,
    upi_id TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    decided_at TIMESTAMPTZ,
    decided_by UUID,
    CONSTRAINT rider_cashout_amount CHECK (amount > 0),
    CONSTRAINT rider_cashout_status CHECK (status IN ('requested', 'paid', 'rejected')),
    CONSTRAINT rider_cashout_payout CHECK (payout_kind IN ('bank', 'upi'))
);

CREATE INDEX rider_cashout_status ON rider_cashout (status, created_at, id);

CREATE TABLE rider_wallet_entry (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES rider_wallet (account_id) ON DELETE CASCADE,
    amount INTEGER NOT NULL,
    kind TEXT NOT NULL,
    order_id UUID,
    cashout_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_wallet_entry_kind CHECK (
        (kind = 'earn' AND amount > 0 AND order_id IS NOT NULL AND cashout_id IS NULL)
        OR (kind = 'cashout' AND amount <> 0 AND order_id IS NULL AND cashout_id IS NOT NULL)
    )
);

CREATE UNIQUE INDEX rider_wallet_earn_once
    ON rider_wallet_entry (account_id, order_id)
    WHERE kind = 'earn';
