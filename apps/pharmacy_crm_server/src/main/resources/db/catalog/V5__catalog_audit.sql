-- The CRM catalog model keeps one product id and who last wrote the row.
-- Existing rows get a placeholder actor. Defaults stay so the pharmacy server can still insert.

CREATE TABLE IF NOT EXISTS catalog_product (
  product_id text PRIMARY KEY
);

INSERT INTO catalog_product (product_id)
SELECT product_id FROM drugs
ON CONFLICT (product_id) DO NOTHING;

INSERT INTO catalog_product (product_id)
SELECT product_id FROM otc_fmcg
ON CONFLICT (product_id) DO NOTHING;

ALTER TABLE drugs ADD COLUMN IF NOT EXISTS created_by uuid NOT NULL DEFAULT '00000000-0000-0000-0000-000000000000';
ALTER TABLE drugs ADD COLUMN IF NOT EXISTS created_at timestamptz NOT NULL DEFAULT now();
ALTER TABLE drugs ADD COLUMN IF NOT EXISTS updated_by uuid NOT NULL DEFAULT '00000000-0000-0000-0000-000000000000';
ALTER TABLE drugs ADD COLUMN IF NOT EXISTS updated_at timestamptz NOT NULL DEFAULT now();

ALTER TABLE otc_fmcg ADD COLUMN IF NOT EXISTS created_by uuid NOT NULL DEFAULT '00000000-0000-0000-0000-000000000000';
ALTER TABLE otc_fmcg ADD COLUMN IF NOT EXISTS created_at timestamptz NOT NULL DEFAULT now();
ALTER TABLE otc_fmcg ADD COLUMN IF NOT EXISTS updated_by uuid NOT NULL DEFAULT '00000000-0000-0000-0000-000000000000';
ALTER TABLE otc_fmcg ADD COLUMN IF NOT EXISTS updated_at timestamptz NOT NULL DEFAULT now();

CREATE OR REPLACE FUNCTION catalog_product_for_insert() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
  INSERT INTO catalog_product (product_id) VALUES (NEW.product_id)
  ON CONFLICT (product_id) DO NOTHING;
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS drugs_catalog_product ON drugs;
CREATE TRIGGER drugs_catalog_product
  BEFORE INSERT ON drugs
  FOR EACH ROW EXECUTE FUNCTION catalog_product_for_insert();

DROP TRIGGER IF EXISTS otc_fmcg_catalog_product ON otc_fmcg;
CREATE TRIGGER otc_fmcg_catalog_product
  BEFORE INSERT ON otc_fmcg
  FOR EACH ROW EXECUTE FUNCTION catalog_product_for_insert();
