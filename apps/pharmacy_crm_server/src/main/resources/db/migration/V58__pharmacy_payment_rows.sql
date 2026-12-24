-- The payouts from before V57 become entries of payments. One transaction, so a mistake undoes it all.
-- It locks pharmacy_payout until its end: deliveries, returns and payout pages wait. Everything else
-- goes on. Take the lock first, so that no delivery is half done.
LOCK TABLE pharmacy_payout IN ACCESS EXCLUSIVE MODE;

ALTER TABLE pharmacy_payout ADD COLUMN payment_id UUID;

-- Orders that were paid with one reference are one payment for each shop. The last time counts, so
-- that no statement shows a payment before the delivery of an order in it.
CREATE TEMPORARY TABLE old_payment ON COMMIT DROP AS
SELECT
    gen_random_uuid() AS id,
    pharmacy_id,
    COALESCE(
        NULLIF(upper(regexp_replace(reference, '\s', '', 'g')), ''), '@' || COALESCE(paid_at, delivered_at)
    ) AS reference_key,
    sum(net) AS total,
    max(COALESCE(paid_at, delivered_at)) AS paid_at,
    (array_agg(paid_by ORDER BY paid_at DESC NULLS LAST))[1] AS paid_by,
    (array_agg(NULLIF(btrim(reference), '') ORDER BY paid_at DESC NULLS LAST))[1] AS reference,
    -- Only when one request was about all of them, and somebody agreed to each.
    CASE WHEN count(approved_at) = count(*) AND count(approval_id) = count(*)
        AND count(DISTINCT approval_id) = 1 THEN min(approval_id::TEXT)::UUID END AS approval_id,
    max(approved_at) AS approved_at
FROM pharmacy_payout
WHERE status = 'paid'
GROUP BY 2, 3;

INSERT INTO pharmacy_payment (
    id, pharmacy_id, status, total, imported, prepared_by, prepared_at, second_person, approval_id,
    approved_at, sent_by, sent_at, paid_by, paid_at, paid_on, reference
)
SELECT
    id, pharmacy_id, 'paid', total, TRUE, paid_by, paid_at, approval_id IS NOT NULL, approval_id,
    CASE WHEN approval_id IS NOT NULL THEN approved_at END, paid_by, paid_at, paid_by, paid_at,
    (paid_at AT TIME ZONE 'Asia/Kolkata')::DATE, reference
FROM old_payment;

-- One of these payments stands for a reference that covered several shops. Nobody can use it again.
INSERT INTO used_reference (reference_key, used_for, used_id)
SELECT DISTINCT ON (reference_key) reference_key, 'pharmacy_payment', id
FROM old_payment
WHERE reference IS NOT NULL
ORDER BY reference_key, paid_at;

-- A second person had agreed, and finance was told to make the transfer. Nobody can know if it was
-- made, so these orders stay out of every new payment until somebody has looked at the bank.
CREATE TEMPORARY TABLE old_approved ON COMMIT DROP AS
SELECT
    gen_random_uuid() AS id,
    p.pharmacy_id,
    p.approval_id,
    sum(p.net) AS total,
    max(p.approved_at) AS approved_at,
    min(r.asked_by::TEXT)::UUID AS asked_by,
    min(r.asked_at) AS asked_at
FROM pharmacy_payout p
JOIN approval_request r ON r.id = p.approval_id
WHERE p.status = 'due' AND p.approved_at IS NOT NULL
GROUP BY p.pharmacy_id, p.approval_id;

INSERT INTO pharmacy_payment (
    id, pharmacy_id, status, total, imported, prepared_by, prepared_at, second_person, approval_id,
    approved_at, sent_at
)
SELECT
    id, pharmacy_id, 'sent', total, TRUE, asked_by, asked_at, TRUE, approval_id, approved_at,
    approved_at
FROM old_approved;

UPDATE pharmacy_payout p
SET payment_id = o.id
FROM old_payment o
WHERE p.status = 'paid'
    AND o.pharmacy_id = p.pharmacy_id
    AND o.reference_key = COALESCE(
        NULLIF(upper(regexp_replace(p.reference, '\s', '', 'g')), ''),
        '@' || COALESCE(p.paid_at, p.delivered_at)
    );
UPDATE pharmacy_payout p
SET payment_id = o.id
FROM old_approved o
WHERE p.status = 'due'
    AND p.approved_at IS NOT NULL
    AND o.pharmacy_id = p.pharmacy_id
    AND o.approval_id = p.approval_id;
INSERT INTO pharmacy_payment_item (payment_id, payout_id, amount)
SELECT payment_id, id, net FROM pharmacy_payout WHERE payment_id IS NOT NULL;

-- A request that still waits names orders and not a payment, so nobody can approve it any more.
UPDATE approval_request
SET state = 'failed',
    decided_at = now(),
    single_admin = FALSE,
    note = 'Payouts are prepared in a new way. Prepare the payment again.'
WHERE type = 'payout.pay' AND state = 'waiting';

-- A locked pharmacy gets no money.
INSERT INTO payout_hold (id, pharmacy_id, source, strict, set_at)
SELECT gen_random_uuid(), p.id, 'lock', TRUE, now()
FROM pharmacy p
JOIN account a ON a.id = p.owner_account_id
WHERE a.disabled;

-- ---- from here on nothing can be changed by hand

DROP INDEX pharmacy_payout_queue;
DROP INDEX pharmacy_payout_paid;
-- The state of an order follows from its payment. The old facts stay as a proof.
ALTER TABLE pharmacy_payout DROP COLUMN status;
ALTER TABLE pharmacy_payout RENAME COLUMN paid_at TO old_paid_at;
ALTER TABLE pharmacy_payout RENAME COLUMN paid_by TO old_paid_by;
ALTER TABLE pharmacy_payout RENAME COLUMN reference TO old_reference;
ALTER TABLE pharmacy_payout RENAME COLUMN approval_id TO old_approval_id;
ALTER TABLE pharmacy_payout RENAME COLUMN approved_at TO old_approved_at;
CREATE INDEX pharmacy_payout_due ON pharmacy_payout (pharmacy_id) WHERE payment_id IS NULL;
CREATE INDEX pharmacy_payout_delivered ON pharmacy_payout (delivered_at);

ALTER TABLE pharmacy_payout ADD CONSTRAINT pharmacy_payout_payment
    FOREIGN KEY (payment_id, id) REFERENCES pharmacy_payment_item (payment_id, payout_id);
ALTER TABLE payout_correction ADD CONSTRAINT payout_correction_payment
    FOREIGN KEY (payment_id, id) REFERENCES pharmacy_payment_item (payment_id, correction_id);

-- An order or a correction: only the payment can change, and only in the allowed direction.
CREATE FUNCTION keep_payout_entry() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    state TEXT;
BEGIN
    IF TG_OP = 'DELETE' OR to_jsonb(NEW) - 'payment_id' <> to_jsonb(OLD) - 'payment_id' THEN
        RAISE EXCEPTION 'An amount in % never changes. Add a correction', TG_TABLE_NAME
            USING ERRCODE = 'insufficient_privilege';
    END IF;
    IF NEW.payment_id IS DISTINCT FROM OLD.payment_id THEN
        SELECT status INTO state FROM pharmacy_payment
        WHERE id = COALESCE(OLD.payment_id, NEW.payment_id);
        IF OLD.payment_id IS NULL AND state <> 'prepared'
            OR OLD.payment_id IS NOT NULL
                AND (NEW.payment_id IS NOT NULL OR state NOT IN ('withdrawn', 'failed')) THEN
            RAISE EXCEPTION 'An entry of a payment that is % cannot move', state
                USING ERRCODE = 'insufficient_privilege';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER pharmacy_payout_fixed BEFORE UPDATE OR DELETE ON pharmacy_payout
    FOR EACH ROW EXECUTE FUNCTION keep_payout_entry();
CREATE TRIGGER payout_correction_fixed BEFORE UPDATE OR DELETE ON payout_correction
    FOR EACH ROW EXECUTE FUNCTION keep_payout_entry();

CREATE TRIGGER pharmacy_payment_item_fixed
    BEFORE UPDATE OR DELETE OR TRUNCATE ON pharmacy_payment_item
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_log_change();
CREATE TRIGGER used_reference_fixed BEFORE UPDATE OR DELETE OR TRUNCATE ON used_reference
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_log_change();

CREATE FUNCTION keep_payment() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'A payment is never deleted' USING ERRCODE = 'insufficient_privilege';
    END IF;
    IF (NEW.pharmacy_id, NEW.total, NEW.imported, NEW.bank_change_id, NEW.second_person,
            NEW.prepared_by, NEW.prepared_at)
        IS DISTINCT FROM
        (OLD.pharmacy_id, OLD.total, OLD.imported, OLD.bank_change_id, OLD.second_person,
            OLD.prepared_by, OLD.prepared_at)
        OR OLD.sent_at IS NOT NULL
            AND (NEW.sent_at, NEW.sent_by, NEW.approval_id, NEW.approved_at)
                IS DISTINCT FROM (OLD.sent_at, OLD.sent_by, OLD.approval_id, OLD.approved_at)
        OR OLD.paid_at IS NOT NULL
            AND (NEW.paid_at, NEW.paid_by, NEW.paid_on, NEW.reference)
                IS DISTINCT FROM (OLD.paid_at, OLD.paid_by, OLD.paid_on, OLD.reference) THEN
        RAISE EXCEPTION 'The facts of a payment never change' USING ERRCODE = 'insufficient_privilege';
    END IF;
    IF OLD.status || '>' || NEW.status NOT IN (
        'prepared>prepared', 'prepared>approved', 'prepared>sent', 'prepared>withdrawn',
        'approved>sent', 'approved>withdrawn', 'sent>paid', 'sent>failed', 'paid>failed'
    ) THEN
        RAISE EXCEPTION 'A payment cannot go from % to %', OLD.status, NEW.status
            USING ERRCODE = 'insufficient_privilege';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER pharmacy_payment_fixed BEFORE UPDATE OR DELETE ON pharmacy_payment
    FOR EACH ROW EXECUTE FUNCTION keep_payment();

-- Looked at when the transaction ends: the total is the sum of the entries to the paisa, and an
-- entry belongs to this payment as long as the payment lives, and to no payment after that.
CREATE FUNCTION check_payment() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    now_status TEXT;
    items NUMERIC;
    wrong BOOLEAN;
BEGIN
    SELECT status INTO now_status FROM pharmacy_payment WHERE id = NEW.id;
    SELECT
        COALESCE(sum(i.amount), 0),
        COALESCE(bool_or(
            i.amount <> COALESCE(p.net, c.amount)
            OR COALESCE(p.pharmacy_id, c.pharmacy_id) <> NEW.pharmacy_id
            OR (COALESCE(p.payment_id, c.payment_id) IS NOT DISTINCT FROM NEW.id)
                = (now_status IN ('withdrawn', 'failed'))
        ), TRUE)
    INTO items, wrong
    FROM pharmacy_payment_item i
    LEFT JOIN pharmacy_payout p ON p.id = i.payout_id
    LEFT JOIN payout_correction c ON c.id = i.correction_id
    WHERE i.payment_id = NEW.id;
    IF wrong OR items <> NEW.total THEN
        RAISE EXCEPTION 'The payment % does not match its entries', NEW.id
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;
CREATE CONSTRAINT TRIGGER pharmacy_payment_sum AFTER INSERT OR UPDATE ON pharmacy_payment
    DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_payment();

-- What an entry is, how its amount came about, and if a hold keeps it out of a payment. For each
-- entry: goods - discount - returned - commission + correction = amount.
CREATE VIEW payout_entry AS
SELECT
    e.*,
    EXISTS (
        SELECT 1 FROM payout_hold h
        WHERE h.pharmacy_id = e.pharmacy_id
            AND h.released_at IS NULL
            AND (h.payout_id IS NULL OR h.payout_id = e.payout_id)
    ) AS held
FROM (
    SELECT
        p.id, 'order' AS kind, p.id AS payout_id, p.order_id, p.pharmacy_id,
        COALESCE(s.merchandise, p.gross) AS goods,
        -- Only the part that the shop bears.
        COALESCE(s.merchandise, p.gross) - p.gross AS discount,
        COALESCE(s.medmate_discount, 0) AS medmate_discount,
        p.returned, p.commission, 0.00 AS correction, p.net AS amount,
        p.delivered_at, p.delivered_at AS at, p.payment_id,
        NULL AS reason_code, NULL AS note, NULL::UUID AS approval_id, NULL::UUID AS corrects_id
    FROM pharmacy_payout p
    LEFT JOIN customer_order_pharmacy s ON s.order_id = p.order_id AND s.pharmacy_id = p.pharmacy_id
    UNION ALL
    SELECT
        c.id, c.kind, c.payout_id, p.order_id, c.pharmacy_id,
        0, 0, 0,
        c.returned,
        CASE WHEN c.kind = 'return' THEN -(c.returned + c.amount) ELSE 0 END,
        CASE WHEN c.kind = 'return' THEN 0 ELSE c.amount END,
        c.amount,
        p.delivered_at, c.created_at, c.payment_id,
        c.reason_code, c.note, c.approval_id, c.corrects_id
    FROM payout_correction c
    JOIN pharmacy_payout p ON p.id = c.payout_id
) e;

-- One line for each order: the entries that are settled together with it, and what came later.
CREATE VIEW payout_order AS
SELECT
    p.id, p.order_id, p.pharmacy_id, p.delivered_at, p.payment_id,
    COALESCE(s.merchandise, p.gross) AS goods,
    COALESCE(s.merchandise, p.gross) - p.gross AS discount,
    COALESCE(s.medmate_discount, 0) AS medmate_discount,
    p.gross,
    p.returned + c.returned AS returned,
    p.commission - c.commission AS commission,
    c.correction,
    p.net + c.amount AS net,
    c.later,
    y.status AS payment_status, y.paid_at, y.reference,
    EXISTS (
        SELECT 1 FROM payout_hold h
        WHERE h.pharmacy_id = p.pharmacy_id
            AND h.released_at IS NULL
            AND (h.payout_id IS NULL OR h.payout_id = p.id)
    ) AS held
FROM pharmacy_payout p
LEFT JOIN customer_order_pharmacy s ON s.order_id = p.order_id AND s.pharmacy_id = p.pharmacy_id
LEFT JOIN pharmacy_payment y ON y.id = p.payment_id
CROSS JOIN LATERAL (
    SELECT
        COALESCE(sum(x.returned) FILTER (WHERE x.together), 0) AS returned,
        COALESCE(sum(x.returned + x.amount) FILTER (WHERE x.together AND x.kind = 'return'), 0)
            AS commission,
        COALESCE(sum(x.amount) FILTER (WHERE x.together AND x.kind <> 'return'), 0) AS correction,
        COALESCE(sum(x.amount) FILTER (WHERE x.together), 0) AS amount,
        COALESCE(sum(x.amount) FILTER (WHERE NOT x.together), 0) AS later
    FROM (
        SELECT q.*, q.payment_id IS NOT DISTINCT FROM p.payment_id AS together
        FROM payout_correction q
        WHERE q.payout_id = p.id
    ) x
) c;

-- Everything that changes what MedMate owes a shop, for the statement and the balance.
CREATE VIEW payout_movement AS
SELECT
    id, pharmacy_id, at, kind, order_id, payment_id, goods, discount, returned, commission,
    correction, amount, reason_code, NULL AS reference, NULL::DATE AS paid_on
FROM payout_entry
UNION ALL
SELECT
    id, pharmacy_id, paid_at, 'payment', NULL, id, 0, 0, 0, 0, 0, -total, NULL, reference, paid_on
FROM pharmacy_payment
WHERE paid_at IS NOT NULL
UNION ALL
SELECT
    -- A second line about the same payment needs an id of its own.
    md5(id || 'failed')::UUID, pharmacy_id, failed_at, 'payment_failed', NULL, id, 0, 0, 0, 0, 0,
    total, failed_code, reference, paid_on
FROM pharmacy_payment
WHERE paid_at IS NOT NULL AND failed_at IS NOT NULL;
