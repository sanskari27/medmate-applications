# 16 Recall

Needs: [05](05-order-desk.md), [15](15-catalog.md), [20](20-communications.md).

## Outcome

When a medicine or a batch is unsafe, MedMate stops its sale at all shops, finds who has it, tells the people who bought it, and can prove each step.

## Use cases

| Who | When | Why |
|---|---|---|
| Compliance | The drug authority or a maker publishes a recall | Act the same hour |
| Pharmacist | Two customers report the same bad batch | Stop it before the authority does |
| Support | The day after | See which customers were not reached |

## Today

- Nothing exists for a recall. The word is not in the server code.
- The data to find a batch exists: stock batches per shop (`M/V10__stock.sql:41`) and batch numbers on each bill line (`M/V13__billing.sql:67`).
- Batch numbers are typed by the shops, so the same batch can be written in different ways.
- A shop can write off stock with the reason "damaged" (`M/V46__stock_adjustments_and_bill_tax.sql:31`).

## P0: the manual procedure

Until the screens exist, use this list. One pharmacist and one admin each keep a printed copy.

1. The pharmacist writes down product, maker, batch numbers, source of the news, and time.
2. Hide the product with CAT-1 in [15](15-catalog.md). Until that exists, ask each shop to switch it off for online sale, and call to confirm.
3. A developer runs two prepared, read-only queries: which shops have the batch in stock, and which bills contain it. **Prepare and test these two queries before launch.**
4. Support cancels open orders with this product by ORD-1 to ORD-3 in [05](05-order-desk.md).
5. Support calls each shop: take the batch off the shelf, count it, keep it apart. Write down name and time.
6. The pharmacist calls the customers who bought the batch in the last 90 days, those with the newest purchase first. For a counter sale, the shop calls its own customer.
7. Refund the online customers by [06](06-refunds-and-disputes.md).
8. The pharmacist reports to the drug authority if this is required. To confirm with the pharmacist.
9. The admin closes it in writing: how many units were found, returned, sold, and customers reached.

## P1: screens and data

| Screen | Shows |
|---|---|
| Recalls | Product, batches, level, start, shops answered, customers reached, state |
| Recall | Source document, matching batches with their spelling, shops with stock and answer, orders, bills, contact list, log |

**Level**

| Level | Meaning | Contact customers |
|---|---|---|
| 1 | Danger to health | All buyers, by call |
| 2 | Possible harm | All buyers, by message, then a call if there is no answer |
| 3 | No harm expected, for example a wrong label | Shops only |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| RCL-1 | Start a recall | Pharmacist, Compliance | Any time | Product or batches are stopped online at all shops. Counter sale of these batches is stopped too | text and source | No, urgent | `recall.start` | P1 |
| RCL-2 | Choose the batches | Pharmacist | A recall is open | The system lists similar spellings, and the pharmacist confirms each | none | No | `recall.batches` | P1 |
| RCL-3 | Cancel open orders | Support | A recall is open | Bulk cancel, ORD-14 | code `recall` | No | `order.cancel`, marked `bulk` | P1 |
| RCL-4 | Tell the shops | Compliance | A recall is open | Notice in the console that must be answered: units found and kept apart | none | No | `recall.shops_notified` | P1 |
| RCL-5 | Tell the customers | Pharmacist | Level 1 or 2 | Message and call list | none | No | `recall.customers_notified` | P1 |
| RCL-6 | Record a contact | Pharmacist, Support | On the list | Reached or not, took the medicine or not, advice | none | No | `recall.contact` | P1 |
| RCL-7 | Change the level or batches | Pharmacist | A recall is open | Lists are calculated again. Earlier contacts stay | text | No | `recall.change` | P1 |
| RCL-8 | Close the recall | Admin | Every shop answered, or has a note why not | Report as PDF. The batches stay stopped for ever | text | Not the person who started it | `recall.close` | P1 |
| RCL-9 | Cancel a recall that was started by mistake | Admin | It is open | Sale works again, and all people who were told get a second message | text | Not the person who started it | `recall.cancel` | P1 |

## Rules

1. Starting needs one person. Ending needs another.
2. A safety message is a service message. It goes to customers who refused offers as well.
3. The message names the product, the batch, what to do now, and a phone number. It does not cause fear, and it does not say that a certain shop is at fault.
4. Names of counter customers belong to the shop. The shop gets its own list and calls them. MedMate sees only counts per shop. If a level 1 recall needs more, a lawyer must confirm it.
5. The search goes back to the start of the batch's sale, not only 90 days.
6. Recalled units are written off by the shop, with a new reason "recall", or sent back to the supplier.

## States

`open` → `closed`, or `cancelled`. Shop: `told` → `answered` → `settled`. Customer: `to contact` → `reached` or `not reached` after three tries.

## Failure cases

| Case | Behaviour |
|---|---|
| A shop typed the batch wrongly | The list shows similar numbers and all batches of that product with the same expiry month |
| A shop does not answer in 4 hours | Alert, then pause the shop by PHA-7 in [07](07-pharmacy-lifecycle.md) |
| The customer erased the account | The order still has the bill. If no phone number is left, the contact is "not possible" |
| SMS is down | Calls, using the list. See [20](20-communications.md) |

## Server and data

- Tables for recalls, batches, shops' answers and contacts.
- A check for stopped batches in the counter bill and in the online order.
- An index on product and batch in bill lines and stock.
- The partner console needs the notice with an answer, and the stop at the counter.

## Acceptance criteria

- **AC-1** Given the manual procedure, when it is practised before launch with one test batch, then all steps are done within 2 hours, and the times are written down.
- **AC-2** Given a recall of batch AB12, when a shop bills this batch at the counter, then the bill is refused with the reason.
- **AC-3** Given the batches "AB12", "AB-12" and "ab 12", when AB12 is chosen, then all three are proposed.
- **AC-4** Given a level 1 recall, then the list has every online buyer of these batches, and each one only once.
- **AC-5** Given a shop did not answer, when an admin closes the recall without a note, then the server refuses.
- **AC-6** Given compliance opens a recall, then counter customers appear only as a number per shop.
- **AC-7** Given a customer who refused offers, when a level 1 recall is sent, then this customer gets the message.

## From the old modules

Nothing. The old set did not cover recalls.

## Out of scope

Recall by a shop for its own stock, automatic reading of government notices.

## Assumptions

- 90 days in the manual procedure is a practical limit, not a legal one.

## Open questions

- Which duties to report does a platform have, compared with the pharmacy? To confirm with the pharmacist and a lawyer.
