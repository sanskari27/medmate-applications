CREATE TABLE order_handover (
    order_id UUID PRIMARY KEY REFERENCES customer_order (id) ON DELETE CASCADE,
    receiver TEXT NOT NULL,
    receiver_name TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT order_handover_receiver CHECK (receiver IN ('customer', 'family')),
    CONSTRAINT order_handover_name CHECK (
        (receiver = 'customer' AND receiver_name IS NULL)
        OR (receiver = 'family' AND char_length(receiver_name) BETWEEN 1 AND 80))
);
