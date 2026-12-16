# 04 Orders

status: pending

order: 4

depends: 01-shell

## Outcome

The orders list and order detail show how long an order has been in its current status, and link the pharmacy, customer, and rider that are already on the payload. Admin does not advance a delivery.

## Current behavior

`/orders` and `/orders/:orderId` call:

- `GET /api/v1/admin/orders`
- `GET /api/v1/admin/orders/{orderId}`
- `GET /api/v1/admin/orders/{orderId}/parcel-photo`

`canViewOrders` is admin, pharmacist, or support. The detail page already shows payment, parcels, status, a status note, and status events when the payload includes them. Customer name and phone and rider fields are already on the detail types in `apps/admin/src/libs/types/orders`.

Rider steps (claim, arrived, on the way, arrived at customer, OTP, deliver) are rider routes under `/api/v1/rider/orders`. Admin has no write for those steps.

## List

Keep the current status tabs. Add a column **In status** whose value is the age from the latest status event time already returned for that row. If the list payload has no event time, show the order's existing created time and label the column **Age** for that cell only. Do not add a status.

Add query `stuck=rider` . The server includes an order only when the order module already has a status that means the order is waiting for a rider and the rider id is null. Read those status names from `OrderRules`. Do not add a status constant in admin. If no such status exists, do not add the query, and leave a one-line comment in the orders service: `shortcut: no waiting-for-rider status, add stuck=rider when OrderRules has one`.

The shell side panel and saved views from module 01 apply here.

## Detail

Keep the current sections. Add:

| Section | Content |
| --- | --- |
| Clock | One row per status event already on the payload: status, time, and duration until the next event. The last row has no duration. |
| Parties | Pharmacy name links to `/pharmacies/{id}` when a pharmacy id is present. Rider links to `/riders/{id}` when the account can `canReview` and a rider id is present. Customer shows the name and phone already on the order. Do not link to a customer page in this module. |
| Notes | Shell notes, `recordType=order` |

No button that claims, delivers, cancels, or refunds.

Parcel photo stays the existing image fetch.

## Out of scope

A live map. Rider reassignment. Admin cancel. Payment capture.

## Done when

- An order detail with two status events shows one duration.
- The page has no control that posts to `/api/v1/rider/orders`.
- `apps/partnerconsole` has no diff.
