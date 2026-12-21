-- flyway:executeInTransaction=false
-- Pictured-first name order for search and category browse.

CREATE INDEX CONCURRENTLY IF NOT EXISTS drugs_pictured_name
    ON drugs (pictured DESC, product_name, product_id);
CREATE INDEX CONCURRENTLY IF NOT EXISTS otc_fmcg_pictured_name
    ON otc_fmcg (pictured DESC, product_name ASC NULLS LAST, product_id);
