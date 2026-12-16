# 06 Customers

status: pending

order: 6

depends: 01-shell

## Outcome

Admin can find a customer account, including one the customer has already deactivated, and finance can post a wallet reversal. Profile data that delete already removes stays removed.

## Current behavior

There is no admin customer list. Customer profile, addresses, privacy, and wallet live under `/api/v1/customer/`. `POST /api/v1/customer/profile/delete` disables the account and deletes `customer_profile` and `customer_privacy` (`ProfileService.delete`, `ProfileStore.delete`).

Wallet entries have kinds the wallet module already writes (`order`, `referral`, and any other kind `WalletService` inserts). Balance is on the wallet row. No admin wallet route exists. `WalletRules` rejects self-referral, a second code, and mutual codes. Those rules stay.

Order detail already shows customer phone, name, and account id. This module is what makes the account id open a record.

## List and record

`/customers` is visible to `canViewOrders` (admin, pharmacist, support) and `canFinance`. Pharmacists and support get read-only. Finance and admin get the reversal button.

`GET /api/v1/admin/customers` pages accounts of type customer: account id, phone, display name, disabled, wallet balance. Phone and display name come from the account row. When the profile row is gone, display name is whatever the account row still has, and the record says the profile was deleted.

`GET /api/v1/admin/customers/{accountId}` returns:

| Section | Source | Write |
| --- | --- | --- |
| Account | phone, display name, disabled | none |
| Profile | email, birthday, gender when the profile row exists. If it does not, the section says the profile was deleted. | none |
| Addresses | the address rows for that account | none |
| Wallet | balance, referral code, entries (id, amount, kind, time) | reversal below |
| Orders | the existing admin order list filtered by this customer account id | none |
| Notes | shell, `recordType=customer` | shell |

Add `customer` to the shell note allow-list. Search from module 01 gains a Customers group for roles that can open `/customers`, matching phone. href `/customers/{id}`.

Do not add family, dosage, or saved medicines to this record. The care module is not an admin surface in this plan.

Order detail's customer account id links to `/customers/{id}` when the viewer can open `/customers`.

## Deactivated accounts

The list includes disabled accounts. The row shows **Inactive**. There is no confirm-delete action and no reinstate action.

`POST /api/v1/customer/profile/delete` stays as it is.

## Wallet reversal

`POST /api/v1/admin/customers/{accountId}/wallet/reversals` with `{ "entryId", "reason" }`. `canFinance` only.

Rules, in a plain type next to `WalletRules`:

- Reason trims to non-blank, max 500 characters.
- `entryId` must be an entry on this account.
- The entry's kind must not be `reversal`.
- One reversal per source entry. A second reversal is 409, detail `This wallet entry is already reversed.`
- The new entry's amount is the negation of the source amount.
- The new entry's kind is `reversal`.
- Balance changes by that amount inside the same transaction that inserts the entry.
- The source entry row is not updated.

Audit `customer.wallet_reversal` with the reason and record id of the new entry.

The wallet section lists reversals like other entries and hides the button on a row that already has a reversal. A pharmacist does not see the button.

Referral linking rules are not called from this route.

## Out of scope

Admin placing an order. Admin editing an address. A segment builder. Campaign send.

## Done when

- After the existing customer delete, the admin list shows that account as inactive and the profile section says the profile was deleted.
- Reversing a 20 credit inserts an entry of −20 and changes the balance by −20.
- Reversing that reversal is rejected.
- A pharmacist token receives 403 on the reversal route.
- `apps/partnerconsole` has no diff.
