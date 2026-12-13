-- Mobile customer. Not the CRM patient. A phone link is the only connection.
-- Pincode stays 560xxx. Leaving Bengaluru is a product decision.
-- shortcut: wallet_entry has no order id until checkout calls credit.

CREATE TABLE customer_profile (
    account_id UUID PRIMARY KEY REFERENCES account (id) ON DELETE CASCADE,
    email TEXT,
    birthday DATE,
    gender TEXT,
    blood_group TEXT,
    allergies TEXT NOT NULL DEFAULT '',
    allergy_note TEXT,
    emergency_name TEXT,
    emergency_phone TEXT,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT profile_gender CHECK (
        gender IS NULL OR gender IN ('female', 'male', 'other')
    ),
    CONSTRAINT profile_blood CHECK (
        blood_group IS NULL
        OR blood_group IN ('A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-')
    )
);

CREATE TABLE customer_privacy (
    account_id UUID PRIMARY KEY REFERENCES account (id) ON DELETE CASCADE,
    location BOOLEAN NOT NULL DEFAULT FALSE,
    notifications BOOLEAN NOT NULL DEFAULT FALSE,
    camera BOOLEAN NOT NULL DEFAULT FALSE,
    health BOOLEAN NOT NULL DEFAULT FALSE,
    usage BOOLEAN NOT NULL DEFAULT FALSE,
    offers BOOLEAN NOT NULL DEFAULT FALSE,
    payments BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE customer_partner_interest (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    pharmacy_name TEXT NOT NULL,
    area TEXT NOT NULL,
    phone TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX customer_partner_interest_account
    ON customer_partner_interest (account_id, created_at DESC);

CREATE TABLE customer_delivery_address (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    label TEXT NOT NULL,
    line1 TEXT NOT NULL,
    line2 TEXT NOT NULL,
    landmark TEXT,
    city TEXT NOT NULL,
    pincode TEXT NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    receiver_name TEXT NOT NULL,
    receiver_phone TEXT NOT NULL,
    call_on_arrival BOOLEAN NOT NULL DEFAULT FALSE,
    leave_with_security BOOLEAN NOT NULL DEFAULT FALSE,
    dont_ring_bell BOOLEAN NOT NULL DEFAULT FALSE,
    lift_not_working BOOLEAN NOT NULL DEFAULT FALSE,
    rider_note TEXT,
    selected BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT address_label CHECK (label IN ('home', 'work', 'other')),
    CONSTRAINT address_pincode CHECK (pincode ~ '^560[0-9]{3}$'),
    CONSTRAINT address_latitude CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT address_longitude CHECK (longitude BETWEEN -180 AND 180)
);

CREATE INDEX customer_address_account
    ON customer_delivery_address (account_id, updated_at DESC, id DESC);

CREATE UNIQUE INDEX customer_address_selected
    ON customer_delivery_address (account_id)
    WHERE selected;

CREATE TABLE customer_wallet (
    customer_id UUID PRIMARY KEY REFERENCES account (id) ON DELETE CASCADE,
    balance INTEGER NOT NULL DEFAULT 0,
    referral_code TEXT NOT NULL UNIQUE,
    referred_by UUID REFERENCES customer_wallet (customer_id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT customer_wallet_balance CHECK (balance >= 0),
    CONSTRAINT customer_wallet_code CHECK (
        referral_code ~ '^[ABCDEFGHJKMNPQRSTVWXYZ23456789]{8}$'
    ),
    CONSTRAINT customer_wallet_not_self CHECK (
        referred_by IS NULL OR referred_by <> customer_id
    )
);

CREATE TABLE wallet_entry (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL REFERENCES customer_wallet (customer_id) ON DELETE CASCADE,
    amount INTEGER NOT NULL,
    kind TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT wallet_entry_shape CHECK (
        (kind = 'order' AND amount = 15)
        OR (kind = 'referral' AND amount = 100)
        OR (kind = 'payment' AND amount < 0)
    )
);

CREATE INDEX wallet_entry_customer
    ON wallet_entry (customer_id, created_at DESC, id DESC);

CREATE TABLE app_section (
    id UUID PRIMARY KEY,
    title TEXT NOT NULL,
    title_key TEXT NOT NULL UNIQUE,
    position INTEGER NOT NULL,
    published BOOLEAN NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT app_section_position CHECK (position BETWEEN 0 AND 10000)
);

CREATE TABLE app_section_category (
    id UUID PRIMARY KEY,
    section_id UUID NOT NULL REFERENCES app_section (id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    name_key TEXT NOT NULL,
    position INTEGER NOT NULL,
    CONSTRAINT app_section_category_name UNIQUE (section_id, name_key),
    CONSTRAINT app_section_category_position CHECK (position >= 0)
);

CREATE TABLE app_section_category_image (
    id UUID PRIMARY KEY,
    category_id UUID NOT NULL REFERENCES app_section_category (id) ON DELETE CASCADE,
    url TEXT NOT NULL,
    position INTEGER NOT NULL,
    CONSTRAINT app_section_image_position CHECK (position >= 0)
);

CREATE INDEX app_section_published
    ON app_section (position, title_key, id)
    WHERE published;
