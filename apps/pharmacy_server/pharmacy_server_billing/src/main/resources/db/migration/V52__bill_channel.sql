ALTER TABLE bill
    ADD COLUMN IF NOT EXISTS channel TEXT NOT NULL DEFAULT 'counter',
    ADD COLUMN IF NOT EXISTS order_id UUID REFERENCES customer_order (id);

ALTER TABLE bill
    DROP CONSTRAINT IF EXISTS bill_channel;

ALTER TABLE bill
    ADD CONSTRAINT bill_channel CHECK (channel IN ('counter', 'online'));

ALTER TABLE bill
    DROP CONSTRAINT IF EXISTS bill_online_order;

ALTER TABLE bill
    ADD CONSTRAINT bill_online_order CHECK (
        (channel = 'counter' AND order_id IS NULL)
        OR (channel = 'online' AND order_id IS NOT NULL));

CREATE UNIQUE INDEX IF NOT EXISTS bill_pharmacy_order
    ON bill (pharmacy_id, order_id)
    WHERE order_id IS NOT NULL;
