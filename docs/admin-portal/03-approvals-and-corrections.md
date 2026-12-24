# 03 Approvals and corrections

Needs: [01](01-access-and-roles.md), [02](02-audit-log.md). Used by 05, 06, 07, 09, 10, 12, 13, 16, 19 and 21.

## Outcome

No single person can move a large amount of money, open a new way to be paid, or create an admin. Every money mistake can be corrected without changing the first record.

## Use cases

| Who | When | Why |
|---|---|---|
| Finance | Pay day | Prepare the payments and send them for approval |
| Admin | A request arrives | See the amount, the evidence and the risk in one place, then decide |
| Finance | A transfer went to a wrong account | Record the reversal, so that the pharmacy is owed the money again |
| Finance | A deposit was typed as ₹5,000 instead of ₹500 | Correct it with a linked entry |
| Finance | A rider's bank account changed yesterday | Stop the cash-out until somebody has called the rider |

## Today

- The only two-step action is the pharmacy block request (`S/application/identity/OwnerService.java:145`).
- One compliance user can carry a whole money chain (D7 in [00](00-current-state.md)).
- A paid payout, a deposit and a customer wallet credit have no correction. The pharmacy's supplier payments do have one, by an opposite entry (`M/V48__daily_operations.sql:13`). Use that pattern.

## When a second person is needed

| Action | Rule |
|---|---|
| Payout, cash-out, refund, wallet credit | Above the limit (Q1: ₹5,000 per payment) |
| Many small payments by one person | When the total for one receiver in 24 hours passes the limit |
| Change of bank details of a pharmacy | Always |
| Reversal of paid money, write-off of rider cash | Always |
| Commission, fees and rider rates | Always |
| New admin, removal of an admin | Always |
| Export with unmasked personal data | Always |
| Coupon above its budget limit | Always |

Urgent safety actions never wait: pause or lock a pharmacy, suspend a rider, block a customer, hide a product, start a recall, use a pause switch.

## Screens

| Screen | Shows |
|---|---|
| Approvals | Waiting requests, oldest first: type, amount, receiver, who asked, when, evidence |
| Request | What will change, before and after, linked records, earlier requests for the same receiver, warnings |
| My requests | State of what I asked for |

Warnings on a request: the bank details changed in the last 7 days, the amount is unusual for this receiver, the same reference was used before, or the receiver has an open dispute.

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| APR-1 | Send for approval | Finance, Support, Sales, Compliance | The action needs a second person | A request is saved with the exact values. Nothing else changes | text | – | `approval.request` | P0 |
| APR-2 | Approve | Admin | The request waits, and the approver is not the person who asked | The action runs with the saved values, in one step | none | This is the second person | `approval.approve` | P0 |
| APR-3 | Reject | Admin | As APR-2 | Nothing changes. The person who asked sees the reason | text | This is the second person | `approval.reject` | P0 |
| APR-4 | Withdraw | The person who asked | The request waits | The request is closed | none | No | `approval.withdraw` | P0 |
| APR-5 | Record a correction | Finance | The entry can be corrected and is not fully corrected yet | A linked opposite entry is added. The first entry stays | code | Always for paid money | `money.correct` | P0 |
| APR-6 | Confirm changed bank details | Finance | A change is on hold | Payments to the new account can start | text | For a pharmacy, always | `bank.confirm` | P0 |
| APR-7 | Refuse changed bank details | Finance | A change is on hold | The old details stay in use, and the owner of the account is told | text | No | `bank.refuse` | P0 |

## Rules

1. The server compares the two account ids. The same person can never do both steps, whatever their roles.
2. Only an admin approves.
3. An approval runs the saved values. If the record changed in the meantime, for example because the cash-out was rejected, the request fails with "This changed. Prepare it again." A return does not change a prepared payout. It goes to the next one, by rule 2 in [12](12-payouts.md).
4. A request ends by itself after 72 hours.
5. If there is only one active admin, the rule "One admin only" in [01](01-access-and-roles.md) applies.
6. **Corrections.** One entry can be corrected in parts, but never by more than its amount. A correction of a correction is allowed and is also linked.
7. **Bank-change hold.** A new or changed bank account or UPI id, for a pharmacy or a rider, starts on hold. MedMate calls the phone number that was on file *before* the change. Payments wait until then. A message goes to the old phone number and email at once.
8. A cash-out that was requested before the change goes to the details it was requested with, because the server copies them (`S/application/riders/RiderWalletService.java:134`). If the change looks like fraud, reject the cash-out.
9. Splitting a payment to stay under the limit does not help, because the 24-hour total counts.

## Reason codes

A code makes counting possible. The note explains. `other` always needs a note of at least 10 characters.

| Area | Codes |
|---|---|
| Order cancel | `customer_asked`, `shop_silent`, `shop_no_stock`, `no_rider`, `rider_problem`, `address_wrong`, `prescription_invalid`, `suspected_fraud`, `recall`, `area_paused`, `other` |
| Refund | `wrong_item`, `damaged`, `missing_item`, `not_delivered`, `expired_item`, `overcharged`, `cancelled_after_cash`, `goodwill`, `other` |
| Money correction | `typed_wrong`, `transfer_failed`, `wrong_receiver`, `paid_twice`, `return_after_payment`, `fraud`, `other` |
| Pharmacy stop | `licence_expired`, `safety`, `fraud`, `silent_on_orders`, `owner_asked`, `unpaid_balance`, `other` |
| Rider stop | `cash_overdue`, `safety`, `fraud`, `documents_expired`, `complaints`, `rider_asked`, `other` |
| Customer block | `refused_deliveries`, `coupon_abuse`, `threat`, `false_prescription`, `other` |
| Staff removal | `left`, `role_changed`, `lost_phone`, `misuse`, `other` |

What the customer reads is a fixed sentence per code, never the note. `suspected_fraud` shows as "We could not complete this order."

## States of a request

`waiting` → `approved` and done, or `rejected`, `withdrawn`, `expired`, `failed` (the record changed).

## Failure cases

| Case | Behaviour |
|---|---|
| Two admins decide at the same time | The first decision counts. The second sees who decided |
| The approver's right is removed while a request waits | Another admin decides |
| The action fails after approval | Request and action are one transaction, so the request is `failed` and nothing moved |
| All admins are away | Requests wait. Money below the limit goes on |

## Server and data

- One table for requests: type, target, saved values, who asked, who decided, times, state. Each feature runs its own action, so there is no general workflow engine.
- Correction entries need new allowed kinds in `wallet_entry`, `rider_wallet_entry` and `rider_cash_entry`, because the database allows only the present ones (`M/V43__order_money.sql:8`, `M/V43__order_money.sql:31`, `M/V47__payouts.sql:27`).
- Balances may not go below zero in both wallets (`M/V16__customer.sql:89`, `M/V22__riders.sql:108`). A correction larger than the balance takes what is there and records the rest as an open amount.

## Acceptance criteria

- **AC-1** Given a payment of ₹6,000 and a limit of ₹5,000, when finance prepares it, then it waits and cannot be marked as paid.
- **AC-2** Given the person who prepared a payment is also an admin, when they try to approve it, then the server refuses.
- **AC-3** Given three payments of ₹2,000 to one rider within 24 hours, when the third is prepared, then it needs a second person.
- **AC-4** Given a request to pay a cash-out of ₹8,000, when the cash-out is rejected before the approval, then the approval fails and nothing is paid.
- **AC-5** Given a deposit of ₹5,000 that should be ₹500, when finance corrects it by ₹4,500, then the first entry is unchanged, a linked entry exists, and the rider's held cash is ₹4,500 higher.
- **AC-6** Given that entry, when somebody tries to correct it by another ₹501, then it is refused.
- **AC-7** Given a rider changed the UPI id today, when a new cash-out is requested, then it cannot be paid until APR-6 is done.
- **AC-8** Given a request that is 72 hours old, when nobody decided, then its state is `expired` and nothing changed.
- **AC-9** Given an order cancelled with code `suspected_fraud`, when the customer opens it, then neither the code nor the note is in the server's answer.

## From the old modules

Taken: required reasons, one correction per entry in the wallet (06), codes for rejected applications (03, now in [07](07-pharmacy-lifecycle.md)). Changed: corrections can be partial, and paid money always needs two people.

## Out of scope

A chain of more than two people, a general workflow builder, approval by email or message.

## Assumptions

- The limit is ₹5,000 (Q1). Weekly payouts will often pass it, so an admin approves most of them.

## Open questions

- Q1 and Q2 in the [README](README.md).
