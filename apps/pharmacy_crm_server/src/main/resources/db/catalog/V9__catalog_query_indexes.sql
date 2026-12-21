-- flyway:executeInTransaction=false
-- Case-insensitive id lookup, and category browse without scanning every label.

CREATE INDEX CONCURRENTLY IF NOT EXISTS drugs_product_id_lower
    ON drugs (lower(product_id));
CREATE INDEX CONCURRENTLY IF NOT EXISTS otc_fmcg_product_id_lower
    ON otc_fmcg (lower(product_id));
CREATE INDEX CONCURRENTLY IF NOT EXISTS drug_categories_segment_lower
    ON drug_categories (lower(segment), product_id);
CREATE INDEX CONCURRENTLY IF NOT EXISTS otc_fmcg_categories_segment_lower
    ON otc_fmcg_categories (lower(segment), product_id);
