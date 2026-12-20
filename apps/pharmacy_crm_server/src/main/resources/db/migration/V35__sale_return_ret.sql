-- Sale returns used SRT-. New codes are RET-.

UPDATE sale_return
SET code = 'RET-' || substr(code, 5)
WHERE code LIKE 'SRT-%';

UPDATE inventory_movement
SET document_code = 'RET-' || substr(document_code, 5)
WHERE kind = 'sale_return'
  AND document_code LIKE 'SRT-%';
