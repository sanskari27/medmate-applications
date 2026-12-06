ALTER TABLE customer_order
    ADD COLUMN delivery_otp TEXT,
    ADD COLUMN delivery_otp_attempts INTEGER NOT NULL DEFAULT 0;

UPDATE customer_order
SET delivery_otp = lpad((floor(random() * 10000))::int::text, 4, '0')
WHERE delivery_otp IS NULL;

ALTER TABLE customer_order
    ALTER COLUMN delivery_otp SET NOT NULL;

ALTER TABLE customer_order
    ADD CONSTRAINT customer_order_delivery_otp CHECK (delivery_otp ~ '^[0-9]{4}$'),
    ADD CONSTRAINT customer_order_delivery_otp_attempts CHECK (delivery_otp_attempts >= 0);
