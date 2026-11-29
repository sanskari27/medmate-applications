ALTER TABLE customer_order
    ADD COLUMN delivery_type TEXT NOT NULL DEFAULT 'STANDARD',
    ADD COLUMN instant_fee NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD CONSTRAINT customer_order_delivery_type
        CHECK (delivery_type IN ('INSTANT', 'STANDARD'));

ALTER TABLE customer_order
    ALTER COLUMN delivery_type DROP DEFAULT;
