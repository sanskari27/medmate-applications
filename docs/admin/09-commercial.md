# 09 Commercial

status: pending

order: 9

depends: 06-customers, 07-riders, 08-catalog

## Outcome

Coupons stay editable and show how often they were used. Partner-console offers are visible and not editable. Finance sees customer wallet liability, rider wallet liability, and cashouts still `requested`.

## Current behavior

`/coupons` is behind `canManageCoupons` (admin, sales). Coupon create and edit already exist. Customer preview is `POST /api/v1/customer/coupons/preview`. Pharmacy offers are the offers module the partner console edits. Admin has no offers screen.

Customer wallet balance and rider wallet balance exist. Cashout `requested` is defined in module 07.

## Coupons

On the coupon list, add a uses column from the count of redemptions the coupons module already stores. If it does not store a redemption row, show the column as `—` and do not add a redemption table in this module. A one-line comment in the coupon service records that: `shortcut: no redemption table, show an em dash until coupons records a use`.

Keep create, edit, and the existing on/off fields. Do not add a second end-date field if the coupon payload already has an end. If it has no end, do not invent one here.

## Offers

`/partner-offers`, group **Coupons**, `canManageCoupons`. Read-only table: pharmacy name, offer name, active flag, from the offers module's current list query scoped across pharmacies for a platform reader. If the offers list is pharmacy-scoped and has no platform reader, add `GET /api/v1/admin/offers` that returns those columns and nothing else. No create, update, or delete.

The row links to `/pharmacies/{pharmacyId}`.

## Liability

`/liability`, `canFinance` only.

`GET /api/v1/admin/liability` returns:

| Field | Meaning |
| --- | --- |
| `customerWallet` | Sum of customer wallet balances |
| `riderWallet` | Sum of rider wallet balances |
| `cashoutRequested` | Sum of rider cashout amounts in status `requested` |
| `cashoutLegacy` | Sum of amounts in status `legacy` |

Each figure links to the list that already shows the rows: `/customers`, `/riders`, `/rider-cashouts`. This page does not post a reversal or an approval.

## Out of scope

Editing an offer. Issuing a coupon to one phone. A payout file.

## Done when

- The offers page has no save control.
- A sales account does not see `/liability`.
- `cashoutRequested` ignores `approved`, `rejected`, and `legacy`.
- `apps/partnerconsole` has no diff.
