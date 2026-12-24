# 11 Clinical review

Needs: [01](01-access-and-roles.md), [02](02-audit-log.md).

## Outcome

A registered pharmacist decides every prescription quickly, in the right order, with the right product, and can take back a wrong decision before it does harm.

## Use cases

| Who | When | Why |
|---|---|---|
| Pharmacist | All day | Decide the one that waits longest |
| Pharmacist | "Dolo 650" on a prescription | Find the right product by name and strength |
| Pharmacist | An hour after approval | See that the strength was wrong, and take the approval back |
| Pharmacist | The medicine is not sold in the area | Say so, instead of rejecting a valid prescription |
| Admin | Start of the day | See how many wait, and who works on them |

## Today

Three queues, each open to pharmacists and admins:

| Queue | What it decides | Expires |
|---|---|---|
| Prescription uploads | Which medicines the customer may order | Validity date set by the pharmacist |
| Order prescriptions | Whether a placed order goes on. A rejection cancels the order | 24 hours |
| Medicine requests | Whether MedMate can supply a medicine | – |

Defects: only the newest 100 rows (D35), product ids typed by hand (D36), no way to revoke (D37). A rejection of an order prescription cancels the order (`S/application/orders/AdminOrderService.java:193`) without a warning on the screen (`A/screens/order-prescription-detail/OrderPrescriptionDetailPage.tsx:435`). An approval fails if no shop has the medicine (`S/application/prescriptions/PrescriptionService.java:432`).

## Screens and data

**Queue.** Oldest first, for each type: customer's first name, age of the request, time left, number of files, assignee, safety mark. True total and pages. Order prescriptions close to their 24-hour limit are on top of all queues.

**Review page.**

| Part | Content |
|---|---|
| Left | The prescription, large, with zoom and rotate, all pages |
| Right | Doctor, date, patient, validity, and one line per medicine |
| Medicine line | Search by name, strength, form or maker. Shows pack, prescription needed, schedule class, whether shops nearby have it |
| Below | The customer's earlier prescriptions of the last 12 months, and allergies that the customer shared for this use |

The page works with the keyboard: next page, zoom, add medicine, approve, reject, next.

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| CLI-1 | Take the next one | Pharmacist | The queue is not empty | It is reserved for 15 minutes | none | No | `clinical.take` | P0 |
| CLI-2 | Approve an upload | Pharmacist | `pending`, doctor and at least one medicine are entered | The customer can order these medicines until the validity date | none | No | `clinical.upload_approve` | P0 |
| CLI-3 | Reject an upload | Pharmacist | `pending` | The customer gets the reason and can upload again | code | No | `clinical.upload_reject` | P0 |
| CLI-4 | Approve an order prescription | Pharmacist | The order waits for it | The order goes to the shop | none | No | `clinical.order_approve` | P0 |
| CLI-5 | Ask for a better file | Pharmacist | The file is unreadable, or a page is missing | The order waits up to 4 more hours. The customer can add a file | code | No | `clinical.ask_file` | P0 |
| CLI-6 | Reject an order prescription | Pharmacist | The order waits for it | **The order is cancelled.** The dialog says so and names the customer's order | code | No | `clinical.order_reject` | P0 |
| CLI-7 | Complete or reject a medicine request | Pharmacist | `pending` | As today, with product search | code for a rejection | No | `clinical.request_decide` | P0 |
| CLI-8 | Revoke an approval | Pharmacist | Approved and not ended | The prescription cannot be used for new orders. See the rules for open orders | text | No | `clinical.revoke` | P0 |
| CLI-9 | Approve as valid but not in stock | Pharmacist | No shop nearby has it | The approval counts, and the customer is told when it can be ordered. It is added to the demand list in [15](15-catalog.md) | none | No | `clinical.upload_approve` | P1 |
| CLI-10 | Assign or return work | Admin | A pharmacist is absent | The item is free or has a new assignee | none | No | `work.assign` | P1 |
| CLI-11 | Ask a second pharmacist | Pharmacist | In doubt | The item moves with a note | none | No | `clinical.second_opinion` | P2 |

## Rules

1. **Who decides.** Only an account with the `pharmacist` role and a stored registration number that is valid (Q8). This also applies to an admin. The registration number at that time is saved with the decision. An admin records it with ACC-12 in [01](01-access-and-roles.md). Turn this check on only when at least one valid registration is stored. Otherwise nobody can decide, and waiting orders expire after 24 hours.
2. **Order of work.** Oldest first. Time left beats age.
3. **Never in bulk.**
4. **Revoke.** Find all open orders that use the prescription.
   - Before pickup, also if the parcel is packed: the order is cancelled with `prescription_invalid`.
   - After pickup: an alert goes to support, and the pharmacist calls the customer. The parcel comes back by ORD-2.
   - Delivered: it becomes a safety event in [06](06-refunds-and-disputes.md).
5. **Restricted medicine.** If the product has class X, it cannot be approved for online sale. To confirm with the pharmacist. The class comes from [15](15-catalog.md). Until classes are stored, the page shows "Class unknown. Check it yourself."
6. **Quantity.** The approved quantity is the limit for all orders with this prescription together. The server already does this (`S/infrastructure/prescriptions/UploadPrescriptionStatus.java:58`). Keep it, and show the used quantity on the review page.
7. **Reason codes.** `unreadable`, `no_doctor`, `no_date`, `too_old`, `wrong_patient`, `not_a_prescription`, `restricted_medicine`, `suspected_false`, `other`. The customer reads a fixed sentence and the pharmacist's note, which is written for the customer. An internal note is a separate field.
8. `suspected_false` tells the customer only that the prescription cannot be accepted. Support gets a mark on the customer.
9. **Targets.** Order prescriptions within 15 minutes, uploads within 60 minutes, in the hours of service. Outside these hours, the app says when somebody will look.

## States

Upload: `pending` → `approved` → `ended` or `revoked`; or `rejected`.

Order prescription and medicine request keep their present states. An order prescription also gets `waiting for customer`.

## Failure cases

| Case | Behaviour |
|---|---|
| Two pharmacists open one item | It is reserved for the first. The second sees the name and can take the next one |
| The customer cancels during the review | The page says so, and the decision is closed |
| The file cannot be loaded | The item stays in the queue. "Ask for a better file" is possible |
| No pharmacist is on duty | Alert to the admin when the oldest item passes the target twice |

## Server and data

- Paged queries, oldest first, in place of "newest 100" (`S/application/prescriptions/PrescriptionService.java:216`, `S/application/orders/AdminOrderService.java:153`).
- For the first version, use the product search that exists and needs no new right (`S/feature/catalog/CatalogSearchController.java:19`). It does not show products that are hidden from customers. For those, give pharmacists read access to the staff catalogue, which only sales and admin can open today (`S/domain/catalog/CatalogAccess.java:17`).
- New states `revoked` and `waiting for customer`. The database checks the present values (`M/V20__prescriptions.sql:17`).
- Store registration number, council and validity for the reviewer.

## Acceptance criteria

- **AC-1** Given 140 waiting uploads, when the queue opens, then the first row is the oldest, and the total shows 140.
- **AC-2** Given the pharmacist types "dolo 650", then products with that name and strength appear, and choosing one fills the line.
- **AC-3** Given an order prescription, when the pharmacist presses reject, then the dialog says that the order will be cancelled, and nothing happens before the confirmation.
- **AC-4** Given an approved upload that is used by an order before pickup, when it is revoked, then that order is cancelled, and a new order with it is refused.
- **AC-5** Given an admin without the pharmacist role, when they send an approval, then the server answers 403. A pharmacist without a valid registration gets the same, once the check is on.
- **AC-6** Given an order prescription with 30 minutes left and an upload that has waited 5 hours, then "take the next one" gives the order prescription.
- **AC-7** Given an approval of 10 tablets, when the first order takes 6, then the next order can take at most 4, as today.
- **AC-8** Given a file is opened, then a row for the sensitive view exists.

## From the old modules

Taken: oldest first, waiting time, internal notes, one reason text for the customer (05). Changed: codes are added, a target time exists, and revoke is possible.

## Out of scope

Reading prescriptions by software, medical advice in chat, changes to a customer's medicine plan.

## Assumptions

- Service hours are 8:00 to 22:00.

## Open questions

- Q8 in the [README](README.md).
- May the pharmacist see allergies that the customer stored for private use? The default is only with the health consent.
