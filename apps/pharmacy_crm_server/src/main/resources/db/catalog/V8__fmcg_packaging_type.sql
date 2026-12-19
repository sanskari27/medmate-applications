-- Group the free-text FMCG package into packaging_type.
-- Strip is loosely sellable. Bottle, jar, box, and packet are loosely sellable
-- when the product form is a countable dose or an inner pack.
-- Original package values stay.

ALTER TABLE otc_fmcg ADD COLUMN IF NOT EXISTS packaging_type text;
ALTER TABLE otc_fmcg ADD COLUMN IF NOT EXISTS loosely_sellable boolean NOT NULL DEFAULT false;

UPDATE otc_fmcg
SET
  packaging_type = CASE lower(btrim(coalesce(package, '')))
    WHEN 'strip' THEN 'Strip'
    WHEN 'bottle' THEN 'Bottle'
    WHEN 'pump bottle' THEN 'Bottle'
    WHEN 'roll-on bottle' THEN 'Bottle'
    WHEN 'roll-on' THEN 'Bottle'
    WHEN 'fliptop bottle' THEN 'Bottle'
    WHEN 'fliptop' THEN 'Bottle'
    WHEN 'grinder bottle' THEN 'Bottle'
    WHEN 'pen' THEN 'Bottle'
    WHEN 'container' THEN 'Bottle'
    WHEN 'vial' THEN 'Vial'
    WHEN 'tube' THEN 'Tube'
    WHEN 'packet' THEN 'Packet'
    WHEN 'bag' THEN 'Packet'
    WHEN 'pouch' THEN 'Packet'
    WHEN 'zipper pack' THEN 'Packet'
    WHEN 'roll' THEN 'Packet'
    WHEN 'ampoule' THEN 'Ampoule'
    WHEN 'box' THEN 'Box'
    WHEN 'combo pack' THEN 'Box'
    WHEN 'kit' THEN 'Box'
    WHEN 'pack' THEN 'Box'
    WHEN 'pop up box' THEN 'Box'
    WHEN 'prefilled syringe' THEN 'Prefilled syringe'
    WHEN 'sachet' THEN 'Sachet'
    WHEN 'straw' THEN 'Sachet'
    WHEN 'jar' THEN 'Jar'
    WHEN 'tin' THEN 'Jar'
    WHEN 'bucket' THEN 'Jar'
    WHEN 'basket' THEN 'Jar'
    WHEN 'canister' THEN 'Canister'
    WHEN 'bowl' THEN 'Other'
    WHEN 'digital' THEN 'Other'
    ELSE 'Unknown'
  END,
  loosely_sellable = CASE
    WHEN lower(btrim(coalesce(package, ''))) = 'strip' THEN true
    WHEN lower(btrim(coalesce(package, ''))) IN (
        'bottle',
        'jar',
        'tin'
      )
      AND lower(btrim(coalesce(product_form, ''))) IN (
        'tablet',
        'capsule',
        'soft gelatin capsule',
        'chewable tablet',
        'vegicap',
        'tablet md',
        'lozenge',
        'tablet sr',
        'tablet dt',
        'effervescent tablet',
        'caplet',
        'sublingual tablet',
        'capsule sr',
        'tablet cr',
        'capsule dr',
        'softule',
        'softgel',
        'tablet er',
        'capsule cr',
        'capsule tr',
        'captab',
        'tablet xl',
        'soflet',
        'pastille',
        'tablet mr',
        'tablet tr',
        'capsule xl',
        'gummy',
        'strip',
        'disintegrating strip',
        'capsule combipack',
        'tablet combikit',
        'vaginal capsule'
      ) THEN true
    WHEN lower(btrim(coalesce(package, ''))) IN (
        'box',
        'combo pack',
        'kit',
        'pack',
        'pop up box',
        'packet',
        'bag',
        'pouch',
        'zipper pack'
      )
      AND lower(btrim(coalesce(product_form, ''))) IN (
        'tablet',
        'capsule',
        'soft gelatin capsule',
        'chewable tablet',
        'vegicap',
        'tablet md',
        'lozenge',
        'tablet sr',
        'tablet dt',
        'effervescent tablet',
        'caplet',
        'sublingual tablet',
        'capsule sr',
        'tablet cr',
        'capsule dr',
        'softule',
        'softgel',
        'tablet er',
        'capsule cr',
        'capsule tr',
        'captab',
        'tablet xl',
        'soflet',
        'pastille',
        'tablet mr',
        'tablet tr',
        'capsule xl',
        'gummy',
        'strip',
        'disintegrating strip',
        'capsule combipack',
        'tablet combikit',
        'vaginal capsule',
        'sachet',
        'sachet (powder)',
        'diaper',
        'pad'
      ) THEN true
    ELSE false
  END;
