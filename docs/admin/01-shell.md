# 01 Shell

status: pending

order: 1

depends: none

## Outcome

Every later module opens from the same chrome: search, a command palette, a row side panel, saved list views, internal notes, and an audit write.

## Current behavior

Home is `DashboardPage` at `/dashboard`. It loads fleet insights and shows sections from `fleetSections` in `apps/admin/src/screens/dashboard/fleetSections.ts`. Navigation is `appRoutes` in `apps/admin/src/routes/routeConfig.tsx`, filtered by `navRoutes`.

There is no command palette, no cross-record search, no saved view, no internal note, and no audit table.

## Build

### Command center

Keep `/dashboard` and the fleet sections. Add a **My queue** block above the fleet board. The block lists counts only, each count linking to a route the signed-in account is already allowed to open:

| Count | Route | Check |
| --- | --- | --- |
| Applications in review | `/reviews` | `canReview` |
| Open support cases | `/support` | `canSupport` |
| Orders | `/orders` | `canViewOrders` |
| Prescriptions waiting | `/prescriptions` | `canReviewPrescriptions` |
| Order prescriptions waiting | `/order-prescriptions` | `canReviewPrescriptions` |
| Medicine requests waiting | `/medicine-requests` | `canReviewPrescriptions` |

A count the role cannot open is omitted. Do not invent SLA numbers. Do not add customer, cashout, or suspend counts here. Later modules may add one line each. They must not redesign this page.

Fleet sections stay role-gated by `fleetSections`. Finance still sees the money section only through that function.

### Search

One field in the shell header. It calls `GET /api/v1/admin/search?q=`.

The query is trimmed. Fewer than 2 characters returns an empty result and does not hit the database.

The result is grouped. Each group is a list of `{ id, label, href }`. This module searches only records the admin app can already open:

| Group | Match | href | Included when |
| --- | --- | --- | --- |
| Pharmacies | pharmacy name or phone | `/pharmacies/{id}` | account can open the portal |
| Orders | order id | `/orders/{id}` | `canViewOrders` |
| Riders | rider phone or name | `/riders/{id}` | `canReview` |
| Leads | lead phone or email | `/leads/{id}` | `canSupport` |
| Cases | case id | `/support/cases/{id}` | `canSupport` |

Empty groups are omitted. The server applies the same role checks the admin routes use. A support account does not receive pharmacy rows they could not already list if the existing pharmacy list is admin-wide. Pharmacy list today is available to every portal account (`navRoutes` returns pharmacies for everyone). Search follows that.

Picking a hit navigates to `href`. The field does not open a second result page.

### Command palette

A dialog opened from the header and from the platform shortcut for command palette. Entries are the `navRoutes` for this account, plus the current page's heading. Choosing an entry navigates. It does not run writes.

### Side panel

A list page may open the selected row in a panel without leaving the list. This module supplies the panel shell (title, close, body). It does not convert every existing list. Orders and pharmacies are the first two lists. The row click still goes to the detail route. A preview control opens the panel and loads the same detail endpoint the detail page already uses.

### Saved views

Persist on this browser, keyed by account id and path. A view stores the path's query string. The list page gains Save view and a menu of saved views for that path. No server table.

Apply this on `/orders`, `/pharmacies`, `/reviews`, and `/riders` only. Other lists keep their current filters.

### Notes

`POST /api/v1/admin/notes` with `recordType`, `recordId`, and `body`. `GET /api/v1/admin/notes?recordType=&recordId=` returns newest first.

`recordType` for this module: `pharmacy`, `order`, `rider`, `lead`, `support_case`.

Body is required, trimmed, max 2000 characters. Notes are internal. No customer, rider, or pharmacy API returns them.

The detail pages for those five types show a Notes section: the list, a text area, and Save. The author sees their account id. Do not add mentions.

### Audit

Table `admin_audit` in the pharmacy server primary database, owned by a small type in `pharmacy_server_identity` next to the other platform writes. Columns: `id`, `actor_id`, `action`, `record_type`, `record_id`, `reason`, `created_at`.

`action`, `record_type`, and `record_id` are required. `reason` is null except when the acting module says it is required.

Expose `GET /api/v1/admin/audit` to admin only (`canManageUsers`). Query params: `recordType`, `recordId`, `actorId`. Page with the server's existing `PageQuery`.

This module writes no audit rows. It only creates the table and the read route. Later modules call the writer.

The Users page links to `/audit`. The page is a table: time, actor, action, record type, record id, reason.

## Out of scope

Watchlists, bulk actions, keyboard approve and reject, announcements, and feature flags. Those are not in this module.

## Done when

- Dashboard still renders the fleet board for an admin and hides money for a role `fleetSections` excludes.
- Search returns no pharmacy row to a query of one character, and a pharmacy hit opens `/pharmacies/{id}`.
- A note saved on a pharmacy is returned by the notes GET and is absent from the owner-directory JSON.
- `/audit` is absent from `navRoutes` for a compliance account.
- `apps/partnerconsole` has no diff.
- Admin format, lint, typecheck, unit, and build pass. Pharmacy server format, unit, and the identity test that covers audit and search pass.
