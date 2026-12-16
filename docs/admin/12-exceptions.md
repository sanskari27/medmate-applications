# 12 Exceptions

status: pending

order: 12

depends: 04-orders, 02-partner-network

## Outcome

Support works from one inbox of orders and pharmacies that already need a person. The inbox does not advance a delivery, cancel an order, or suspend a pharmacy.

## Current behavior

`customer_order.status` uses the constants in `OrderRules`: `PAYMENT_PENDING`, `PRESCRIPTION_PENDING`, `CONFIRMATION_PENDING`, `ASSIGNING_RIDER`, `RIDER_ASSIGNED`, `RIDER_ARRIVED_PHARMACY`, `RIDER_ON_THE_WAY`, `RIDER_ARRIVED_CUSTOMER`, `DELIVERED`, `CANCELLED`.

`customer_order_event` stores `status` and `occurred_at` per order. Payment status is `NOT_REQUIRED`, `PENDING`, `PAID`, `FAILED`, or `REFUNDED` (`AdminOrderRules`).

Module 02 marks a pharmacy suspended. Module 04 already links an order to its pharmacy, customer, and rider.

## Screen

`/exceptions`, nav label **Exceptions**, group **Operations**. Visible to `canViewOrders` (admin, pharmacist, support).

`GET /api/v1/admin/exceptions` returns four groups. A group with no rows is omitted. Each row has `kind`, `id`, `label`, `age`, and `href`. `age` is the time since `occurred_at` of the latest matching event, or since `suspended_at` for a hold. No SLA minute threshold.

| Kind | Include when | href |
| --- | --- | --- |
| `assigning` | Status is `ASSIGNING_RIDER` and the order has no rider id | `/orders/{id}` |
| `payment_failed` | `payment_status` is `FAILED` | `/orders/{id}` |
| `payment_stuck` | `payment_status` is `PENDING` and status is not `PAYMENT_PENDING` | `/orders/{id}` |
| `cancelled_after_rider` | Status is `CANCELLED` and `customer_order_event` contains `RIDER_ASSIGNED`, `RIDER_ARRIVED_PHARMACY`, `RIDER_ON_THE_WAY`, or `RIDER_ARRIVED_CUSTOMER` | `/orders/{id}` |
| `suspended` | `pharmacy_suspension.lifted_at` is null | `/pharmacies/{id}` |

`label` is the pharmacy name plus the order id, or the pharmacy name for `suspended`. Do not add a status. Do not post to rider or pharmacy routes from this page.

Shell notes stay on the order and pharmacy pages. This page does not add a note type.

## Out of scope

A live map. Reassignment. Refunds. Counting prescriptions or cashouts here.

## Done when

- An order in `ASSIGNING_RIDER` with a rider id is absent.
- An order in `PAYMENT_PENDING` with payment `PENDING` is absent.
- A cancelled order whose events never left `CONFIRMATION_PENDING` is absent.
- A suspended pharmacy is present and opens `/pharmacies/{id}`.
- The page has no control that posts an order or pharmacy change.
- `apps/partnerconsole` has no diff.
