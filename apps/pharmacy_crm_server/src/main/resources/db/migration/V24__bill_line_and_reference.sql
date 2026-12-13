-- Bill line HSN and the paid/free split from the sale. Card and UPI at the counter
-- keep a reference. Rows already stored have none, so null stays legal here.
-- BillRules rejects a new counter card or UPI bill that omits it.

ALTER TABLE bill
    ADD COLUMN tender_reference TEXT,
    ADD CONSTRAINT bill_tender_reference CHECK (
        CASE
            WHEN channel = 'counter' AND tender IN ('card', 'upi')
                THEN tender_reference IS NULL
                    OR tender_reference ~ '^[A-Za-z0-9/-]{1,40}$'
            ELSE tender_reference IS NULL
        END
    );

ALTER TABLE bill_line
    ADD COLUMN hsn TEXT,
    ADD COLUMN paid_qty INTEGER,
    ADD COLUMN free_qty INTEGER,
    ADD CONSTRAINT bill_line_split CHECK (
        (paid_qty IS NULL AND free_qty IS NULL)
        OR (
            paid_qty >= 0
            AND free_qty >= 0
            AND paid_qty + free_qty = qty
        )
    );
