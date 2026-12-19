-- Pack size and sell-loose live on the product. Remaining opened tablets stay on the batch.

ALTER TABLE inventory_product
    ADD COLUMN packaging_type TEXT,
    ADD COLUMN qty_amount NUMERIC,
    ADD COLUMN qty_unit TEXT,
    ADD COLUMN loosely_sellable BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN sell_loose BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN units_per_pack INTEGER;

UPDATE inventory_product product
SET
    sell_loose = packed.sell_loose,
    units_per_pack = packed.units_per_pack
FROM (
    SELECT
        pharmacy_id,
        product_id,
        BOOL_OR(sell_loose) AS sell_loose,
        MAX(units_per_pack) FILTER (WHERE sell_loose) AS units_per_pack
    FROM inventory_batch
    GROUP BY pharmacy_id, product_id
) packed
WHERE product.pharmacy_id = packed.pharmacy_id
  AND product.product_id = packed.product_id
  AND packed.sell_loose;

ALTER TABLE inventory_product
    ADD CONSTRAINT inventory_product_loose CHECK (
        (
            sell_loose = FALSE
        )
        OR (
            sell_loose = TRUE
            AND units_per_pack BETWEEN 2 AND 999
        )
    );

ALTER TABLE inventory_batch DROP CONSTRAINT inventory_batch_loose;
ALTER TABLE inventory_batch
    ADD CONSTRAINT inventory_batch_loose CHECK (
        loose_qty >= 0
        AND (loose_qty > 0 OR loose_paid = FALSE)
    );
