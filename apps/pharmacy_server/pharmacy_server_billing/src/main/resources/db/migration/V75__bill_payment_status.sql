ALTER TABLE bill
    ADD COLUMN IF NOT EXISTS payment_status TEXT NOT NULL DEFAULT 'paid';

ALTER TABLE bill
    DROP CONSTRAINT IF EXISTS bill_payment_status;

ALTER TABLE bill
    ADD CONSTRAINT bill_payment_status CHECK (payment_status IN ('paid', 'unpaid', 'cancelled'));

CREATE INDEX IF NOT EXISTS bill_order_payment
    ON bill (order_id, payment_status)
    WHERE order_id IS NOT NULL;
