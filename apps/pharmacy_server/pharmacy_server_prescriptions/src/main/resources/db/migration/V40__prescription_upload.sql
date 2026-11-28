CREATE TABLE prescription_upload (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    object_key TEXT NOT NULL UNIQUE,
    content_type TEXT NOT NULL,
    file_name TEXT NOT NULL,
    status TEXT NOT NULL,
    rejection_reason TEXT,
    reviewer_account_id UUID REFERENCES account (id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT prescription_upload_status CHECK (status IN ('pending', 'approved', 'rejected')),
    CONSTRAINT prescription_upload_type CHECK (
        content_type IN ('application/pdf', 'image/jpeg', 'image/png', 'image/webp')),
    CONSTRAINT prescription_upload_name_len CHECK (char_length(file_name) BETWEEN 1 AND 120),
    CONSTRAINT prescription_upload_reason CHECK (
        (status = 'rejected' AND rejection_reason IS NOT NULL AND char_length(rejection_reason) BETWEEN 1 AND 240)
        OR (status <> 'rejected' AND rejection_reason IS NULL)),
    CONSTRAINT prescription_upload_review CHECK (
        (status = 'pending' AND reviewer_account_id IS NULL AND reviewed_at IS NULL)
        OR (status <> 'pending' AND reviewer_account_id IS NOT NULL AND reviewed_at IS NOT NULL))
);

CREATE INDEX prescription_upload_account
    ON prescription_upload (account_id, created_at DESC, id DESC);

CREATE INDEX prescription_upload_queue
    ON prescription_upload (status, created_at DESC, id DESC);

CREATE TABLE prescription_upload_line (
    id UUID PRIMARY KEY,
    prescription_id UUID NOT NULL REFERENCES prescription_upload (id) ON DELETE CASCADE,
    product_id TEXT NOT NULL,
    name TEXT NOT NULL,
    qty INTEGER NOT NULL,
    CONSTRAINT prescription_upload_line_product UNIQUE (prescription_id, product_id),
    CONSTRAINT prescription_upload_line_name_len CHECK (char_length(name) BETWEEN 1 AND 120),
    CONSTRAINT prescription_upload_line_qty CHECK (qty >= 1 AND qty <= 99)
);

CREATE INDEX prescription_upload_line_prescription
    ON prescription_upload_line (prescription_id, name, product_id);

ALTER TABLE customer_cart
    ADD COLUMN prescription_upload_id UUID REFERENCES prescription_upload (id) ON DELETE SET NULL;
