-- The supplier's trade discount, in percent. Tax is charged on the amount after it.
-- The rate stays as printed on the bill. The batch on the shelf holds the rate after the discount.
ALTER TABLE purchase_line ADD COLUMN discount NUMERIC(5, 2) NOT NULL DEFAULT 0;
ALTER TABLE purchase_line
    ADD CONSTRAINT purchase_line_discount CHECK (discount >= 0 AND discount <= 100);

-- A supplier in another state charges IGST. Stored with the bill, so a later GSTIN change does not
-- move it. Purchases saved before this column stay as CGST and SGST.
ALTER TABLE purchase ADD COLUMN interstate BOOLEAN NOT NULL DEFAULT FALSE;
