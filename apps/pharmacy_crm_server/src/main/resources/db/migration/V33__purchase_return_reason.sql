ALTER TABLE purchase_return
    ADD COLUMN reason TEXT;

ALTER TABLE purchase_return_line
    ADD COLUMN reason TEXT;
