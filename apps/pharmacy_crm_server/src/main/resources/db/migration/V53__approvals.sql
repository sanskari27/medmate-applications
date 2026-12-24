-- An action that needs a second person waits here until another admin decides it.
CREATE TABLE approval_request (
    id UUID PRIMARY KEY,
    type VARCHAR(40) NOT NULL,
    state VARCHAR(10) NOT NULL,
    -- The record that the action changes.
    target_type VARCHAR(40) NOT NULL,
    target_id VARCHAR(80) NOT NULL,
    -- Who gets the money. Empty for an action that pays nobody.
    receiver_type VARCHAR(20),
    receiver_id UUID,
    amount NUMERIC(12, 2),
    -- What the action needs, and the target as it was. Encrypted with the data key.
    saved TEXT NOT NULL,
    reason TEXT NOT NULL,
    asked_by UUID NOT NULL REFERENCES account (id),
    asked_at TIMESTAMPTZ NOT NULL,
    -- The only admin asked, so the action runs by itself after 24 hours.
    single_admin BOOLEAN NOT NULL,
    decided_by UUID REFERENCES account (id),
    decided_at TIMESTAMPTZ,
    -- Why it was rejected, or why it failed.
    note TEXT,
    CONSTRAINT approval_request_state CHECK (
        state IN ('waiting', 'approved', 'rejected', 'withdrawn', 'expired', 'failed')
    ),
    CONSTRAINT approval_request_end CHECK ((state = 'waiting') = (decided_at IS NULL)),
    CONSTRAINT approval_request_money CHECK (
        (amount IS NULL AND receiver_id IS NULL AND receiver_type IS NULL)
        OR (amount > 0 AND receiver_id IS NOT NULL AND receiver_type IS NOT NULL)
    ),
    CONSTRAINT approval_request_second_person CHECK (
        CASE state
            WHEN 'approved' THEN
                COALESCE(decided_by <> asked_by, FALSE)
                OR (
                    single_admin
                    AND decided_by IS NULL
                    AND decided_at - asked_at >= INTERVAL '24 hours'
                )
            WHEN 'rejected' THEN COALESCE(decided_by <> asked_by, FALSE)
            WHEN 'withdrawn' THEN COALESCE(decided_by = asked_by, FALSE)
            ELSE TRUE
        END
    )
);

CREATE UNIQUE INDEX approval_request_once
    ON approval_request (type, target_type, target_id) WHERE state = 'waiting';
CREATE INDEX approval_request_queue ON approval_request (state, asked_at, id);
CREATE INDEX approval_request_mine ON approval_request (asked_by, asked_at DESC, id);
CREATE INDEX approval_request_receiver
    ON approval_request (receiver_id, asked_at DESC) WHERE receiver_id IS NOT NULL;

-- The request that a payment belongs to, and when the second person agreed. A payment that waited
-- or was paid before this release has neither. A waiting one then follows the new rule.
ALTER TABLE rider_cashout
    ADD COLUMN approval_id UUID REFERENCES approval_request (id),
    ADD COLUMN approved_at TIMESTAMPTZ,
    ADD CONSTRAINT rider_cashout_approved CHECK (approved_at IS NULL OR approval_id IS NOT NULL);
ALTER TABLE pharmacy_payout
    ADD COLUMN approval_id UUID REFERENCES approval_request (id),
    ADD COLUMN approved_at TIMESTAMPTZ,
    ADD CONSTRAINT pharmacy_payout_approved CHECK (approved_at IS NULL OR approval_id IS NOT NULL);

-- The total of 24 hours reads the payments of one receiver.
CREATE INDEX rider_cashout_rider ON rider_cashout (account_id, decided_at);
CREATE INDEX pharmacy_payout_paid ON pharmacy_payout (pharmacy_id, paid_at);
