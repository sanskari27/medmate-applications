# 17 Staff activity

status: pending

order: 17

depends: 01-shell

## Outcome

An admin can see what each staff member wrote to the audit log on one day, and open the record they changed.

## Current behavior

Module 01 stores `admin_audit` (`actor_id`, `action`, `record_type`, `record_id`, `reason`, `created_at`) and reads it from `GET /api/v1/admin/audit` for `canManageUsers`. Later modules write suspend, reject, approve, wallet reversal, cashout decisions, catalog hide and show, app-section publish, and platform flags. This screen only reads those rows.

## Screen

`/staff-activity`, nav label **Staff activity**, group **Staff management**. `canManageUsers` only. The Users page links here.

Extend `GET /api/v1/admin/audit` with `from` and `to` instants. Both are optional. When the activity page calls it, `from` is the start of the chosen date in `Asia/Kolkata` and `to` is the start of the next date. An inverted range is 400, detail `End must be after start.`

The page groups the returned rows by `actor_id`. Each group header is the account display name, or the phone when the name is blank, then the count. Rows inside the group are time, action, record type, record id, and reason. The record id links when the type already has a page:

| record_type | href |
| --- | --- |
| `pharmacy` | `/pharmacies/{id}` |
| `order` | `/orders/{id}` |
| `rider` | `/riders/{id}` |
| `customer` | `/customers/{id}` |
| anything else | no link; the id is text |

The date defaults to today in `Asia/Kolkata`. A day with no rows says no activity was recorded. The page does not write audit rows.

## Out of scope

A last-login column. Editing staff. Export.

## Done when

- A compliance account receives 403 on the audit GET.
- Rows outside the chosen Kolkata date are absent.
- A `pharmacy` record id opens `/pharmacies/{id}`.
- `apps/partnerconsole` has no diff.
