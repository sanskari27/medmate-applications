-- What the platform owes a pharmacy for each delivered online order.
CREATE TABLE pharmacy_payout (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES customer_order (id) ON DELETE RESTRICT,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE RESTRICT,
    gross NUMERIC(12, 2) NOT NULL,
    returned NUMERIC(12, 2) NOT NULL DEFAULT 0,
    commission_percent NUMERIC(5, 2) NOT NULL,
    commission NUMERIC(12, 2) NOT NULL,
    net NUMERIC(12, 2) NOT NULL,
    status TEXT NOT NULL,
    delivered_at TIMESTAMPTZ NOT NULL,
    paid_at TIMESTAMPTZ,
    paid_by UUID REFERENCES account (id),
    reference TEXT,
    CONSTRAINT pharmacy_payout_order UNIQUE (order_id, pharmacy_id),
    CONSTRAINT pharmacy_payout_status CHECK (status IN ('due', 'paid')),
    CONSTRAINT pharmacy_payout_amounts CHECK (
        returned >= 0 AND returned <= gross AND net = gross - returned - commission
    )
);

CREATE INDEX pharmacy_payout_queue ON pharmacy_payout (status, delivered_at);
CREATE INDEX pharmacy_payout_shop ON pharmacy_payout (pharmacy_id, delivered_at);

ALTER TABLE rider_wallet_entry DROP CONSTRAINT rider_wallet_entry_kind;
ALTER TABLE rider_wallet_entry ADD CONSTRAINT rider_wallet_entry_kind CHECK (
    (kind IN ('earn', 'bonus') AND amount > 0 AND order_id IS NOT NULL AND cashout_id IS NULL)
    OR (kind = 'cashout' AND amount <> 0 AND order_id IS NULL AND cashout_id IS NOT NULL)
);
CREATE UNIQUE INDEX rider_wallet_bonus_once
    ON rider_wallet_entry (account_id, order_id)
    WHERE kind = 'bonus';
