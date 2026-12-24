# 07 Pharmacy lifecycle

Needs: [02](02-audit-log.md). "Close" also needs [12](12-payouts.md) and [13](13-rider-cash.md).

## Outcome

Admin controls a pharmacy from the first application to the final settlement, with a measured response to each problem. A small profile change can never take a good shop offline, and a bad shop can be stopped within a minute.

## Use cases

| Who | When | Why |
|---|---|---|
| Compliance | An application arrives | Check documents, ask for a better scan, decide |
| Compliance | A live shop changes its licence number | Compare old and new before the new one is used |
| Support | A shop does not answer orders | Pause online orders, and let it go on billing at the counter |
| Admin | A shop sells fake medicine | Lock it, after settling the open orders |
| Compliance | A licence runs out next month | Ask for the new one in time |
| Support | The owner lost the phone | Move the login to a new number, safely |
| Admin and finance | A shop leaves | Settle the balance, export its records, close it |

## Today

- States: `incomplete`, `pending_compliance`, `pending_admin`, `approved`, `rejected` (`M/V2__identity.sql:60`).
- Two review stages. One admin can do both, because an admin also passes the compliance check (`S/application/identity/ReviewService.java:82`).
- A change of important profile fields starts a recheck, but the new values are used at once (D21). A rejection takes the shop offline (D22).
- Block disables the owner. The whole shop is then signed out and disappears from the customer app (`S/persistence/identity/PharmacyRepository.java:50`).
- No decision reaches the owner by email (D38).

## Three ways to stop a pharmacy

| | Pause | Lock | Close |
|---|---|---|---|
| New online orders | Stopped | Stopped | Stopped |
| Orders already accepted | Continue | Must be settled first | None may be open |
| Sign in and counter billing | Works | Stopped for everybody | Owner can only read and export for 90 days |
| Payouts | Continue | On hold | Final settlement |
| Typical cause | Silent, licence expired, area problem | Fraud, danger | The shop leaves |
| Who | Support, compliance, admin | Admin | Admin, with finance |
| Second person | No | No, urgent | Yes |

The pharmacy's own switch for online orders is a separate setting. A pause never changes it, so the shop returns to its own choice afterwards.

## Screens and data

| Screen | Shows |
|---|---|
| Applications | Stage, age, assignee, missing documents |
| Application | Details, documents side by side with the typed values, earlier decisions |
| Profile changes | Old and new value per field, documents, time |
| Licences | Pharmacy, type, number, valid until, state, document |
| Stop dialog | Open orders with their state, unpaid payouts, open cases, what will happen |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| PHA-1 | Approve, first stage | Compliance | `pending_compliance` | Goes to the admin stage | none | The final stage is by a different person | `pharmacy.compliance_approve` | P0 |
| PHA-2 | Approve, final stage | Admin | `pending_admin`, and not the person of PHA-1 | The shop is live. A message goes out | none | This is the second person | `pharmacy.approve` | P0 |
| PHA-3 | Reject an application | Compliance | Under review | The owner gets the reason and can apply again | code | No | `pharmacy.reject` | P0 |
| PHA-4 | Ask for a correction | Compliance | Under review | Only the named fields or documents open again. The place in the queue stays | code per item | No | `pharmacy.ask` | P1 |
| PHA-5 | Approve a profile change | Compliance | A change waits | The new values replace the old ones | none | No | `pharmacy.change_approve` | P0 |
| PHA-6 | Reject a profile change | Compliance | A change waits | The old values stay in use and the shop stays live | code | No | `pharmacy.change_reject` | P0 |
| PHA-7 | Pause online orders | Support, Compliance | The shop is live | The shop disappears for customers, and checkout refuses it. Has a review date | code | No | `pharmacy.pause` | P0 |
| PHA-8 | End a pause | Support, Compliance | Paused. If compliance paused it, only compliance or an admin | The shop returns, if its own switch is on | text | No | `pharmacy.resume` | P0 |
| PHA-9 | Ask for a lock | Compliance | The shop is live | A request to the admin | code | – | `pharmacy.lock_request` | P0 |
| PHA-10 | Lock | Admin | Each open order has a decision | Nobody at the shop can sign in. Payouts go on hold | code | No | `pharmacy.lock` | P0 |
| PHA-11 | Unlock | Admin | Locked | Sign-in works. Payouts stay on hold until finance releases them | text | No | `pharmacy.unlock` | P0 |
| PHA-12 | Record a licence | Compliance | The shop exists | Stores type, number, dates and document | none | No | `pharmacy.licence` | P0 |
| PHA-13 | Move the owner's phone number | Support | Identity checked by a video call or with a document | Old sessions end, the PIN is removed, and both numbers get a message | text | Always | `pharmacy.owner_phone` | P1 |
| PHA-14 | Correct a profile field | Compliance | A typing mistake, with proof | Goes through the same change record | text | No | `pharmacy.correct` | P1 |
| PHA-15 | Close and settle | Admin | No open order, dispute or unconfirmed parcel | See below | code | Always, prepared by finance | `pharmacy.close` | P1 |

## Rules

1. **Held changes.** A change to an important field is saved as a proposal. The live profile keeps its old values until PHA-5. Which fields are important stays as the server decides today (`S/application/identity/OutletService.java:359`). Other fields change at once.
2. **Rejected licence change.** If the old licence is still valid, the shop goes on. If the old one is no longer valid, pause the shop (Q7).
3. **Stage rule.** The same person cannot do both stages. With one admin and no compliance person, the wait in [01](01-access-and-roles.md) applies.
4. **Open orders before a lock.** The dialog lists each accepted order. For each one, choose cancel, or let it finish because the rider has the parcel already. In danger, "Lock now" cancels all orders before pickup in one step.
5. **Pause and running orders.** Orders that wait for the shop's confirmation stay. The shop can accept or refuse them.
6. **Licence dates.** Reminders go out 30, 15 and 5 days before the end. On the day after the end, online orders are paused with `licence_expired`. An admin can give one extension of 15 days, with proof of the renewal. Some licences may have a fee date instead of an end date, so store both kinds. **No date stored:** the shop is not paused, and compliance gets a task to record it with PHA-12. All present shops start this way. To confirm with the drug licence adviser.
7. **Licences kept.** Drug licence, pharmacist registration (name, number, council, valid until), FSSAI and trade licence where they apply.
8. **Messages.** The owner gets each decision by email and in the console: what was decided, why, and what to do next.

### Reject codes for applications

Taken from the earlier plan: `unreadable_document` (Document is unreadable), `name_mismatch` (Name does not match the document), `licence_expired` (Licence is expired), `incomplete` (Required documents are missing), `other` (Other). The dialog shows the exact message before it is sent.

```text
{pharmacy name} was not approved.
Reason: {title}
{comment}
You can sign in and submit a new application.
```

### Close and settle

1. Pause the shop and wait until no order is open.
2. Finance calculates the balance: unpaid payouts, minus recoveries and corrections.
3. If MedMate owes money, pay it. If the shop owes money, record it, and the shop can close with an open amount only with approval.
4. The owner can read and export for 90 days, then sign-in ends.
5. Records stay for the legal period. Nothing is deleted.

## States

Application: `incomplete` → `pending_compliance` → `pending_admin` → `approved` or `rejected`.

Operation of an approved shop: `live`, `paused`, `locked`, `closing`, `closed`. Keep this apart from the application state, so that a pause or a change never touches the approval.

## Failure cases

| Case | Behaviour |
|---|---|
| Paused while a customer is at checkout | Checkout checks again and says that the shop is not taking orders now. The cart stays |
| Pause and lock together | The lock is stronger. Unlock returns to the pause |
| The owner changes the same field twice before review | The newer proposal replaces the older one. Both are in the history |
| The email address is wrong | The console shows the decision, and support gets a task to call |

## Server and data

- A table for proposed changes, a table for pauses with history, and a table for licences.
- Every place that offers or accepts an online order checks the pause: the shop list (`S/persistence/identity/PharmacyRepository.java:46`), the shop's catalogue, the cart and checkout.
- Add reason, person and time to block and unblock (`S/application/identity/OwnerService.java:207`).
- Existing blocked shops become `locked` with the reason "before the audit log".
- The partner console must show a pause and its reason. That is a small change there.

## Acceptance criteria

- **AC-1** Given a live shop changes its GSTIN, when the change waits, then a new bill still has the old GSTIN.
- **AC-2** Given that change is rejected, then the shop is live, its old GSTIN is in use, and the owner has the reason.
- **AC-3** Given a paused shop, when a customer searches, then it is absent, and a checkout started before is refused. A counter bill still works.
- **AC-4** Given a pause ends, then the shop's own switch has the same value as before.
- **AC-5** Given a shop with two accepted orders, when an admin locks it, then the dialog lists both, and the lock needs a decision for each.
- **AC-6** Given a lock or unlock, then the audit log has the person, the time and the reason.
- **AC-7** Given a licence that ended yesterday, then the shop is paused with `licence_expired`, and compliance has a task.
- **AC-8** Given the person who did the compliance stage is also an admin, when they open the final stage, then the server refuses their decision.
- **AC-9** Given a rejection with code `licence_expired`, then the email that leaves the server equals the preview.
- **AC-10** Given a shop with an unpaid payout of ₹2,000 and a recovery of ₹300, when it is closed, then the final payment is ₹1,700 and needs approval.

## From the old modules

Taken: suspend without changing the shop's own switch (02), reason codes, preview and message text (03), missing documents (02). Changed: suspend is called pause, block stays as lock, and changes are held.

## Out of scope

Several outlets under one owner, moving a shop to another owner, automatic checks against government registers.

## Assumptions

- 90 days of read access after closing. To confirm with the chartered accountant.

## Open questions

- Q7 in the [README](README.md).
- How often does the licence authority ask for proof of retention, and which date counts?
