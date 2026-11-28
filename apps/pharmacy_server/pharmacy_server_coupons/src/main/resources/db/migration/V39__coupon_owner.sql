ALTER TABLE coupon
    ADD COLUMN owner_pharmacy_id UUID REFERENCES pharmacy (id);

CREATE INDEX coupon_owner ON coupon (owner_pharmacy_id, created_at DESC, id DESC);
