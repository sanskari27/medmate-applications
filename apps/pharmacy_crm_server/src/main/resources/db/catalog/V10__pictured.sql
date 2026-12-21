-- Store pictured so search can sort without an EXISTS on every match.

ALTER TABLE drugs ADD COLUMN IF NOT EXISTS pictured boolean NOT NULL DEFAULT false;
ALTER TABLE otc_fmcg ADD COLUMN IF NOT EXISTS pictured boolean NOT NULL DEFAULT false;

UPDATE drugs d
SET pictured = exists (
    select 1 from drug_images img
    where img.product_id = d.product_id and btrim(img.url) <> ''
);

UPDATE otc_fmcg f
SET pictured = exists (
    select 1 from otc_fmcg_images img
    where img.product_id = f.product_id and btrim(img.url) <> ''
);

CREATE OR REPLACE FUNCTION catalog_refresh_drug_pictured() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE pid text;
BEGIN
  pid := coalesce(NEW.product_id, OLD.product_id);
  UPDATE drugs
  SET pictured = exists (
      select 1 from drug_images img
      where img.product_id = pid and btrim(img.url) <> ''
  )
  WHERE product_id = pid;
  RETURN NULL;
END;
$$;

CREATE OR REPLACE FUNCTION catalog_refresh_fmcg_pictured() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE pid text;
BEGIN
  pid := coalesce(NEW.product_id, OLD.product_id);
  UPDATE otc_fmcg
  SET pictured = exists (
      select 1 from otc_fmcg_images img
      where img.product_id = pid and btrim(img.url) <> ''
  )
  WHERE product_id = pid;
  RETURN NULL;
END;
$$;

DROP TRIGGER IF EXISTS drug_images_pictured ON drug_images;
CREATE TRIGGER drug_images_pictured
  AFTER INSERT OR UPDATE OR DELETE ON drug_images
  FOR EACH ROW EXECUTE FUNCTION catalog_refresh_drug_pictured();

DROP TRIGGER IF EXISTS otc_fmcg_images_pictured ON otc_fmcg_images;
CREATE TRIGGER otc_fmcg_images_pictured
  AFTER INSERT OR UPDATE OR DELETE ON otc_fmcg_images
  FOR EACH ROW EXECUTE FUNCTION catalog_refresh_fmcg_pictured();
