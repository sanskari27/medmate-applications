ALTER TABLE customer_order
    DROP CONSTRAINT customer_order_payment_status;

ALTER TABLE customer_order
    ADD CONSTRAINT customer_order_payment_status CHECK (
        payment_status IN ('NOT_REQUIRED', 'PENDING', 'PAID', 'FAILED', 'REFUNDED'));
