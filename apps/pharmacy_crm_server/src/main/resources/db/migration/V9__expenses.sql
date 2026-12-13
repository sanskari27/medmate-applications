-- Operating costs only. An expense does not move stock.

CREATE TABLE expense (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    seq INTEGER NOT NULL,
    number TEXT NOT NULL,
    spent_on DATE NOT NULL,
    party TEXT NOT NULL,
    category TEXT NOT NULL,
    payment_mode TEXT NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    gst SMALLINT NOT NULL,
    note TEXT,
    idempotency_key TEXT NOT NULL,
    actor_account_id UUID NOT NULL,
    inserted_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT expense_number UNIQUE (pharmacy_id, number),
    CONSTRAINT expense_seq UNIQUE (pharmacy_id, seq),
    CONSTRAINT expense_idempotency UNIQUE (pharmacy_id, idempotency_key),
    CONSTRAINT expense_seq_positive CHECK (seq > 0),
    CONSTRAINT expense_amount CHECK (amount > 0),
    CONSTRAINT expense_payment_mode CHECK (payment_mode IN ('cash', 'upi', 'card', 'cod')),
    -- 28 is allowed on expenses and is not a sale or purchase slab.
    CONSTRAINT expense_gst CHECK (gst IN (0, 5, 12, 18, 28))
);

CREATE INDEX expense_page ON expense (pharmacy_id, spent_on DESC, seq DESC);
