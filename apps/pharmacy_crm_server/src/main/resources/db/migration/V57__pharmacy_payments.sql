-- One transfer to one pharmacy, the entries inside it, and every reason why an entry stays out.
-- An entry has a fixed amount. What changes is only the payment that it belongs to.
--
-- Only new tables and quick changes here, because they lock accounts, pharmacies and orders. V58
-- moves the rows, which takes longer, and locks the payouts only.

-- The part of the discount that MedMate pays. Orders from before this release keep 0: their shops
-- bear the discount, as they were told.
ALTER TABLE customer_order_pharmacy
    ADD COLUMN medmate_discount NUMERIC(12, 2) NOT NULL DEFAULT 0,
    ADD CONSTRAINT customer_order_pharmacy_medmate_discount
        CHECK (medmate_discount >= 0 AND medmate_discount <= discount);

-- New bank details of a pharmacy. The ones in use are the last confirmed ones.
CREATE TABLE pharmacy_bank_change (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE RESTRICT,
    state VARCHAR(10) NOT NULL,
    new_kind VARCHAR(10) NOT NULL,
    new_holder TEXT,
    -- The numbers are encrypted with the data key.
    new_account_number TEXT,
    new_ifsc TEXT,
    new_upi_id TEXT,
    old_kind VARCHAR(10),
    old_holder TEXT,
    old_account_number TEXT,
    old_ifsc TEXT,
    old_upi_id TEXT,
    -- The phone number of the owner before the change. This is the one to call.
    phone VARCHAR(20) NOT NULL,
    proof_key TEXT NOT NULL,
    proof_type TEXT NOT NULL,
    changed_by UUID NOT NULL REFERENCES account (id),
    changed_at TIMESTAMPTZ NOT NULL,
    -- The request to the second person who confirms the details.
    approval_id UUID REFERENCES approval_request (id),
    decided_by UUID REFERENCES account (id),
    decided_at TIMESTAMPTZ,
    CONSTRAINT pharmacy_bank_change_state CHECK (
        state IN ('waiting', 'confirmed', 'refused', 'replaced')
    ),
    CONSTRAINT pharmacy_bank_change_kind CHECK (new_kind IN ('bank', 'upi')),
    CONSTRAINT pharmacy_bank_change_end CHECK ((state = 'waiting') = (decided_at IS NULL)),
    CONSTRAINT pharmacy_bank_change_second_person CHECK (
        state <> 'confirmed' OR approval_id IS NOT NULL
    ),
    CONSTRAINT pharmacy_bank_change_shop UNIQUE (id, pharmacy_id)
);
CREATE UNIQUE INDEX pharmacy_bank_change_waiting
    ON pharmacy_bank_change (pharmacy_id) WHERE state = 'waiting';
CREATE INDEX pharmacy_bank_change_history ON pharmacy_bank_change (pharmacy_id, changed_at DESC);

CREATE TABLE pharmacy_payment (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE RESTRICT,
    status TEXT NOT NULL,
    total NUMERIC(12, 2) NOT NULL,
    -- Made by V58 from orders that were paid or approved before it. Some facts are then unknown.
    imported BOOLEAN NOT NULL DEFAULT FALSE,
    bank_change_id UUID,
    prepared_by UUID REFERENCES account (id),
    prepared_at TIMESTAMPTZ NOT NULL,
    second_person BOOLEAN NOT NULL DEFAULT FALSE,
    approval_id UUID REFERENCES approval_request (id),
    approved_at TIMESTAMPTZ,
    sent_by UUID REFERENCES account (id),
    sent_at TIMESTAMPTZ,
    paid_by UUID REFERENCES account (id),
    paid_at TIMESTAMPTZ,
    -- The day in the statement of the bank.
    paid_on DATE,
    reference TEXT,
    withdrawn_by UUID REFERENCES account (id),
    withdrawn_at TIMESTAMPTZ,
    withdrawn_reason TEXT,
    failed_by UUID REFERENCES account (id),
    failed_at TIMESTAMPTZ,
    failed_code TEXT,
    failed_note TEXT,
    failed_approval_id UUID REFERENCES approval_request (id),
    CONSTRAINT pharmacy_payment_status CHECK (
        status IN ('prepared', 'approved', 'sent', 'paid', 'withdrawn', 'failed')
    ),
    CONSTRAINT pharmacy_payment_known CHECK (
        imported OR (total > 0 AND prepared_by IS NOT NULL AND bank_change_id IS NOT NULL)
    ),
    CONSTRAINT pharmacy_payment_total CHECK (total >= 0),
    CONSTRAINT pharmacy_payment_approved CHECK (approved_at IS NULL OR approval_id IS NOT NULL),
    -- A payment that needs a second person cannot leave without one.
    CONSTRAINT pharmacy_payment_second_person CHECK (
        status NOT IN ('approved', 'sent', 'paid') OR NOT second_person OR approved_at IS NOT NULL
    ),
    CONSTRAINT pharmacy_payment_approved_state CHECK (
        status <> 'approved' OR approved_at IS NOT NULL
    ),
    CONSTRAINT pharmacy_payment_sent CHECK (
        status NOT IN ('sent', 'paid', 'failed') OR sent_at IS NOT NULL
    ),
    CONSTRAINT pharmacy_payment_paid CHECK (status <> 'paid' OR paid_at IS NOT NULL),
    CONSTRAINT pharmacy_payment_paid_facts CHECK (
        paid_at IS NULL
        OR imported
        OR (paid_by IS NOT NULL AND reference IS NOT NULL AND paid_on IS NOT NULL)
    ),
    CONSTRAINT pharmacy_payment_withdrawn CHECK ((status = 'withdrawn') = (withdrawn_at IS NOT NULL)),
    CONSTRAINT pharmacy_payment_failed CHECK (
        (status = 'failed') = (failed_at IS NOT NULL)
        AND (failed_at IS NULL OR failed_code IS NOT NULL)
    ),
    CONSTRAINT pharmacy_payment_bank
        FOREIGN KEY (bank_change_id, pharmacy_id) REFERENCES pharmacy_bank_change (id, pharmacy_id),
    CONSTRAINT pharmacy_payment_shop UNIQUE (id, pharmacy_id)
);
CREATE INDEX pharmacy_payment_list ON pharmacy_payment (prepared_at DESC, id);
CREATE INDEX pharmacy_payment_pharmacy ON pharmacy_payment (pharmacy_id, prepared_at DESC);
CREATE INDEX pharmacy_payment_open
    ON pharmacy_payment (pharmacy_id) WHERE status IN ('prepared', 'approved', 'sent');

-- An amount for a shop that is not the order itself. Never changed: a wrong one is corrected by
-- another one, which names it.
CREATE TABLE payout_correction (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE RESTRICT,
    payout_id UUID NOT NULL REFERENCES pharmacy_payout (id) ON DELETE RESTRICT,
    corrects_id UUID REFERENCES payout_correction (id),
    kind TEXT NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    -- Only for a return: the worth of the goods that came back. The rest of the amount is the
    -- commission that the shop gets back.
    returned NUMERIC(12, 2) NOT NULL DEFAULT 0,
    reason_code TEXT,
    note TEXT,
    created_by UUID REFERENCES account (id),
    created_at TIMESTAMPTZ NOT NULL,
    approval_id UUID REFERENCES approval_request (id),
    payment_id UUID REFERENCES pharmacy_payment (id),
    CONSTRAINT payout_correction_kind CHECK (
        (
            kind = 'return'
            AND returned > 0
            AND amount <= 0
            AND amount >= -returned
            AND corrects_id IS NULL
        )
        OR (
            kind = 'manual'
            AND returned = 0
            AND amount <> 0
            AND reason_code IS NOT NULL
            AND created_by IS NOT NULL
            AND approval_id IS NOT NULL
        )
    )
);
CREATE INDEX payout_correction_order ON payout_correction (payout_id);
CREATE INDEX payout_correction_pharmacy ON payout_correction (pharmacy_id, created_at);
CREATE INDEX payout_correction_due ON payout_correction (pharmacy_id) WHERE payment_id IS NULL;

CREATE TABLE pharmacy_payment_item (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    payment_id UUID NOT NULL REFERENCES pharmacy_payment (id) ON DELETE RESTRICT,
    payout_id UUID REFERENCES pharmacy_payout (id) ON DELETE RESTRICT,
    correction_id UUID REFERENCES payout_correction (id) ON DELETE RESTRICT,
    amount NUMERIC(12, 2) NOT NULL,
    CONSTRAINT pharmacy_payment_item_one CHECK (num_nonnulls(payout_id, correction_id) = 1),
    CONSTRAINT pharmacy_payment_item_payout UNIQUE (payment_id, payout_id),
    CONSTRAINT pharmacy_payment_item_correction UNIQUE (payment_id, correction_id)
);
CREATE INDEX pharmacy_payment_item_of_payout ON pharmacy_payment_item (payout_id);
CREATE INDEX pharmacy_payment_item_of_correction ON pharmacy_payment_item (correction_id);

-- An order, or the whole shop when the order is empty, that no new payment may contain.
CREATE TABLE payout_hold (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE RESTRICT,
    payout_id UUID REFERENCES pharmacy_payout (id) ON DELETE RESTRICT,
    source TEXT NOT NULL,
    reason_code TEXT,
    note TEXT,
    -- Compliance or an admin set it, so its release needs a second person.
    strict BOOLEAN NOT NULL,
    -- Empty when V58 made it for a shop that was locked already.
    set_by UUID REFERENCES account (id),
    set_at TIMESTAMPTZ NOT NULL,
    released_by UUID REFERENCES account (id),
    released_at TIMESTAMPTZ,
    release_reason TEXT,
    release_approval_id UUID REFERENCES approval_request (id),
    CONSTRAINT payout_hold_source CHECK (source IN ('staff', 'lock')),
    CONSTRAINT payout_hold_lock CHECK (source <> 'lock' OR payout_id IS NULL),
    CONSTRAINT payout_hold_released CHECK ((released_at IS NULL) = (released_by IS NULL)),
    CONSTRAINT payout_hold_second_person CHECK (
        released_at IS NULL OR NOT strict OR release_approval_id IS NOT NULL
    )
);
CREATE UNIQUE INDEX payout_hold_open
    ON payout_hold (
        pharmacy_id, COALESCE(payout_id, '00000000-0000-0000-0000-000000000000'::UUID), source
    )
    WHERE released_at IS NULL;

-- Every reference of a transfer that left MedMate, without spaces and in capitals.
CREATE TABLE used_reference (
    reference_key TEXT PRIMARY KEY,
    used_for TEXT NOT NULL,
    used_id UUID NOT NULL
);

ALTER TABLE pharmacy_notification DROP CONSTRAINT pharmacy_notification_type;
ALTER TABLE pharmacy_notification ADD CONSTRAINT pharmacy_notification_type CHECK (
    type IN (
        'order_new', 'rider_arrived', 'still_looking', 'support_reply', 'support_resolved',
        'stock_low', 'stock_out', 'stock_expiring', 'stock_expired', 'payout_bank'
    )
);
