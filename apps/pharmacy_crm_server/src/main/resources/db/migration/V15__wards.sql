-- Hospital bed board. A stay is one row. Discharge stores room rent; it is not a tax invoice.
-- shortcut: doctor_id is checked in the service, add a foreign key when a doctor delete must fail.

CREATE TABLE ward (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    code TEXT NOT NULL,
    code_key TEXT NOT NULL,
    floor TEXT,
    category TEXT NOT NULL,
    beds INTEGER NOT NULL,
    sister TEXT,
    daily_rate NUMERIC(14, 2) NOT NULL,
    beds_held INTEGER NOT NULL,
    under_maintenance BOOLEAN NOT NULL,
    maintenance_note TEXT,
    CONSTRAINT ward_code_key UNIQUE (pharmacy_id, code_key),
    CONSTRAINT ward_category CHECK (
        category IN ('General', 'ICU', 'Pediatric', 'Maternity', 'Surgical', 'Private')
    ),
    CONSTRAINT ward_beds CHECK (beds BETWEEN 1 AND 200),
    CONSTRAINT ward_beds_held CHECK (beds_held >= 0 AND beds_held <= beds),
    CONSTRAINT ward_daily_rate CHECK (daily_rate >= 0)
);

CREATE INDEX ward_pharmacy_name
    ON ward (pharmacy_id, lower(name), lower(code));

CREATE TABLE admission (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    ward_id UUID NOT NULL REFERENCES ward (id) ON DELETE RESTRICT,
    name TEXT NOT NULL,
    uhid TEXT NOT NULL,
    uhid_key TEXT NOT NULL,
    phone TEXT,
    age INTEGER,
    gender TEXT,
    bed TEXT NOT NULL,
    bed_number INTEGER NOT NULL,
    doctor_id UUID,
    doctor TEXT,
    diagnosis TEXT,
    payer_type TEXT NOT NULL,
    insurer TEXT,
    policy_no TEXT,
    admitted_at TIMESTAMPTZ NOT NULL,
    status TEXT NOT NULL,
    discharged_at TIMESTAMPTZ,
    pay_mode TEXT,
    rate_used NUMERIC(14, 2),
    settled_amount NUMERIC(18, 2),
    CONSTRAINT admission_status CHECK (status IN ('admitted', 'discharged')),
    CONSTRAINT admission_payer CHECK (payer_type IN ('self', 'insurance')),
    CONSTRAINT admission_bed_number CHECK (bed_number >= 1),
    CONSTRAINT admission_age CHECK (age IS NULL OR age BETWEEN 0 AND 150),
    CONSTRAINT admission_gender CHECK (
        gender IS NULL OR gender IN ('Male', 'Female', 'Other')
    ),
    CONSTRAINT admission_pay_mode CHECK (
        pay_mode IS NULL OR pay_mode IN ('cash', 'upi', 'card', 'insurance')
    )
);

CREATE UNIQUE INDEX admission_open_uhid
    ON admission (pharmacy_id, uhid_key)
    WHERE status = 'admitted';

CREATE INDEX admission_pharmacy_status
    ON admission (pharmacy_id, status, admitted_at DESC);
