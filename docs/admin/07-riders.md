# 07 Riders

status: pending

order: 7

depends: 01-shell

## Outcome

Rider review stays. Cashout no longer debits the wallet until finance approves. Work rates stay the screen the admin already has, and they also show on the rider record.

## Current behavior

`/riders` and `/riders/:accountId` use the admin rider routes:

- `GET /api/v1/admin/riders`
- `GET /api/v1/admin/riders/{accountId}`
- `POST /api/v1/admin/riders/{accountId}/review`
- document and photo GETs

`canReview` (admin, compliance) sees the nav item. Review publishes `PushCopy.riderApproved` or `PushCopy.riderRejected`.

`POST /api/v1/rider/wallet/cashout` inserts `rider_cashout` with status `requested` and debits the wallet in the same transaction (`RiderWalletService.cashout`). Nothing updates that status later. Work rates: `GET` and `PUT /api/v1/admin/rider-work-rates`.

Live location is in memory (`MemoryRiderLocationIndex`). There is no location history table.

## Cashout hold

Change `RiderWalletService.cashout` for new requests:

- Still validate payout destination and amount against the current balance (`RiderWalletRules`).
- Insert `rider_cashout` as `requested`.
- Do not insert a wallet entry and do not change the balance.

A second requested cashout is allowed only when the sum of open `requested` amounts plus the new amount is within the balance. Otherwise the existing overdraw detail from `RiderWalletRules` is returned. Open means status `requested` and not `legacy`.

Existing rows that are `requested` at migration time are set to `legacy`. They already took the money. Approve and reject refuse `legacy` with 409, detail `This cashout was already taken.`

`POST /api/v1/admin/rider-cashouts/{id}/approve` and `.../reject`. Body `{ "reason" }`. `canFinance` only. Reason required, max 500 characters.

Approve, in one transaction:

- Status must be `requested`.
- Lock the wallet. If the balance is now below the amount, 409, detail `The wallet balance is below this cashout.` Leave status `requested`.
- Insert the cashout wallet entry for the negative amount, set balance, set status `approved`.

Reject:

- Status must be `requested`.
- Set status `rejected`. Do not change the balance.

Audit `rider.cashout_approve` or `rider.cashout_reject` with the reason.

The rider's own wallet GET shows `requested`, `approved`, `rejected`, and `legacy` with those words. Do not add a push in this module.

## Admin screens

Keep `/riders` and the detail page. Add wallet entries and cashout rows to the detail payload if they are not already there. Show work rates on the detail as read-only text from `GET /api/v1/admin/rider-work-rates`. Editing rates stays on the control that already calls `PUT /api/v1/admin/rider-work-rates`.

New `/rider-cashouts` for `canFinance`. Also show it to admin. Compliance does not see it (`canReview` is not enough). Columns: time, rider, amount, status, destination kind. Approve and reject open a reason dialog. `legacy` rows have no buttons.

Shell notes on the rider detail: `recordType=rider` is already allowed.

Search already finds riders.

## Presence

On the rider detail, show the fields the admin rider payload already has for review status. If the payload has no online flag, do not read `RiderLive` from the admin process and do not add a map. A one-line note on the page is enough: location is not stored.

## Out of scope

Changing work-rate math. Admin assigning an order. A location history table.

## Done when

- A new cashout leaves the balance unchanged and status `requested`.
- Approve then reduces the balance by that amount once.
- Reject leaves the balance unchanged.
- A `legacy` row cannot be approved.
- `apps/partnerconsole` has no diff.
