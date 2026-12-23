-- One family is one signed-in device. Replaying a spent token ends its family.
ALTER TABLE refresh_session ADD COLUMN family_id UUID NOT NULL DEFAULT gen_random_uuid();
ALTER TABLE refresh_session ADD COLUMN revoked_at TIMESTAMPTZ;
CREATE INDEX refresh_session_family_idx ON refresh_session (family_id);
CREATE INDEX refresh_session_expiry_idx ON refresh_session (expires_at);
