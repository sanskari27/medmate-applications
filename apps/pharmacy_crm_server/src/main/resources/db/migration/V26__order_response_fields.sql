-- Fee parts, checkout instructions, handover, and the sealed parcel photo.
-- V24 and V25 are reserved. Old rows keep 0.00 for the fee parts.

ALTER TABLE customer_order
    ADD COLUMN delivery_instructions TEXT,
    ADD COLUMN tax_total NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN handling_fee NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN cod_fee NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN instant_fee NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN handed_to TEXT,
    ADD COLUMN handed_to_name TEXT;

ALTER TABLE customer_order
    ADD CONSTRAINT customer_order_fee_parts CHECK (
        tax_total >= 0
        AND handling_fee >= 0
        AND cod_fee >= 0
        AND instant_fee >= 0
    ),
    ADD CONSTRAINT customer_order_instructions CHECK (
        delivery_instructions IS NULL OR char_length(delivery_instructions) BETWEEN 1 AND 240
    ),
    ADD CONSTRAINT customer_order_handover CHECK (
        handed_to IS NULL OR handed_to IN ('customer', 'family')
    ),
    ADD CONSTRAINT customer_order_handover_name CHECK (
        handed_to_name IS NULL OR char_length(handed_to_name) BETWEEN 1 AND 80
    );

CREATE TABLE order_parcel_photo (
    order_id UUID PRIMARY KEY REFERENCES customer_order (id) ON DELETE CASCADE,
    content_type TEXT NOT NULL,
    file_name TEXT NOT NULL,
    body BYTEA NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT order_parcel_photo_type CHECK (content_type IN ('image/jpeg', 'image/png')),
    CONSTRAINT order_parcel_photo_name CHECK (char_length(file_name) BETWEEN 1 AND 120)
);
