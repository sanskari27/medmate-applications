-- A stale copy of a batch or an order must not overwrite a newer one.
ALTER TABLE inventory_batch ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE customer_order ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- Rewards and returned credit are written once per order.
ALTER TABLE wallet_entry ADD COLUMN order_id UUID;
ALTER TABLE wallet_entry DROP CONSTRAINT wallet_entry_shape;
ALTER TABLE wallet_entry ADD CONSTRAINT wallet_entry_shape CHECK (
    (kind = 'order' AND amount = 15)
    OR (kind = 'referral' AND amount = 100)
    OR (kind = 'refund' AND amount > 0 AND order_id IS NOT NULL)
    OR (kind = 'payment' AND amount < 0)
);
CREATE UNIQUE INDEX wallet_entry_order_once
    ON wallet_entry (customer_id, kind, order_id)
    WHERE order_id IS NOT NULL;

-- Who moved an order by hand, and why.
ALTER TABLE customer_order_event ADD COLUMN actor_account_id UUID;
ALTER TABLE customer_order_event ADD COLUMN note TEXT;

-- Cash a rider collected at the door and still owes.
CREATE TABLE rider_cash_entry (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    kind TEXT NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    order_id UUID REFERENCES customer_order (id),
    recorded_by UUID NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_cash_entry_shape CHECK (
        (kind = 'collected' AND amount > 0 AND order_id IS NOT NULL)
        OR (kind = 'deposited' AND amount < 0 AND order_id IS NULL)
    )
);
CREATE UNIQUE INDEX rider_cash_entry_order ON rider_cash_entry (order_id) WHERE order_id IS NOT NULL;
CREATE INDEX rider_cash_entry_account ON rider_cash_entry (account_id, recorded_at DESC);

CREATE INDEX customer_order_waiting
    ON customer_order (status, updated_at)
    WHERE status IN ('PAYMENT_PENDING', 'PRESCRIPTION_PENDING', 'CONFIRMATION_PENDING');
