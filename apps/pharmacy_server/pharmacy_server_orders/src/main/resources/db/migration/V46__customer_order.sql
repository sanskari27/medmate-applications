CREATE TABLE customer_order (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    address_id UUID REFERENCES customer_delivery_address (id),
    payment_method TEXT NOT NULL,
    coupon_code TEXT,
    prescription_upload_id UUID,
    status TEXT NOT NULL,
    currency TEXT NOT NULL,
    merchandise NUMERIC(12, 2) NOT NULL,
    delivery NUMERIC(12, 2) NOT NULL,
    discount NUMERIC(12, 2) NOT NULL,
    tax_total NUMERIC(12, 2) NOT NULL,
    platform_fee NUMERIC(12, 2) NOT NULL,
    handling_fee NUMERIC(12, 2) NOT NULL,
    cod_fee NUMERIC(12, 2) NOT NULL,
    payable NUMERIC(12, 2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT customer_order_status CHECK (
        status IN (
            'CONFIRMATION_PENDING', 'ORDER_CONFIRMED', 'RIDER_ASSIGNED',
            'RIDER_ON_THE_WAY', 'DELIVERED', 'CANCELLED')),
    CONSTRAINT customer_order_payment_method CHECK (payment_method IN ('COD', 'CARD', 'UPI')),
    CONSTRAINT customer_order_currency CHECK (currency = 'INR')
);

CREATE INDEX customer_order_account
    ON customer_order (account_id, created_at DESC, id DESC);

CREATE TABLE customer_order_pharmacy (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES customer_order (id) ON DELETE CASCADE,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id),
    merchandise NUMERIC(12, 2) NOT NULL,
    delivery NUMERIC(12, 2) NOT NULL,
    discount NUMERIC(12, 2) NOT NULL,
    payable NUMERIC(12, 2) NOT NULL,
    CONSTRAINT customer_order_pharmacy_unique UNIQUE (order_id, pharmacy_id)
);

CREATE TABLE customer_order_line (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES customer_order (id) ON DELETE CASCADE,
    product_id TEXT NOT NULL,
    name TEXT NOT NULL,
    qty INTEGER NOT NULL,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id),
    unit_price NUMERIC(12, 2) NOT NULL,
    line_total NUMERIC(12, 2) NOT NULL,
    requires_prescription BOOLEAN NOT NULL,
    CONSTRAINT customer_order_line_qty CHECK (qty >= 1 AND qty <= 99),
    CONSTRAINT customer_order_line_name_len CHECK (char_length(name) BETWEEN 1 AND 120)
);

CREATE INDEX customer_order_line_order
    ON customer_order_line (order_id, product_id);

CREATE TABLE customer_order_event (
    id UUID PRIMARY KEY,
    order_id UUID NOT NULL REFERENCES customer_order (id) ON DELETE CASCADE,
    status TEXT NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX customer_order_event_order
    ON customer_order_event (order_id, occurred_at DESC, id DESC);
