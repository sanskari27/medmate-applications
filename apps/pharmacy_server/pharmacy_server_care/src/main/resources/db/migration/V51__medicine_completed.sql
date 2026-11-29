ALTER TABLE customer_medicine
    ADD COLUMN completed_at TIMESTAMPTZ;

CREATE INDEX customer_medicine_active
    ON customer_medicine (account_id, member_id, name, id)
    WHERE completed_at IS NULL;
