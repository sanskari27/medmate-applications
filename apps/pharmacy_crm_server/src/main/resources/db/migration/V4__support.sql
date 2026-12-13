-- Global FAQs and platform help cases. Pharmacy id is null on a personal case.

CREATE SEQUENCE support_ticket_seq;

CREATE TABLE support_faq (
    id UUID PRIMARY KEY,
    question TEXT NOT NULL,
    answer TEXT NOT NULL,
    position INTEGER NOT NULL,
    published BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX support_faq_position ON support_faq (position, id);

CREATE TABLE support_case (
    id UUID PRIMARY KEY,
    ticket_number BIGINT NOT NULL UNIQUE,
    pharmacy_id UUID REFERENCES pharmacy (id) ON DELETE CASCADE,
    opened_by UUID NOT NULL REFERENCES account (id),
    subject TEXT NOT NULL,
    category TEXT NOT NULL,
    status TEXT NOT NULL,
    assignee_id UUID REFERENCES account (id),
    created_at TIMESTAMPTZ NOT NULL,
    resolved_at TIMESTAMPTZ,
    resolved_by UUID REFERENCES account (id),
    order_ref TEXT,
    bill_number TEXT,
    CONSTRAINT support_case_status CHECK (status IN ('waiting', 'open', 'resolved')),
    CONSTRAINT support_case_order_ref CHECK (
        order_ref IS NULL OR order_ref ~ '^[A-Za-z0-9-]{1,40}$'
    ),
    CONSTRAINT support_case_bill_number CHECK (
        bill_number IS NULL OR bill_number ~ '^[A-Za-z0-9-]{1,40}$'
    )
);

CREATE INDEX support_case_created ON support_case (created_at DESC, id DESC);

CREATE INDEX support_case_pharmacy_created ON support_case (pharmacy_id, created_at DESC);

CREATE INDEX support_case_opened_created ON support_case (opened_by, created_at DESC);

CREATE TABLE support_message (
    id UUID PRIMARY KEY,
    case_id UUID NOT NULL REFERENCES support_case (id) ON DELETE CASCADE,
    author_id UUID NOT NULL REFERENCES account (id),
    body TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    image_type TEXT,
    image_bytes BYTEA,
    CONSTRAINT support_message_image_pair CHECK (
        (image_type IS NULL AND image_bytes IS NULL)
        OR (
            image_type IN ('image/jpeg', 'image/png', 'image/webp')
            AND image_bytes IS NOT NULL
            AND octet_length(image_bytes) BETWEEN 1 AND 2000000
        )
    )
);

CREATE INDEX support_message_case ON support_message (case_id, created_at, id);
