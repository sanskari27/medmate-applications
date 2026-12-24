# 06 Refunds and disputes

Needs: [03](03-approvals-and-corrections.md), [05](05-order-desk.md), [12](12-payouts.md), [13](13-rider-cash.md). Design the ledger entries of 06, 12 and 13 together.

## Outcome

A customer with a wrong, damaged, missing or undelivered item gets the money back quickly from MedMate. MedMate then recovers it from the side at fault, or decides to bear it. Nothing is settled by word of mouth.

## Use cases

| Who | When | Why |
|---|---|---|
| Support | "I got the wrong tablets" | Record it, stop the medicine from being taken, start the refund |
| Pharmacist | A wrong medicine was delivered | Call the customer the same day |
| Finance | Every day | Pay the approved refunds and record the reference |
| Finance | Pay day for the shop | Take the refund from the next payout |
| Compliance | A shop has five wrong items in a month | See the pattern |

## Today

- Only the pharmacy can record a return, and it lowers the payout (`S/application/billing/BillingService.java:315`). Nothing records who paid the customer.
- After the payout is paid, the return is refused (`S/application/orders/PayoutService.java:80`).
- The refund code covers online payments only (`S/domain/orders/OrderRules.java:239`), and online payment is switched off.
- Support cases store an order reference as text, but no type of problem.

## The three questions

Every dispute answers three separate questions. They can be answered on different days by different people.

| Question | Record | Decided by |
|---|---|---|
| What went wrong? | Dispute | Support |
| What does the customer get? | Refund | Support proposes, finance pays |
| Who bears the cost? | Recovery | Finance proposes, an admin approves above the limit |

The customer never waits for the third answer.

## Screens and data

| Screen | Shows |
|---|---|
| Disputes | Order, problem, age, state, safety mark, assignee |
| Dispute | The customer's words and photos, items affected, parcel photo, delivery times, earlier disputes of this customer, shop and rider, refund, recovery |
| Refunds to pay | Amount, receiver, method, state, evidence |
| Recovery | Who owes, amount, taken from which payout, what is left |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| REF-1 | Open a dispute | Support | Order delivered in the last 7 days, or cancelled. No time limit for a safety event or a recall | Stores items, problem and photos. The payout of the whole order goes on hold, if it is not paid | code | No | `dispute.open` | P0 |
| REF-2 | Mark as a safety event | Support, Pharmacist | Wrong, expired or damaged medicine | Goes to the top of the pharmacist's queue | code | No | `dispute.safety` | P0 |
| REF-3 | Record the safety call | Pharmacist | A safety event | Stores what was advised and whether the customer took the item | text | No | `dispute.safety_call` | P0 |
| REF-4 | Propose a refund | Support | A dispute, or a cancel after cash | Amount per item, up to what the customer paid | code | Above the limit | `refund.propose` | P0 |
| REF-5 | Pay the refund | Finance | Approved, or under the limit. Never the person who proposed it | Stores method, receiver and reference. The customer gets a message | none | No | `refund.paid` | P0 |
| REF-6 | Record cash given back at the door | Support | The rider still has the cash of this order, and the customer confirmed: a code sent to their phone is read out | The refund is paid and the rider's held cash goes down by that amount | text | Above the limit | `refund.rider_returned` | P0 |
| REF-7 | Reject the claim | Support | Before payment | The customer gets a fixed sentence and can appeal once | code | No | `dispute.reject` | P0 |
| REF-8 | Decide an appeal | Admin | The customer appealed | Final | text | Not the person who rejected | `dispute.appeal` | P1 |
| REF-9 | Set who bears the cost | Finance | A refund or a lost parcel exists | Pharmacy, rider, MedMate, or a split in rupees | text | Above the limit, and always for a rider | `recovery.set` | P0 |
| REF-10 | Change who bears the cost | Finance | New evidence | A linked correction in both ledgers | text | Always | `recovery.correct` | P1 |
| REF-11 | Correct a failed refund | Finance | The transfer came back | The refund is open again. The first payment stays, with its correction | code | Always | `refund.correct` | P0 |
| REF-12 | Release the hold on the payout | Finance | The dispute is closed | The payout can be paid | none | No | `dispute.hold_release` | P0 |

## Rules

1. **What the customer gets.** The price paid for the item after its share of the coupon. If the whole order fails, also all fees. Credit that was spent goes back as credit.
2. **Method.** Cash or bank transfer (Q5), because MedMate Money cannot be spent at checkout. UPI id or bank details are entered for this refund only and are deleted from view after 90 days.
3. **Order of recovery from a pharmacy.** First reduce the payout of this order if it is unpaid. If it is paid, take it from the next payouts. If the shop leaves, it is part of the closing balance in [07](07-pharmacy-lifecycle.md).
4. **Recovery from a rider.** It is recorded as an amount owed in [13](13-rider-cash.md). It is never taken from earnings without the approval of an admin and a message to the rider. Whether the contract allows it is to be confirmed with a lawyer.
5. **Pharmacy return and refund.** If the shop has recorded a return for the same items, it is linked, and the payout is lowered once, not twice.
6. **Denied delivery.** Compare the code check, the time and place of arrival, the parcel photo and the call log. The correct code entered by the rider at the door is strong evidence, but not proof. The place is not stored today, so add it to the "arrived" step.
7. **Safety event.** The pharmacist calls within 2 hours, in service hours. At night, the person on call in [17](17-support-desk.md) tells the customer not to take the medicine, and the pharmacist calls when the service opens. If the same product and batch has two events in 7 days, propose a recall in [16](16-recall.md).
8. **Returned medicine is not put back on sale.** It is written off, or sent back to the supplier by the shop.
9. **Patterns.** Three disputes in 30 days for one customer, shop or rider put a mark on the record. A mark never blocks anybody by itself.
10. **Two people for each refund.** The person who proposes never pays, also below the limit and also if they hold both roles. With one person on duty, the wait in [01](01-access-and-roles.md) applies.
11. **No code from the customer.** If the customer cannot read out the code for REF-6, finance calls them and confirms. Without this, a rider could keep the cash and call it a refund.
12. Refund targets: proposed the same day, paid within 2 working days.

## States

Dispute: `open` → `refund proposed` → `closed`, or `rejected` → `appealed` → `closed`.

Refund: `proposed` → `waiting for approval` → `approved` → `paid`. Also `withdrawn` before payment, and `corrected` after it.

Recovery: `not decided` → `owed` → `partly recovered` → `recovered`, or `borne by MedMate`.

## Failure cases

| Case | Behaviour |
|---|---|
| The customer erased the account | The refund stays payable. The contact is taken from the dispute, not the account |
| The shop disagrees | Its answer is stored in the dispute. The customer keeps the refund. An admin decides the recovery |
| The refund is paid and the claim was false | Recovery stays with MedMate, and the customer gets a mark. No money is taken back from the customer automatically |
| A cash order with zero to pay | No refund, only credit that was spent |
| Recovery is larger than the next payout | The rest moves to the following one. The daily close shows the total |

## Server and data

- Tables for disputes with items, refunds, and recoveries. Each money row links to the payout adjustment or rider entry that it caused.
- Allow a return after payment (`S/application/orders/PayoutService.java:80`). It creates an adjustment instead of an error.
- GST: a returned sale needs a credit note by the seller, which is the pharmacy. MedMate's refund does not replace it. To confirm with the chartered accountant.

## Acceptance criteria

- **AC-1** Given a delivered order of two items, when support opens a dispute for one, then the payout of the whole order is on hold, and the payouts of the shop's other orders can be paid.
- **AC-2** Given an item bought for ₹200 with a ₹20 share of the coupon, when support proposes a refund, then the highest allowed amount is ₹180.
- **AC-3** Given a refund of ₹180 is paid with a reference, when the customer opens the order, then it shows the amount, method and date, and no reference to the shop's fault.
- **AC-4** Given a paid payout and a recovery of ₹180 from the shop, when the next payout of ₹1,000 is prepared, then it shows ₹1,000, minus ₹180, total ₹820.
- **AC-5** Given the shop already recorded a return for the same item, when the refund is paid, then the shop's payout is lowered once.
- **AC-6** Given a refund of ₹6,000, when finance opens it, then it cannot be paid before an admin approves.
- **AC-7** Given a wrong medicine, when support marks it as a safety event, then it is first in the pharmacist's queue.
- **AC-8** Given a rider gives ₹450 back at the door, and the customer reads out the code, when support records it, then the rider's held cash is ₹450 lower and the refund is paid.
- **AC-9** Given a refund transfer fails, when finance corrects it, then the refund is open again, and the first payment and its correction are both visible.
- **AC-10** Given a person with the roles support and finance proposed a refund of ₹300, when they try to pay it, then the server refuses.
- **AC-11** Given an order delivered 40 days ago and a recall of its batch, when support opens a dispute, then it is accepted.

## From the old modules

Taken: nothing directly. The old set excluded refunds (04, 12, 13). The read-only list of counter returns is in [14](14-daily-close.md).

## Out of scope

Refunds of card and UPI payments, until a real payment gateway exists. Disputes about counter sales. Compensation beyond the price paid, except goodwill credit in [09](09-customers.md).

## Assumptions

- 7 days to report a problem. The customer app must say so.

## Open questions

- Q5 in the [README](README.md).
- Are 7 days right for the law on consumer protection? To confirm with a lawyer.
