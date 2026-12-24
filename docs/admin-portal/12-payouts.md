# 12 Payouts

Needs: [03](03-approvals-and-corrections.md).

## Outcome

Every pharmacy gets the right amount, to the right account, on the agreed day. Each rupee can be explained order by order, and each mistake can be corrected.

## Use cases

| Who | When | Why |
|---|---|---|
| Finance | Every Monday | Prepare one payment per pharmacy |
| Admin | After that | Check the unusual ones and approve |
| Finance | The bank refuses a transfer | Record it and pay again after the details are corrected |
| Finance | A return comes after the payment | Take it from the next payment |
| Admin | A large shop negotiates | Give it its own commission from next month |
| Pharmacy | "Why is it ₹8,214?" | Show orders, returns, commission and corrections |

## Today

- One payout row per delivered order and shop: goods minus discount minus commission (`S/application/orders/PayoutService.java:62`). States: `due` and `paid`.
- The commission is one number for all, set at deployment, 0% by default (`R/application.properties:92`). Each row keeps the percentage it was created with.
- Defects D25 to D28 in [00](00-current-state.md): the total is not checked, one reference can cover several shops, paid is final, and bank details are missing.
- Orders delivered before the release of payouts have no row.

## Screens and data

| Screen | Shows |
|---|---|
| Due | One line per pharmacy: orders, goods, discounts, returns, commission, corrections, on hold, **to pay**, state of the bank details |
| Payment | All orders and corrections in it, the receiver's account (masked), warnings, history |
| Payments | All payments with state, reference, prepared by, approved by |
| Pharmacy statement | Opening balance, movements, closing balance, for any period, as PDF and CSV |

The pharmacy sees the same statement in its console. It has a payout list already.

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| PAY-1 | Record bank details | Finance | From the pharmacy, with proof such as a cancelled cheque | On hold until confirmed | none | Always | `payout.bank_set` | P0 |
| PAY-2 | Prepare payments | Finance | Bank details are confirmed | One payment **per pharmacy** with fixed rows and a fixed total | none | – | `payout.prepare` | P0 |
| PAY-3 | Approve a payment | Admin | Prepared, above the limit, by another person | Can be sent to the bank | none | This is the second person | `payout.approve` | P0 |
| PAY-4 | Mark as paid | Finance | `sent` | Stores date, reference and amount. The amount must equal the fixed total | none | No | `payout.paid` | P0 |
| PAY-5 | Mark as failed | Finance | Sent or paid, and the bank confirms that the money did not arrive or came back | The rows are due again. The payment stays in the history | code | Only if it was marked as paid | `payout.failed` | P0 |
| PAY-6 | Put on hold | Finance | Not paid | One order or the whole shop is left out | code | No | `payout.hold` | P0 |
| PAY-7 | Release a hold | Finance | On hold | Can be paid again | text | If compliance or an admin set it | `payout.release` | P0 |
| PAY-8 | Add a correction | Finance | Any time | A linked amount, plus or minus, for the next payment | code | Always | `payout.correct` | P0 |
| PAY-9 | Set the commission of a pharmacy | Finance | The start date is in the future | Applies to orders delivered from that date | text | Always | `payout.commission` | P1 |
| PAY-10 | Export a bank file | Finance | Approved payments | A file in the format of the bank. The payments in it become `sent` | none | No | `payout.export` | P1 |
| PAY-11 | Create rows for old orders | Finance | Delivered, without a row | Creates the missing payouts with the present rule | text | Always | `payout.backfill` | P1 |
| PAY-12 | Mark as sent | Finance | Approved, or under the limit | Set **before** the transfer is made at the bank. The rows cannot be prepared again | none | No | `payout.sent` | P0 |

## Rules

1. **One payment, one pharmacy, one reference.** The server refuses a reference that was used before.
2. **Fixed total.** Preparing a payment fixes its rows. A return after that does not change it. It becomes a correction for the next payment.
3. **Return after payment.** It is accepted, and creates a negative correction. This replaces today's refusal (`S/domain/orders/PayoutRules.java:23`).
4. **Waiting time.** An order becomes payable 7 days after delivery, the same period as for a dispute in [06](06-refunds-and-disputes.md). Shops must know this before they join.
5. **Negative balance.** If corrections are larger than the payout, nothing is paid, and the rest moves on. After 30 days, finance gets a task to call the shop.
6. **Order of the commission.** The pharmacy's own rate, or the platform's rate from [21](21-settings.md). A row never changes its rate later.
7. **Commission base.** Goods after returns. Whether the discount lowers the base depends on who funds the coupon. See [19](19-coupons-offers-referrals.md).
8. **Discount funded by MedMate.** It does not lower the payout.
9. **Taxes.** GST on the commission, GST TCS and income tax TDS may apply, because MedMate's riders collect the money. Do not calculate them before the chartered accountant gives a written answer. The statement keeps separate lines for them. `enable_tds` and `enable_tcs` on the pharmacy are only stored today (`M/V2__identity.sql:37`).
10. A locked pharmacy is on hold as a whole.

## States

Row: `due` → `in payment` → `paid`. Also `on hold`.

Payment: `prepared` → `approved` → `sent` → `paid`. Below the limit, `prepared` goes directly to `sent`. Also `withdrawn`, `failed`.

## Failure cases

| Case | Behaviour |
|---|---|
| Two people prepare the same shop | Rows can be in one payment only. The second sees that nothing is due |
| "Paid" is pressed twice | The second press has no effect |
| Money went to the wrong account | PAY-5 with `wrong_receiver`, then a new payment. The lost amount is a loss in [14](14-daily-close.md) until it comes back |
| Bank details change after preparing | Before `sent`, the payment is withdrawn automatically. After `sent`, it stays, because the money may be on its way. Finance checks the bank, then uses PAY-4 or PAY-5 |
| The amount in the bank differs by one rupee | It cannot be marked as paid. Finance finds the cause first |

## Server and data

- Tables for payments and corrections. Existing rows with `paid` get one payment per reference and pharmacy.
- Bank details, encrypted like those of the riders, with history and hold.
- The present request to mark as paid (`S/application/orders/PayoutService.java:127`) is replaced, so that the old way cannot be used beside the new one.
- Add the discount's funder to the split when an order is placed.

## Acceptance criteria

- **AC-1** Given due rows of two pharmacies, when finance prepares payments, then two payments exist.
- **AC-2** Given a payment of ₹1,000 is prepared and a return of ₹100 is recorded, when it is paid, then the amount is ₹1,000, and the next payment contains −₹100.
- **AC-3** Given the amount typed is ₹999 for a total of ₹1,000, then the server refuses.
- **AC-4** Given a reference that exists on another payment, then the server refuses.
- **AC-5** Given a pharmacy without confirmed bank details, then its line shows "Bank details missing", and it cannot be prepared.
- **AC-6** Given a payment above the limit, when the person who prepared it tries to approve, then the server refuses.
- **AC-7** Given a paid payment is marked as failed, then its rows are due again, and both events are in the history.
- **AC-8** Given a commission of 5% from 1 February, then an order delivered on 31 January has the old rate, and one on 1 February has 5%.
- **AC-9** Given any payment, then its total equals the sum of its rows and corrections, to the paisa.
- **AC-10** Given an order in dispute, when payments are prepared, then the whole order is left out.
- **AC-11** Given a payment is `sent`, when the shop's bank details change, then its rows are not due again, and no second payment can contain them.

## From the old modules

Taken: nothing directly. The old set had no payouts and excluded a "payout file" (09). It exists here as PAY-10.

## Out of scope

Automatic transfers through a bank interface, payment in advance to pharmacies, invoices for plans.

## Assumptions

- Weekly payments on Monday.

## Open questions

- Q1, Q3 and Q4 in the [README](README.md).
- Is 7 days of waiting acceptable to the pharmacies?
