CREATE TABLE medicine_request (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    details TEXT,
    qty INTEGER NOT NULL,
    prescription TEXT NOT NULL,
    prescription_upload_id UUID REFERENCES prescription_upload (id) ON DELETE SET NULL,
    timing TEXT NOT NULL,
    needed_at TIMESTAMPTZ,
    address_id UUID REFERENCES customer_delivery_address (id) ON DELETE SET NULL,
    address_line TEXT NOT NULL,
    phone TEXT NOT NULL,
    note TEXT,
    status TEXT NOT NULL,
    rejection_reason TEXT,
    reviewer_account_id UUID REFERENCES account (id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT medicine_request_name_len CHECK (char_length(name) BETWEEN 1 AND 120),
    CONSTRAINT medicine_request_details_len CHECK (details IS NULL OR char_length(details) BETWEEN 1 AND 240),
    CONSTRAINT medicine_request_qty CHECK (qty >= 1 AND qty <= 99),
    CONSTRAINT medicine_request_prescription CHECK (prescription IN ('required', 'not_required', 'unsure')),
    CONSTRAINT medicine_request_timing CHECK (
        (timing = 'asap' AND needed_at IS NULL) OR (timing = 'scheduled' AND needed_at IS NOT NULL)),
    CONSTRAINT medicine_request_address_len CHECK (char_length(address_line) BETWEEN 1 AND 240),
    CONSTRAINT medicine_request_phone CHECK (phone ~ '^\+91[6-9][0-9]{9}$'),
    CONSTRAINT medicine_request_note_len CHECK (note IS NULL OR char_length(note) BETWEEN 1 AND 500),
    CONSTRAINT medicine_request_status CHECK (status IN ('pending', 'completed', 'rejected', 'cancelled')),
    CONSTRAINT medicine_request_reason CHECK (
        (status = 'rejected' AND rejection_reason IS NOT NULL AND char_length(rejection_reason) BETWEEN 1 AND 240)
        OR (status <> 'rejected' AND rejection_reason IS NULL)),
    CONSTRAINT medicine_request_review CHECK (
        (status IN ('pending', 'cancelled') AND reviewer_account_id IS NULL AND reviewed_at IS NULL)
        OR (status IN ('completed', 'rejected') AND reviewer_account_id IS NOT NULL AND reviewed_at IS NOT NULL))
);

CREATE INDEX medicine_request_account
    ON medicine_request (account_id, created_at DESC, id DESC);

CREATE INDEX medicine_request_queue
    ON medicine_request (status, created_at DESC, id DESC);
