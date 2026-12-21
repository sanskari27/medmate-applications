-- flyway:executeInTransaction=false
-- Tenant filters that currently scan every shop's rows.

CREATE INDEX CONCURRENTLY IF NOT EXISTS bill_line_pharmacy
    ON bill_line (pharmacy_id);
CREATE INDEX CONCURRENTLY IF NOT EXISTS sale_return_line_pharmacy
    ON sale_return_line (pharmacy_id);
CREATE INDEX CONCURRENTLY IF NOT EXISTS purchase_line_pharmacy_product
    ON purchase_line (pharmacy_id, product_id);
CREATE INDEX CONCURRENTLY IF NOT EXISTS purchase_return_line_pharmacy
    ON purchase_return_line (pharmacy_id);
CREATE INDEX CONCURRENTLY IF NOT EXISTS customer_order_pharmacy_shop
    ON customer_order_pharmacy (pharmacy_id, order_id);
CREATE INDEX CONCURRENTLY IF NOT EXISTS bill_order
    ON bill (order_id)
    WHERE order_id IS NOT NULL;
CREATE INDEX CONCURRENTLY IF NOT EXISTS coupon_pharmacy_shop
    ON coupon_pharmacy (pharmacy_id, coupon_id);
CREATE INDEX CONCURRENTLY IF NOT EXISTS inventory_batch_live
    ON inventory_batch (product_id, pharmacy_id)
    WHERE qty > 0;
