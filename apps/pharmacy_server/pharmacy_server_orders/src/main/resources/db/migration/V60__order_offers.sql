DO $$
BEGIN
  IF EXISTS (
    SELECT 1 FROM customer_order
    WHERE status IN ('RIDER_ASSIGNED', 'RIDER_ON_THE_WAY')
      AND rider_account_id IS NOT NULL
    GROUP BY rider_account_id
    HAVING COUNT(*) > 1
  ) THEN
    RAISE EXCEPTION 'rider already has two active orders';
  END IF;
END $$;

CREATE UNIQUE INDEX customer_order_one_active_rider
  ON customer_order (rider_account_id)
  WHERE status IN ('RIDER_ASSIGNED', 'RIDER_ON_THE_WAY');

CREATE TABLE order_offers (
    order_id UUID PRIMARY KEY REFERENCES customer_order (id) ON DELETE CASCADE,
    wave INTEGER NOT NULL,
    next_action TEXT,
    radius_km DOUBLE PRECISION NOT NULL,
    offered_rider_ids UUID[] NOT NULL DEFAULT '{}',
    next_wave_at TIMESTAMPTZ,
    closed_at TIMESTAMPTZ,
    closed_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT order_offers_action CHECK (
        next_action IS NULL OR next_action IN ('NEAR', 'WIDE', 'WIDE_RETRY', 'GRACE')),
    CONSTRAINT order_offers_reason CHECK (
        closed_reason IS NULL OR closed_reason IN ('CLAIMED', 'EXHAUSTED', 'NO_PIN')),
    CONSTRAINT order_offers_closed CHECK (
        (closed_at IS NULL AND closed_reason IS NULL AND next_action IS NOT NULL)
        OR (closed_at IS NOT NULL AND closed_reason IS NOT NULL))
);

CREATE INDEX order_offers_due ON order_offers (next_wave_at) WHERE closed_at IS NULL;
