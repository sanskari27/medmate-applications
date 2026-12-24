# 13 Rider cash and cash-outs

Needs: [03](03-approvals-and-corrections.md).

## Outcome

MedMate knows at any time how much of its cash each rider holds, gets it back on time, pays riders what they earned, and can prove each step.

## Two different accounts

Do not mix them.

| | Cash held | Earnings wallet |
|---|---|---|
| Whose money | MedMate's | The rider's |
| Goes up | Cash collected at the door | Pay for a delivery, bonus |
| Goes down | Deposit, cash given back to a customer | Cash-out |
| Unit | Rupees and paise | Whole rupees |

## Use cases

| Who | When | Why |
|---|---|---|
| Finance | A rider brings ₹3,450 | Record it and give a receipt |
| Finance | ₹450 was typed as ₹4,500 | Correct it |
| Finance | A rider did not deposit for three days | Follow up, then stop new cash orders |
| Finance | A cash-out of ₹1,200 | Pay it and store the reference |
| Rider | "I did not get my money" | Show the reference and date |

## Today

- Cash is recorded when the rider confirms the amount at the door (`S/application/orders/RiderTripService.java:208`). A deposit lowers it.
- A rider cannot take a cash order that would bring the held cash above ₹5,000 (`R/application.properties:86`).
- A cash-out takes the amount from the wallet at once, copies the bank details, and gives the money back if it is rejected (`S/application/riders/RiderWalletService.java:144`). States: `requested`, `paid`, `rejected`.
- Defects D29 to D31 in [00](00-current-state.md): no reference, no history, no correction, and bank details can change freely.

## Screens and data

| Screen | Shows |
|---|---|
| Cash held | Rider, amount, oldest collection not deposited, last deposit, state |
| Rider account | Every collection, deposit, return and correction, with a running balance |
| Cash-outs | Waiting, paid and rejected, with reference, person and date. Search by rider or reference |
| Cash-out | Amount, receiver (masked), wallet before and after, cash still held, hold on bank details, earlier cash-outs |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| CSH-1 | Record a deposit | Finance | Not more than the cash held | Method (cash, bank, UPI), reference for bank and UPI, optional photo. The rider gets a receipt in the app | none | No | `cash.deposit` | P0 |
| CSH-2 | Correct a deposit | Finance | Not fully corrected | A linked opposite entry. The rider is told | code | Above the limit | `cash.correct` | P0 |
| CSH-3 | Stop cash orders for a rider | Finance | Late or missing deposit | Offers contain no cash orders | code | No | `cash.stop` | P1 |
| CSH-4 | End the cash stop | Finance | The cash is settled | Normal offers again | none | No | `cash.resume` | P1 |
| CSH-5 | Record a shortage | Finance | The rider cannot hand in the cash | The amount moves from "held" to "owed by the rider" | text | Always | `cash.shortage` | P0 |
| CSH-6 | Write off an owed amount | Finance | It cannot be recovered | A loss in the daily close | text | Always | `cash.write_off` | P1 |
| CSH-7 | Pay a cash-out | Finance | `requested`, bank details not on hold | State `paid`, with **reference and date** | none | Above the limit | `cashout.paid` | P0 |
| CSH-8 | Reject a cash-out | Finance | `requested` | The money returns to the wallet. The rider sees the reason | code | No | `cashout.reject` | P0 |
| CSH-9 | Correct a failed cash-out | Finance | `paid`, and the transfer came back | A linked entry returns the money to the wallet | code | Always | `cashout.correct` | P0 |
| CSH-10 | Correct a rider's pay | Finance | An order was paid wrongly, or a trip was cancelled without the rider's fault | A linked entry in the wallet | text | Above the limit | `rider.pay_correct` | P1 |
| CSH-11 | Record a repayment | Finance | The rider owes an amount. Not more than that amount | The owed amount goes down. Method and reference as in CSH-1. The rider gets a receipt | none | No | `cash.repaid` | P0 |

## Rules

1. **Finance does it, compliance reads.** Compliance reviews riders and therefore does not handle their money.
2. **Late deposit.** Default: the oldest collection is older than 24 hours. It shows in the queue. After 48 hours, the system proposes CSH-3.
3. **Cash-out with cash held.** Held cash limits what can be paid out, as today (`S/application/riders/RiderWalletService.java:131`). **Held plus owed** counts, here and for the limit for cash orders. Otherwise recording a shortage would free the rider's whole wallet and allow new cash orders.
4. **Offsetting.** Earnings are not used to settle missing cash without the rider's written consent. To confirm with a lawyer.
5. **Bank change.** The hold in [03](03-approvals-and-corrections.md) applies. A cash-out that waits keeps the details it was requested with.
6. **Reference.** It is required and used once. Several cash-outs in one transfer are not allowed.
7. **Cash given back at the door** is recorded by REF-6 in [06](06-refunds-and-disputes.md). It lowers the held cash.
8. **Statement.** Per rider and day, in India time, with separate totals for pay, bonus, cash-outs paid and corrections. A waiting or rejected cash-out is listed but not counted as paid.
9. **No change of the flow.** The wallet is still debited when the rider asks. The earlier plan wanted to debit at the approval and to mark waiting rows as `legacy`. That would take money from riders whose requests wait now.

## States

Cash-out: `requested` → `paid` or `rejected`. After `paid`, a correction can follow, and it shows as "Paid, then returned".

Shortage: `owed` → `partly settled` → `settled` or `written off`.

## Failure cases

| Case | Behaviour |
|---|---|
| The form is sent twice | The request key gives one deposit, as today. If the form was closed and opened again, it warns: "A deposit of ₹3,450 was recorded 2 minutes ago." |
| The rider says "I gave ₹5,000", finance recorded ₹4,500 | The receipt in the app shows it at once. A dispute goes to support |
| A correction would make the held cash negative | It is allowed only up to the deposit that it corrects |
| The rider disappears | Suspend the rider in [10](10-riders.md), then CSH-5 |

## Server and data

- `rider_cash_entry` allows only `collected` and `deposited` (`M/V43__order_money.sql:31`). Add `returned`, `correction`, `shortage` and `repaid`, each with a link.
- `rider_cashout` needs reference, paid date and reason (`M/V22__riders.sql:111`).
- The list of cash-outs needs all states and pages (`S/application/riders/RiderWalletService.java:189`).
- A screen for one rider's cash entries. The entries exist, but no staff route reads them.

## Acceptance criteria

- **AC-1** Given a rider with ₹3,450, when finance records a deposit of ₹3,450, then the held cash is 0 and the rider's app shows a receipt.
- **AC-2** Given a cash-out, when finance marks it as paid without a reference, then the server refuses.
- **AC-3** Given a paid cash-out from last month, when finance searches its reference, then it appears with person and date.
- **AC-4** Given a deposit of ₹4,500 that should be ₹450, when it is corrected, then the held cash rises by ₹4,050, and both entries are visible.
- **AC-5** Given a cash-out of ₹1,200 is rejected, then the wallet has ₹1,200 more, and the rider reads the reason.
- **AC-6** Given a compliance account, when it sends a deposit, then the server answers 403.
- **AC-7** Given the oldest collection is 25 hours old, then the rider is in the list "Late deposits".
- **AC-8** Given a day with pay of ₹300, a bonus of ₹50, and a rejected cash-out of ₹200, then the statement shows pay ₹300, bonus ₹50, paid out ₹0.
- **AC-9** Given a shortage is recorded, when the same person tries to approve it, then the server refuses.
- **AC-10** Given a rider with a wallet of ₹2,000 and a shortage of ₹3,000, when the rider asks for a cash-out, then it is refused.
- **AC-11** Given a rider owes ₹3,000, when finance records a repayment of ₹1,000, then ₹2,000 is owed, and the held cash is unchanged.

## From the old modules

Taken: cash-out page for finance, required reasons (07), daily statement with the rule for its totals (16). Dropped: debit at approval and the `legacy` state (07).

## Out of scope

Automatic transfers, cash pickup from riders, collection points at shops.

## Assumptions

- Riders deposit once a day.

## Open questions

- Q1 in the [README](README.md).
- Who receives the cash in person, and where is it kept overnight?
