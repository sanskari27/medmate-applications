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
    verification_status TEXT NOT NULL,
    online BOOLEAN NOT NULL DEFAULT FALSE,
    submitted_at TIMESTAMPTZ,
    reviewed_at TIMESTAMPTZ,
    review_comment TEXT,
    reviewer_account_id UUID REFERENCES account (id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_profile_partner_type CHECK (
        partner_type IS NULL OR partner_type IN ('DELIVERY_PARTNER', 'MEDMATE_EMPLOYEE')
    ),
    CONSTRAINT rider_profile_status CHECK (
        verification_status IN ('incomplete', 'pending', 'approved', 'rejected')
    )
);

CREATE TABLE rider_document (
    account_id UUID NOT NULL REFERENCES rider_profile (account_id) ON DELETE CASCADE,
    slot TEXT NOT NULL,
    file_name TEXT NOT NULL,
    content_type TEXT NOT NULL,
    object_key TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (account_id, slot),
    CONSTRAINT rider_document_slot CHECK (
        slot IN ('aadhaar', 'pan', 'driving_licence', 'registration_certificate', 'insurance')
    )
);

CREATE TABLE rider_photo (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES rider_profile (account_id) ON DELETE CASCADE,
    sort_order INTEGER NOT NULL,
    file_name TEXT NOT NULL,
    content_type TEXT NOT NULL,
    object_key TEXT NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_photo_sort UNIQUE (account_id, sort_order),
    CONSTRAINT rider_photo_latitude CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT rider_photo_longitude CHECK (longitude BETWEEN -180 AND 180)
);

CREATE INDEX rider_profile_status ON rider_profile (verification_status, submitted_at DESC, account_id);
CREATE INDEX rider_photo_account ON rider_photo (account_id, sort_order);
