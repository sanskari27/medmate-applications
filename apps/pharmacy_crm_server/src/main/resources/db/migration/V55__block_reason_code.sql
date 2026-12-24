-- Requests from before the reason codes have no code. The note is only needed for "other".
ALTER TABLE pharmacy_block_request
    ADD COLUMN reason_code VARCHAR(40),
    ALTER COLUMN reason DROP NOT NULL;
