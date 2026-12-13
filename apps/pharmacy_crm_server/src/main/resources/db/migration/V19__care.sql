-- Home cabinet. Not the CRM patient chart and not a prescription upload.
-- Dose stock is the care row only. Pharmacy inventory is a different table.
-- shortcut: care_reminder.sent_at stays null until a worker exists.

CREATE TABLE customer_family_member (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    display_name TEXT NOT NULL,
    relation TEXT NOT NULL,
    age_years INTEGER,
    birthday DATE,
    conditions TEXT NOT NULL DEFAULT '',
    allergies TEXT NOT NULL DEFAULT '',
    mobile TEXT,
    consent BOOLEAN NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT family_relation CHECK (
        relation IN (
            'self', 'mother', 'father', 'spouse', 'son', 'daughter',
            'brother', 'sister', 'grandmother', 'grandfather', 'other'
        )
    ),
    CONSTRAINT family_name CHECK (char_length(display_name) BETWEEN 1 AND 80),
    CONSTRAINT family_shape CHECK (
        (
            relation = 'self'
            AND consent
            AND age_years IS NULL
            AND birthday IS NULL
            AND mobile IS NULL
        )
        OR (
            relation <> 'self'
            AND consent
            AND ((age_years IS NULL) <> (birthday IS NULL))
        )
    ),
    CONSTRAINT family_age CHECK (age_years IS NULL OR age_years BETWEEN 0 AND 120),
    CONSTRAINT family_mobile CHECK (mobile IS NULL OR mobile ~ '^\+91[6-9][0-9]{9}$')
);

CREATE UNIQUE INDEX customer_family_one_self
    ON customer_family_member (account_id)
    WHERE relation = 'self';

CREATE INDEX customer_family_account ON customer_family_member (account_id, display_name, id);

CREATE TABLE customer_prescription (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    source TEXT NOT NULL,
    issued_on DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT prescription_source CHECK (char_length(source) BETWEEN 1 AND 80)
);

CREATE INDEX customer_prescription_account
    ON customer_prescription (account_id, issued_on DESC, created_at DESC, id DESC);

CREATE TABLE customer_prescription_line (
    id UUID PRIMARY KEY,
    prescription_id UUID NOT NULL REFERENCES customer_prescription (id) ON DELETE CASCADE,
    product_id TEXT,
    name TEXT NOT NULL,
    dose_label TEXT NOT NULL,
    scheduled BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT prescription_line_name CHECK (char_length(name) BETWEEN 1 AND 120),
    CONSTRAINT prescription_line_label CHECK (char_length(dose_label) BETWEEN 1 AND 80)
);

CREATE INDEX customer_prescription_line_prescription
    ON customer_prescription_line (prescription_id, name, id);

CREATE TABLE customer_medicine (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES customer_family_member (id) ON DELETE CASCADE,
    prescription_line_id UUID REFERENCES customer_prescription_line (id) ON DELETE SET NULL,
    product_id TEXT,
    name TEXT NOT NULL,
    dose_amount NUMERIC(12, 2) NOT NULL,
    dose_unit TEXT NOT NULL,
    food TEXT NOT NULL,
    weekdays TEXT NOT NULL,
    starts_on DATE NOT NULL,
    ends_on DATE,
    stock_units NUMERIC(12, 2) NOT NULL,
    units_per_dose NUMERIC(12, 2) NOT NULL,
    reminders BOOLEAN NOT NULL,
    note TEXT,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT medicine_name CHECK (char_length(name) BETWEEN 1 AND 120),
    CONSTRAINT medicine_unit CHECK (dose_unit IN ('tablet', 'capsule', 'ml')),
    CONSTRAINT medicine_food CHECK (food IN ('before', 'after', 'any')),
    CONSTRAINT medicine_weekdays CHECK (weekdays ~ '^[01]{7}$' AND weekdays <> '0000000'),
    CONSTRAINT medicine_dates CHECK (ends_on IS NULL OR ends_on >= starts_on),
    CONSTRAINT medicine_dose CHECK (dose_amount > 0 AND dose_amount <= 1000),
    CONSTRAINT medicine_stock CHECK (stock_units >= 0 AND stock_units <= 1000),
    CONSTRAINT medicine_units CHECK (units_per_dose = dose_amount),
    CONSTRAINT medicine_note CHECK (note IS NULL OR char_length(note) <= 120)
);

CREATE UNIQUE INDEX customer_medicine_prescription_line
    ON customer_medicine (prescription_line_id)
    WHERE prescription_line_id IS NOT NULL;

CREATE INDEX customer_medicine_account ON customer_medicine (account_id, name, id);

CREATE TABLE customer_medicine_time (
    id UUID PRIMARY KEY,
    medicine_id UUID NOT NULL REFERENCES customer_medicine (id) ON DELETE CASCADE,
    local_time TIME NOT NULL,
    CONSTRAINT medicine_time_once UNIQUE (medicine_id, local_time)
);

CREATE TABLE customer_dose (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    medicine_id UUID NOT NULL REFERENCES customer_medicine (id) ON DELETE CASCADE,
    member_id UUID NOT NULL REFERENCES customer_family_member (id) ON DELETE CASCADE,
    scheduled_on DATE NOT NULL,
    scheduled_at TIME NOT NULL,
    status TEXT NOT NULL,
    acted_at TIMESTAMPTZ,
    units_removed NUMERIC(12, 2),
    CONSTRAINT dose_status CHECK (status IN ('pending', 'taken', 'skipped')),
    CONSTRAINT dose_removed CHECK (units_removed IS NULL OR units_removed >= 0),
    CONSTRAINT dose_once UNIQUE (medicine_id, scheduled_on, scheduled_at)
);

CREATE INDEX customer_dose_account ON customer_dose (account_id, scheduled_on, scheduled_at);

CREATE TABLE care_reminder (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    dose_id UUID NOT NULL REFERENCES customer_dose (id) ON DELETE CASCADE,
    run_at TIMESTAMPTZ NOT NULL,
    sent_at TIMESTAMPTZ,
    CONSTRAINT care_reminder_dose UNIQUE (dose_id)
);

CREATE INDEX care_reminder_account ON care_reminder (account_id, run_at);
