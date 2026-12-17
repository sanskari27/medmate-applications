ALTER TABLE inventory_product DROP CONSTRAINT inventory_hsn;

ALTER TABLE inventory_product
    ADD CONSTRAINT inventory_hsn CHECK (
        hsn IS NULL
        OR hsn ~ '^[0-9]{4}$'
        OR hsn ~ '^[0-9]{6}$'
        OR hsn ~ '^[0-9]{8}$'
    );
