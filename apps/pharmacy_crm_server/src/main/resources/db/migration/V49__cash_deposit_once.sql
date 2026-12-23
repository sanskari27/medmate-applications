-- A repeated request must not record the same deposit twice.
ALTER TABLE rider_cash_entry ADD COLUMN idempotency_key TEXT;
CREATE UNIQUE INDEX rider_cash_entry_once
    ON rider_cash_entry (account_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
