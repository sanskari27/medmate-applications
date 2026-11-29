ALTER TABLE customer_cart
    ADD COLUMN payment_method TEXT,
    ADD CONSTRAINT customer_cart_payment_method
        CHECK (payment_method IN ('COD', 'CARD', 'UPI'));
