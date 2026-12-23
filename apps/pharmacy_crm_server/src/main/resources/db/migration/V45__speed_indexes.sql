-- flyway:executeInTransaction=false
-- V37 asked for an index named bill_order, but that name belongs to a constraint of V13, so nothing was
-- made.
CREATE INDEX CONCURRENTLY IF NOT EXISTS bill_by_order
    ON bill (order_id)
    WHERE order_id IS NOT NULL;
CREATE INDEX CONCURRENTLY IF NOT EXISTS inventory_product_by_product
    ON inventory_product (product_id);
CREATE INDEX CONCURRENTLY IF NOT EXISTS inventory_batch_by_product
    ON inventory_batch (product_id, batch_no);
CREATE INDEX CONCURRENTLY IF NOT EXISTS patient_by_phone
    ON patient (phone);
CREATE INDEX CONCURRENTLY IF NOT EXISTS customer_order_by_time
    ON customer_order (created_at DESC);
CREATE INDEX CONCURRENTLY IF NOT EXISTS customer_order_by_account
    ON customer_order (account_id, created_at DESC);
