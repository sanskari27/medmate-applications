CREATE TABLE pharmacy_cash_opening (
    pharmacy_id UUID PRIMARY KEY REFERENCES pharmacy (id) ON DELETE CASCADE,
    amount NUMERIC(14, 2) NOT NULL,
    set_on DATE NOT NULL,
    actor_account_id UUID NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL
);
