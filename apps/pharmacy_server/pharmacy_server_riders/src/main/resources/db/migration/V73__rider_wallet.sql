CREATE TABLE rider_wallet (
    rider_id UUID PRIMARY KEY REFERENCES account (id) ON DELETE CASCADE,
    balance INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_wallet_balance CHECK (balance >= 0)
);

CREATE TABLE rider_cashout (
    id UUID PRIMARY KEY,
    rider_id UUID NOT NULL REFERENCES rider_wallet (rider_id) ON DELETE CASCADE,
    amount INTEGER NOT NULL,
    status TEXT NOT NULL,
    payout_kind TEXT NOT NULL,
    account_holder TEXT,
    account_number TEXT,
    ifsc TEXT,
    upi_id TEXT,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_cashout_amount CHECK (amount > 0),
    CONSTRAINT rider_cashout_status CHECK (status IN ('requested')),
    CONSTRAINT rider_cashout_kind CHECK (payout_kind IN ('bank', 'upi')),
    CONSTRAINT rider_cashout_destination CHECK (
        (payout_kind = 'bank'
            AND account_holder IS NOT NULL
            AND account_number IS NOT NULL
            AND ifsc IS NOT NULL
            AND upi_id IS NULL)
        OR (payout_kind = 'upi'
            AND upi_id IS NOT NULL
            AND account_holder IS NULL
            AND account_number IS NULL
            AND ifsc IS NULL)
    )
);

CREATE TABLE rider_wallet_entry (
    id UUID PRIMARY KEY,
    rider_id UUID NOT NULL REFERENCES rider_wallet (rider_id) ON DELETE CASCADE,
    amount INTEGER NOT NULL,
    kind TEXT NOT NULL,
    order_id UUID,
    cashout_id UUID REFERENCES rider_cashout (id),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT rider_wallet_entry_amount CHECK (amount <> 0),
    CONSTRAINT rider_wallet_entry_kind CHECK (kind IN ('earn', 'cashout')),
    CONSTRAINT rider_wallet_entry_shape CHECK (
        (kind = 'earn' AND amount > 0 AND order_id IS NOT NULL AND cashout_id IS NULL)
        OR (kind = 'cashout' AND amount < 0 AND order_id IS NULL AND cashout_id IS NOT NULL)
    )
);

CREATE UNIQUE INDEX rider_wallet_entry_earn_once
    ON rider_wallet_entry (rider_id, order_id) WHERE kind = 'earn';

CREATE UNIQUE INDEX rider_wallet_entry_cashout_once
    ON rider_wallet_entry (cashout_id) WHERE kind = 'cashout';

CREATE INDEX rider_wallet_entry_rider
    ON rider_wallet_entry (rider_id, created_at DESC, id DESC);
