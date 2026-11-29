UPDATE customer_order
    SET status = 'ASSIGNING_RIDER'
    WHERE status = 'ORDER_CONFIRMED';

ALTER TABLE customer_order
    DROP CONSTRAINT IF EXISTS customer_order_status;

ALTER TABLE customer_order
    ADD CONSTRAINT customer_order_status CHECK (
        status IN (
            'PRESCRIPTION_PENDING',
            'PHARMACIST_RX_PENDING',
            'CONFIRMATION_PENDING',
            'ASSIGNING_RIDER',
            'RIDER_ASSIGNED',
            'RIDER_ON_THE_WAY',
            'DELIVERED',
            'CANCELLED'));

ALTER TABLE customer_order
    ADD COLUMN IF NOT EXISTS rider_account_id UUID REFERENCES account (id),
    ADD COLUMN IF NOT EXISTS status_note TEXT;

ALTER TABLE customer_order
    DROP CONSTRAINT IF EXISTS customer_order_status_note_len;

ALTER TABLE customer_order
    ADD CONSTRAINT customer_order_status_note_len CHECK (
        status_note IS NULL OR char_length(status_note) BETWEEN 1 AND 240);

CREATE INDEX IF NOT EXISTS customer_order_status_created
    ON customer_order (status, created_at DESC, id DESC);

CREATE INDEX IF NOT EXISTS customer_order_rider
    ON customer_order (rider_account_id, updated_at DESC, id DESC)
    WHERE rider_account_id IS NOT NULL;
