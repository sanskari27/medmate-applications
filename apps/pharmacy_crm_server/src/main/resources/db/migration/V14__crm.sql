-- Counter patient file. Not the mobile customer account. customer_account_id stays null
-- until the customer module links a phone. Clinical notes stay on this row.

CREATE TABLE patient (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    phone TEXT NOT NULL,
    name TEXT NOT NULL,
    orders INTEGER NOT NULL,
    units INTEGER NOT NULL,
    spent NUMERIC(14, 2) NOT NULL,
    paid_spend NUMERIC(14, 2) NOT NULL,
    rx BOOLEAN NOT NULL,
    first_at TIMESTAMPTZ NOT NULL,
    first_number TEXT NOT NULL,
    last_at TIMESTAMPTZ NOT NULL,
    udhaar_given NUMERIC(14, 2) NOT NULL,
    udhaar_returned NUMERIC(14, 2) NOT NULL,
    repaid NUMERIC(14, 2) NOT NULL,
    redeemed_points INTEGER NOT NULL,
    credit_limit NUMERIC(14, 2) NOT NULL DEFAULT 0,
    customer_account_id UUID,
    age INTEGER,
    gender TEXT,
    blood_group TEXT,
    conditions TEXT,
    allergies TEXT,
    note TEXT,
    consent BOOLEAN NOT NULL DEFAULT FALSE,
    chronic BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT patient_phone UNIQUE (pharmacy_id, phone),
    CONSTRAINT patient_phone_digits CHECK (phone ~ '^[0-9]{10}$'),
    CONSTRAINT patient_counts CHECK (orders >= 0 AND units >= 0 AND redeemed_points >= 0),
    CONSTRAINT patient_age CHECK (age IS NULL OR (age >= 0 AND age <= 120)),
    CONSTRAINT patient_gender CHECK (gender IS NULL OR gender IN ('Male', 'Female', 'Other')),
    CONSTRAINT patient_money CHECK (
        spent >= 0
        AND paid_spend >= 0
        AND udhaar_given >= 0
        AND udhaar_returned >= 0
        AND repaid >= 0
        AND credit_limit >= 0
    )
);

CREATE TABLE patient_sale (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    phone TEXT NOT NULL,
    number TEXT NOT NULL,
    sold_at TIMESTAMPTZ NOT NULL,
    payable NUMERIC(14, 2) NOT NULL,
    tender TEXT NOT NULL,
    units INTEGER NOT NULL,
    prescribed BOOLEAN NOT NULL,
    CONSTRAINT patient_sale_number UNIQUE (pharmacy_id, number),
    CONSTRAINT patient_sale_patient
        FOREIGN KEY (pharmacy_id, phone) REFERENCES patient (pharmacy_id, phone) ON DELETE CASCADE,
    CONSTRAINT patient_sale_units CHECK (units >= 0 AND payable >= 0),
    CONSTRAINT patient_sale_tender CHECK (tender IN ('cash', 'udhaar', 'card', 'upi', 'cod'))
);

CREATE INDEX patient_sale_phone ON patient_sale (pharmacy_id, phone, sold_at DESC, number DESC);

CREATE TABLE patient_udhaar (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    phone TEXT NOT NULL,
    number TEXT NOT NULL,
    sold_at TIMESTAMPTZ NOT NULL,
    payable NUMERIC(14, 2) NOT NULL,
    returned NUMERIC(14, 2) NOT NULL,
    CONSTRAINT patient_udhaar_number UNIQUE (pharmacy_id, number),
    CONSTRAINT patient_udhaar_patient
        FOREIGN KEY (pharmacy_id, phone) REFERENCES patient (pharmacy_id, phone) ON DELETE CASCADE,
    CONSTRAINT patient_udhaar_money CHECK (payable >= 0 AND returned >= 0)
);

CREATE INDEX patient_udhaar_phone ON patient_udhaar (pharmacy_id, phone, sold_at, number);

CREATE TABLE credit_repayment_counter (
    pharmacy_id UUID PRIMARY KEY REFERENCES pharmacy (id) ON DELETE CASCADE,
    last_number INTEGER NOT NULL,
    CONSTRAINT credit_repayment_counter_positive CHECK (last_number > 0)
);

CREATE TABLE credit_repayment (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    phone TEXT NOT NULL,
    code TEXT NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    mode TEXT NOT NULL,
    note TEXT,
    idempotency_key TEXT NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    actor_account_id UUID NOT NULL,
    CONSTRAINT credit_repayment_code UNIQUE (pharmacy_id, code),
    CONSTRAINT credit_repayment_once UNIQUE (pharmacy_id, phone, idempotency_key),
    CONSTRAINT credit_repayment_patient
        FOREIGN KEY (pharmacy_id, phone) REFERENCES patient (pharmacy_id, phone) ON DELETE CASCADE,
    CONSTRAINT credit_repayment_amount CHECK (amount > 0),
    CONSTRAINT credit_repayment_mode CHECK (mode IN ('cash', 'upi', 'card')),
    CONSTRAINT credit_repayment_phone CHECK (phone ~ '^[0-9]{10}$')
);

CREATE TABLE patient_reminder (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    phone TEXT NOT NULL,
    kind TEXT NOT NULL,
    channel TEXT NOT NULL,
    run_at TIMESTAMPTZ NOT NULL,
    status TEXT NOT NULL,
    sent_at TIMESTAMPTZ,
    CONSTRAINT patient_reminder_patient
        FOREIGN KEY (pharmacy_id, phone) REFERENCES patient (pharmacy_id, phone) ON DELETE CASCADE,
    CONSTRAINT patient_reminder_kind CHECK (kind IN ('refill', 'adherence', 'followup', 'winback')),
    CONSTRAINT patient_reminder_channel CHECK (channel IN ('whatsapp', 'sms')),
    CONSTRAINT patient_reminder_status CHECK (status IN ('pending', 'sent')),
    CONSTRAINT patient_reminder_sent CHECK (
        (status = 'pending' AND sent_at IS NULL) OR (status = 'sent' AND sent_at IS NOT NULL)
    ),
    CONSTRAINT patient_reminder_phone CHECK (phone ~ '^[0-9]{10}$')
);

CREATE INDEX patient_reminder_pharmacy ON patient_reminder (pharmacy_id, run_at DESC);

CREATE TABLE loyalty_redemption (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    phone TEXT NOT NULL,
    points INTEGER NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT loyalty_redemption_patient
        FOREIGN KEY (pharmacy_id, phone) REFERENCES patient (pharmacy_id, phone) ON DELETE CASCADE,
    CONSTRAINT loyalty_redemption_points CHECK (points > 0 AND points <= 50 AND amount = points),
    CONSTRAINT loyalty_redemption_phone CHECK (phone ~ '^[0-9]{10}$')
);

CREATE TABLE patient_feedback (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    phone TEXT NOT NULL,
    rating INTEGER NOT NULL,
    nps INTEGER,
    comment TEXT,
    recorded_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT patient_feedback_patient
        FOREIGN KEY (pharmacy_id, phone) REFERENCES patient (pharmacy_id, phone) ON DELETE CASCADE,
    CONSTRAINT patient_feedback_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT patient_feedback_nps CHECK (nps IS NULL OR nps BETWEEN 0 AND 10),
    CONSTRAINT patient_feedback_phone CHECK (phone ~ '^[0-9]{10}$')
);

CREATE INDEX patient_feedback_pharmacy ON patient_feedback (pharmacy_id, recorded_at DESC);

CREATE TABLE crm_campaign (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    segment TEXT NOT NULL,
    channel TEXT NOT NULL,
    message TEXT NOT NULL,
    offer_label TEXT,
    reach INTEGER NOT NULL,
    audience TEXT NOT NULL,
    run_at TIMESTAMPTZ NOT NULL,
    status TEXT NOT NULL,
    sent_at TIMESTAMPTZ,
    CONSTRAINT crm_campaign_channel CHECK (channel IN ('whatsapp', 'sms')),
    CONSTRAINT crm_campaign_reach CHECK (reach >= 0),
    CONSTRAINT crm_campaign_status CHECK (status IN ('pending', 'sent')),
    CONSTRAINT crm_campaign_sent CHECK (
        (status = 'pending' AND sent_at IS NULL) OR (status = 'sent' AND sent_at IS NOT NULL)
    )
);

CREATE INDEX crm_campaign_pharmacy ON crm_campaign (pharmacy_id, run_at DESC);

CREATE TABLE patient_export (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    actor_account_id UUID NOT NULL,
    exported_at TIMESTAMPTZ NOT NULL
);
