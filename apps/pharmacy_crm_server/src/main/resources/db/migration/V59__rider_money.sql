-- Cash that riders hold, what they owe after a shortage, and the way of a cash-out to the bank.
-- Every amount is written once. A mistake gets a second entry that takes it back.

-- held = sum(amount), owed = sum(owed). A shortage moves money from one to the other in one row, so
-- no reader can see it in both sums or in none.
ALTER TABLE rider_cash_entry
    ADD COLUMN owed NUMERIC(12, 2) NOT NULL DEFAULT 0,
    -- Empty for the deposits from before this release.
    ADD COLUMN method VARCHAR(10),
    ADD COLUMN reference TEXT,
    ADD COLUMN reference_key TEXT,
    ADD COLUMN photo_key TEXT,
    ADD COLUMN photo_type TEXT,
    ADD COLUMN corrects_id UUID,
    ADD COLUMN reason_code TEXT,
    ADD COLUMN note TEXT,
    ADD COLUMN approval_id UUID,
    DROP CONSTRAINT rider_cash_entry_shape,
    ADD CONSTRAINT rider_cash_entry_shape CHECK (
        (kind = 'collected' AND amount > 0 AND owed = 0 AND order_id IS NOT NULL)
        OR (kind = 'deposited' AND amount < 0 AND owed = 0 AND order_id IS NULL)
        OR (kind = 'shortage' AND amount < 0 AND owed = -amount AND order_id IS NULL
            AND note IS NOT NULL AND approval_id IS NOT NULL)
        OR (kind = 'repaid' AND amount = 0 AND owed < 0 AND order_id IS NULL)
        OR (kind = 'correction' AND (amount <> 0 OR owed <> 0) AND order_id IS NULL
            AND corrects_id IS NOT NULL AND reason_code IS NOT NULL)
    ),
    ADD CONSTRAINT rider_cash_entry_link CHECK (kind = 'correction' OR corrects_id IS NULL),
    ADD CONSTRAINT rider_cash_entry_method CHECK (
        method IS NULL
        OR (method = 'cash' AND reference_key IS NULL)
        OR (method IN ('bank', 'upi') AND reference IS NOT NULL AND reference_key IS NOT NULL)
    ),
    ADD CONSTRAINT rider_cash_entry_photo CHECK ((photo_key IS NULL) = (photo_type IS NULL)),
    -- For new rows only. Old deposits have no method.
    ADD CONSTRAINT rider_cash_entry_paid_how CHECK (
        kind NOT IN ('deposited', 'repaid') OR method IS NOT NULL
    ) NOT VALID,
    ADD CONSTRAINT rider_cash_entry_corrects
        FOREIGN KEY (corrects_id) REFERENCES rider_cash_entry (id) NOT VALID,
    ADD CONSTRAINT rider_cash_entry_approval
        FOREIGN KEY (approval_id) REFERENCES approval_request (id) NOT VALID,
    ADD CONSTRAINT rider_cash_entry_used
        FOREIGN KEY (reference_key) REFERENCES used_reference (reference_key) NOT VALID;

-- Only the collection is once for each order. Cash that goes back to a customer has the same order.
DROP INDEX rider_cash_entry_order;
CREATE UNIQUE INDEX rider_cash_entry_order ON rider_cash_entry (order_id) WHERE kind = 'collected';
CREATE INDEX rider_cash_entry_corrected ON rider_cash_entry (corrects_id)
    WHERE corrects_id IS NOT NULL;
CREATE INDEX rider_cash_entry_reference ON rider_cash_entry (reference_key)
    WHERE reference_key IS NOT NULL;

CREATE TRIGGER rider_cash_entry_fixed BEFORE UPDATE OR DELETE OR TRUNCATE ON rider_cash_entry
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_log_change();

-- ---- the wallet

ALTER TABLE rider_wallet_entry
    DROP CONSTRAINT rider_wallet_entry_kind,
    ADD CONSTRAINT rider_wallet_entry_kind CHECK (
        (kind IN ('earn', 'bonus') AND amount > 0 AND order_id IS NOT NULL AND cashout_id IS NULL)
        OR (kind = 'cashout' AND amount <> 0 AND order_id IS NULL AND cashout_id IS NOT NULL)
        -- A transfer that came back.
        OR (kind = 'cashout_failed' AND amount > 0 AND order_id IS NULL AND cashout_id IS NOT NULL)
    );
CREATE INDEX rider_wallet_entry_cashout ON rider_wallet_entry (cashout_id)
    WHERE cashout_id IS NOT NULL;
-- A transfer comes back at most once. A rejection from before this release can have two credits,
-- because nothing stopped two people at the same moment. Those rows must not stop the release, so
-- no unique index covers them. A new rejection happens once, see keep_cashout().
CREATE UNIQUE INDEX rider_wallet_return_once ON rider_wallet_entry (cashout_id)
    WHERE kind = 'cashout_failed';
CREATE INDEX rider_wallet_entry_account ON rider_wallet_entry (account_id, created_at DESC);

CREATE TRIGGER rider_wallet_entry_fixed BEFORE UPDATE OR DELETE OR TRUNCATE ON rider_wallet_entry
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_log_change();

-- The old rows that do not add up, for the log of the release. Somebody has to look at them.
DO $$
DECLARE
    bad TEXT;
BEGIN
    SELECT string_agg(c.id::TEXT, ', ' ORDER BY c.created_at) INTO bad
    FROM rider_cashout c
    LEFT JOIN (
        SELECT cashout_id, sum(amount) AS total FROM rider_wallet_entry GROUP BY cashout_id
    ) e ON e.cashout_id = c.id
    WHERE COALESCE(e.total, 0) <> CASE WHEN c.status = 'rejected' THEN 0 ELSE -c.amount END;
    IF bad IS NOT NULL THEN
        RAISE WARNING 'The wallet entries of these cash-outs do not add up: %', bad;
    END IF;
    SELECT string_agg(s.account_id::TEXT, ', ' ORDER BY s.account_id) INTO bad
    FROM (
        SELECT account_id FROM rider_cash_entry GROUP BY account_id HAVING sum(amount) < 0
    ) s;
    IF bad IS NOT NULL THEN
        RAISE WARNING 'These riders handed in more cash than they collected: %', bad;
    END IF;
END;
$$;

-- ---- cash-outs: requested > sent > paid, or requested > rejected, and sent or paid > failed

ALTER TABLE rider_cashout
    ADD COLUMN sent_at TIMESTAMPTZ,
    ADD COLUMN sent_by UUID,
    ADD COLUMN reference TEXT,
    ADD COLUMN paid_on DATE,
    -- Why it was rejected, or why the transfer failed. The note is for staff only.
    ADD COLUMN reason_code TEXT,
    ADD COLUMN note TEXT,
    ADD COLUMN failed_at TIMESTAMPTZ,
    ADD COLUMN failed_by UUID,
    ADD COLUMN failed_approval_id UUID,
    DROP CONSTRAINT rider_cashout_status,
    ADD CONSTRAINT rider_cashout_status CHECK (
        status IN ('requested', 'sent', 'paid', 'rejected', 'failed')
    ),
    ADD CONSTRAINT rider_cashout_failed CHECK (
        (status = 'failed') = (failed_at IS NOT NULL)
        AND (status <> 'failed' OR (sent_at IS NOT NULL OR decided_at IS NOT NULL)
            AND failed_by IS NOT NULL AND reason_code IS NOT NULL
            -- What was marked as paid, or was approved by a second person, returns only with one.
            AND (decided_at IS NULL AND approved_at IS NULL OR failed_approval_id IS NOT NULL))
    ),
    ADD CONSTRAINT rider_cashout_failed_approval
        FOREIGN KEY (failed_approval_id) REFERENCES approval_request (id) NOT VALID;

-- A second person had agreed, and finance was told to pay. Nobody can know if the transfer was made,
-- so somebody must look at the bank first and mark it as paid or as failed.
UPDATE rider_cashout SET status = 'sent', sent_at = approved_at
WHERE status = 'requested' AND approved_at IS NOT NULL;

CREATE INDEX rider_cashout_created ON rider_cashout (created_at DESC, id);

CREATE FUNCTION keep_cashout() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'requested' THEN
            RAISE EXCEPTION 'A cash-out starts as requested' USING ERRCODE = 'check_violation';
        END IF;
        RETURN NEW;
    END IF;
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'A cash-out is never deleted' USING ERRCODE = 'insufficient_privilege';
    END IF;
    IF (NEW.account_id, NEW.amount, NEW.payout_kind, NEW.account_holder, NEW.ifsc, NEW.upi_id,
            NEW.bank_change_id, NEW.created_at)
        IS DISTINCT FROM
        (OLD.account_id, OLD.amount, OLD.payout_kind, OLD.account_holder, OLD.ifsc, OLD.upi_id,
            OLD.bank_change_id, OLD.created_at)
        -- The start of the server encrypts the numbers from before the encryption.
        OR NEW.account_number IS DISTINCT FROM OLD.account_number
            AND (OLD.account_number NOT LIKE 'enc1:%' AND NEW.account_number LIKE 'enc1:%')
                IS NOT TRUE
        OR OLD.sent_at IS NOT NULL
            AND (NEW.sent_at, NEW.sent_by, NEW.approval_id, NEW.approved_at)
                IS DISTINCT FROM (OLD.sent_at, OLD.sent_by, OLD.approval_id, OLD.approved_at)
        OR OLD.decided_at IS NOT NULL
            AND (NEW.decided_at, NEW.decided_by, NEW.reference, NEW.paid_on)
                IS DISTINCT FROM (OLD.decided_at, OLD.decided_by, OLD.reference, OLD.paid_on)
        OR OLD.reason_code IS NOT NULL
            AND (NEW.reason_code, NEW.note) IS DISTINCT FROM (OLD.reason_code, OLD.note) THEN
        RAISE EXCEPTION 'The facts of a cash-out never change'
            USING ERRCODE = 'insufficient_privilege';
    END IF;
    IF NEW.status <> OLD.status AND OLD.status || '>' || NEW.status NOT IN (
        'requested>sent', 'requested>rejected', 'sent>paid', 'sent>failed', 'paid>failed'
    ) THEN
        RAISE EXCEPTION 'A cash-out cannot go from % to %', OLD.status, NEW.status
            USING ERRCODE = 'insufficient_privilege';
    END IF;
    -- Here and not as a CHECK: old rows have neither a reference nor a reason, and the start of the
    -- server still updates them.
    IF NEW.status <> OLD.status
        AND (NEW.status = 'paid' AND (NEW.reference IS NULL OR NEW.paid_on IS NULL)
            OR NEW.status = 'rejected' AND NEW.reason_code IS NULL) THEN
        RAISE EXCEPTION 'A paid cash-out needs a reference and a day, a rejected one a reason'
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER rider_cashout_fixed BEFORE INSERT OR UPDATE OR DELETE ON rider_cashout
    FOR EACH ROW EXECUTE FUNCTION keep_cashout();

-- ---- what the pages read

-- What each rider holds and owes now. A deposit settles the oldest collections first, so the part
-- that is still held is always the newest one: a collection is open as long as the collections
-- after it do not add up to the cash held.
CREATE VIEW rider_cash_state AS
SELECT
    s.account_id, COALESCE(p.name, a.display_name) AS name, a.phone, s.held, s.owed,
    s.last_deposit_at, s.last_repayment_at, o.oldest_at
FROM (
    SELECT
        account_id, sum(amount) AS held, sum(owed) AS owed,
        max(recorded_at) FILTER (WHERE kind = 'deposited') AS last_deposit_at,
        max(recorded_at) FILTER (WHERE kind = 'repaid') AS last_repayment_at
    FROM rider_cash_entry
    GROUP BY account_id
) s
JOIN account a ON a.id = s.account_id
LEFT JOIN rider_profile p ON p.account_id = s.account_id
LEFT JOIN LATERAL (
    SELECT min(c.recorded_at) AS oldest_at
    FROM (
        SELECT
            e.recorded_at, e.amount, sum(e.amount) OVER (ORDER BY e.recorded_at DESC, e.id DESC) AS upto
        FROM rider_cash_entry e
        WHERE e.account_id = s.account_id AND e.kind = 'collected'
    ) c
    WHERE c.upto - c.amount < s.held
) o ON s.held > 0;

-- One entry with the two sums after it.
CREATE VIEW rider_cash_line AS
SELECT
    e.*,
    sum(e.amount) OVER so_far AS held_after,
    sum(e.owed) OVER so_far AS owed_after
FROM rider_cash_entry e
WINDOW so_far AS (PARTITION BY e.account_id ORDER BY e.recorded_at, e.id);
