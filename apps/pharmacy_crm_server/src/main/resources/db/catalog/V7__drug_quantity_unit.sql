-- Blank drug quantity units are counts. er was a form label stored as a unit.

UPDATE drugs
SET qty_unit = 'count'
WHERE qty_unit IS NULL
   OR btrim(qty_unit) = ''
   OR lower(btrim(qty_unit)) = 'er';
