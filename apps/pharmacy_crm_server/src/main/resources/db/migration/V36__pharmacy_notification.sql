-- Shared pharmacy inbox. A cleared row stays for audit; the desk only lists uncleared rows.
CREATE TABLE pharmacy_notification (
    id UUID PRIMARY KEY,
    pharmacy_id UUID NOT NULL REFERENCES pharmacy (id) ON DELETE CASCADE,
    type TEXT NOT NULL,
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    subject_id TEXT,
    href TEXT NOT NULL,
    dedupe_key TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    cleared_at TIMESTAMPTZ,
    CONSTRAINT pharmacy_notification_type CHECK (
        type IN (
            'order_new',
            'rider_arrived',
            'still_looking',
            'support_reply',
            'support_resolved',
            'stock_low',
            'stock_out',
            'stock_expiring',
            'stock_expired'
        )
    )
);

CREATE INDEX pharmacy_notification_inbox
    ON pharmacy_notification (pharmacy_id, cleared_at, created_at DESC);

CREATE UNIQUE INDEX pharmacy_notification_open_dedupe
    ON pharmacy_notification (pharmacy_id, dedupe_key)
    WHERE cleared_at IS NULL;
