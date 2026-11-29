ALTER TABLE customer_cart
    ADD COLUMN delivery_type TEXT,
    ADD CONSTRAINT customer_cart_delivery_type
        CHECK (delivery_type IN ('INSTANT', 'STANDARD'));
