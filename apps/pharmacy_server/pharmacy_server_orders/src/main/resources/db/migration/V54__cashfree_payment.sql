ALTER TABLE customer_order
    ADD COLUMN payment_status TEXT NOT NULL DEFAULT 'NOT_REQUIRED',
    ADD COLUMN cashfree_order_id TEXT,
    ADD COLUMN payment_session_id TEXT;

ALTER TABLE customer_order
    DROP CONSTRAINT IF EXISTS customer_order_status;

ALTER TABLE customer_order
    ADD CONSTRAINT customer_order_status CHECK (
        status IN (
            'PAYMENT_PENDING',
            'PRESCRIPTION_PENDING',
            'PHARMACIST_RX_PENDING',
            'CONFIRMATION_PENDING',
            'ASSIGNING_RIDER',
            'RIDER_ASSIGNED',
            'RIDER_ON_THE_WAY',
            'DELIVERED',
            'CANCELLED'));

ALTER TABLE customer_order
    ADD CONSTRAINT customer_order_payment_status CHECK (
        payment_status IN ('NOT_REQUIRED', 'PENDING', 'PAID', 'FAILED'));

CREATE UNIQUE INDEX customer_order_cashfree
    ON customer_order (cashfree_order_id)
    WHERE cashfree_order_id IS NOT NULL;
