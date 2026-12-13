-- Shelf: supplier receipt, batches, racks, reorder, HSN, and online price.
-- Free units sit in qty and are left out of paid_qty, so shelf cost is paid_qty * rate.
-- Catalog rows stay in the catalog database.

CREATE TABLE purchase (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    code TEXT NOT NULL,
    code_number INTEGER NOT NULL,
    distributor_code TEXT NOT NULL,
    invoice_no TEXT NOT NULL,
    invoice_date DATE NOT NULL,
    taxable NUMERIC(14, 2) NOT NULL,
    gst NUMERIC(14, 2) NOT NULL,
    total NUMERIC(14, 2) NOT NULL,
    ledger_amount INTEGER NOT NULL,
    actor_account_id UUID NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT purchase_code UNIQUE (pharmacy_id, code),
    CONSTRAINT purchase_code_number UNIQUE (pharmacy_id, code_number),
    CONSTRAINT purchase_invoice UNIQUE (pharmacy_id, distributor_code, invoice_no),
    CONSTRAINT purchase_distributor FOREIGN KEY (pharmacy_id, distributor_code)
        REFERENCES distributor (pharmacy_id, code) ON DELETE CASCADE,
    CONSTRAINT purchase_code_number_positive CHECK (code_number >= 1),
    CONSTRAINT purchase_invoice_length CHECK (
        length(invoice_no) BETWEEN 1 AND 40 AND length(distributor_code) > 0
    ),
    CONSTRAINT purchase_money CHECK (taxable >= 0 AND gst >= 0 AND total >= 0),
    CONSTRAINT purchase_ledger CHECK (ledger_amount >= 0)
);

CREATE INDEX purchase_page ON purchase (pharmacy_id, recorded_at DESC, code DESC);

CREATE TABLE purchase_line (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    purchase_id UUID NOT NULL REFERENCES purchase (id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    product_id TEXT NOT NULL,
    batch_no TEXT NOT NULL,
    expiry TEXT NOT NULL,
    qty INTEGER NOT NULL,
    free_qty INTEGER NOT NULL,
    rate NUMERIC(14, 2) NOT NULL,
    mrp NUMERIC(14, 2) NOT NULL,
    gst INTEGER NOT NULL,
    amount NUMERIC(14, 2) NOT NULL,
    CONSTRAINT purchase_line_position UNIQUE (purchase_id, position),
    CONSTRAINT purchase_line_units CHECK (qty >= 0 AND free_qty >= 0 AND qty + free_qty > 0),
    CONSTRAINT purchase_line_money CHECK (rate >= 0 AND mrp >= 0 AND amount >= 0),
    CONSTRAINT purchase_line_gst CHECK (gst IN (0, 5, 12, 18)),
    CONSTRAINT purchase_line_text CHECK (
        length(product_id) BETWEEN 1 AND 80
        AND length(batch_no) BETWEEN 1 AND 40
        AND length(expiry) = 7
    )
);

CREATE TABLE purchase_return (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    code TEXT NOT NULL,
    code_number INTEGER NOT NULL,
    purchase_id UUID NOT NULL REFERENCES purchase (id) ON DELETE CASCADE,
    purchase_code TEXT NOT NULL,
    distributor_code TEXT NOT NULL,
    invoice_no TEXT NOT NULL,
    invoice_date DATE NOT NULL,
    taxable NUMERIC(14, 2) NOT NULL,
    gst NUMERIC(14, 2) NOT NULL,
    total NUMERIC(14, 2) NOT NULL,
    ledger_amount INTEGER NOT NULL,
    actor_account_id UUID NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT purchase_return_code UNIQUE (pharmacy_id, code),
    CONSTRAINT purchase_return_code_number UNIQUE (pharmacy_id, code_number),
    CONSTRAINT purchase_return_code_number_positive CHECK (code_number >= 1),
    CONSTRAINT purchase_return_money CHECK (taxable >= 0 AND gst >= 0 AND total >= 0),
    CONSTRAINT purchase_return_ledger CHECK (ledger_amount >= 0)
);

CREATE INDEX purchase_return_page ON purchase_return (pharmacy_id, recorded_at DESC, code DESC);
CREATE INDEX purchase_return_purchase ON purchase_return (purchase_id, recorded_at);

CREATE TABLE purchase_return_line (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    return_id UUID NOT NULL REFERENCES purchase_return (id) ON DELETE CASCADE,
    position INTEGER NOT NULL,
    qty INTEGER NOT NULL,
    free_qty INTEGER NOT NULL,
    CONSTRAINT purchase_return_line_position UNIQUE (return_id, position),
    CONSTRAINT purchase_return_line_units CHECK (qty >= 0 AND free_qty >= 0 AND qty + free_qty > 0)
);

CREATE TABLE inventory_product (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    product_id TEXT NOT NULL,
    name TEXT NOT NULL,
    marketer TEXT,
    composition TEXT,
    form TEXT,
    pack TEXT,
    type TEXT,
    reorder_level INTEGER NOT NULL,
    rack TEXT,
    rack_alt TEXT,
    prescription_required BOOLEAN NOT NULL,
    hsn TEXT,
    online_mrp NUMERIC(14, 2),
    online_price NUMERIC(14, 2),
    CONSTRAINT inventory_product_key UNIQUE (pharmacy_id, product_id),
    CONSTRAINT inventory_reorder CHECK (reorder_level >= 0),
    CONSTRAINT inventory_hsn CHECK (hsn IS NULL OR hsn ~ '^[0-9]{4}$' OR hsn ~ '^[0-9]{6}$'),
    CONSTRAINT inventory_rack CHECK (
        (rack IS NULL OR length(rack) BETWEEN 1 AND 40)
        AND (rack_alt IS NULL OR length(rack_alt) BETWEEN 1 AND 40)
    ),
    CONSTRAINT inventory_online CHECK (
        (
            online_mrp IS NULL
            AND online_price IS NULL
        )
        OR (
            online_mrp >= 0
            AND online_price >= 0
            AND online_price <= online_mrp
        )
    )
);

CREATE INDEX inventory_product_name ON inventory_product (pharmacy_id, name, product_id);

CREATE TABLE inventory_batch (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL,
    product_id TEXT NOT NULL,
    batch_no TEXT NOT NULL,
    expiry TEXT NOT NULL,
    qty INTEGER NOT NULL,
    paid_qty INTEGER NOT NULL,
    rate NUMERIC(14, 2) NOT NULL,
    mrp NUMERIC(14, 2) NOT NULL,
    gst INTEGER NOT NULL,
    CONSTRAINT inventory_batch_key UNIQUE (pharmacy_id, product_id, batch_no),
    CONSTRAINT inventory_batch_product FOREIGN KEY (pharmacy_id, product_id)
        REFERENCES inventory_product (pharmacy_id, product_id) ON DELETE CASCADE,
    CONSTRAINT inventory_batch_qty CHECK (qty >= 0 AND paid_qty >= 0 AND paid_qty <= qty),
    CONSTRAINT inventory_batch_money CHECK (rate >= 0 AND mrp >= 0),
    CONSTRAINT inventory_batch_gst CHECK (gst IN (0, 5, 12, 18))
);

CREATE TABLE inventory_movement (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    product_id TEXT NOT NULL,
    batch_no TEXT NOT NULL,
    kind TEXT NOT NULL,
    qty INTEGER NOT NULL,
    free_qty INTEGER NOT NULL,
    rate NUMERIC(14, 2) NOT NULL,
    document_code TEXT NOT NULL,
    actor_account_id UUID NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT inventory_movement_kind CHECK (kind IN ('purchase', 'purchase_return')),
    CONSTRAINT inventory_movement_units CHECK (qty >= 0 AND free_qty >= 0 AND qty + free_qty > 0),
    CONSTRAINT inventory_movement_rate CHECK (rate >= 0)
);

CREATE INDEX inventory_movement_document
    ON inventory_movement (pharmacy_id, document_code, recorded_at);

CREATE TABLE rack (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    code TEXT NOT NULL,
    CONSTRAINT rack_code UNIQUE (pharmacy_id, code),
    CONSTRAINT rack_code_length CHECK (length(code) BETWEEN 1 AND 40)
);

CREATE INDEX rack_page ON rack (pharmacy_id, code);
