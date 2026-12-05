CREATE TABLE rider_ride_offers (
    rider_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    order_id UUID NOT NULL REFERENCES customer_order (id) ON DELETE CASCADE,
    status TEXT NOT NULL,
    distance_meters INTEGER NOT NULL,
    duration_seconds INTEGER NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (rider_id, order_id),
    CONSTRAINT rider_ride_offers_status CHECK (status IN ('OFFERED', 'APPROVED', 'DENIED', 'EXPIRED'))
);

CREATE UNIQUE INDEX rider_ride_offers_one_open
    ON rider_ride_offers (rider_id)
    WHERE status = 'OFFERED';

CREATE INDEX rider_ride_offers_denied_order
    ON rider_ride_offers (order_id)
    WHERE status = 'DENIED';
