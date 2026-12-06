ALTER TABLE support_case ALTER COLUMN pharmacy_id DROP NOT NULL;

CREATE INDEX support_case_opened_created ON support_case (opened_by, created_at DESC);
