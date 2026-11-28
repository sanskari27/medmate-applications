ALTER TABLE medicine_request
    ADD COLUMN product_id TEXT,
    ADD COLUMN product_name TEXT,
    ADD CONSTRAINT medicine_request_product CHECK (
        (
            status = 'completed'
            AND product_id IS NOT NULL
            AND char_length(product_id) BETWEEN 1 AND 80
            AND product_name IS NOT NULL
            AND char_length(product_name) BETWEEN 1 AND 120
        )
        OR (status <> 'completed' AND product_id IS NULL AND product_name IS NULL)
    );
