# 18 City desk

status: pending

order: 18

depends: 01-shell

## Outcome

Sales and support can look at one city: how many pharmacies, how they are approved, which adoption flags are on, how many cases are open, and how many customer orders were created today. The page does not show riders on a map.

## Current behavior

`pharmacy.city` is stored on the pharmacy row. Fleet insights already count pharmacies by city (`InsightViews.Fleet.byCity`). Adoption flags on the pharmacy are `accept_online_orders`, `self_order_kiosk`, `e_invoicing`, `loose_selling`, and `low_stock_alerts`. `support_case.pharmacy_id` references the pharmacy. `customer_order_pharmacy` ties an order to a pharmacy. Rider location is in memory and has no history.

`DashboardRules.ZONE` is `Asia/Kolkata`.

## Screen

`/cities`, nav label **City desk**, group **Pharmacies**. Visible to every account that can open the portal. The city control lists the distinct non-blank `pharmacy.city` values, sorted. Choosing a city loads `GET /api/v1/admin/cities?city=`.

The response for that exact city string:

| Field | Meaning |
| --- | --- |
| `pharmacies` | Count of pharmacies with that city |
| `byStatus` | Counts by the verification status values already stored on `pharmacy` |
| `onlineOrders`, `kiosk`, `eInvoicing`, `looseSelling`, `lowStockAlerts` | How many of those pharmacies have the flag true |
| `openCases` | Support cases for those pharmacies that the support module already treats as open. Read that status from the support rules. Do not add a status. |
| `ordersToday` | Customer orders created today in `Asia/Kolkata` whose pharmacy id is in that city |
| `rows` | Pharmacy id and name |

A pharmacy name links to `/pharmacies/{id}`. An empty city returns zeros and no rows. There is no map and no rider list.

## Out of scope

Editing a pharmacy's city. Live rider location. Orders from the counter till.

## Done when

- A pharmacy in another city is absent from `rows`.
- `ordersToday` ignores an order created on the previous Kolkata date.
- The page does not call the rider location route.
- `apps/partnerconsole` has no diff.
