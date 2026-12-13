ALTER TABLE patient ADD COLUMN dob TEXT;
ALTER TABLE patient ADD COLUMN address TEXT;

ALTER TABLE admission ADD COLUMN accrued_amount NUMERIC(18, 2) NOT NULL DEFAULT 0;
ALTER TABLE admission ADD COLUMN segment_started_at TIMESTAMPTZ;

ALTER TABLE admission
    ADD CONSTRAINT admission_doctor_fk
    FOREIGN KEY (doctor_id) REFERENCES doctor (id) ON DELETE RESTRICT;
