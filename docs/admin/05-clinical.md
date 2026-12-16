# 05 Clinical review

status: pending

order: 5

depends: 01-shell

## Outcome

Pharmacists work the three existing queues oldest-first and can see how long a row has been waiting. Reject still sends the same reason string the customer push already uses.

## Current behavior

Routes, all behind `canReviewPrescriptions` (admin or pharmacist):

| List | Detail | Decision |
| --- | --- | --- |
| `/prescriptions` | `/prescriptions/:prescriptionId` | `PrescriptionService` approve or reject. Reject stores `decision.reason()` and publishes `PushCopy.prescriptionRejected`. |
| `/order-prescriptions` | `/order-prescriptions/:orderId` | `POST /api/v1/admin/order-prescriptions/{orderId}/decision` |
| `/medicine-requests` | `/medicine-requests/:requestId` | `MedicineRequestService` complete or reject. Reject stores `decision.reason()` and publishes `PushCopy.medicineRejected`. |

## Queues

Each list sorts by the waiting timestamp the API already returns, oldest first. If the payload has no timestamp, keep the current order and do not invent one.

Show the age next to the status pill, computed from that timestamp. Do not add an SLA threshold, a color rule tied to a minute count, or a new status.

## Reject

Keep one reason field. It stays required when the current rule already requires it. Do not add the pharmacy reason codes from module 03.

The detail page shows the reason that will be stored, in the same control it has today. Empty reject stays invalid when the server already rejects an empty reason.

Shell notes on the three detail pages:

| Page | recordType |
| --- | --- |
| Prescription | `prescription` |
| Order prescription | `order_prescription` |
| Medicine request | `medicine_request` |

Add those three types to the shell note allow-list.

## Out of scope

A checklist stored on the review. Editing family or dosage from this screen. Changing push copy.

## Done when

- A pharmacist still cannot open `/users`.
- Reject on a prescription still publishes the reason string and does not require `reasonCode`.
- `apps/partnerconsole` has no diff.
