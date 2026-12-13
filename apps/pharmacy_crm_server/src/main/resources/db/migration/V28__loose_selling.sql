-- A loose batch is still purchased in strips. units_per_pack is the tablets in one strip.
-- loose_qty is the opened strip, always less than one pack, and it is either paid or free.

ALTER TABLE purchase_line
    ADD COLUMN sell_loose BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN units_per_pack INTEGER,
    ADD CONSTRAINT purchase_line_loose CHECK (
        (sell_loose = FALSE AND units_per_pack IS NULL)
        OR (sell_loose = TRUE AND units_per_pack BETWEEN 2 AND 999)
    );

ALTER TABLE inventory_batch
    ADD COLUMN sell_loose BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN units_per_pack INTEGER,
    ADD COLUMN loose_qty INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN loose_paid BOOLEAN NOT NULL DEFAULT FALSE,
    ADD CONSTRAINT inventory_batch_loose CHECK (
        (
            sell_loose = FALSE
            AND units_per_pack IS NULL
            AND loose_qty = 0
            AND loose_paid = FALSE
        )
        OR (
            sell_loose = TRUE
            AND units_per_pack BETWEEN 2 AND 999
            AND loose_qty >= 0
            AND loose_qty < units_per_pack
        )
    );

ALTER TABLE prep_line
    ADD COLUMN sell_loose BOOLEAN,
    ADD COLUMN units_per_pack INTEGER,
    ADD CONSTRAINT prep_line_loose CHECK (
        (sell_loose IS NOT TRUE AND units_per_pack IS NULL)
        OR (
            sell_loose = TRUE
            AND (units_per_pack IS NULL OR units_per_pack BETWEEN 2 AND 999)
        )
    );

ALTER TABLE bill_line DROP CONSTRAINT bill_line_qty;
ALTER TABLE bill_line
    ADD COLUMN loose_qty INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN returned_loose_qty INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN loose_unit_price NUMERIC(14, 2),
    ADD COLUMN loose_paid_qty INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN loose_free_qty INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT bill_line_qty CHECK (
        qty >= 0
        AND loose_qty >= 0
        AND qty + loose_qty >= 1
        AND returned_qty >= 0
        AND returned_qty <= qty
        AND returned_loose_qty >= 0
        AND returned_loose_qty <= loose_qty
        AND loose_paid_qty >= 0
        AND loose_free_qty >= 0
        AND loose_paid_qty + loose_free_qty = loose_qty
    ),
    ADD CONSTRAINT bill_line_loose_price CHECK (
        (loose_qty = 0 AND loose_unit_price IS NULL)
        OR (loose_qty > 0 AND loose_unit_price > 0)
    );

ALTER TABLE sale_return_line DROP CONSTRAINT sale_return_line_units;
ALTER TABLE sale_return_line
    ADD COLUMN loose_qty INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN loose_paid_qty INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN loose_free_qty INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT sale_return_line_units CHECK (
        qty >= 0
        AND loose_qty >= 0
        AND qty + loose_qty >= 1
        AND amount >= 0
        AND loose_paid_qty >= 0
        AND loose_free_qty >= 0
        AND loose_paid_qty + loose_free_qty = loose_qty
    );

ALTER TABLE inventory_movement DROP CONSTRAINT inventory_movement_units;
ALTER TABLE inventory_movement
    ADD COLUMN loose_paid_qty INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN loose_free_qty INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT inventory_movement_units CHECK (
        qty >= 0
        AND free_qty >= 0
        AND loose_paid_qty >= 0
        AND loose_free_qty >= 0
        AND qty + free_qty + loose_paid_qty + loose_free_qty > 0
    );
