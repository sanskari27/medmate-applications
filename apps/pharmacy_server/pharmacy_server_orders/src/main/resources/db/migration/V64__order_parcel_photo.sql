CREATE TABLE order_parcel_photo (
    order_id UUID PRIMARY KEY REFERENCES customer_order (id) ON DELETE CASCADE,
    object_key TEXT NOT NULL,
    content_type TEXT NOT NULL,
    file_name TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT order_parcel_photo_type CHECK (content_type IN ('image/jpeg', 'image/png')),
    CONSTRAINT order_parcel_photo_name_len CHECK (char_length(file_name) BETWEEN 1 AND 120)
);
