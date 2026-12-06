ALTER TABLE support_message
    ADD COLUMN image_type TEXT,
    ADD COLUMN image_bytes BYTEA,
    ADD CONSTRAINT support_message_image_pair CHECK (
        (image_type IS NULL AND image_bytes IS NULL)
        OR (
            image_type IN ('image/jpeg', 'image/png', 'image/webp')
            AND image_bytes IS NOT NULL
            AND octet_length(image_bytes) BETWEEN 1 AND 2000000
        )
    );
