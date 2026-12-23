-- A wrong expense stays in the book with its reason, and leaves every total.
ALTER TABLE expense ADD COLUMN voided_at TIMESTAMPTZ;
ALTER TABLE expense ADD COLUMN voided_by UUID;
ALTER TABLE expense ADD COLUMN void_reason TEXT;
ALTER TABLE expense ADD CONSTRAINT expense_void CHECK (
    (voided_at IS NULL AND voided_by IS NULL AND void_reason IS NULL)
    OR (voided_at IS NOT NULL AND voided_by IS NOT NULL AND length(void_reason) BETWEEN 1 AND 200)
);

-- A wrong supplier payment is answered by one opposite entry. reference holds the payment code.
ALTER TABLE distributor_transaction DROP CONSTRAINT distributor_transaction_type;
ALTER TABLE distributor_transaction ADD CONSTRAINT distributor_transaction_type
    CHECK (type IN ('purchase', 'payment', 'return', 'reversal'));
ALTER TABLE distributor_transaction DROP CONSTRAINT distributor_transaction_shape;
ALTER TABLE distributor_transaction ADD CONSTRAINT distributor_transaction_shape CHECK (
    (
        type = 'payment'
        AND mode IN ('cash', 'upi', 'card', 'bank_transfer')
        AND idempotency_key IS NOT NULL
    )
    OR (
        type = 'reversal'
        AND mode IN ('cash', 'upi', 'card', 'bank_transfer')
        AND reference IS NOT NULL
        AND idempotency_key IS NULL
    )
    OR (
        type IN ('purchase', 'return')
        AND mode IS NULL
        AND idempotency_key IS NULL
    )
);
CREATE UNIQUE INDEX distributor_transaction_reversed
    ON distributor_transaction (pharmacy_id, reference)
    WHERE type = 'reversal';

-- Suppliers start their invoice numbers again every April.
ALTER TABLE purchase DROP CONSTRAINT purchase_invoice;
CREATE UNIQUE INDEX purchase_invoice ON purchase (
    pharmacy_id,
    distributor_code,
    invoice_no,
    (extract(year FROM invoice_date - interval '3 months'))
);

-- One cash count per day. No code wrote this table before.
ALTER TABLE pharmacy_cash_opening DROP CONSTRAINT pharmacy_cash_opening_pkey;
ALTER TABLE pharmacy_cash_opening ADD PRIMARY KEY (pharmacy_id, set_on);
ALTER TABLE pharmacy_cash_opening ADD CONSTRAINT pharmacy_cash_opening_amount CHECK (amount >= 0);

-- Deleting a pharmacy by hand must not take its books along.
ALTER TABLE bill DROP CONSTRAINT bill_pharmacy_id_fkey;
ALTER TABLE bill ADD CONSTRAINT bill_pharmacy_id_fkey
    FOREIGN KEY (pharmacy_id) REFERENCES pharmacy (id) ON DELETE RESTRICT;
ALTER TABLE purchase DROP CONSTRAINT purchase_pharmacy_id_fkey;
ALTER TABLE purchase ADD CONSTRAINT purchase_pharmacy_id_fkey
    FOREIGN KEY (pharmacy_id) REFERENCES pharmacy (id) ON DELETE RESTRICT;
ALTER TABLE expense DROP CONSTRAINT expense_pharmacy_id_fkey;
ALTER TABLE expense ADD CONSTRAINT expense_pharmacy_id_fkey
    FOREIGN KEY (pharmacy_id) REFERENCES pharmacy (id) ON DELETE RESTRICT;
ALTER TABLE distributor_transaction DROP CONSTRAINT distributor_transaction_pharmacy_id_fkey;
ALTER TABLE distributor_transaction ADD CONSTRAINT distributor_transaction_pharmacy_id_fkey
    FOREIGN KEY (pharmacy_id) REFERENCES pharmacy (id) ON DELETE RESTRICT;
