-- The log of views holds every kind of sensitive data, the reason, and a refused try.
ALTER TABLE health_access_log
    ADD COLUMN detail TEXT,
    ADD COLUMN reason TEXT,
    ADD COLUMN refused BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN request_id TEXT,
    ADD COLUMN network_address TEXT;

ALTER TABLE health_access_log DROP CONSTRAINT health_access_kind;
ALTER TABLE health_access_log ADD CONSTRAINT health_access_kind CHECK (
    kind IN (
        'prescription',
        'patient',
        'medicine_request',
        'health_profile',
        'rider_document',
        'pharmacy_document',
        'support_photo',
        'export',
        'rider.number_view',
        'pharmacy.number_view'
    )
);

CREATE INDEX health_access_time ON health_access_log (viewed_at DESC);

CREATE TRIGGER health_access_append_only
    BEFORE UPDATE OR DELETE OR TRUNCATE ON health_access_log
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_log_change();

REVOKE UPDATE, DELETE, TRUNCATE ON health_access_log FROM PUBLIC, CURRENT_USER;
