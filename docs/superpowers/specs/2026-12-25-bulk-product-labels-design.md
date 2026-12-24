# Bulk product labels in the partner console

**Why:** labels print one product at a time from Product details. A pharmacy needs to label a whole delivery, or the stock already on its shelves, in one job.

## Approaches
1. From the purchase receipt only: quantities are known, but stock already on the shelf is not covered.
2. From Inventory only: covers old stock, but each new item must be found by hand.
3. **Picked by the owner (2026-12-25): both, sharing one dialog.**

## Design
- `LabelsDialog` lists products with an editable number of copies and a Remove button. It prints one job, one label per sticker, grouped by product, with the same label as Product details.
- Purchase receipt: copies start at quantity + free - returned. Batches of one product become one row. Purchase returns have no button.
- Inventory: a tick box on each row and one for the whole page. Ticks stay when the page, search or filter changes. Copies start at full packs in stock, without loose units.
- At most 500 labels in one job. Above that the dialog says so and does not print.
- Codes over 13 characters, or with characters a barcode cannot hold, are shown and skipped.

## Not included
MRP, batch and expiry on the label, A4 sticker sheets, server changes.

## Constraint
The label size was checked in Chrome PDF output only, not on the Posiflex CD140.
