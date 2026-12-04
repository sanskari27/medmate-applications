CREATE TABLE rider_work_rates (
    id BOOLEAN PRIMARY KEY DEFAULT TRUE CHECK (id),
    per_order_rupees INTEGER,
    per_km_rupees INTEGER,
    daily_bonus_rupees INTEGER,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO rider_work_rates (id) VALUES (TRUE);
