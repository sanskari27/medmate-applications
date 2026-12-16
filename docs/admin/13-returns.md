# 13 Returns

status: pending

order: 13

depends: 01-shell

## Outcome

Finance can see counter returns across pharmacies. The return itself stays in the partner console.

## Current behavior

`sale_return` is keyed by `pharmacy_id` and `code`, and stores `bill_number`, `recorded_at`, and `amount` (`V17__sale_returns.sql`). `sale_return_line` stores `position`, `bill_position`, `qty`, and `amount` for that return. Billing writes these from the pharmacy till. Admin has no read.

## Screen

`/returns`, nav label **Returns**, group **Operations**. `canFinance` only.

`GET /api/v1/admin/returns` pages returns newest `recorded_at` first. Each row: pharmacy id, pharmacy name, code, bill number, amount, recorded time.

`GET /api/v1/admin/returns/{pharmacyId}/{code}` returns that header plus lines: position, bill position, qty, amount. Unknown pair is 404, detail `Return was not found.`

The list row opens a shell side panel with the lines. The pharmacy name links to `/pharmacies/{id}`. There is no save, no edit, and no link into partner console.

Query `pharmacyId` filters one pharmacy. Saved views from the shell apply to this path.

## Out of scope

Creating a return. Changing stock. Online-order refunds (`payment_status` `REFUNDED` stays on the order).

## Done when

- A return for pharmacy A is not returned for a path that names pharmacy B and A's code.
- The panel shows the line qty and amount stored on `sale_return_line`.
- The page has no write control.
- `apps/partnerconsole` has no diff.
