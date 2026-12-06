ALTER TABLE rider_ride_offers
    ADD COLUMN earn_rupees INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN trip_meters INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN trip_duration_seconds INTEGER NOT NULL DEFAULT 0;

ALTER TABLE customer_order
    ADD COLUMN rider_earn_rupees INTEGER;
