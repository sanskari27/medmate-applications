-- Who changed what in the admin portal. No foreign keys: a row must outlive the record it names.
CREATE TABLE staff_audit (
    id UUID PRIMARY KEY,
    at TIMESTAMPTZ NOT NULL,
    -- Empty for work done by the system.
    actor_account_id UUID,
    actor_name TEXT,
    actor_roles TEXT NOT NULL,
    action TEXT NOT NULL,
    record_type TEXT NOT NULL,
    record_id TEXT NOT NULL,
    -- Only the fields that changed, with secret fields masked.
    before_values JSONB,
    after_values JSONB,
    reason_code TEXT,
    reason TEXT,
    approval_id UUID,
    mark TEXT,
    bulk_id UUID,
    -- Only for the catalogue, which is a second database.
    phase TEXT,
    started_id UUID,
    request_id TEXT,
    network_address TEXT,
    CONSTRAINT staff_audit_mark CHECK (mark IN ('single_admin', 'urgent', 'bulk', 'system')),
    CONSTRAINT staff_audit_phase CHECK (
        (phase IS NULL AND started_id IS NULL)
        OR (phase = 'started' AND started_id IS NULL)
        OR (phase IN ('done', 'failed') AND started_id IS NOT NULL)
    )
);

CREATE INDEX staff_audit_time ON staff_audit (at DESC);
CREATE INDEX staff_audit_record ON staff_audit (record_type, record_id, at DESC);
CREATE INDEX staff_audit_started ON staff_audit (at) WHERE phase = 'started';
CREATE UNIQUE INDEX staff_audit_ended ON staff_audit (started_id) WHERE started_id IS NOT NULL;

CREATE FUNCTION refuse_log_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Rows of % can only be added', TG_TABLE_NAME
        USING ERRCODE = 'insufficient_privilege';
END;
$$;

CREATE TRIGGER staff_audit_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON staff_audit
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_log_change();

-- The server account owns the table and could grant this back, so the trigger refuses as well.
REVOKE UPDATE, DELETE, TRUNCATE ON staff_audit FROM PUBLIC, CURRENT_USER;
