# 15 Referrals

status: pending

order: 15

depends: 06-customers

## Outcome

Finance can see who received a referral credit and which customer caused it. Referral rules and wallet reversals stay where they are.

## Current behavior

`customer_wallet.referred_by` is the referrer account. On the referred customer's order credit, `WalletService` inserts a `wallet_entry` for the referrer with kind `referral`, amount `WalletRules.REFERRAL_CREDITS`, and `related_customer_id` set to the referred customer. `WalletRules` still rejects a self code, a second code, and a mutual pair. Module 06 can reverse an entry, including this one, and does not change those rules.

## Screen

`/referrals`, nav label **Referrals**, group **Coupons**. `canFinance` only.

`GET /api/v1/admin/referrals` pages `wallet_entry` rows of kind `referral`, newest first. Each row:

| Field | Source |
| --- | --- |
| Entry id | `wallet_entry.id` |
| Referrer account id | `wallet_entry.customer_id` |
| Referred account id | `wallet_entry.related_customer_id` |
| Amount | `wallet_entry.amount` |
| Time | `wallet_entry.created_at` |
| Reversed | true when a `reversal` entry already points at this entry the way module 06 records it |

Both account ids link to `/customers/{id}`. Phone and display name come from the account row, the same way the customer list does. No button posts a credit or a reversal. Reversal stays on the customer record.

## Out of scope

Editing `referred_by`. Issuing a code. A campaign.

## Done when

- A wallet entry of kind `order` is absent.
- The referrer link and the referred link open the two different customer records.
- The page has no post control.
- `apps/partnerconsole` has no diff.
