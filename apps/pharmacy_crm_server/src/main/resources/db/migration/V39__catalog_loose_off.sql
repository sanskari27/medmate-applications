-- Catalog already forbids loose sale; inventory must not keep selling loose.

UPDATE inventory_product
SET sell_loose = FALSE
WHERE loosely_sellable = FALSE
  AND sell_loose = TRUE;
