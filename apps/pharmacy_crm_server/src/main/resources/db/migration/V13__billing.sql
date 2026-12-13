-- Sale invoices. Purchase returns stay RET-. Sale returns are SRT-.

CREATE TABLE bill_counter (
    pharmacy_id UUID PRIMARY KEY REFERENCES pharmacy (id) ON DELETE CASCADE,
    last_number INTEGER NOT NULL,
    CONSTRAINT bill_counter_positive CHECK (last_number > 0)
);

CREATE TABLE bill (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    number TEXT NOT NULL,
    channel TEXT NOT NULL,
    order_id UUID,
    patient_name TEXT NOT NULL,
    patient_phone TEXT NOT NULL,
    prescribed_by TEXT,
    prescription_number TEXT,
    tender TEXT NOT NULL,
    sold_at TIMESTAMPTZ NOT NULL,
    subtotal NUMERIC(14, 2) NOT NULL,
    discount NUMERIC(14, 2) NOT NULL,
    fee NUMERIC(14, 2) NOT NULL,
    payable NUMERIC(14, 2) NOT NULL,
    extra_type TEXT NOT NULL,
    extra_value NUMERIC(14, 2) NOT NULL,
    idempotency_key TEXT,
    actor_account_id UUID NOT NULL,
    CONSTRAINT bill_number UNIQUE (pharmacy_id, number),
    CONSTRAINT bill_idempotency UNIQUE (pharmacy_id, idempotency_key),
    CONSTRAINT bill_order UNIQUE (pharmacy_id, order_id),
    CONSTRAINT bill_channel CHECK (channel IN ('counter', 'online')),
    CONSTRAINT bill_tender CHECK (tender IN ('cash', 'udhaar', 'card', 'upi', 'cod')),
    CONSTRAINT bill_online_tender CHECK (
        channel <> 'online' OR tender IN ('card', 'upi', 'cod')
    ),
    CONSTRAINT bill_order_channel CHECK (
        (channel = 'counter' AND order_id IS NULL)
        OR (channel = 'online' AND order_id IS NOT NULL)
    ),
    CONSTRAINT bill_phone CHECK (patient_phone ~ '^[0-9]{10}$'),
    CONSTRAINT bill_money CHECK (
        subtotal >= 0
        AND discount >= 0
        AND fee >= 0
        AND payable >= 0
        AND payable = subtotal - discount + fee
    ),
    CONSTRAINT bill_extra CHECK (
        extra_type IN ('none', 'percent', 'flat')
        AND extra_value >= 0
        AND (extra_type <> 'percent' OR extra_value <= 100)
        AND (extra_type <> 'none' OR extra_value = 0)
    )
);

CREATE INDEX bill_sold ON bill (pharmacy_id, sold_at DESC, number DESC);

CREATE TABLE bill_line (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    bill_id UUID NOT NULL REFERENCES bill (id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    product_id TEXT NOT NULL,
    name TEXT NOT NULL,
    composition TEXT,
    batch_no TEXT NOT NULL,
    expiry TEXT NOT NULL,
    qty INTEGER NOT NULL,
    returned_qty INTEGER NOT NULL,
    mrp NUMERIC(14, 2) NOT NULL,
    unit_price NUMERIC(14, 2) NOT NULL,
    rate NUMERIC(14, 2) NOT NULL,
    gst INTEGER NOT NULL,
    discount NUMERIC(14, 2) NOT NULL,
    offer_id TEXT,
    offer_title TEXT,
    amount NUMERIC(14, 2) NOT NULL,
    CONSTRAINT bill_line_position UNIQUE (bill_id, position),
    CONSTRAINT bill_line_qty CHECK (qty >= 1 AND returned_qty >= 0 AND returned_qty <= qty),
    CONSTRAINT bill_line_gst CHECK (gst IN (0, 5, 12, 18)),
    CONSTRAINT bill_line_money CHECK (
        mrp >= 0
        AND unit_price > 0
        AND rate >= 0
        AND discount >= 0
        AND amount >= 0
    )
);

CREATE TABLE sale_return (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    bill_id UUID NOT NULL REFERENCES bill (id) ON DELETE CASCADE,
    code TEXT NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    actor_account_id UUID NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT sale_return_code UNIQUE (pharmacy_id, code),
    CONSTRAINT sale_return_amount CHECK (amount >= 0)
);

CREATE TABLE sale_return_line (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    return_id UUID NOT NULL REFERENCES sale_return (id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    bill_position INTEGER NOT NULL,
    qty INTEGER NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    CONSTRAINT sale_return_line_position UNIQUE (return_id, position),
    CONSTRAINT sale_return_line_units CHECK (qty >= 1 AND amount >= 0)
);

ALTER TABLE inventory_movement DROP CONSTRAINT inventory_movement_kind;
ALTER TABLE inventory_movement
    ADD CONSTRAINT inventory_movement_kind
    CHECK (kind IN ('purchase', 'purchase_return', 'sale', 'sale_return'));
