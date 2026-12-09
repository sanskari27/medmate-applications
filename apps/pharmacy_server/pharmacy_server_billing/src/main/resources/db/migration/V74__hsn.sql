ALTER TABLE inventory_product
    ADD COLUMN hsn TEXT,
    ADD CONSTRAINT inventory_product_hsn CHECK (hsn IS NULL OR hsn ~ '^[0-9]{4}$' OR hsn ~ '^[0-9]{6}$');

ALTER TABLE bill_line
    ADD COLUMN hsn TEXT,
    ADD CONSTRAINT bill_line_hsn CHECK (hsn IS NULL OR hsn ~ '^[0-9]{4}$' OR hsn ~ '^[0-9]{6}$');
