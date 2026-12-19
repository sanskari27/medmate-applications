-- Amount collected on the bill. The rest of payable is udhaar for that phone.
-- Existing udhaar bills stay unpaid; every other tender was collected in full.

ALTER TABLE bill ADD COLUMN paid NUMERIC(14, 2);

UPDATE bill
SET paid = CASE WHEN tender = 'udhaar' THEN 0 ELSE payable END;

ALTER TABLE bill ALTER COLUMN paid SET NOT NULL;

ALTER TABLE bill
    ADD CONSTRAINT bill_paid CHECK (paid >= 0 AND paid <= payable);
