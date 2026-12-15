-- Wholesale hospital accounts. Bills stay on bill with channel hospital.
-- Outstanding is udhaar_given - udhaar_returned - repaid.

CREATE TABLE hospital (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    phone TEXT NOT NULL,
    contact_name TEXT NOT NULL,
    udhaar_given NUMERIC(14, 2) NOT NULL,
    udhaar_returned NUMERIC(14, 2) NOT NULL,
    repaid NUMERIC(14, 2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT hospital_phone UNIQUE (pharmacy_id, phone),
    CONSTRAINT hospital_phone_digits CHECK (phone ~ '^[0-9]{10}$'),
    CONSTRAINT hospital_name CHECK (length(btrim(name)) > 0),
    CONSTRAINT hospital_contact CHECK (length(btrim(contact_name)) > 0),
    CONSTRAINT hospital_money CHECK (
        udhaar_given >= 0
        AND udhaar_returned >= 0
        AND repaid >= 0
    )
);

CREATE INDEX hospital_pharmacy_name ON hospital (pharmacy_id, lower(name));

CREATE TABLE hospital_repayment_counter (
    pharmacy_id UUID PRIMARY KEY REFERENCES pharmacy (id) ON DELETE CASCADE,
    last_number INTEGER NOT NULL,
    CONSTRAINT hospital_repayment_counter_positive CHECK (last_number > 0)
);

CREATE TABLE hospital_repayment (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    hospital_id UUID NOT NULL REFERENCES hospital (id) ON DELETE CASCADE,
    code TEXT NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    mode TEXT NOT NULL,
    note TEXT,
    idempotency_key TEXT NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    actor_account_id UUID NOT NULL,
    CONSTRAINT hospital_repayment_code UNIQUE (pharmacy_id, code),
    CONSTRAINT hospital_repayment_once UNIQUE (pharmacy_id, hospital_id, idempotency_key),
    CONSTRAINT hospital_repayment_amount CHECK (amount > 0),
    CONSTRAINT hospital_repayment_mode CHECK (mode IN ('cash', 'upi', 'card'))
);

CREATE INDEX hospital_repayment_hospital
    ON hospital_repayment (pharmacy_id, hospital_id, recorded_at DESC);

ALTER TABLE bill
    ADD COLUMN hospital_id UUID REFERENCES hospital (id);

ALTER TABLE bill DROP CONSTRAINT bill_channel;
ALTER TABLE bill
    ADD CONSTRAINT bill_channel CHECK (channel IN ('counter', 'online', 'hospital'));

ALTER TABLE bill DROP CONSTRAINT bill_order_channel;
ALTER TABLE bill
    ADD CONSTRAINT bill_order_channel CHECK (
        (channel = 'counter' AND order_id IS NULL AND hospital_id IS NULL)
        OR (channel = 'online' AND order_id IS NOT NULL AND hospital_id IS NULL)
        OR (channel = 'hospital' AND order_id IS NULL AND hospital_id IS NOT NULL)
    );

ALTER TABLE bill
    ADD CONSTRAINT bill_hospital_tender CHECK (
        channel <> 'hospital' OR tender = 'udhaar'
    );
