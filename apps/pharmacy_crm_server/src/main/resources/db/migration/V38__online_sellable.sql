-- Existing online-priced stock stays listed until the pharmacy turns the flag off.

ALTER TABLE inventory_product
    ADD COLUMN online_sellable BOOLEAN NOT NULL DEFAULT TRUE;
