-- The address as it was when the order was placed. A later edit must not move a delivery.
ALTER TABLE customer_order
    ADD COLUMN ship_label TEXT,
    ADD COLUMN ship_line1 TEXT,
    ADD COLUMN ship_line2 TEXT,
    ADD COLUMN ship_landmark TEXT,
    ADD COLUMN ship_city TEXT,
    ADD COLUMN ship_pincode TEXT,
    ADD COLUMN ship_receiver_name TEXT,
    ADD COLUMN ship_receiver_phone TEXT;

UPDATE customer_order o
SET ship_label = a.label,
    ship_line1 = a.line1,
    ship_line2 = a.line2,
    ship_landmark = a.landmark,
    ship_city = a.city,
    ship_pincode = a.pincode,
    ship_receiver_name = a.receiver_name,
    ship_receiver_phone = a.receiver_phone
FROM customer_delivery_address a
WHERE a.id = o.address_id;

-- The doctor on the prescription, typed by the reviewer and copied to the bill.
ALTER TABLE prescription_upload ADD COLUMN prescribed_by TEXT;

CREATE INDEX customer_order_prescription
    ON customer_order (prescription_upload_id)
    WHERE prescription_upload_id IS NOT NULL;

-- A licence change is checked while the approved shop keeps working.
ALTER TABLE pharmacy ADD COLUMN recheck_status VARCHAR(32);
ALTER TABLE pharmacy ADD CONSTRAINT pharmacy_recheck CHECK (
    recheck_status IS NULL
    OR (
        verification_status = 'approved'
        AND recheck_status IN ('pending_compliance', 'pending_admin')
    )
);
CREATE INDEX pharmacy_recheck_queue ON pharmacy (recheck_status, submitted_at)
    WHERE recheck_status IS NOT NULL;

-- Append only. No foreign keys: the record must outlive the rows it names.
CREATE TABLE health_access_log (
    id UUID PRIMARY KEY,
    actor_account_id UUID NOT NULL,
    subject_account_id UUID,
    pharmacy_id UUID,
    kind TEXT NOT NULL,
    record_id TEXT NOT NULL,
    viewed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT health_access_kind CHECK (kind IN ('prescription', 'patient'))
);

CREATE INDEX health_access_subject ON health_access_log (subject_account_id, viewed_at DESC);
CREATE INDEX health_access_record ON health_access_log (kind, record_id, viewed_at DESC);

CREATE TABLE customer_consent_event (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    consent TEXT NOT NULL,
    granted BOOLEAN NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX customer_consent_account ON customer_consent_event (account_id, recorded_at);

-- Says which sold lines belong in the prescription register.
ALTER TABLE bill_line ADD COLUMN prescription_required BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE bill_line line
SET prescription_required = TRUE
FROM inventory_product product
WHERE product.pharmacy_id = line.pharmacy_id
  AND product.product_id = line.product_id
  AND product.prescription_required;
