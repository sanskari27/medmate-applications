-- Group the free-text package into packaging_type. Strip and Disk can be sold loosely.
-- Original package values stay. New catalog writes leave these columns until a later change.

ALTER TABLE drugs ADD COLUMN IF NOT EXISTS packaging_type text;
ALTER TABLE drugs ADD COLUMN IF NOT EXISTS loosely_sellable boolean NOT NULL DEFAULT false;

UPDATE drugs
SET
  packaging_type = CASE lower(btrim(coalesce(package, '')))
    WHEN 'strip' THEN 'Strip'
    WHEN 'disk' THEN 'Strip'
    WHEN 'bottle' THEN 'Bottle'
    WHEN 'pump bottle' THEN 'Bottle'
    WHEN 'roll-on bottle' THEN 'Bottle'
    WHEN 'siplet' THEN 'Bottle'
    WHEN 'vial' THEN 'Vial'
    WHEN 'tube' THEN 'Tube'
    WHEN 'packet' THEN 'Packet'
    WHEN 'ampoule' THEN 'Ampoule'
    WHEN 'box' THEN 'Box'
    WHEN 'combo pack' THEN 'Box'
    WHEN 'kit' THEN 'Box'
    WHEN 'pack' THEN 'Box'
    WHEN 'prefilled syringe' THEN 'Prefilled syringe'
    WHEN 'sachet' THEN 'Sachet'
    WHEN 'pre-filled pen' THEN 'Prefilled pen'
    WHEN 'prefilled pen' THEN 'Prefilled pen'
    WHEN 'flexpen' THEN 'Prefilled pen'
    WHEN 'disposable pen' THEN 'Prefilled pen'
    WHEN 'penfill' THEN 'Prefilled pen'
    WHEN 'jar' THEN 'Jar'
    WHEN 'tin' THEN 'Jar'
    WHEN 'cartridge' THEN 'Cartridge'
    WHEN 'pouch' THEN 'Other'
    WHEN 'pipette' THEN 'Other'
    WHEN 'canister' THEN 'Other'
    ELSE 'Unknown'
  END,
  loosely_sellable = lower(btrim(coalesce(package, ''))) IN ('strip', 'disk');
