ALTER TABLE offer
    ADD COLUMN starts_at TIMESTAMPTZ,
    ADD COLUMN ends_at TIMESTAMPTZ;

UPDATE offer
SET starts_at = created_at,
    ends_at = created_at + INTERVAL '100 years'
WHERE starts_at IS NULL OR ends_at IS NULL;

ALTER TABLE offer
    ALTER COLUMN starts_at SET NOT NULL,
    ALTER COLUMN ends_at SET NOT NULL;

ALTER TABLE offer
    ADD CONSTRAINT offer_window CHECK (ends_at > starts_at);

ALTER TABLE offer
    ADD CONSTRAINT offer_pct_cap CHECK (discount_type <> 'pct' OR discount_value <= 100);
