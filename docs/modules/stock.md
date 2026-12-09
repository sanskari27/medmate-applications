# Module: Stock

Evidence date: 2026-12-08. Behavior below is what the code does. Confidence is High unless a row says otherwise.

## 1. Overview

A pharmacy records a supplier invoice, and the same action puts those packs on the shelf. Staff can send packs back to the supplier, see what is on hand, set a reorder level, put a product on one or two racks, and publish an online MRP and selling price. The same stock rows are what the counter, the online invoice, the customer app, and prescription review later draw down or display.

The module is `in.medmate:pharmacy_server_stock` (`apps/pharmacy_server/pharmacy_server_stock`). It is Java 21 and Spring Boot 3.5.6 (`apps/pharmacy_server/pom.xml:9-10`, `apps/pharmacy_server/pom.xml:52`). HTTP is a thin controller over `StockService`. Rules live in plain types (`PurchaseRules`, `InventoryRules`, `RackRules`). Persistence is `JdbcClient` in `StockStore`. There is no JPA, no in-memory stock store, no cache, no queue, and no scheduler. The medicine master is read from the catalog module's own datasource. Distributor balances are written through `DistributorStore`.

No `CODEOWNERS` file exists in the repo. Git history for `apps/pharmacy_server/pharmacy_server_stock` is five commits, all authored by Sanskar (sanskar.i274@gmail.com). The latest is `a263705` on 2026-11-28. That is authorship, not a team assignment. Confidence: authorship High, named owner Medium.

Maturity: 16 main Java files (3,228 lines) and 6 test classes (813 lines), plus `PurchaseIT` in the app module. `TODO` / `FIXME` / `HACK` in this module: 0. The controller, service, and JDBC beans are registered only on profiles `local`, `prod`, and `identity-it`.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound HTTP is `StockController`, 15 mappings, all present in the route appendix of `docs/modules/_module-inventory.md`. No appendix row is missing, and the controller has no extra route.

Other modules call stock types in-process, or read the stock tables with their own SQL.

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Pharmacy staff clients | HTTP `/pharmacy/purchases`, `/pharmacy/inventory`, `/pharmacy/racks`, `/pharmacy/medicines` | Purchases, returns, shelf, racks, online price, medicine lookup | `stock/web/StockController.java:31-130` |
| Inbound | billing | `CounterStock` | Lock the pharmacy, list batches, decrement on a counter bill and an online invoice, increment on a sale return | `billing/web/BillService.java:47-61`, `OnlineInvoiceService.java:49-83`, `SaleService.java:107-134` |
| Inbound | offers | `InventoryNames` | Offer item counts and "does this product exist in this pharmacy" | `offers/web/OfferService.java:106-115` |
| Inbound | customer | `StockStore` | Product ids with any unexpired stock; per-pharmacy online listings for the shelf; per-pharmacy online prices on a product | `customer/web/CustomerCatalogService.java:66-87`, `customer/web/CustomerCatalogService.java:166`, `customer/web/PharmacyShelfService.java:117-124` |
| Inbound | cart | `StockStore.onlineListings` | Nearby pharmacies' online price and available qty for cart lines | `cart/web/CartService.java:540-555` |
| Inbound | prescriptions | `StockStore.availableProductIds` | Staff medicine search and "stocked at a pharmacy" checks for uploads and medicine requests | `prescriptions/web/PrescriptionService.java:183-227`, `requests/web/MedicineRequestService.java:188-220` |
| Inbound | reports | SQL on `purchase`, `purchase_return`, `purchase_line`, `purchase_return_line`, `inventory_product`, `inventory_batch` | Report books | `reports/store/ReportStore.java:54-110` |
| Inbound | oversight | SQL on `inventory_product` and `rack` | Product counts, prescription counts, used racks, empty racks | `oversight/store/InsightStore.java:166-189` |
| Inbound | distributors | SQL union of `purchase` and `purchase_return` into the distributor ledger when no matching `distributor_transaction` exists | Ledger rows for purchases that were not posted as transactions | `distributors/store/DistributorStore.java:156-191` |
| Outbound | identity | `Current.require`, `Access.pharmacy`, servlet filters | Caller and permission | `StockService.java:821-836`, `IdentityConfiguration.java:90-127` |
| Outbound | shared | `ApiProblem`, `PageQuery`, `DayRange` | Errors, paging, date range | `StockController.java:41-47`, `StockService.java:846-847` |
| Outbound | distributors | `DistributorStore` function calls | Lock pharmacy, load distributor, reject inactive or hidden distributors, post `purchase` / `return` ledger rows, read outstanding | `StockService.java:181-212`, `StockService.java:366-376` |
| Outbound | catalog | `CatalogStore` through `StoreMedicineCatalog` | Search and id lookup on the catalog database | `StoreMedicineCatalog.java:22-68`, `CatalogConfiguration.java:34-48` |
| Outbound | Postgres (primary) | JDBC | Tables in section 6 | `StockStore.java:21-28` |
| Outbound | Postgres (catalog) | Separate `DataSource` and `DataSourceTransactionManager` | Drug and FMCG rows. A catalog failure does not roll back with the primary transaction manager | `JdbcCatalogStore.java:136-138` |

No Kafka, cache, or `@Scheduled` job was found in this module.

```mermaid
flowchart LR
  staff[Pharmacy staff HTTP] --> controller[StockController]
  controller --> service[StockService]
  service --> rules[PurchaseRules InventoryRules RackRules]
  service --> store[StockStore]
  service --> dist[DistributorStore]
  service --> meds[MedicineCatalog]
  meds --> catdb[(Catalog database)]
  store --> pg[(Primary Postgres)]
  dist --> pg
  billing[billing CounterStock] --> store
  offers[offers InventoryNames] --> store
  shop[customer and cart] --> store
  rx[prescriptions] --> store
  readers[reports oversight distributors SQL] --> pg
```

## 3. What It Contains

| Path | Purpose |
| --- | --- |
| `pom.xml` | Depends on shared, identity, distributors, catalog, web, jdbc. Test starter is test-scoped |
| `stock/web/StockController.java` | 15 HTTP mappings. Profile `local`, `prod`, `identity-it` |
| `stock/web/StockService.java` | Auth, transactions, catalog calls, response assembly |
| `stock/web/StockViews.java` | Response records |
| `stock/PurchaseRules.java` | Purchase, return, reorder, search-limit, and id-list checks. Permission constants |
| `stock/InventoryRules.java` | Filter, expiry window, online price, and unused classifiers |
| `stock/RackRules.java` | Rack code, location patch, bulk ids |
| `stock/MedicineCatalog.java` | Search and lookup interface |
| `stock/StoreMedicineCatalog.java` | Catalog adapter. Profile `local`, `prod` |
| `stock/FakeMedicineCatalog.java` | Fixed lookup for profile `identity-it` |
| `stock/CatalogUnavailable.java` | Runtime exception when catalog JDBC fails |
| `stock/CounterStock.java` | Port billing uses to lock, list, decrement, and increment batches |
| `stock/JdbcCounterStock.java` | JDBC implementation of that port |
| `stock/InventoryNames.java` | Port offers uses for product id and name |
| `stock/JdbcInventoryNames.java` | JDBC implementation of that port |
| `stock/store/StockStore.java` | All primary-database SQL. Class, not an interface. No memory twin |
| `db/migration/V10__stock.sql` | Purchase, return, product, batch tables and two indexes |
| `db/migration/V13__racks.sql` | `rack` table and `rack` / `rack_alt` columns |
| `db/migration/V14__batch_gst_and_prescription.sql` | Nullable batch GST and nullable `prescription_required`, plus a backfill |
| `db/migration/V34__online_price.sql` | `online_mrp` and `online_price` with a paired check |
| `src/test/...` | Six unit tests. Full-process coverage is `pharmacy_server_app/.../stock/PurchaseIT.java` |

There is no `@Configuration`, `@Value`, `@Scheduled`, listener, or feature flag inside the module. Profile is the switch: `StockController`, `StockService`, `StockStore`, `JdbcCounterStock`, and `JdbcInventoryNames` use `@Profile({"local", "prod", "identity-it"})`. `StoreMedicineCatalog` is `local` or `prod`. `FakeMedicineCatalog` is `identity-it` only.

The module reads no environment variable itself. On `local` and `prod` the process enables Flyway and a primary datasource, and the catalog module opens `medmate.catalog.*` (`application-local.yml:4-9`, `application-local.yml:27-30`, `application-prod.yml:7-12`). Secret values in those files are not copied here.

`billing` also creates indexes `purchase_return_recorded` and `inventory_product_name` (`pharmacy_server_billing/.../V18__list_pages.sql:5-7`).

## 4. Interfaces: Requests and Responses

### Shared authentication

On `local`, `prod`, and `identity-it`, `IdentityConfiguration` requires an authenticated session for every path that is not in its permit list. Stock paths are not in that list (`IdentityConfiguration.java:97-115`). CSRF is disabled. Session policy is stateless.

`JwtFilter` (`JwtFilter.java:32-81`):

- No `Authorization` header: the filter continues, and the chain returns 401 `Sign in is required`.
- `Authorization: Bearer <token>`. A token that does not parse, a missing account, or a disabled account: 401 `Session was not accepted`.
- Staff of a restricted pharmacy: 401 `This pharmacy is restricted.`
- A valid account is stored as `AccountAuthentication`.

`PharmacyGateFilter` (`PharmacyGateFilter.java:27-33`): a pharmacy account whose verification status is not approved gets 403 `Pharmacy is not approved`. Stock paths are not in the gate allow-list.

`Current.require` (`Current.java:12-16`): if the principal is not an `AccountPrincipal`, 401 `Sign in is required`.

`Access.pharmacy` (`Access.java:30-48`), called from `StockService.allowed`: the account must be type `PHARMACY`, not disabled, verification `APPROVED`, and the account's pharmacy id must be the target. `OWNER` passes every key. `STAFF` must hold the key. Admin, customer, and rider accounts fail this check and get the action's 403 detail.

On any other profile, `OpenSecurityConfig` permits every request (`OpenSecurityConfig.java:12-19`) and the stock beans are not created, so these routes are absent. Confidence High.

Optional header `X-Request-Id` is copied into the error body when it matches `^[A-Za-z0-9._-]{1,64}$`. Otherwise the shared code generates an id (`RequestIds.java:7-18`, `ProblemResponses.java:32-38`).

### Shared error body

`ApiProblem` becomes `ProblemDetail`: `title`, HTTP status, `detail` (the exception message), and `requestId` (`ApiExceptionHandler.java:17-22`). Filter and entry-point bodies from `ProblemResponses.write` are `type` `about:blank`, `title`, `status`, `detail`, `requestId` (`ProblemResponses.java:21-28`).

Unhandled exceptions, including a database check or numeric overflow that this module does not catch, become 500 title `Unexpected error`, detail `Unexpected error`, and the stack is logged (`ApiExceptionHandler.java:34-44`).

Malformed JSON is an `ErrorResponse`. The handler rethrows it (`ApiExceptionHandler.java:36-37`). MVC problem details are enabled (`application.yml:21-23`). The exact body text is not set in this module.

There is no idempotency key, rate limit, or API version prefix on these routes. Paging uses `PageQuery`: omitted `page` is 1, omitted `size` is 25, size above 100 or a non-integer or a value below 1 is 400 `Page is not valid` (`PageQuery.java:8-22`). Offset is `(page - 1) * size`.

Money fields on purchase and inventory views are strings with two decimal places, half-up (`StockService.java:814-818`). `null` money stays JSON null. Search and validate MRP fields are `BigDecimal` on the record (`StockViews.java:84-97`). No Jackson date customizer exists under `src/main`. Stock tests do not assert the `recordedAt` string. Examples below use the record names and synthetic values.

### GET `/pharmacy/purchases`

Auth: `purchases:read`. 403 detail `Purchases cannot be read`.

Query: `productId` optional exact line product id; `q` optional contains match; `from` and `to` optional `YYYY-MM-DD`; `distributorId` optional exact distributor code; `page` and `size` optional as above. `from` after `to` is 400 `The date range is not valid.` (`DayRange.java:13-18`).

`q` is trimmed, lowercased, and matched with `LIKE` on purchase or return code, invoice number, and distributor name (`StockStore.java:844-877`). `productId` keeps only documents that have that product on a line. Purchases are filtered on `invoice_date`. Returns are filtered on `recorded_at` converted to `Asia/Kolkata` (`StockStore.java:842-872`).

Success 200 `PurchaseList`: `purchases` (list of `DocumentView`), `stats`, `page`, `size`, `total`. `stats` is for the current Asia/Kolkata month and is the same on every page (`StockService.java:667-680`, `StockControllerTest` `purchaseStatsStayWithThePage`).

`DocumentView`: `id`, `type` (`purchase` or `return`), `purchaseId` (null on a purchase, parent code on a return), `distributorId` (the distributor code), `distributorName`, `invoiceNo`, `invoiceDate`, `recordedAt`, `taxable`, `gst`, `total`, `ledgerAmount` (int rupees), `units`, `lines`.

`LineView`: `position`, `productId`, `name`, `batchNo`, `expiry`, `qty`, `freeQty`, `rate`, `mrp`, `gst`, `amount`, `returnedQty`, `returnedFree`, `onHand`. On a purchase line the last three are prior returns and current batch qty. On a return line they are written as 0 (`StockService.java:528-542`).

`StatsView`: `purchasesThisMonth`, `purchaseCount`, `outstanding`, `returnsThisMonth`, `returnCount`. `outstanding` is every distributor's opening balance plus purchase transactions minus other transaction types, clamped to a 32-bit int (`DistributorStore.java:94-109`, `StockService.java:672-678`).

Sort: `recorded_at` descending, then id descending.

Example: `GET /pharmacy/purchases?page=1&size=25&q=inv-1&from=2026-11-01` → 200 `{ "purchases": [], "stats": { "purchasesThisMonth": 0, "purchaseCount": 0, "outstanding": 0, "returnsThisMonth": 0, "returnCount": 0 }, "page": 1, "size": 25, "total": 0 }`.

### GET `/pharmacy/purchases/{id}`

Auth: `purchases:read`. Same 403.

Path `id`: purchase code or return code (`PUR-001`, `RET-001`).

Success 200 `PurchaseOne`: `{ "purchase": DocumentView }`.

404 `Purchase was not found` when the id is absent for this pharmacy, including another pharmacy's code (`PurchaseIT` asserts that). A return whose parent purchase row is missing is skipped and then hits the same 404 (`StockService.java:502-508`, `StockService.java:460-466`).

This handler loads every purchase, line, return, return line, and batch for the pharmacy, then searches in memory (`StockService.java:421-436`, `StockService.java:460-466`).

Example: `GET /pharmacy/purchases/PUR-001` → 200 with `purchase.type` `purchase` and `purchase.id` `PUR-001`.

### POST `/pharmacy/purchases`

Auth: `purchases:create`. 403 `Purchases cannot be created`.

Body object:

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `distributorId` | string | yes | Trimmed, non-empty. Must be an existing distributor code for this pharmacy, `active`, and `showInPurchases` |
| `invoiceNo` | string | yes | Trimmed, length 1 to 40. Unique per pharmacy and distributor code |
| `invoiceDate` | string | yes | ISO local date, not after today in `Asia/Kolkata`. No earliest date |
| `lines` | array | yes | 1 to 200 objects |

Each line:

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `productId` | string | yes | Trimmed, length 1 to 80. Must resolve to one catalog product |
| `batchNo` | string | yes | Trimmed, length 1 to 40 |
| `expiry` | string | yes | `YYYY-MM` |
| `qty` | integer | yes | ≥ 0, fits in a Java `int` |
| `freeQty` | integer | yes | ≥ 0. `qty` and `freeQty` cannot both be 0 |
| `rate` | number | yes | ≥ 0, at most 2 decimal places |
| `mrp` | number | yes | ≥ 0, at most 2 decimal places |
| `gst` | integer | yes | 0, 5, 12, or 18 |

Same `productId` and `batchNo` on two lines merge when expiry, rate, MRP, and GST match. Otherwise 400 `Batch details do not match`.

Success 201 `PurchaseOne`. `id` is the next `PUR-` code (`PUR-001` through `PUR-999`, then `PUR-1000`).

400 details from `PurchaseRules.prepare` and `StockService.create`: `Distributor is required`, `Invoice number is required`, `Invoice date is not valid`, `Invoice date is in the future`, `Add at least one line`, `A purchase can have at most 200 lines`, `Product is required`, `Batch number is required`, `Expiry is not valid`, `Quantity must be a whole number`, `Add at least one unit`, `Rate is not valid`, `MRP is not valid`, `GST percent is not recognised`, `Bill total is too large`, `Batch details do not match`, `Distributor cannot be used for purchases`, `Invoice number is already used`, `Product was not found`, `Product id is ambiguous`.

404 `Pharmacy was not found` when the pharmacy row cannot be locked. 404 `Distributor was not found`. 503 `Medicine catalog is unavailable` when catalog JDBC throws `DataAccessException`.

Example:

```json
POST /pharmacy/purchases
{ "distributorId": "DST-001", "invoiceNo": "INV-1", "invoiceDate": "2026-12-08",
  "lines": [{ "productId": "DR100", "batchNo": "B1", "expiry": "2027-06", "qty": 2, "freeQty": 0, "rate": 10.50, "mrp": 18, "gst": 0 }] }
```

201 body includes `purchase.id` `PUR-001`, `purchase.ledgerAmount` 21, and the line's `onHand` after the insert. `PurchaseIT` asserts the 21 and the batch qty 2 against the identity-it catalog stand-in.

### POST `/pharmacy/purchases/{id}/returns`

Auth: `purchases:return`. 403 `Purchases cannot be returned`.

Path `id`: an existing purchase code for this pharmacy.

Body: `{ "lines": [ { "position": <int>, "qty": <int>, "freeQty": <int> } ] }`. `lines` must be an array. Each position may appear once. A line with qty 0 and freeQty 0 is skipped. At least one positive line is required. Returned qty and free qty cannot exceed the quantity still left on that purchase line, and the sum per batch cannot exceed current on-hand qty.

Success 201 `PurchaseOne` with `type` `return` and the next `RET-` code.

400: `Return at least one unit`, `Return line was not found`, `Return line is repeated`, `Quantity must be a whole number`, `Return is more than the quantity received`, `Return is more than the batch`, `Bill total is too large`.

404: `Pharmacy was not found`, `Purchase was not found`.

The check and the `UPDATE ... WHERE qty >= :units` both run inside one transaction after `SELECT ... FOR UPDATE` on the pharmacy row (`StockService.java:217-257`, `DistributorStore.java:72-77`).

### GET `/pharmacy/inventory`

Auth: `inventory:read`, or `billing:read`, or `offers:read` (`StockService.java:839-843`). 403 `Inventory cannot be read` when none of those keys pass. `inventory:update` alone is rejected (`StockControllerTest` `readIsRequiredToListInventory`).

Query: `page`, `size`, `q`, `filter`. `filter` omitted or blank means `all`. Allowed: `all`, `low`, `out`, `expiring`, `expired`. Anything else is 400 `Filter is not valid`.

`q` matches name, composition, marketer, product id, rack, alternate rack, and batch number (`StockStore.java:883-898`). Sort: exact lowercased product id first, then name, then product id (`StockStore.java:781`).

Success 200 `InventoryList`: `products` (`ProductView`), `summary`, `page`, `size`, `total`.

`ProductView`: `productId`, `name`, `marketer`, `composition`, `form`, `pack`, `type`, `reorderLevel`, `rack`, `rackAlt`, `prescriptionRequired` (boolean or null), `onlineMrp`, `onlinePrice`, `batches`.

`BatchView`: `batchNo`, `expiry`, `qty`, `rate`, `mrp`, `gst` (integer or null).

`InventorySummary`: `skuCount`, `unitCount`, `cost`, `retail`, `lowCount`, `outCount`, `expiringCount`, `expiringCost`. Summary ignores `q` and `filter`. It covers the whole pharmacy (`StockService.java:119-130`).

`low` keeps products whose summed positive qty is less than or equal to `reorderLevel`, which includes zero. `out` keeps summed qty 0. `expiring` and `expired` use the SQL flags in the quote in section 5. The window is the current Asia/Kolkata month through four months ahead (`InventoryRules.java:85-87`).

Products whose `prescriptionRequired` is null are looked up in the catalog and updated before the response is built. A catalog failure on this read is ignored (`StockService.java:716-724`).

Example: `GET /pharmacy/inventory?filter=out&page=1&size=25` → 200 with `summary.outCount` and `total` from the store. A caller with only `billing:read` receives the full product rows, including batch rate and MRP (`StockService.java:114-133`).

### GET `/pharmacy/inventory/{productId}`

Auth: `inventory:read` only. `billing:read` is not accepted here. 403 `Inventory cannot be read`.

Success 200 `InventoryOne`: `{ "product": ProductView }`. 404 `Product was not found`.

This path does not backfill `prescriptionRequired`. It loads every batch for the pharmacy and keeps the matching product (`StockService.java:731-738`).

### PATCH `/pharmacy/inventory/{productId}`

Auth: `inventory:update`. 403 `Inventory cannot be updated`.

Body: `{ "reorderLevel": <int> }`. The value must be an integral number ≥ 0. 400 `Reorder level must be zero or more`. No upper bound other than a Java `int`.

Success 200 `InventoryOne`. 404 `Product was not found` when the update changes 0 rows.

### PUT `/pharmacy/inventory/{productId}/online-price`

Auth: `inventory:update`. 403 `Inventory cannot be updated`.

Body fields `onlineMrp` and `onlinePrice`. Each may be a JSON number or a numeric string. Both are required, ≥ 0, at most 2 decimal places, at most 10 digits before the decimal, and `onlinePrice` ≤ `onlineMrp` (`InventoryRules.java:24-39`, `InventoryRules.java:134-151`).

400: `Online MRP is required` (body missing or not an object), `Online MRP is not valid`, `Online price is not valid`, `Online price cannot exceed online MRP`.

Success 200 `InventoryOne` with both prices as two-decimal strings. 404 `Product was not found`.

Example: body `{ "onlineMrp": "120.00", "onlinePrice": "99.00" }` → 200 `product.onlineMrp` `120.00`, `product.onlinePrice` `99.00`.

### DELETE `/pharmacy/inventory/{productId}/online-price`

Auth: `inventory:update`. No body.

Success 200 `InventoryOne` with `onlineMrp` and `onlinePrice` null. 404 `Product was not found`.

### GET `/pharmacy/racks`

Auth: `racks:read`. 403 `Racks cannot be read`.

Success 200 `RackList`: `racks` (codes, ordered) and `products` (every product, with batches). No paging. Prescription flags are backfilled the same way as the inventory list (`StockService.java:683-693`, `StockService.java:870-871`).

### POST `/pharmacy/racks`

Auth: `racks:create`. 403 `Racks cannot be created`.

Body: `{ "rack": "<text>" }`. The value is trimmed and uppercased. Blank is 400 `Rack code is required`. A code already in `rack` for this pharmacy is 409 `That rack already exists`. There is no maximum length in Java. The column is `TEXT` with `length(code) > 0`.

Success 201 `RackList` for the whole pharmacy.

`a3-12` is stored as `A3-12` (`RackRulesTest`).

### PATCH `/pharmacy/inventory/{productId}/location`

Auth: `racks:update`. 403 `Racks cannot be updated`.

Body object may include `rack`, `rackAlt`, both, or neither. A present field must be text or JSON null. Non-text is 400 `Rack code is required`. A missing field keeps the current value. Text is trimmed and uppercased. Blank or null clears that slot to SQL null (`RackRules.java:70-90`, `RackRulesTest`).

The code is not checked against the `rack` table.

Success 200 `InventoryOne`. 404 `Product was not found`. An empty object `{}` updates the row with the current values and returns 200.

Example: product rack null and alt `C2`, body `{ "rack": "a1" }` → 200 `rack` `A1`, `rackAlt` `C2`.

### POST `/pharmacy/inventory/location/bulk`

Auth: `racks:update`. 403 `Racks cannot be updated`.

Body: `ids` (array of strings) and `rack` (text). Duplicate ids are dropped. Empty, non-text, or blank ids: 400 `Product is required`. More than 200 ids: 400 `A location can be set on at most 200 products`. Rack rules match create.

Each product's primary rack is replaced. `rackAlt` is kept (`RackRules.java:93-95`). One missing product aborts the transaction.

Success 200 `RackList`. 404 `Product was not found`.

### GET `/pharmacy/medicines/search`

Auth: `purchases:create`. 403 `Purchases cannot be created`. `purchases:read` is rejected (`StockControllerTest` `createIsRequiredToSearchAndValidate`).

Query: `q` required after trim, length 2 to 80. `limit` optional. Blank limit means 20. A value below 1 or not an integer is 400 `limit must be a whole number`. Values above 50 become 50 (`PurchaseRules.java:251-263`). Bad `q` is 400 `q must be 2 to 80 characters`.

Success 200 `{ "medicines": [ { "productId", "name", "marketer", "pack", "mrp" } ] }`. The catalog search returns up to `limit` drugs and up to `limit` FMCG rows (`JdbcCatalogStore.java:149-156`). This module concatenates both (`StoreMedicineCatalog.java:26-41`), so the array can hold `2 * limit` hits. 503 when catalog JDBC fails.

`identity-it` ignores the query and returns one fixed hit (`FakeMedicineCatalog.java:17-18`).

### POST `/pharmacy/medicines/validate`

Auth: `purchases:create`. Same 403.

Body: `{ "ids": [ "<string>", ... ] }`. After trim, blanks and duplicates are dropped. Each remaining id must be 1 to 80 characters. The kept list must be 1 to 200. Otherwise 400 `Send 1 to 200 product ids`.

Success 200 `{ "products": [ SnapshotView ], "missing": [ ids ], "ambiguous": [ ids ] }`. `SnapshotView` is `productId`, `name`, `marketer`, `composition`, `form`, `pack`, `type`, `mrp`. An id found as both a drug and an FMCG item is listed in `ambiguous` and is not copied into `products` (`StoreMedicineCatalog.java:54-64`). FMCG snapshots set prescription required to false (`StoreMedicineCatalog.java:84-94`). This call does not write stock. 503 on catalog JDBC failure.

### In-process API

`CounterStock` (`CounterStock.java:7-27`), bean `JdbcCounterStock` on the same three profiles:

- `lockPharmacy`: `SELECT id FROM pharmacy WHERE id = :id FOR UPDATE`. False when the row is absent.
- `batches`: one row per product-batch, with name, composition, prescription flag, expiry, qty, MRP, GST. Products with no batches are omitted (`JdbcCounterStock.java:28-50`).
- `decrement`: true only when `qty` was at least the requested units and one row changed.
- `increment`: true only when the batch row exists. It does not insert a missing batch.

`InventoryNames`: `list` returns every product id and name. `contains` is true when that product row exists. A null product id is false (`JdbcInventoryNames.java:21-31`).

`StockStore` methods other modules call directly:

- `availableProductIds(currentMonth)`: distinct `product_id` from `inventory_batch` where `qty > 0` and (`expiry` is `''` or `expiry >= currentMonth`). No `pharmacy_id` predicate (`StockStore.java:78-88`).
- `pharmacyListings(pharmacyId, currentMonth)`: products at that pharmacy with both online prices set, summed qty of unexpired or blank-expiry batches with qty > 0 (`StockStore.java:494-517`).
- `onlineListings(pharmacyIds, productIds, currentMonth)`: the same filter for a set of pharmacies and product ids (`StockStore.java:520-549`).

Callers pass `YearMonth.now` in `Asia/Kolkata` (`CustomerCatalogService.java:38`, `CartService.java:45`, `PrescriptionService.java:45`).

## 5. Business Rules and Validations

The live inventory list uses SQL. `InventoryRules.low`, `out`, `pricedLow`, `units`, `cost`, `retail`, `expiring`, and `expiringCost` are not called from `StockService`. They disagree with the SQL `low` filter. The SQL filter is:

```923:930:apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/store/StockStore.java
    static String inventoryMatch() {
        return """
                WHERE :filter = 'all'
                   OR (:filter = 'low' AND units <= reorder_level)
                   OR (:filter = 'out' AND units = 0)
                   OR (:filter = 'expiring' AND expiring)
                   OR (:filter = 'expired' AND expired)
                """;
    }
```

`InventoryRules.low` is `units > 0 && units <= reorderLevel` (`InventoryRules.java:59-61`).

| ID | Rule | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-STOCK-001 | Caller is an approved, enabled pharmacy account for that pharmacy. Owner skips keys. Staff needs the key | authorization | `Access.java:30-48`, `StockService.java:821-836` | 403 with the action detail |
| BR-STOCK-002 | An unapproved pharmacy account is stopped before the controller | authorization | `PharmacyGateFilter.java:27-33` | 403 `Pharmacy is not approved` |
| BR-STOCK-003 | Purchase list and detail require `purchases:read` | authorization | `StockService.java:56`, `StockService.java:80` | 403 `Purchases cannot be read` |
| BR-STOCK-004 | Create, medicine search, and validate require `purchases:create` | authorization | `StockService.java:142`, `StockService.java:160`, `StockService.java:175` | 403 `Purchases cannot be created` |
| BR-STOCK-005 | A purchase return requires `purchases:return` | authorization | `StockService.java:219` | 403 `Purchases cannot be returned` |
| BR-STOCK-006 | Inventory detail requires `inventory:read`. The list also allows `billing:read` and `offers:read` | authorization | `StockService.java:137`, `StockService.java:839-843` | 403 `Inventory cannot be read` |
| BR-STOCK-007 | Reorder and online price require `inventory:update` | authorization | `StockService.java:267`, `StockService.java:280`, `StockService.java:293` | 403 `Inventory cannot be updated` |
| BR-STOCK-008 | Rack list requires `racks:read`, create requires `racks:create`, location requires `racks:update` | authorization | `StockService.java:301`, `StockService.java:307`, `StockService.java:321`, `StockService.java:337` | 403 `Racks cannot be read` / `created` / `updated` |
| BR-STOCK-009 | A purchase needs a distributor id, an invoice number of 1 to 40 characters, an invoice date on or before today in Asia/Kolkata, and 1 to 200 lines | validation | `PurchaseRules.java:91-122` | 400, see section 4 |
| BR-STOCK-010 | A line needs a product id ≤ 80, a batch ≤ 40, expiry `YYYY-MM`, whole qty and free qty ≥ 0 with at least one unit, rate and MRP ≥ 0 with at most 2 decimals, GST in 0, 5, 12, 18 | validation | `PurchaseRules.java:319-359`. DB checks match GST and non-negative money and qty | 400, or 500 if a value passes Java and fails `numeric(12,2)` |
| BR-STOCK-011 | Two lines with the same product and batch merge when expiry, rate, MRP, and GST match | validation | `PurchaseRules.java:266-300` | 400 `Batch details do not match`, or `Quantity must be a whole number` on overflow |
| BR-STOCK-012 | Taxable amount is rate times paid qty, half-up to 2 decimals. GST is that amount times the percent, half-up to 2 decimals. Free qty is not taxed. The ledger amount is the sum, half-up to whole rupees | calculation | `PurchaseRules.java:66-85`. Test: rate 10.50, qty 1, free 1, GST 0 → ledger 11. Rate 10.50, qty 1, GST 18 → GST 1.89 and ledger 12 | 400 `Bill total is too large` on overflow |
| BR-STOCK-013 | The distributor must exist, be active, and be shown on purchases. The invoice number is unique for that pharmacy and distributor | constraint | `StockService.java:184-190`. Unique key `V10__stock.sql:10` | 404 missing distributor, 400 inactive or duplicate invoice |
| BR-STOCK-014 | On-hand qty increases by paid qty plus free qty. A later purchase of the same batch adds qty and replaces expiry, rate, MRP, and GST | state transition | `StockStore.java:383-393` | Insert is inside the purchase transaction |
| BR-STOCK-015 | A distributor transaction is inserted only when the rounded rupee amount is at least 1. Type `purchase` increases outstanding. Type `return` decreases it | calculation | `StockService.java:211-212`, `StockService.java:259-260`, `DistributorRules.java:78-83` | Amount 0 is stored on the document and posts no transaction |
| BR-STOCK-016 | A new product row starts at reorder level 20. A later purchase refreshes name, marketer, composition, form, pack, type, and prescription flag, and leaves reorder, racks, and online prices | default | `StockStore.java:345-356` literal `20` | Conflict update listed in the SQL |
| BR-STOCK-017 | A return position may appear once, must exist on the purchase, and cannot exceed remaining received qty or current batch qty. Stock falls by qty plus free qty | state transition | `PurchaseRules.java:156-194`, `StockStore.java:420-430` | 400 as in section 4. A lost race that updates 0 rows is also `Return is more than the batch`, and the transaction rolls back |
| BR-STOCK-018 | Document codes are `PUR-`, `RET-`, and `TXN-` plus the max existing positive suffix plus one. Numbers under 1000 are three digits. `TXN-` is shared with distributor payments | default | `DistributorRules.java:25-44`, `DistributorRules.java:378-384`, `StockService.java:193`, `StockService.java:247`, `StockService.java:374` | Next code is chosen while the pharmacy row is locked |
| BR-STOCK-019 | Purchase pages default to page 1 and size 25, maximum size 100. Text search is case-insensitive contains. Product and distributor filters are exact. Purchase dates use the invoice date. Return dates use the recorded instant in Asia/Kolkata | validation | `PageQuery.java:9-22`, `StockStore.java:826-878` | 400 `Page is not valid` or `The date range is not valid.` |
| BR-STOCK-020 | Inventory filter `low` is units ≤ reorder level, including zero. `out` is units 0. Expiring is positive qty with expiry from the current month through four months ahead. Expired is positive qty with a non-blank expiry before the current month. A blank expiry is neither | constraint | `StockStore.java:904-929`, `InventoryRules.java:85-87` | 400 `Filter is not valid` |
| BR-STOCK-021 | Summary cost is sum of rate times positive qty. Retail is sum of MRP times positive qty. Expiring cost uses the four-month window. `unitCount` is that sum cast to a 32-bit int | calculation | `StockStore.java:799-821`, `StockService.java:124` | Cast truncation is not handled |
| BR-STOCK-022 | Inventory sort is exact product id, then name, then product id | default | `StockStore.java:781` | None |
| BR-STOCK-023 | Reorder level is a whole number ≥ 0 | validation | `PurchaseRules.java:240-248`. DB `inventory_reorder` | 400 `Reorder level must be zero or more` |
| BR-STOCK-024 | Online MRP and online price are both set or both null. Price cannot exceed MRP. Java also rejects negatives, more than 2 decimals, and more than 10 integer digits | validation | `InventoryRules.java:24-39`, `V34__online_price.sql:4-7` | 400, or 0-row update → 404 |
| BR-STOCK-025 | Online listings and `availableProductIds` keep qty > 0 and treat blank expiry as still available. Online listings also require both prices | constraint | `StockStore.java:78-88`, `StockStore.java:502-506` | Empty result |
| BR-STOCK-026 | Rack text is trimmed and uppercased. Blank clears a location field. Create rejects blank. A duplicate code is a conflict. Bulk assign changes the primary rack and keeps the alternate. At most 200 ids | validation | `RackRules.java:41-123` | 400 or 409 |
| BR-STOCK-027 | A location write does not require the code to exist in `rack` | constraint | `StockService.java:320-332` has no `rackCodes` check | Update succeeds for any non-blank text |
| BR-STOCK-028 | Medicine `q` is 2 to 80 characters. Limit defaults to 20, minimum 1, cap 50. Drugs and FMCG are each capped, then concatenated | validation | `StockService.java:143-150`, `JdbcCatalogStore.java:149-156`, `StoreMedicineCatalog.java:26-41` | 400 or a list up to twice the cap |
| BR-STOCK-029 | Validate keeps 1 to 200 distinct ids of length ≤ 80. An id that is both drug and FMCG is ambiguous and is omitted from products. Unknown ids are missing. FMCG prescription flag is false | validation | `PurchaseRules.java:216-237`, `StoreMedicineCatalog.java:49-94` | 400 for a bad list. A successful call still returns missing and ambiguous arrays |
| BR-STOCK-030 | Creating a purchase fails when any line id is missing or ambiguous | validation | `StockService.java:386-400` | 400 `Product was not found` or `Product id is ambiguous` |
| BR-STOCK-031 | Inventory list and rack list save `prescription_required` when it is null, using the catalog. Catalog failure on that path returns without saving | default | `StockService.java:696-728` | Silent skip. Create and search turn the same failure into 503 |
| BR-STOCK-032 | Counter bills and online invoices decrement batch qty by the sold qty. Sale returns increment qty only when the batch row exists. Those paths and purchase create or return all lock the pharmacy row with `FOR UPDATE` inside a transaction | state transition | `BillService.java:47-61`, `OnlineInvoiceService.java:49-83`, `SaleService.java:107-134`, `StockStore.java:91-96`, `DistributorStore.java:72-77` | Billing raises its own errors when the update count is not 1. Qty cannot go negative because the update requires `qty >= units` |
| BR-STOCK-033 | Month purchase and return totals use `recorded_at` from the start of the current Asia/Kolkata month up to the next month. Outstanding is clamped to a 32-bit int on the purchase list | calculation | `StockService.java:37`, `StockService.java:667-680`, `StockStore.java:637-656` | A SQL sum that does not fit `getInt` becomes an unhandled 500 |
| BR-STOCK-034 | Stock HTTP and JDBC beans exist on `local`, `prod`, and `identity-it`. `local` and `prod` use the catalog database. `identity-it` uses `FakeMedicineCatalog`, which treats id `missing` as missing and id `both` as ambiguous | default | Profile annotations on the beans, `FakeMedicineCatalog.java:13-35` | Other profiles have no stock controller |

`inventory:export` and `racks:export` are listed in `PharmacyPermissions.java:30-34` and on `InventoryRules` / `RackRules`. No stock method checks them.

Purchase create and return, reorder, online price, rack create, and both location writes are `@Transactional` (`StockService.java:173`, `217`, `265`, `278`, `291`, `305`, `319`, `335`). `ApiProblem` is a `RuntimeException` (`ApiProblem.java:5`), so those methods roll back on the 400, 404, and 409 thrown after a write. List, detail, search, validate, and rack list are not transactional. The prescription backfill on the list commits per `UPDATE`.

The same purchase checks exist in Java and in the database (GST set, non-negative money, qty + free qty > 0, unique invoice, online price pair). They match for values the Java accepts. Java does not pre-check `numeric(12,2)` on purchase rate and MRP. Online price does pre-check integer digits.

## 6. Data Used and Produced

Reads: `pharmacy` (lock), `distributor` (name and eligibility), `purchase`, `purchase_line`, `purchase_return`, `purchase_return_line`, `inventory_product`, `inventory_batch`, `rack`, `distributor_transaction` (outstanding and the next `TXN-` code), and catalog drug / FMCG tables through `CatalogStore`.

Writes:

| Action | Writes |
| --- | --- |
| Create purchase | `purchase`, `purchase_line`, upsert `inventory_product`, upsert `inventory_batch` (qty += paid + free), and `distributor_transaction` type `purchase` when ledger ≥ 1. Reference is the purchase code. Note is the invoice number. Mode is null |
| Create return | `purchase_return`, `purchase_return_line`, `inventory_batch.qty` reduced by paid + free, and `distributor_transaction` type `return` when ledger ≥ 1. Note is the purchase code |
| Reorder | `inventory_product.reorder_level` |
| Online price | `online_mrp` and `online_price` together, or both null on delete |
| Rack create | `rack` insert, `ON CONFLICT DO NOTHING` |
| Location | `inventory_product.rack` and `rack_alt` |
| Inventory or rack read | `prescription_required` only where it is still null |
| Counter bill / online invoice | `inventory_batch.qty` down by sold qty |
| Sale return | `inventory_batch.qty` up by returned qty when the row exists |

Deleting a pharmacy cascades to stock rows (`V10__stock.sql:11`, `V10__stock.sql:58`, `V13__racks.sql:8`). Deleting a distributor cascades to its purchases. Deleting a purchase cascades to lines and returns.

Tables and constraints:

- `purchase`: PK `(pharmacy_id, code)`, unique `(pharmacy_id, distributor_code, invoice_no)`, FK to `distributor`, `ledger_amount >= 0`. Index `(pharmacy_id, recorded_at DESC, code DESC)`.
- `purchase_line`: PK `(pharmacy_id, purchase_code, position)`, FK to `purchase`, qty and free qty ≥ 0 and sum > 0, rate and MRP ≥ 0 as `numeric(12,2)`, GST in (0, 5, 12, 18).
- `purchase_return`: PK `(pharmacy_id, code)`, FK to `purchase`, `ledger_amount >= 0`. Indexes on `(pharmacy_id, purchase_code, recorded_at)` and, from billing's migration, `(pharmacy_id, recorded_at DESC, code DESC)`.
- `purchase_return_line`: PK `(pharmacy_id, return_code, position)`, qty and free qty ≥ 0 and sum > 0.
- `inventory_product`: PK `(pharmacy_id, product_id)`, FK to `pharmacy`, `reorder_level >= 0`, optional rack text with length > 0 when present, nullable `prescription_required`, online prices both null or both ≥ 0 with price ≤ MRP. Index `(pharmacy_id, name, product_id)` from billing's migration.
- `inventory_batch`: PK `(pharmacy_id, product_id, batch_no)`, FK to the product, `qty >= 0`, rate and MRP ≥ 0, GST null or in (0, 5, 12, 18).
- `rack`: PK `(pharmacy_id, code)`, FK to `pharmacy`, `length(code) > 0`.

No events are published. Sensitive data here is commercial: invoice numbers, rates, MRP, ledger rupees, batch numbers, and expiry. There is no patient name or phone on these tables. `prescription_required` is a product flag.

Lineage: supplier invoice JSON → `PurchaseRules` (merge, tax, rupee rounding) → catalog snapshot for the name and the product flag → `purchase` / `purchase_line` / `inventory_*` / optional `distributor_transaction` → `DocumentView`. Sales leave through `CounterStock.decrement`. Customer and cart reads see only batches that are in qty and in date, and only where an online price was published, except `availableProductIds`, which is global and ignores online price.

`V14` backfills batch GST from the latest purchase line for that batch. Rows with no purchase line stay null.

## 7. Logging, Monitoring and Error Handling

This module creates no logger and writes no log line. Search of `src/main` found no `Logger`, `log.`, metric, trace, or audit call.

| Level | Message / event | Location | Context fields | Trigger |
| --- | --- | --- | --- | --- |
| — | No stock log | stock module | — | Purchases, returns, price changes, and catalog skips are not logged |
| warn | `Rejected request` plus request id | `ApiExceptionHandler.java:27` | request id only | `IllegalArgumentException`. Stock validation throws `ApiProblem`, so this path is not the stock 400s |
| error | `Unhandled error` plus request id and the exception | `ApiExceptionHandler.java:40` | stack, which can include SQL | Any exception that is not `ApiProblem` or an `ErrorResponse` |

The process log pattern prints the MDC `requestId` (`application.yml:25-26`). `prod` switches the console to ECS JSON (`application-prod.yml:1-4`). Health is `/actuator/health` and `/actuator/info` only. This module adds no health indicator.

`CatalogUnavailable` on create, search, and validate is mapped to 503. The same exception during prescription backfill is caught and discarded with no log (`StockService.java:720-724`). `DataAccessException` is the only catalog failure converted to `CatalogUnavailable` (`StoreMedicineCatalog.java:43-45`, `StoreMedicineCatalog.java:66-67`). Other catalog exceptions become 500.

There is no retry. The pharmacy-row lock is the concurrency control for qty and for `TXN-` codes. Conditional `UPDATE ... WHERE qty >= :units` stops a negative balance if a writer skips the lock.

No stock field is written to a log by this module. The shared 500 log includes the exception cause. Severity: Medium, because a JDBC exception message can contain SQL text.

Audit of who posted a purchase, return, rack, or price: absent. Rows store `recorded_at` and no account id.

## 8. Security Considerations

Authentication is the JWT filter plus the authenticated rule on `local`, `prod`, and `identity-it`. Authorization is `Access.pharmacy` and the permission key for the action. Pharmacy id always comes from the principal (`StockService.java:57`, `StockService.java:86`). Body and path ids are scoped with `pharmacy_id` in the SQL.

SQL uses bound parameters, including `IN (:codes)` lists. `LIKE` patterns escape `\`, `%`, and `_` (`PageQuery.java:32-37`).

Gaps that are visible in the code:

- `GET /pharmacy/inventory` accepts `billing:read` or `offers:read` and returns batch rate, MRP, racks, and online prices (`StockService.java:114-133`, `StockService.java:839-843`). Detail of one product requires `inventory:read`.
- `availableProductIds` has no pharmacy predicate, so customer browse and prescription review treat a product as stocked when any pharmacy has an unexpired or blank-expiry batch (`StockStore.java:78-88`).
- `inventory:export` and `racks:export` can be granted and are never consulted.
- Location text is stored after trim and uppercase, with no length cap.
- Unhandled database errors are returned as a generic 500 and logged with the stack.

The module reads no secret. Local and prod datasource passwords and the JWT secret live in app profile files and are not repeated here.

`OpenSecurityConfig` permits all requests on profiles other than `local`, `prod`, and `identity-it`, and the stock controller is not registered there.

## 9. Testing and Quality

| Test | What it covers |
| --- | --- |
| `PurchaseRulesTest` | Half-up ledger, free qty left out of the bill, GST 18 on 10.50, merging a matching batch, mismatch, GST 9 rejected, future invoice date, return capped by remaining qty and by on-hand, free-only return ledger 0 |
| `InventoryRulesTest` | Java `low` excludes 0, `pricedLow` threshold 999.50, expiry window November 2026 through March 2027, cost and retail sums, online price above MRP and a negative MRP |
| `RackRulesTest` | Uppercase trim, blank rejected, duplicate registry code, bulk assign keeps the alternate slot, patch clears only the emptied field |
| `StockStoreLookupTest` | Asserts substrings of the SQL: invoice and distributor name, batch and rack search, `units <= reorder_level`, expired flag |
| `StoreMedicineCatalogTest` | Ambiguous drug-and-FMCG id, composition `name strength`, pack preference, blank FMCG name falls back to the id |
| `StockControllerTest` | Standalone `MockMvc`, not `@WebMvcTest`. Permission denials, bad page, stats on an empty page, invoice search parameters, `billing:read` inventory page, bad filter, rack duplicate 409, location uppercase, online price 400 and 200, clear prices |
| `PurchaseIT` | Profile `identity-it`, real HTTP and Postgres. Owner posts a purchase, distributor outstanding matches the ledger, return reduces qty and can take outstanding negative, duplicate invoice is 400, unknown catalog id is 400, a read-only staff member can list and cannot create, another pharmacy sees an empty list and 404 for the first pharmacy's code |

`StockControllerTest` does not boot security filters. `PurchaseIT` does, for the owner and one staff member. The IT does not cover racks, online price, search limits, or the inventory filters.

Untested in this module's tests: catalog 503, pharmacy-row lock under two concurrent writers, batch upsert replacing rate, `availableProductIds` across pharmacies, export keys, and the prescription backfill.

Code smells: `StockService` is 884 lines and loads a pharmacy's full books for one document and for a return. `StockStore.purchase(UUID, String)` (`StockStore.java:141`) and `returnDocument` (`StockStore.java:181`) have no callers. `InventoryRules.DEFAULT_REORDER` is unused while the insert SQL hardcodes `20`. `pricedLow` and the Java stock classifiers are used only by `InventoryRulesTest`. `documents()` can filter by product id, and its only caller passes an empty filter (`StockService.java:460`). No `TODO` or `FIXME`.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-STOCK-001 | security | Inventory list allows `billing:read` and `offers:read` and returns full batch rate, MRP, racks, and online prices. One-product detail requires `inventory:read` | `StockService.java:114-133`, `StockService.java:137`, `StockService.java:839-843` | High | Staff granted billing or offers can read purchase cost | Return a smaller list payload, or require `inventory:read` for the cost fields |
| GAP-STOCK-002 | integrity | A second purchase of the same batch adds qty and overwrites expiry, rate, MRP, and GST for every unit already on that batch | `StockStore.java:388-393` | High | Valuation and expiry of older units change | Keep the original batch terms, or split batches |
| GAP-STOCK-003 | rule inconsistency | SQL `low` and `lowCount` are units ≤ reorder level, so zero-qty products are both low and out. `InventoryRules.low` says zero is not low, and the unit test locks that | `StockStore.java:804`, `StockStore.java:926`, `InventoryRules.java:59-61`, `InventoryRulesTest.java:27-28` | High | Low-stock counts include out-of-stock SKUs | Make the SQL match the Java rule, or change the Java rule and the test |
| GAP-STOCK-004 | performance | One purchase, a return, one product, and the rack list load every line or every batch for the pharmacy. `availableProductIds` scans every pharmacy's batches. Code allocation loads every code | `StockService.java:421-436`, `StockService.java:731-738`, `StockService.java:870-871`, `StockStore.java:78-88`, `StockStore.java:99-103` | High | Latency and memory grow with history and with all tenants | Load the one document, the one product's batches, and a paged rack list. Scope availability by pharmacy |
| GAP-STOCK-005 | error handling | Catalog failure on a purchase or search is 503. The same failure while filling prescription flags is ignored and not logged | `StockService.java:405-410`, `StockService.java:720-724` | High | Flags stay null and operators see no error | Log the failure. Keep the read successful only after that log exists |
| GAP-STOCK-006 | integrity | Free units increase batch qty, and cost and retail are rate or MRP times that qty. The purchase ledger does not tax or include free qty | `StockStore.java:399`, `StockStore.java:906-907`, `PurchaseRules.java:66-68` | Medium | Shelf value can exceed the supplier bill | Value free units at zero, or document the valuation as a chosen rule |
| GAP-STOCK-007 | calculation | Each document rounds to whole rupees on its own. A two-unit bill at 10.50 posts 21. Returning one unit posts 11 | `PurchaseRules.java:83-85`, `PurchaseIT.java:81-114` | Medium | Distributor outstanding can move by a rupee that was not on the original line | Round from the remaining unbilled paise, or store paise |
| GAP-STOCK-008 | integrity | Setting a location does not require the code to exist in `rack`. Oversight counts used racks from product columns and empty racks from the `rack` table separately | `StockService.java:320-332`, `InsightStore.java:170-189` | Medium | Products can sit on codes nobody created, and empty-rack counts ignore those codes | Reject unknown codes, or insert the code when it is first used |
| GAP-STOCK-009 | security | `availableProductIds` is global. Customer catalog and prescription review use it as "stocked" | `StockStore.java:78-88`, `CustomerCatalogService.java:66-87`, `PrescriptionService.java:224-227` | Medium | A product stocked at one pharmacy is treated as available everywhere those callers look | Pass the pharmacy id, or keep the global meaning only where product existence is intended |
| GAP-STOCK-010 | missing | `inventory:export` and `racks:export` are valid permissions and have no handler in this module | `PharmacyPermissions.java:30-34`, no `require` of those constants in `StockService` | Medium | Granting export does nothing here. Reports use different keys | Add the export, or stop issuing the keys |
| GAP-STOCK-011 | validation | Purchase rate and MRP are not limited to 10 integer digits. Online price is. A value that overflows `numeric(12,2)` becomes a 500 | `PurchaseRules.java:362-374`, `InventoryRules.java:145-146`, `V10__stock.sql:25-26` | Medium | A large number fails as an unexpected error | Apply the same digit check before insert |
| GAP-STOCK-012 | resilience | Purchase and return have no idempotency key. The same invoice number is rejected. A retry that changes the invoice number creates a second purchase | `StockController.java:55-64`, `StockService.java:189-190` | Medium | A timed-out client can double-receive stock | Store a client key, or treat a replay of the same body as the original document |
| GAP-STOCK-013 | integrity | Purchase, return, rack, and price rows do not store the acting account | `V10__stock.sql:1-8`, `StockStore.java:207-228` | Medium | The shelf cannot show who posted the invoice | Add the account id from the principal |
| GAP-STOCK-014 | logging | The module logs nothing. Successful stock movement and swallowed catalog errors leave no trace | stock `src/main` has no logger. `StockService.java:720-724` | Medium | Production incidents have request ids only on unhandled errors | Log create, return, and catalog skip with pharmacy id, document code, and request id |
| GAP-STOCK-015 | validation | GST accepts only 0, 5, 12, and 18 | `PurchaseRules.java:22`, `V10__stock.sql:32` | Medium | Any other rate is 400 | Confirm the rate list with the business |
| GAP-STOCK-016 | contract | The same `from` and `to` query uses invoice date for purchases and the Asia/Kolkata recorded date for returns | `StockStore.java:842-872` | Medium | A date filter hides a return that was recorded on a different day from the supplier invoice | Filter both on one timestamp, and name it in the response |
| GAP-STOCK-017 | contract | Inventory list and rack list backfill a null prescription flag. Product detail does not | `StockService.java:100`, `StockService.java:706-713`, `StockService.java:731-738` | Medium | Detail can show null after the list has stored a value, until something else reads the list | Run the same backfill on detail, or stop writing on GET |
| GAP-STOCK-018 | dead code | `StockStore.purchase(UUID, String)`, `returnDocument`, `InventoryRules.DEFAULT_REORDER`, `pricedLow`, and the Java cost helpers are unused by the service. `documents()` is only called with an empty product filter | `StockStore.java:141-153`, `StockStore.java:181-191`, `InventoryRules.java:16`, `InventoryRules.java:63-68`, `StockService.java:460` | Low | The tested Java `low` rule is not the API rule | Delete the unused methods or call them from the one code path |
| GAP-STOCK-019 | contract | Return lines always send `returnedQty`, `returnedFree`, and `onHand` as 0 | `StockService.java:528-542` | Low | Clients cannot read remaining qty from a return document | Omit the fields or fill them |
| GAP-STOCK-020 | hardcoded | New products get reorder level 20 from a SQL literal. `InventoryRules.DEFAULT_REORDER` is the same number and is unused | `StockStore.java:348`, `InventoryRules.java:16` | Low | A future edit can change one and leave the other | Use the constant in the SQL binding |
| GAP-STOCK-021 | validation | Rack codes have no maximum length | `RackRules.java:41-53`, `V13__racks.sql:11` | Low | A huge string is stored | Cap the length |
| GAP-STOCK-022 | integrity | `unitCount` and purchase-list `outstanding` are forced into a 32-bit int. Month sums use `ResultSet.getInt` | `StockService.java:124`, `StockService.java:672-677`, `StockStore.java:938` | Low | Very large totals truncate or fail the request | Return a 64-bit number |
| GAP-STOCK-023 | resilience | `local` together with `identity-it` would register both `StoreMedicineCatalog` and `FakeMedicineCatalog` | `StoreMedicineCatalog.java:12`, `FakeMedicineCatalog.java:10` | Low | The process would fail to start with two `MedicineCatalog` beans | Make the profiles mutually exclusive |
| GAP-STOCK-024 | contract | The server skill says this app has no Flyway and no Spring Security. This module ships four Flyway scripts and its routes sit behind the identity security chain | `.cursor/skills/medmate-server/SKILL.md:21`, `V10__stock.sql`, `IdentityConfiguration.java:90-127` | Low | Readers of the skill will look in the wrong place | Update the skill |
| GAP-STOCK-025 | naming | The JSON field `distributorId` is `distributor.code` | `StockViews.java:33`, `StockService.java:572-573` | Low | Clients may send a UUID | Name the field `distributorCode`, or document the code |

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-STOCK-001 | Should a person who can bill or edit offers see batch purchase rates, or only quantities? The list currently returns rates. |
| OQ-STOCK-002 | Should "low stock" include products with zero units? The API includes them. The Java helper excludes them. |
| OQ-STOCK-003 | When the same batch is purchased again at a new rate or expiry, should the old units keep the old terms? |
| OQ-STOCK-004 | Should free packs add to shelf value at the paid rate? They do today, and they do not add to the supplier ledger. |
| OQ-STOCK-005 | Should medicine search and validate be allowed for staff who can read purchases and cannot create them? |
| OQ-STOCK-006 | Is "in stock" for the customer catalog and for prescription review meant to mean any pharmacy, or one pharmacy? |
| OQ-STOCK-007 | Are GST rates other than 0, 5, 12, and 18 sold? |
| OQ-STOCK-008 | Must a rack be created before a product can be placed on it? |
| OQ-STOCK-009 | Who is the accountable owner? Git shows one author and the repo has no CODEOWNERS file. |
| OQ-STOCK-010 | Should the purchase and the return store the staff account that posted them? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Purchase | A supplier invoice, code `PUR-…`, type `purchase` |
| Return | Stock sent back against one purchase, code `RET-…`, type `return` |
| Ledger amount | Whole rupees, half-up, posted to the distributor only when it is at least 1 |
| Free qty | Units received or returned that are not multiplied into tax or the ledger. They do change on-hand qty |
| Batch | `(pharmacy, product, batch number)` row in `inventory_batch` |
| On hand | `inventory_batch.qty` |
| Reorder level | Per product, default 20 on first insert |
| Expiring | Positive qty with expiry from the current Asia/Kolkata month through four months ahead |
| Online price | Optional pair `online_mrp` and `online_price` on the product. Customer shelf and cart read this pair |
| Rack | A code in `rack`, plus optional primary and alternate slots on the product |
| Catalog | The medicine database, separate from the pharmacy database |

### Files reviewed

Main and test sources under `apps/pharmacy_server/pharmacy_server_stock` (all 16 main Java files, all 6 test classes, `pom.xml`, and all four Flyway scripts).

Also read for behavior this module depends on or that calls it:

- `apps/pharmacy_server/pom.xml` (version header)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml` (keys only; secret values redacted)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (lines 1-19; secret values are environment variable names)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/stock/PurchaseIT.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java` (security chain)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/PharmacyPermissions.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/PageQuery.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/DayRange.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/DistributorRules.java` (code format, outstanding sign, `codeNumber`)
- `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/store/DistributorStore.java` (`lockPharmacy`, `outstanding`, `ledgerRows`, `insertTransaction`)
- `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorService.java` (payment lock and `TXN-` allocation)
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/BillService.java` (create and `stockLines`)
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/OnlineInvoiceService.java` (create through decrement)
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/SaleService.java` (sale return increment)
- `apps/pharmacy_server/pharmacy_server_billing/src/main/resources/db/migration/V18__list_pages.sql`
- `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/web/OfferService.java` (name lookup)
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/CustomerCatalogService.java` (list, product, and the online-listing loop cited)
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/PharmacyShelfService.java` (listings)
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartService.java` (`offers`)
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionService.java` (medicine list and decide availability)
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestService.java` (medicine list and decide availability)
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/store/ReportStore.java` lines 50-149
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/store/InsightStore.java` lines 163-190
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/store/JdbcCatalogStore.java` constructor and `search` / `available`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/config/CatalogConfiguration.java` datasource bean lines found by search
- `docs/modules/_module-inventory.md` route appendix for stock
- `docs/modules/_analyst-brief.md`

Git: `git log` for `apps/pharmacy_server/pharmacy_server_stock`. No `CODEOWNERS` file.
