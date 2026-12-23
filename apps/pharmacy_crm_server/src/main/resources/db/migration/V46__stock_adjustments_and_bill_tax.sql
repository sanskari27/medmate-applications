-- Stock that did not come from a supplier: opening stock, counts, losses and corrected batches.
-- Each row keeps the values before and after, so a change can always be explained.
CREATE TABLE stock_adjustment (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id),
    code TEXT NOT NULL,
    code_number INTEGER NOT NULL,
    position INTEGER NOT NULL,
    idempotency_key TEXT NOT NULL,
    reason TEXT NOT NULL,
    note TEXT,
    product_id TEXT NOT NULL,
    batch_no TEXT NOT NULL,
    qty_before INTEGER NOT NULL,
    qty_after INTEGER NOT NULL,
    loose_before INTEGER NOT NULL,
    loose_after INTEGER NOT NULL,
    expiry_before TEXT,
    expiry_after TEXT NOT NULL,
    rate_before NUMERIC(14, 2),
    rate_after NUMERIC(14, 2) NOT NULL,
    mrp_before NUMERIC(14, 2),
    mrp_after NUMERIC(14, 2) NOT NULL,
    gst_before INTEGER,
    gst_after INTEGER NOT NULL,
    actor_account_id UUID NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT stock_adjustment_line UNIQUE (pharmacy_id, code_number, position),
    CONSTRAINT stock_adjustment_key UNIQUE (pharmacy_id, idempotency_key, position),
    CONSTRAINT stock_adjustment_reason CHECK (
        reason IN ('opening', 'count', 'damaged', 'expired', 'lost', 'correction')
    )
);

CREATE INDEX stock_adjustment_page
    ON stock_adjustment (pharmacy_id, recorded_at DESC, position);

ALTER TABLE inventory_movement DROP CONSTRAINT inventory_movement_kind;
ALTER TABLE inventory_movement
    ADD CONSTRAINT inventory_movement_kind CHECK (
        kind IN (
            'purchase', 'purchase_return', 'sale', 'sale_return',
            'opening', 'adjust_in', 'adjust_out'
        )
    );

-- The price asked online may not be above the price printed on a pack that is still in stock.
UPDATE inventory_product product
SET online_mrp = LEAST(product.online_mrp, held.mrp),
    online_price = LEAST(product.online_price, held.mrp)
FROM (
    SELECT pharmacy_id, product_id, MIN(mrp) AS mrp
    FROM inventory_batch
    WHERE qty > 0
    GROUP BY pharmacy_id, product_id
) held
WHERE held.pharmacy_id = product.pharmacy_id
  AND held.product_id = product.product_id
  AND product.online_mrp > held.mrp;

-- A return sent twice is posted once.
ALTER TABLE sale_return ADD COLUMN idempotency_key TEXT;
ALTER TABLE sale_return ADD CONSTRAINT sale_return_key UNIQUE (pharmacy_id, idempotency_key);
ALTER TABLE purchase_return ADD COLUMN idempotency_key TEXT;
ALTER TABLE purchase_return ADD CONSTRAINT purchase_return_key UNIQUE (pharmacy_id, idempotency_key);

-- Money given back. The rest of a return only lowers what the patient owes.
ALTER TABLE sale_return ADD COLUMN refunded NUMERIC(14, 2);
UPDATE sale_return back
SET refunded = CASE
        WHEN bill.tender = 'udhaar' OR bill.channel = 'hospital' THEN 0
        ELSE GREATEST(back.amount - GREATEST(bill.payable - bill.paid, 0), 0)
    END
FROM bill
WHERE bill.id = back.bill_id;
ALTER TABLE sale_return ALTER COLUMN refunded SET NOT NULL;
ALTER TABLE sale_return
    ADD CONSTRAINT sale_return_refunded CHECK (refunded >= 0 AND refunded <= amount);

-- The tax of a sale is stored with the sale.
ALTER TABLE hospital ADD COLUMN gstin TEXT;
ALTER TABLE bill ADD COLUMN buyer_gstin TEXT;
ALTER TABLE bill ADD COLUMN interstate BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE bill_line ADD COLUMN taxable NUMERIC(14, 2);
ALTER TABLE bill_line ADD COLUMN tax NUMERIC(14, 2);
UPDATE bill_line SET taxable = ROUND(amount * 100 / (100 + gst), 2);
UPDATE bill_line SET tax = amount - taxable;
ALTER TABLE bill_line ALTER COLUMN taxable SET NOT NULL;
ALTER TABLE bill_line ALTER COLUMN tax SET NOT NULL;
