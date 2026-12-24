-- New or changed payout details of a rider wait here until somebody has called the rider. A rider
-- without a waiting row has confirmed details, so nobody is put on hold by this release.
CREATE TABLE rider_bank_change (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES rider_profile (account_id) ON DELETE CASCADE,
    state VARCHAR(10) NOT NULL,
    new_kind VARCHAR(10) NOT NULL,
    new_holder TEXT,
    new_account_number TEXT,
    new_ifsc TEXT,
    new_upi_id TEXT,
    -- The confirmed details before the change. Empty when these are the first ones.
    old_kind VARCHAR(10),
    old_holder TEXT,
    old_account_number TEXT,
    old_ifsc TEXT,
    old_upi_id TEXT,
    -- The phone number on file before the change. This is the one to call.
    phone VARCHAR(20) NOT NULL,
    changed_at TIMESTAMPTZ NOT NULL,
    decided_by UUID REFERENCES account (id),
    decided_at TIMESTAMPTZ,
    CONSTRAINT rider_bank_change_state CHECK (
        state IN ('waiting', 'confirmed', 'refused', 'replaced')
    ),
    CONSTRAINT rider_bank_change_kind CHECK (new_kind IN ('bank', 'upi')),
    CONSTRAINT rider_bank_change_end CHECK ((state = 'waiting') = (decided_at IS NULL))
);

CREATE UNIQUE INDEX rider_bank_change_waiting
    ON rider_bank_change (account_id) WHERE state = 'waiting';
CREATE INDEX rider_bank_change_rider ON rider_bank_change (account_id, changed_at DESC);

-- The change that was on hold when the rider asked. The cash-out can be paid when it is confirmed.
-- Empty for details that were confirmed already, and for every cash-out before this release.
ALTER TABLE rider_cashout ADD COLUMN bank_change_id UUID REFERENCES rider_bank_change (id);
