-- Supplier directory and the rupee ledger. Payment terms are labels. Amounts are whole rupees.

CREATE TABLE distributor (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    code TEXT NOT NULL,
    code_number INTEGER NOT NULL,
    name TEXT NOT NULL,
    contact_person TEXT,
    phone TEXT NOT NULL,
    email TEXT,
    gstin TEXT,
    drug_licence_number TEXT,
    address TEXT,
    city TEXT,
    state TEXT,
    payment_terms TEXT NOT NULL,
    opening_balance_rupees INTEGER NOT NULL,
    active BOOLEAN NOT NULL,
    show_in_purchases BOOLEAN NOT NULL,
    CONSTRAINT distributor_code UNIQUE (pharmacy_id, code),
    CONSTRAINT distributor_code_number UNIQUE (pharmacy_id, code_number),
    CONSTRAINT distributor_code_number_positive CHECK (code_number >= 1),
    CONSTRAINT distributor_opening_balance CHECK (opening_balance_rupees >= 0),
    CONSTRAINT distributor_payment_terms CHECK (
        payment_terms IN (
            'Advance',
            'On delivery',
            '7 days credit',
            '15 days credit',
            '30 days credit',
            '45 days credit'
        )
    )
);

CREATE INDEX distributor_pharmacy_code ON distributor (pharmacy_id, code_number);

CREATE TABLE distributor_transaction (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    distributor_id UUID NOT NULL REFERENCES distributor (id) ON DELETE CASCADE,
    code TEXT NOT NULL,
    code_number INTEGER NOT NULL,
    type TEXT NOT NULL,
    amount_rupees INTEGER NOT NULL,
    reference TEXT,
    note TEXT,
    mode TEXT,
    idempotency_key TEXT,
    actor_account_id UUID NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT distributor_transaction_code UNIQUE (pharmacy_id, code),
    CONSTRAINT distributor_transaction_code_number UNIQUE (pharmacy_id, code_number),
    CONSTRAINT distributor_transaction_idempotency UNIQUE (pharmacy_id, idempotency_key),
    CONSTRAINT distributor_transaction_code_number_positive CHECK (code_number >= 1),
    CONSTRAINT distributor_transaction_amount CHECK (amount_rupees > 0),
    CONSTRAINT distributor_transaction_type CHECK (type IN ('purchase', 'payment', 'return')),
    CONSTRAINT distributor_transaction_shape CHECK (
        (
            type = 'payment'
            AND mode IN ('cash', 'upi', 'card', 'bank_transfer')
            AND idempotency_key IS NOT NULL
        )
        OR (
            type IN ('purchase', 'return')
            AND mode IS NULL
            AND idempotency_key IS NULL
        )
    )
);

CREATE INDEX distributor_transaction_distributor
    ON distributor_transaction (distributor_id, recorded_at, code_number);
