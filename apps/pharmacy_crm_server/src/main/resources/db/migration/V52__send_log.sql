-- One row for each message to a person: what left, to whom, and what the provider said.
-- It is also the outbox: an email waits here until it is sent. Rows are deleted after 180 days.
CREATE TABLE send_log (
    id UUID PRIMARY KEY,
    at TIMESTAMPTZ NOT NULL,
    channel VARCHAR(10) NOT NULL,
    type VARCHAR(40) NOT NULL,
    state VARCHAR(10) NOT NULL,
    -- The person, in full, because staff search by it. Lists show only the masked receiver.
    phone VARCHAR(20),
    email VARCHAR(254),
    receiver VARCHAR(254) NOT NULL,
    -- One number can belong to a customer, a rider and a shop. This says which of them got it.
    account_type VARCHAR(20),
    error VARCHAR(200),
    record_type VARCHAR(40),
    record_id VARCHAR(80),
    -- For COM-4, which sends a failed message again.
    repeats_id UUID REFERENCES send_log (id) ON DELETE SET NULL,
    -- Only while an email waits. The body is encrypted with the data key.
    subject VARCHAR(200),
    body TEXT,
    attempts INTEGER NOT NULL DEFAULT 0,
    next_try_at TIMESTAMPTZ,
    -- A server sends this email now. No other one may take it before this time.
    busy_until TIMESTAMPTZ,
    -- The last failed try of an email that still waits.
    tried_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ,
    -- When somebody signed in with the code.
    used_at TIMESTAMPTZ,
    CONSTRAINT send_log_channel CHECK (channel IN ('email', 'sms', 'push')),
    CONSTRAINT send_log_state CHECK (state IN ('waiting', 'sent', 'failed')),
    -- A code of an SMS can never be stored here, and no text stays after the end.
    CONSTRAINT send_log_text CHECK (
        (subject IS NULL AND body IS NULL) OR (channel = 'email' AND state = 'waiting')
    ),
    CONSTRAINT send_log_end CHECK ((state = 'waiting') = (ended_at IS NULL))
);

CREATE INDEX send_log_time ON send_log (at DESC);
CREATE INDEX send_log_phone ON send_log (phone, at DESC);
CREATE INDEX send_log_email ON send_log (lower(email), at DESC) WHERE email IS NOT NULL;
CREATE INDEX send_log_record ON send_log (record_id, at DESC) WHERE record_id IS NOT NULL;
CREATE INDEX send_log_health ON send_log (channel, state, ended_at DESC);
CREATE INDEX send_log_used ON send_log (used_at) WHERE used_at IS NOT NULL;
-- Without it, each deleted row reads the whole table, because of ON DELETE SET NULL.
CREATE INDEX send_log_repeats ON send_log (repeats_id) WHERE repeats_id IS NOT NULL;
CREATE INDEX send_log_waiting ON send_log (next_try_at) WHERE state = 'waiting';

-- One row from the first bad figures until the channel works again, so that an outage alerts once.
CREATE TABLE channel_outage (
    id UUID PRIMARY KEY,
    channel VARCHAR(10) NOT NULL,
    problem VARCHAR(200) NOT NULL,
    -- False while the only sign is that nobody uses a code.
    codes_failed BOOLEAN NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    -- When the problem was last true.
    seen_at TIMESTAMPTZ NOT NULL,
    -- Empty while no admin with a confirmed address could be told.
    alerted_at TIMESTAMPTZ,
    next_alert_at TIMESTAMPTZ NOT NULL,
    ended_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX channel_outage_open ON channel_outage (channel) WHERE ended_at IS NULL;

-- Only for staff and admins, and only after the owner of the address has confirmed it.
ALTER TABLE account ADD COLUMN email VARCHAR(254);

CREATE TABLE email_confirmation (
    account_id UUID PRIMARY KEY REFERENCES account (id) ON DELETE CASCADE,
    email VARCHAR(254) NOT NULL,
    code_hash VARCHAR(100) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0
);
