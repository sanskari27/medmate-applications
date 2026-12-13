-- Clinical requests: a prescription file, or one named medicine. Not a care dose
-- and not an order. Approval expires on expires_on; that day is still valid.

CREATE TABLE prescription_upload (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    file_name VARCHAR(120) NOT NULL,
    content_type VARCHAR(32) NOT NULL,
    object_key TEXT NOT NULL,
    status VARCHAR(16) NOT NULL,
    rejection_reason VARCHAR(240),
    reviewer_account_id UUID REFERENCES account (id),
    expires_on DATE,
    created_at TIMESTAMPTZ NOT NULL,
    reviewed_at TIMESTAMPTZ,
    CONSTRAINT prescription_upload_object_key UNIQUE (object_key),
    CONSTRAINT prescription_upload_status CHECK (status IN ('pending', 'approved', 'rejected')),
    CONSTRAINT prescription_upload_type CHECK (
        content_type IN ('application/pdf', 'image/jpeg', 'image/png', 'image/webp')
    ),
    CONSTRAINT prescription_upload_name CHECK (length(file_name) BETWEEN 1 AND 120),
    CONSTRAINT prescription_upload_reason CHECK (
        rejection_reason IS NULL OR length(rejection_reason) BETWEEN 1 AND 240
    ),
    CONSTRAINT prescription_upload_review CHECK (
        (
            status = 'pending'
            AND rejection_reason IS NULL
            AND reviewer_account_id IS NULL
            AND reviewed_at IS NULL
            AND expires_on IS NULL
        )
        OR (
            status = 'approved'
            AND rejection_reason IS NULL
            AND reviewer_account_id IS NOT NULL
            AND reviewed_at IS NOT NULL
            AND expires_on IS NOT NULL
        )
        OR (
            status = 'rejected'
            AND rejection_reason IS NOT NULL
            AND reviewer_account_id IS NOT NULL
            AND reviewed_at IS NOT NULL
            AND expires_on IS NULL
        )
    )
);

CREATE INDEX prescription_upload_account_idx
    ON prescription_upload (account_id, created_at DESC, id DESC);

CREATE INDEX prescription_upload_status_idx
    ON prescription_upload (status, created_at DESC, id DESC);

CREATE TABLE prescription_upload_line (
    id UUID PRIMARY KEY,
    upload_id UUID NOT NULL REFERENCES prescription_upload (id) ON DELETE CASCADE,
    product_id TEXT NOT NULL,
    name TEXT NOT NULL,
    qty INTEGER NOT NULL,
    CONSTRAINT prescription_upload_line_product UNIQUE (upload_id, product_id),
    CONSTRAINT prescription_upload_line_qty CHECK (qty BETWEEN 1 AND 99),
    CONSTRAINT prescription_upload_line_text CHECK (
        length(product_id) BETWEEN 1 AND 80 AND length(name) BETWEEN 1 AND 120
    )
);

CREATE TABLE medicine_request (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    name VARCHAR(120) NOT NULL,
    details VARCHAR(240),
    qty INTEGER NOT NULL,
    prescription VARCHAR(16) NOT NULL,
    prescription_upload_id UUID REFERENCES prescription_upload (id) ON DELETE SET NULL,
    timing VARCHAR(16) NOT NULL,
    needed_at TIMESTAMPTZ,
    address_id UUID REFERENCES customer_delivery_address (id) ON DELETE SET NULL,
    address_line VARCHAR(240) NOT NULL,
    phone VARCHAR(13) NOT NULL,
    note VARCHAR(500),
    status VARCHAR(16) NOT NULL,
    rejection_reason VARCHAR(240),
    product_id TEXT,
    product_name VARCHAR(120),
    reviewer_account_id UUID REFERENCES account (id),
    expires_on DATE,
    created_at TIMESTAMPTZ NOT NULL,
    reviewed_at TIMESTAMPTZ,
    CONSTRAINT medicine_request_status CHECK (
        status IN ('pending', 'completed', 'rejected', 'cancelled')
    ),
    CONSTRAINT medicine_request_prescription CHECK (
        prescription IN ('required', 'not_required', 'unsure')
    ),
    CONSTRAINT medicine_request_timing CHECK (timing IN ('asap', 'scheduled')),
    CONSTRAINT medicine_request_qty CHECK (qty BETWEEN 1 AND 99),
    CONSTRAINT medicine_request_name CHECK (length(name) BETWEEN 1 AND 120),
    CONSTRAINT medicine_request_phone CHECK (length(phone) = 13 AND left(phone, 3) = '+91'),
    CONSTRAINT medicine_request_details CHECK (
        details IS NULL OR length(details) BETWEEN 1 AND 240
    ),
    CONSTRAINT medicine_request_note CHECK (note IS NULL OR length(note) BETWEEN 1 AND 500),
    CONSTRAINT medicine_request_address CHECK (length(address_line) BETWEEN 1 AND 240),
    CONSTRAINT medicine_request_needed CHECK (
        (timing = 'asap' AND needed_at IS NULL)
        OR (timing = 'scheduled' AND needed_at IS NOT NULL)
    ),
    CONSTRAINT medicine_request_review CHECK (
        (
            status = 'pending'
            AND rejection_reason IS NULL
            AND product_id IS NULL
            AND product_name IS NULL
            AND reviewer_account_id IS NULL
            AND reviewed_at IS NULL
            AND expires_on IS NULL
        )
        OR (
            status = 'completed'
            AND rejection_reason IS NULL
            AND product_id IS NOT NULL
            AND length(product_id) BETWEEN 1 AND 80
            AND product_name IS NOT NULL
            AND length(product_name) BETWEEN 1 AND 120
            AND reviewer_account_id IS NOT NULL
            AND reviewed_at IS NOT NULL
            AND expires_on IS NOT NULL
        )
        OR (
            status = 'rejected'
            AND rejection_reason IS NOT NULL
            AND length(rejection_reason) BETWEEN 1 AND 240
            AND product_id IS NULL
            AND product_name IS NULL
            AND reviewer_account_id IS NOT NULL
            AND reviewed_at IS NOT NULL
            AND expires_on IS NULL
        )
        OR (
            status = 'cancelled'
            AND rejection_reason IS NULL
            AND product_id IS NULL
            AND product_name IS NULL
            AND reviewer_account_id IS NULL
            AND reviewed_at IS NULL
            AND expires_on IS NULL
        )
    )
);

CREATE INDEX medicine_request_account_idx
    ON medicine_request (account_id, created_at DESC, id DESC);

CREATE INDEX medicine_request_status_idx
    ON medicine_request (status, created_at DESC, id DESC);

ALTER TABLE customer_cart
    ADD CONSTRAINT customer_cart_prescription_fk
    FOREIGN KEY (prescription_upload_id) REFERENCES prescription_upload (id) ON DELETE SET NULL;
