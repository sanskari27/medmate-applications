# 16 Rider day book

status: pending

order: 16

depends: 07-riders

## Outcome

Finance can read one rider's earn entries and cashouts for one calendar day. The page does not assign an order or decide a cashout.

## Current behavior

`rider_wallet_entry` kind `earn` is a positive amount with an `order_id`. Kind `cashout` is a negative amount with a `cashout_id`. Module 07 adds cashout statuses `requested`, `approved`, `rejected`, and `legacy`. A `requested` or `rejected` cashout has no wallet entry. An `approved` cashout has one. A `legacy` row was debited before that module and has the entry that already existed.

The dashboard day boundary is `DashboardRules.ZONE`, `Asia/Kolkata`.

## Screen

`/rider-day-book`, nav label **Rider day book**, group **Riders**. `canFinance` only.

The page asks for a rider and a date. The date defaults to today in `Asia/Kolkata`. The rider field searches the admin rider list by phone or name and keeps the account id.

`GET /api/v1/admin/riders/{accountId}/day-book?date=YYYY-MM-DD` returns:

| Section | Rows |
| --- | --- |
| Earn | `earn` entries whose `created_at` falls on that date in `Asia/Kolkata`: order id, amount, time. Order id links to `/orders/{id}` when the viewer also `canViewOrders`. Finance without that check still sees the order id as text. |
| Cashouts | `rider_cashout` rows for that rider whose `created_at` falls on that date: id, amount, status. Status is one of `requested`, `approved`, `rejected`, `legacy`. |

The earn total is the sum of those earn amounts. The cashout total is the sum of `approved` and `legacy` amounts only. `requested` and `rejected` stay in the list and stay out of the total.

Unknown rider is 404, detail `Rider was not found.` A date that is not `YYYY-MM-DD` is 400, detail `Date is required.`

Approve and reject stay on `/rider-cashouts`. This page has no decision buttons.

## Out of scope

A date range longer than one day. Location history. Editing work rates.

## Done when

- An earn entry from the previous Kolkata date is absent when the query date is today.
- A `rejected` cashout on that date is listed and is not in the cashout total.
- The page does not call the cashout approve route.
- `apps/partnerconsole` has no diff.
