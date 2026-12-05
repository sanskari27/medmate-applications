ALTER TABLE customer_order
    ADD COLUMN checkout_id UUID;

UPDATE customer_order
SET checkout_id = id
WHERE checkout_id IS NULL;

CREATE INDEX customer_order_checkout
    ON customer_order (checkout_id, created_at, id);
