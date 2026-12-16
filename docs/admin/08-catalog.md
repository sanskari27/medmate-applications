# 08 Catalog

status: pending

order: 8

depends: 01-shell

## Outcome

Catalog editing stays. A product can be hidden from the customer catalog. App sections the customer app reads are only the published ones. Opening-stock sheets gain a status the admin sets.

## Current behavior

`/catalog`, `/catalog/drugs/...`, and `/catalog/fmcg/...` are behind `canManageCatalog` (admin, sales). `/app-sections` uses `/api/v1/app-sections`. `AppSectionStore` has no published flag. `GET /api/v1/customer/app-sections` returns the sections that were saved. `/inventory-prep` and `/inventory-prep/:listId` are behind `canPrepareInventory`. Prep sheets already save and export CSV.

Customer catalog reads products that stock and catalog already expose. This module does not document a new product table.

## Takedown

Add `hidden_from_customer` on the catalog product the customer catalog already queries, default false. If drugs and FMCG are two tables, add the column to both.

`POST /api/v1/admin/catalog/{kind}/{productId}/hide` and `.../show`. `kind` is `drug` or `fmcg`. `canManageCatalog`. Hide body `{ "reason" }`, reason required, max 500. Show body `{ "reason" }`, same rule.

`GET /api/v1/customer/catalog` and `GET /api/v1/customer/catalog/{productId}` omit hidden products. Pharmacy shelf and cart lines that already resolve a product id omit a hidden product the same way they omit a missing one. Do not delete the product. Do not change partner inventory rows.

Audit `catalog.hide` and `catalog.show` with the reason.

The catalog editor shows Hidden or Visible and the two actions. The list can filter `hidden=true` through the query string.

## App sections

Add `published boolean not null default false` on the app section table. The migration sets `published = true` on every existing row before the default applies to new rows, so today's customer home does not go blank.

Staff `GET /api/v1/app-sections` returns drafts and published, with `published` on each section.

`POST /api/v1/admin/app-sections/{id}/publish` and `.../unpublish`. No reason. `canManageCatalog`. Publish sets the flag true. Unpublish sets it false. Saving a section does not change the flag. A new section is inserted unpublished.

`GET /api/v1/customer/app-sections` returns published sections only, in the existing position order.

The app sections page shows a Published or Draft label and Publish or Unpublish. The editor form stays the current fields.

Audit `app_section.publish` and `app_section.unpublish` with a null reason.

## Opening stock

On the prep list, add a status the prep module stores: `draft`, `sent`, `acknowledged`. Existing rows migrate to `draft`.

The sheet page gets three actions that only set that status, for `canPrepareInventory`: Mark sent, Mark acknowledged. Acknowledged is allowed only from `sent`. Sent is allowed only from `draft`. Any other move is 409, detail `This sheet cannot move to that status.`

CSV export stays as it is and does not change status.

This status is admin-only. Partner console does not read it.

## Out of scope

Editing a pharmacy's stock or rack from admin. A preview that renders the customer app.

## Done when

- A hidden product is absent from `GET /api/v1/customer/catalog/{productId}` and still opens in the admin editor.
- A new app section is absent from the customer app sections GET until publish.
- An existing section is still on that GET immediately after migration.
- A `draft` sheet cannot be marked acknowledged.
- `apps/partnerconsole` has no diff.
