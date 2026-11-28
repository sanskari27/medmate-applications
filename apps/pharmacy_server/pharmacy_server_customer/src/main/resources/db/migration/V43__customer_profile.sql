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
    CONSTRAINT customer_profile_gender CHECK (gender IS NULL OR gender IN ('female', 'male', 'other')),
    CONSTRAINT customer_profile_blood CHECK (
        blood_group IS NULL OR blood_group IN ('A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-')
    )
);

CREATE TABLE customer_partner_interest (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    pharmacy_name TEXT NOT NULL,
    area TEXT NOT NULL,
    phone TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);
