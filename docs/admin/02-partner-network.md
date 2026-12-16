# 02 Partner network

status: pending

order: 2

depends: 01-shell

## Outcome

Admin can see a pharmacy's compliance documents, adoption flags, and activity, and can suspend or reinstate online orders without disabling the owner and without editing partner console.

## Current behavior

`/pharmacies` lists owners from the owner directory. `/pharmacies/:pharmacyId` is `PharmacyDetailPage`. Staff can request a block with a reason. Admin can approve that request, block directly, or unblock. Those calls hit:

- `POST /pharmacy-owners/{id}/block-requests`
- `POST /pharmacy-owners/{id}/block-requests/{requestId}/decision`
- `POST /pharmacy-owners/{id}/block`
- `POST /pharmacy-owners/{id}/unblock`

Approve and direct block set the owner account disabled (`OwnerDirectoryService`). `BlockRules.restrictedOwnerSession` then limits that owner. `accept_online_orders` is a pharmacy profile flag. Customer catalog and shelf already skip a pharmacy when `acceptOnlineOrders` is false (`CustomerCatalogService`, `PharmacyShelfService`). Block does not change that flag.

Oversight already returns a read-only pharmacy snapshot from `GET /pharmacy-insights/{id}`. The fleet board reads `GET /pharmacy-insights`. Adoption counts use `accept_online_orders`, `self_order_kiosk`, `e_invoicing`, `loose_selling`, and `low_stock_alerts`.

## Suspend

Add `pharmacy_suspension`:

| Column | |
| --- | --- |
| `pharmacy_id` | primary key |
| `reason` | required text |
| `actor_id` | |
| `suspended_at` | |
| `lifted_at` | null while active |
| `lift_reason` | null while active |
| `lift_actor_id` | null while active |

A pharmacy is suspended when a row exists and `lifted_at` is null.

`POST /api/v1/admin/pharmacies/{id}/suspend` with `{ "reason" }`. Admin only. Reason trims to non-blank, max 500 characters. If already suspended, return the existing conflict style (`ApiProblem` 409) with detail `This pharmacy is already suspended.`

`POST /api/v1/admin/pharmacies/{id}/reinstate` with `{ "reason" }`. Admin only. Same reason rule. If not suspended, detail `This pharmacy is not suspended.`

Suspend does not write `accept_online_orders`. Reinstate does not write it. Suspend does not call `accounts.setDisabled`.

Every customer read that already branches on `acceptOnlineOrders` also treats a suspended pharmacy as not accepting online orders. Counter sale routes are untouched. Partner console profile can still save `accept_online_orders`. While suspended, the customer app still does not offer that pharmacy for online order.

Write audit `pharmacy.suspend` and `pharmacy.reinstate` with the reason.

Owner detail gains `suspended: boolean` and `suspensionReason: string | null`. The pharmacy list gains `suspended`.

## Pharmacy list

Keep `/pharmacies`. Add columns the directory payload already has or that this module adds: name, phone, status, block state, suspended, city when the directory row already includes city. Do not add a city column by joining a new source if the owner summary has no city. Filters via the query string, saved by the shell: `suspended=true`, and the existing status values the directory already returns.

Document queue is a section on `/pharmacies`, not a new route. It lists pharmacies whose application documents are missing a slot the review detail already returns. Compliance and admin (`canReview`) see it. Other roles do not. The row opens `/pharmacies/{id}`.

## Pharmacy record

Keep the current detail sections. Add:

| Section | Content | Write |
| --- | --- | --- |
| Hold | Suspended or not, reason, who, when. Suspend and Reinstate buttons for admin. | The two routes above |
| Adoption | Online orders, kiosk, e-invoicing, loose selling, low-stock alerts, read from the pharmacy row | none |
| Activity | The existing oversight snapshot for this pharmacy | none |
| Notes | Shell notes, `recordType=pharmacy` | shell |

Remove Request block, Approve block, Block, and Unblock from this screen. Leave the server block routes in place. Show block state and block history as read-only text so an owner who is already disabled is still visible.

Adoption is read-only. Sales does not toggle those flags from admin.

## Out of scope

Editing pharmacy users, invoice settings, stock, or offers. Opening partner console as the owner. A map.

## Done when

- Suspending a pharmacy makes the customer catalog path that checks `acceptOnlineOrders` exclude it even when that flag is true.
- The pharmacy row's `accept_online_orders` is unchanged after suspend and after reinstate.
- The owner account `disabled` flag is unchanged by suspend.
- Admin pharmacy detail has no block button.
- A partner console file has no diff.
- Audit contains `pharmacy.suspend` with the reason.
