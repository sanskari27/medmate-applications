-- Who may enter the admin portal, since when, and how that ends.
ALTER TABLE account
    -- Added in the portal and never signed in.
    ADD COLUMN invited BOOLEAN NOT NULL DEFAULT FALSE,
    -- Empty for an account from before this release, and for one from the bootstrap route.
    ADD COLUMN created_by UUID REFERENCES account (id),
    -- Only for staff and admins. Empty until the first sign-in after this release.
    ADD COLUMN last_sign_in_at TIMESTAMPTZ,
    -- Access returns at this moment by itself. No job is needed.
    ADD COLUMN suspended_until TIMESTAMPTZ,
    -- Every access token names this number. A higher one ends all earlier tokens. A token from
    -- before this release names none, which counts as 0, so nobody is signed out by the release.
    ADD COLUMN session_epoch INTEGER NOT NULL DEFAULT 0,
    -- Typed by the admin who added the person. It counts only after the person confirmed it.
    ADD COLUMN proposed_email VARCHAR(254),
    ADD CONSTRAINT account_suspended_admin CHECK (
        suspended_until IS NULL OR account_type = 'admin'
    );

-- One signed-in device. Sessions from before this release have neither.
ALTER TABLE refresh_session
    ADD COLUMN created_at TIMESTAMPTZ,
    ADD COLUMN device VARCHAR(60);

-- The urgent removal of an admin: 24 hours by one admin alone, for good with a second person.
CREATE TABLE admin_suspension (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    suspended_by UUID NOT NULL REFERENCES account (id),
    suspended_at TIMESTAMPTZ NOT NULL,
    until TIMESTAMPTZ NOT NULL,
    reason_code VARCHAR(40) NOT NULL,
    note TEXT,
    confirmed_at TIMESTAMPTZ,
    -- Empty when the person who controls the server confirmed it with the bootstrap token.
    confirmed_by UUID REFERENCES account (id),
    CONSTRAINT admin_suspension_other CHECK (suspended_by <> account_id),
    CONSTRAINT admin_suspension_third CHECK (
        confirmed_by IS NULL
        OR (confirmed_at IS NOT NULL AND confirmed_by <> suspended_by AND confirmed_by <> account_id)
    )
);

CREATE INDEX admin_suspension_account ON admin_suspension (account_id, suspended_at DESC);

-- Each code replaces one SMS code. A used code is deleted, so it can never work twice.
CREATE TABLE recovery_code (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES account (id),
    position SMALLINT NOT NULL,
    code_hash VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT recovery_code_once UNIQUE (account_id, position)
);

-- Who may decide about a prescription, see 11.
CREATE TABLE pharmacist_registration (
    account_id UUID PRIMARY KEY REFERENCES account (id),
    number VARCHAR(40) NOT NULL,
    council VARCHAR(80) NOT NULL,
    valid_until DATE NOT NULL,
    proof_key VARCHAR(240) NOT NULL,
    proof_type VARCHAR(120) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID NOT NULL REFERENCES account (id)
);

CREATE INDEX support_case_assignee ON support_case (assignee_id) WHERE status = 'open';

ALTER TABLE health_access_log DROP CONSTRAINT health_access_kind;
ALTER TABLE health_access_log ADD CONSTRAINT health_access_kind CHECK (
    kind IN (
        'prescription',
        'patient',
        'medicine_request',
        'health_profile',
        'rider_document',
        'pharmacy_document',
        'staff_document',
        'support_photo',
        'export',
        'rider.number_view',
        'pharmacy.number_view',
        'staff.number_view'
    )
);
