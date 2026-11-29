ALTER TABLE customer_order_pharmacy
    ADD COLUMN name TEXT,
    ADD COLUMN distance_km DOUBLE PRECISION;

ALTER TABLE customer_order_line
    ADD COLUMN image TEXT;
