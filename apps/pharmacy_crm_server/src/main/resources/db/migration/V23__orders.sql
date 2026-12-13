-- Online orders: checkout, payment, pharmacy accept, and the rider trip.
-- Cashfree events are stored only after the signature verifies.

CREATE TABLE order_checkout (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    idempotency_key TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT order_checkout_once UNIQUE (account_id, idempotency_key),
    CONSTRAINT order_checkout_key CHECK (char_length(idempotency_key) BETWEEN 1 AND 80)
);

CREATE TABLE customer_order (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    checkout_key TEXT NOT NULL,
    address_id UUID REFERENCES customer_delivery_address (id) ON DELETE SET NULL,
    payment_method TEXT NOT NULL,
    delivery_type TEXT NOT NULL,
    coupon_code TEXT,
    prescription_upload_id UUID,
    status TEXT NOT NULL,
    status_note TEXT,
    rider_account_id UUID REFERENCES account (id),
    currency TEXT NOT NULL,
    merchandise NUMERIC(12, 2) NOT NULL,
    delivery_fee NUMERIC(12, 2) NOT NULL,
    discount NUMERIC(12, 2) NOT NULL,
    platform_fee NUMERIC(12, 2) NOT NULL,
    extra_fee NUMERIC(12, 2) NOT NULL,
    payable NUMERIC(12, 2) NOT NULL,
    wallet_spent INTEGER NOT NULL,
    payment_status TEXT NOT NULL,
    cashfree_order_id TEXT,
    payment_session_id TEXT,
    patient_name TEXT NOT NULL,
    patient_phone TEXT NOT NULL,
    customer_latitude DOUBLE PRECISION,
    customer_longitude DOUBLE PRECISION,
    delivery_otp TEXT NOT NULL,
    delivery_otp_attempts INTEGER NOT NULL,
    delivery_otp_matched BOOLEAN NOT NULL,
    rider_earn_rupees INTEGER,
    reward_granted BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT customer_order_method CHECK (payment_method IN ('COD', 'CARD', 'UPI')),
    CONSTRAINT customer_order_delivery CHECK (delivery_type IN ('INSTANT', 'STANDARD')),
    CONSTRAINT customer_order_status CHECK (
        status IN (
            'PAYMENT_PENDING',
            'PRESCRIPTION_PENDING',
            'CONFIRMATION_PENDING',
            'ASSIGNING_RIDER',
            'RIDER_ASSIGNED',
            'RIDER_ARRIVED_PHARMACY',
            'RIDER_ON_THE_WAY',
            'RIDER_ARRIVED_CUSTOMER',
            'DELIVERED',
            'CANCELLED'
        )
    ),
    CONSTRAINT customer_order_note CHECK (
        status_note IS NULL OR char_length(status_note) BETWEEN 1 AND 240
    ),
    CONSTRAINT customer_order_currency CHECK (currency = 'INR'),
    CONSTRAINT customer_order_money CHECK (
        merchandise >= 0
        AND delivery_fee >= 0
        AND discount >= 0
        AND platform_fee >= 0
        AND extra_fee >= 0
        AND payable >= 0
        AND wallet_spent >= 0
    ),
    CONSTRAINT customer_order_payment CHECK (
        payment_status IN ('NOT_REQUIRED', 'PENDING', 'PAID', 'FAILED', 'REFUNDED')
    ),
    CONSTRAINT customer_order_otp CHECK (delivery_otp ~ '^[0-9]{4}$'),
    CONSTRAINT customer_order_otp_attempts CHECK (delivery_otp_attempts >= 0),
    CONSTRAINT customer_order_phone CHECK (patient_phone ~ '^[0-9]{10}$')
);

CREATE INDEX customer_order_checkout ON customer_order (account_id, checkout_key, id);
CREATE INDEX customer_order_status ON customer_order (status, created_at, id);

CREATE UNIQUE INDEX customer_order_cashfree
    ON customer_order (cashfree_order_id)
    WHERE cashfree_order_id IS NOT NULL;

CREATE UNIQUE INDEX customer_order_one_rider
    ON customer_order (rider_account_id)
    WHERE rider_account_id IS NOT NULL
      AND status IN (
          'RIDER_ASSIGNED',
          'RIDER_ARRIVED_PHARMACY',
          'RIDER_ON_THE_WAY',
          'RIDER_ARRIVED_CUSTOMER'
      );

CREATE TABLE customer_order_pharmacy (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES customer_order (id) ON DELETE CASCADE,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id),
    name TEXT NOT NULL,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    merchandise NUMERIC(12, 2) NOT NULL,
    discount NUMERIC(12, 2) NOT NULL,
    platform_fee NUMERIC(12, 2) NOT NULL,
    extra_fee NUMERIC(12, 2) NOT NULL,
    wallet_spent INTEGER NOT NULL,
    payable NUMERIC(12, 2) NOT NULL,
    CONSTRAINT customer_order_pharmacy_once UNIQUE (order_id, pharmacy_id),
    CONSTRAINT customer_order_pharmacy_money CHECK (
        merchandise >= 0
        AND discount >= 0
        AND platform_fee >= 0
        AND extra_fee >= 0
        AND wallet_spent >= 0
        AND payable >= 0
    )
);

CREATE TABLE customer_order_line (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES customer_order (id) ON DELETE CASCADE,
    pharmacy_id UUID NOT NULL,
    product_id TEXT NOT NULL,
    name TEXT NOT NULL,
    image TEXT,
    qty INTEGER NOT NULL,
    unit_price NUMERIC(12, 2) NOT NULL,
    line_total NUMERIC(12, 2) NOT NULL,
    requires_prescription BOOLEAN NOT NULL,
    CONSTRAINT customer_order_line_name CHECK (char_length(name) BETWEEN 1 AND 120),
    CONSTRAINT customer_order_line_qty CHECK (qty BETWEEN 1 AND 99),
    CONSTRAINT customer_order_line_money CHECK (unit_price >= 0 AND line_total >= 0)
);

CREATE INDEX customer_order_line_order ON customer_order_line (order_id, id);

CREATE TABLE customer_order_event (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES customer_order (id) ON DELETE CASCADE,
    status TEXT NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX customer_order_event_order ON customer_order_event (order_id, occurred_at, id);

CREATE TABLE order_offers (
    order_id UUID PRIMARY KEY REFERENCES customer_order (id) ON DELETE CASCADE,
    wave TEXT NOT NULL,
    radius_km NUMERIC(8, 2) NOT NULL,
    next_wave_at TIMESTAMPTZ NOT NULL,
    closed_at TIMESTAMPTZ,
    CONSTRAINT order_offers_wave CHECK (wave IN ('NEAR', 'WIDE', 'GRACE', 'WIDE_RETRY'))
);

CREATE INDEX order_offers_due ON order_offers (next_wave_at) WHERE closed_at IS NULL;

CREATE TABLE rider_ride_offers (
    id UUID PRIMARY KEY,
    rider_id UUID NOT NULL REFERENCES rider_profile (account_id),
    order_id UUID NOT NULL REFERENCES customer_order (id) ON DELETE CASCADE,
    status TEXT NOT NULL,
    distance_km DOUBLE PRECISION NOT NULL,
    earn_rupees INTEGER NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    denied_at TIMESTAMPTZ,
    CONSTRAINT rider_ride_offers_once UNIQUE (rider_id, order_id),
    CONSTRAINT rider_ride_offers_status CHECK (
        status IN ('OFFERED', 'APPROVED', 'DENIED', 'EXPIRED')
    ),
    CONSTRAINT rider_ride_offers_earn CHECK (earn_rupees >= 0)
);

CREATE TABLE rider_duty (
    account_id UUID PRIMARY KEY REFERENCES rider_profile (account_id) ON DELETE CASCADE,
    busy BOOLEAN NOT NULL
);

CREATE TABLE cashfree_event (
    id UUID PRIMARY KEY,
    digest TEXT NOT NULL UNIQUE,
    cashfree_order_id TEXT NOT NULL,
    status TEXT NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT cashfree_event_status CHECK (status IN ('PAID', 'FAILED'))
);
