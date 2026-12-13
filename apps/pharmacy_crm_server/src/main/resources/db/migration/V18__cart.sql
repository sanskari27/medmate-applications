-- One cart per customer account. The line cap is enforced by locking this row
-- before the count and the insert. prescription_upload_id has no table yet.

CREATE TABLE customer_cart (
    account_id UUID PRIMARY KEY REFERENCES account (id),
    coupon_code VARCHAR(20),
    payment_method VARCHAR(8),
    delivery_type VARCHAR(8),
    prescription_upload_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT customer_cart_payment CHECK (
        payment_method IS NULL OR payment_method IN ('COD', 'CARD', 'UPI')
    ),
    CONSTRAINT customer_cart_delivery CHECK (
        delivery_type IS NULL OR delivery_type IN ('STANDARD', 'INSTANT')
    )
);

CREATE TABLE customer_cart_line (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES customer_cart (account_id),
    product_id TEXT NOT NULL,
    qty INTEGER NOT NULL,
    CONSTRAINT customer_cart_line_product UNIQUE (account_id, product_id),
    CONSTRAINT customer_cart_line_qty CHECK (qty BETWEEN 1 AND 99),
    CONSTRAINT customer_cart_line_product_length CHECK (length(product_id) BETWEEN 1 AND 80)
);

CREATE TABLE customer_cart_pharmacy (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES customer_cart (account_id),
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id),
    CONSTRAINT customer_cart_pharmacy_one UNIQUE (account_id, pharmacy_id)
);
