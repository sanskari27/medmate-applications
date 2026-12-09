# Module: Billing

## 1. Overview

Billing is the pharmacy counter's till and the record of what was sold. A cashier posts a bill for a named patient, the module prices each line from batch MRP minus the best active offer and any extra discount, then reduces stock and stores the invoice. The same books record online-order invoices and later returns. Returns put stock back and refund a share of what the patient actually paid, including a fair split of a bill-level discount down to the paise.

The module is a Maven library inside the only server process, `pharmacy_server_app`. It is Java 21 and Spring Boot 3.5.6 (`apps/pharmacy_server/pom.xml:7-11` and `:52`). Rules are plain types with no Spring. Services are `@Transactional` and talk to PostgreSQL through `JdbcClient`, not JPA. Flyway scripts in this module create `bill`, `bill_line`, `bill_counter`, and `sale_return`. Controllers, services, and stores are registered only on profiles `local`, `prod`, and `identity-it`.

Module owner or team: Not found in code. No `CODEOWNERS` entry names this module.

Maturity: unit tests cover pricing, returns, online fee share, and the HTTP permission and query edges. Full-process tests `BillIT` and `SaleIT` live in `pharmacy_server_app`, not in this module. No `TODO`, `FIXME`, or `HACK` in the module. Last commit on this path: `fc47e2e` on 2026-12-04, "Enhance invoice processing with online adjustments and totals calculation".

## 2. Where It Is Used (Consumers and Dependencies)

Inbound:

- Partner console posts `POST /pharmacy/bills` (`apps/partnerconsole/src/features/billing/billing.api.ts:21-22`) and calls the three sales routes (`apps/partnerconsole/src/features/sales/sales.api.ts:14-37`).
- Orders, on pharmacy approval of a confirmation-pending order, calls `OnlineInvoiceService.create` and `OnlineInvoiceRules.invoicePayable` (`apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderService.java:172-173` and `:249-259`). There is no HTTP route for that path.
- CRM loads every sale and refund for a pharmacy through `PatientBills` (`apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientService.java:224-240`).
- Reports read `bill`, `bill_line`, and `sale_return` directly (`apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/store/ReportStore.java:34-51` and `:124-129`). The dashboard uses that report load (`apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/web/DashboardService.java:18-21`).
- Oversight counts buyers, repeat phones, last `sold_at`, and lines with an offer (`apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/store/InsightStore.java:115`, `:205-220`, `:236-241`).
- Orders also read online bills by `order_id` (`apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/store/OrderStore.java:775-789`).

The route appendix in `docs/modules/_module-inventory.md` lists the same four HTTP routes this module declares. No fifth controller route was found. Online invoicing is not in that appendix because it is an in-process call.

Outbound: `pharmacy_server_shared` (errors, paging, date range), `pharmacy_server_identity` (principal, permission check, invoice prefix, JWT and pharmacy gate), `pharmacy_server_stock` (`CounterStock`), `pharmacy_server_offers` (`ActiveOffers`). Tables `pharmacy`, `inventory_batch`, `inventory_product`, `offer`, and `customer_order` are read or referenced. No cache, queue, or third-party HTTP client in this module.

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | partnerconsole | HTTP | Counter bill, sales list, sale read, return | `billing.api.ts:21-22`, `sales.api.ts:14-37` |
| Inbound | orders | Java call | Create one online invoice when the pharmacy approves the order; add this pharmacy's share of order fees to the payable | `StaffOrderService.java:172-173`, `:249-259` |
| Inbound | crm | Java call | All bills and refunds for patient directory and credit | `PatientService.java:224-240` |
| Inbound | reports, dashboard | SQL read | Bills, lines, sale returns for books | `ReportStore.java:34-51`; `DashboardService.java:18-21` |
| Inbound | oversight | SQL read | Last sale, distinct phones, offer-stamped lines | `InsightStore.java:115`, `:205-220`, `:236-241` |
| Inbound | orders | SQL read | Online bills linked to one order | `OrderStore.java:775-789` |
| Outbound | identity | Function | `Access.pharmacy`, `Current.require`, `InvoiceNumbers.prefix` | `BillService.java:156-166`; `JdbcInvoiceNumbers.java:19-26` |
| Outbound | identity | HTTP filter | JWT and unapproved-pharmacy gate, only on `local`, `prod`, `identity-it` | `IdentityConfiguration.java:33-34`, `:90-127` |
| Outbound | stock | Function + SQL | Lock pharmacy row, list batches, decrement or restore qty | `JdbcCounterStock.java:23-60`; `StockStore.java:91-96`, `:406-431` |
| Outbound | offers | Function + SQL | Active discounts for the pharmacy | `JdbcActiveOffers.java:21-29`; `OfferStore.java:65-75` |
| Outbound | shared | Function | `ApiProblem` to `ProblemDetail`, `PageQuery`, `DayRange` | `ApiExceptionHandler.java:17-22`; `PageQuery.java:16-22`; `DayRange.java:13-19` |
| Outbound | PostgreSQL | JDBC | `bill`, `bill_line`, `bill_counter`, `sale_return`, `sale_return_line` | `BillStore.java`, `JdbcPatientBills.java` |

```mermaid
flowchart LR
  console[partnerconsole] -->|HTTP| controllers[BillController and SaleController]
  orders[orders StaffOrderService] -->|create and invoicePayable| online[OnlineInvoiceService]
  crm[crm PatientService] -->|sales and refunds| patientBills[PatientBills]
  controllers --> billSvc[BillService]
  controllers --> saleSvc[SaleService]
  billSvc --> rules[BillRules]
  saleSvc --> returns[SaleReturnRules]
  online --> onlineRules[OnlineInvoiceRules]
  billSvc --> offers[ActiveOffers]
  billSvc --> stock[CounterStock]
  saleSvc --> stock
  online --> stock
  billSvc --> numbers[InvoiceNumbers]
  online --> numbers
  billSvc --> store[BillStore]
  saleSvc --> store
  online --> store
  patientBills --> jdbc[JdbcPatientBills]
  reports[reports and oversight] -->|SQL| tables[(bill and sale_return)]
  store --> tables
  jdbc --> tables
```

## 3. What It Contains

`apps/pharmacy_server/pharmacy_server_billing/`

- `pom.xml` — depends on shared, identity, stock, offers, and Spring Web, JDBC, and test.
- `src/main/java/.../billing/BillRules.java` — counter request parsing and the MRP, offer, and discount arithmetic.
- `src/main/java/.../billing/OnlineInvoiceRules.java` — FIFO batch pick for an online order, pay-mode mapping, phone digits, fee share.
- `src/main/java/.../billing/SaleReturnRules.java` — return parsing, extra-discount shares, paise refund, return codes.
- `src/main/java/.../billing/PatientBills.java` — read API CRM calls.
- `src/main/java/.../billing/web/BillController.java` — `POST /pharmacy/bills`.
- `src/main/java/.../billing/web/BillService.java` — permission, stock, price, persist a counter bill.
- `src/main/java/.../billing/web/BillViews.java` — counter response records.
- `src/main/java/.../billing/web/SaleController.java` — list, read, return.
- `src/main/java/.../billing/web/SaleService.java` — sales list, document, return.
- `src/main/java/.../billing/web/SaleViews.java` — list and document records.
- `src/main/java/.../billing/web/OnlineInvoiceService.java` — persist an online invoice. Orders calls this.
- `src/main/java/.../billing/store/BillStore.java` — JDBC for bills, lines, returns, list, month totals.
- `src/main/java/.../billing/store/JdbcPatientBills.java` — `PatientBills` queries.
- `src/main/resources/db/migration/V15__bills.sql` — `bill_counter`, `bill`, `bill_line`.
- `src/main/resources/db/migration/V16__bill_extra_discount.sql` — bill-level extra discount columns.
- `src/main/resources/db/migration/V17__sale_returns.sql` — `returned_qty`, `sale_return`, `sale_return_line`.
- `src/main/resources/db/migration/V18__list_pages.sql` — list indexes, including tables this module does not own.
- `src/main/resources/db/migration/V52__bill_channel.sql` — `channel`, `order_id`, one online bill per pharmacy and order.
- `src/test/java/.../billing/BillRulesTest.java` — pricing and prepare failures.
- `src/test/java/.../billing/OnlineInvoiceRulesTest.java` — FIFO, stock shortfall, fee share, pay mode, phone.
- `src/test/java/.../billing/SaleReturnRulesTest.java` — shares, paise, full return, codes.
- `src/test/java/.../billing/store/BillStoreLookupTest.java` — sale search SQL text.
- `src/test/java/.../billing/web/BillControllerTest.java` — create permission and missing pharmacy.
- `src/test/java/.../billing/web/SaleControllerTest.java` — list and return permissions, page, dates, type.

Key types:

| Name | Responsibility | Evidence |
| --- | --- | --- |
| `BillRules` | Parse the counter body and price it | `BillRules.java:91-239` |
| `BillService` | Authorize, lock, price, decrement, insert | `BillService.java:43-103` |
| `SaleReturnRules` | Quote a refund from sold lines and extra discount | `SaleReturnRules.java:96-164` |
| `SaleService` | List, read, and post a return | `SaleService.java:41-183` |
| `OnlineInvoiceRules` | Pick batches and split order fees | `OnlineInvoiceRules.java:40-151` |
| `OnlineInvoiceService` | Write an online bill from an order request | `OnlineInvoiceService.java:47-110` |
| `PatientBills` | Sales and refunds for CRM | `PatientBills.java:8-24`, `JdbcPatientBills.java:24-51` |
| `BillStore` | Persistence and the sales union query | `BillStore.java:30-129`, `:279-329`, `:393-438` |

Configuration this module reads: none of its own. No `@Value`, `@ConfigurationProperties`, or feature flag. Beans exist only when the profile is `local`, `prod`, or `identity-it` (`BillController.java:14`, `BillStore.java:21`). Invoice prefix is `pharmacy.invoice_prefix` via identity (`JdbcInvoiceNumbers.java:19-26`). Clock is `Instant.now()` and `YearMonth.now` in `Asia/Kolkata` (`BillService.java:29`, `:55`, `:65`). The app's default profile excludes datasource auto-config and disables Flyway (`apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:7-14`). `local` and `prod` enable a PostgreSQL datasource and Flyway (`application-local.yml:4-9`).

Scheduled jobs, listeners, and consumers owned here: none.

## 4. Interfaces: Requests and Responses

Auth for every HTTP route, on `local`, `prod`, and `identity-it` (High):

- The chain is `IdentityConfiguration.securityFilterChain`, not `OpenSecurityConfig`. `OpenSecurityConfig` is `@Profile("!local & !prod & !identity-it")` and permits every request (`OpenSecurityConfig.java:12-20`). On the three real profiles that chain is absent and the identity chain is present (`IdentityConfiguration.java:33-34`, `:90-127`).
- Session is stateless. CSRF, HTTP basic, and form login are off. `/pharmacy/bills` and `/pharmacy/sales` are not in the `permitAll` list, so they need an authenticated principal (`IdentityConfiguration.java:97-115`).
- `JwtFilter` reads `Authorization: Bearer`. Missing header continues unauthenticated, and the entry point returns 401 `Sign in is required` (`JwtFilter.java:38-42`, `IdentityConfiguration.java:116-122`). A bearer that does not parse returns 401 `Session was not accepted` unless the route is an anonymous credential route, which these are not (`JwtFilter.java:43-53`). A disabled account, or staff of a restricted pharmacy, is rejected in that filter (`JwtFilter.java:65-79`).
- `PharmacyGateFilter` returns 403 `Pharmacy is not approved` for a pharmacy account whose verification is not approved, and these paths are not on its allow list (`PharmacyGateFilter.java:27-33`).
- The controller then requires an `AccountPrincipal` (`Current.java:12-17`). `Access.pharmacy` allows the call only when the account is a pharmacy account, not disabled, verification is `APPROVED`, and the account's pharmacy is the target pharmacy. An owner is allowed any key. A staff user must hold the key. Any other account type is refused (`Access.java:30-48`). The target pharmacy is always `actor.pharmacyId()`. The body cannot name another pharmacy (`BillService.java:46`, `:156-166`).
- On any other profile the controllers are not registered. Those profiles also do not open the main datasource.

Permission keys are declared in `PharmacyPermissions` (`PharmacyPermissions.java:39-44`). `billing:create` gates the counter post. `sales:read` gates list and read. `sales:return` gates the return post. `billing:read` is not checked by any method in this module (`BillRules.java:15-16` defines it; no caller in this module uses it).

Money on HTTP responses is a string with two decimal places (`BillService.java:152-154`). Request discounts are JSON numbers. `soldAt` and `recordedAt` are `Instant`. The app does not set a Jackson date format (`application.yml` has no `spring.jackson` block), so Spring Boot's default writes an ISO-8601 string (High).

Error body from `ApiProblem`: `ProblemDetail` with `title`, HTTP status, `detail` equal to the exception message, and `requestId` (`ApiExceptionHandler.java:17-22`). `type` is the `ProblemDetail` default `about:blank`. Filter failures use the same fields via `ProblemResponses.java:17-28`. `requestId` comes from header `X-Request-Id` or a generated id (`RequestIds.java:8-9`, `ProblemResponses.java:32-38`). Malformed JSON is an `ErrorResponse` and is rethrown, so this module does not choose that detail string (`ApiExceptionHandler.java:35-38`).

There is no idempotency key, rate limit, or API version on these routes. Pagination and filters exist only on the sales list.

### POST /pharmacy/bills

`BillController.create` (`BillController.java:23-26`). Status 201. Auth key `billing:create`. Profile gate as above.

Request body is a JSON object. Unknown fields are ignored because parsing is by name (`BillRules.text`, `BillRules.java:364-369`).

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `patientName` | string | required | Trimmed, must be non-empty | none |
| `patientPhone` | string | required | After trim, exactly ten digits `[0-9]{10}` | none |
| `payMode` | string | required | `cash` or `credit` | none |
| `prescribedBy` | string | optional | Trimmed. Required only when a priced line is prescription-only | empty, stored as null unless a prescription line qualifies |
| `prescriptionNumber` | string | optional | Same as prescribed by | same |
| `discount` | object | optional | See adjustment | `{type: none, value: 0}` when missing or null |
| `discount.type` | string | optional | `none`, `percent`, or `flat`. Empty type becomes `none` | `none` |
| `discount.value` | number | optional | Not negative. Percent must be ≤ 100. `none` forces 0 | 0 |
| `lines` | array | required | At least one object | none |
| `lines[].productId` | string | required | Trimmed, non-empty | none |
| `lines[].batchNo` | string | required | Trimmed, non-empty | none |
| `lines[].qty` | integer | required | Integral JSON number ≥ 1. A decimal fails | none |
| `lines[].discount` | object | optional | Same adjustment rules as the bill discount | none / 0 |

Credit is rejected when the trimmed name is exactly `Walk-in` or `Kiosk (self-order)` (`BillRules.java:107-108`).

Success 201 body: `{ "bill": BillView }`.

| Field | Type |
| --- | --- |
| `bill.number` | string, invoice prefix plus a four-digit counter (`BillRules.java:86-89`) |
| `bill.patientName`, `bill.patientPhone` | string |
| `bill.prescribedBy`, `bill.prescriptionNumber` | string or null |
| `bill.payMode` | `cash` or `credit` |
| `bill.soldAt` | timestamp |
| `bill.subtotal`, `bill.discount`, `bill.payable` | string money |
| `bill.extraType` | `none`, `percent`, or `flat` |
| `bill.extraValue`, `bill.extraAmount` | string money |
| `bill.lines[]` | `productId`, `name`, `composition` (nullable), `batchNo`, `expiry`, `qty` (number), `mrp`, `unitPrice` (strings), `gst` (number), `offerId`, `offerTitle` (nullable), `discount` (string) |

`channel` is stored as `counter` and is not in this response (`BillStore.java:64-81`, `BillViews.java:24-38`).

Errors this method can return:

| Status | Detail | When |
| --- | --- | --- |
| 401 | `Sign in is required` | No accepted principal (`Current.java:16`, filter entry point) |
| 401 | `Session was not accepted` | Bad token, unknown account, or disabled account (`JwtFilter.java:51-72`) |
| 401 | `This pharmacy is restricted.` | Staff of a restricted pharmacy (`JwtFilter.java:75-78`) |
| 403 | `Pharmacy is not approved` | Pharmacy account not approved (`PharmacyGateFilter.java:33`) |
| 403 | `Bills cannot be created` | Signed-in pharmacy user lacks `billing:create` and is not owner (`BillService.java:45`, `:168-171`) |
| 404 | `Pharmacy was not found` | Pharmacy row lock misses (`BillService.java:47-48`, `:184-186`) |
| 404 | `Batch was not found` | `productId` is blank (`BillRules.java:123-126`), or the product and batch are not in the stock snapshot (`BillRules.java:169-170`). Both details are mapped to 404 (`BillService.java:174-176`) |
| 409 | `Not enough stock` | Requested qty exceeds the snapshot, or the conditional decrement updates no row (`BillRules.java:181-182`, `BillService.java:59-62`, `:178-179`) |
| 400 | `Patient name is required` | Missing object, blank name (`BillRules.java:92-98`) |
| 400 | `Phone is not valid` | Not ten digits (`BillRules.java:99-102`) |
| 400 | `Payment type is not available` | Pay mode other than cash or credit (`BillRules.java:103-106`) |
| 400 | `Credit needs a customer name` | Credit for the two blocked names (`BillRules.java:107-108`) |
| 400 | `A line is required` | No lines (`BillRules.java:110-113`) |
| 400 | `Batch is required` | Line is not an object, or blank batch (`BillRules.java:115-122`) |
| 400 | `Quantity is not valid` | Qty missing, not an integer, or under 1 (`BillRules.java:127-129`) |
| 400 | `Discount is not valid` | Bad bill or line adjustment (`BillRules.java:131-140`, `:241-272`) |
| 400 | `Prescription status is unknown` | Stock flag is null (`BillRules.java:172-174`) |
| 400 | `GST rate is unknown` | Stock GST is null (`BillRules.java:175-177`) |
| 400 | `Batch is expired` | Expiry month is before the current Kolkata month, or not parseable as `YYYY-MM` (`BillRules.java:178-180`, `:294-299`) |
| 400 | `Prescribed by is required` | Any line requires a prescription and the doctor is blank (`BillRules.java:214-217`) |
| 400 | `Prescription number is required` | Same, and the number is blank (`BillRules.java:218-220`) |

The same detail strings are mapped in `BillService.problem` (`BillService.java:174-181`). A database check failure (GST not in `0, 5, 12, 18`, phone, money) is not mapped and becomes 500 `Unexpected error` (`ApiExceptionHandler.java:34-44`).

Pagination, sorting, filtering, idempotency: none. A second identical post allocates a new number and decrements stock again.

Example. Two units of a batch at MRP 30.00, with a product flat offer of 6.00 beating a 10 percent storewide offer. Unit price 24.00, discount 12.00, payable 48.00. That is the case in `BillRulesTest.java:27-39` and `BillIT.java:83-88`.

```json
POST /pharmacy/bills
Authorization: Bearer <access-token>
{"patientName":"Ada","patientPhone":"9999999999","payMode":"cash","lines":[{"productId":"med-a","batchNo":"B1","qty":2}]}
```

```json
201
{"bill":{"number":"INV-0001","patientName":"Ada","patientPhone":"9999999999","prescribedBy":null,"prescriptionNumber":null,"payMode":"cash","soldAt":"2026-12-08T12:00:00Z","subtotal":"60.00","discount":"12.00","payable":"48.00","extraType":"none","extraValue":"0.00","extraAmount":"0.00","lines":[{"productId":"med-a","name":"Crocin Advance","composition":"Paracetamol","batchNo":"B1","expiry":"2027-06","qty":2,"mrp":"30.00","unitPrice":"24.00","gst":12,"offerId":"OFR-002","offerTitle":"Six off","discount":"12.00"}]}}
```

The timestamp depends on `Instant.now()`. The prefix depends on `invoice_prefix`. Names and composition come from stock.

### GET /pharmacy/sales

`SaleController.list` (`SaleController.java:28-45`). Status 200. Key `sales:read`.

Query parameters, all optional:

| Name | Type | Constraints | Default |
| --- | --- | --- | --- |
| `page` | integer | ≥ 1. Blank or non-integer is 400 | 1 |
| `size` | integer | 1 to 100 | 25 |
| `q` | string | Trimmed, lower-cased, `%` and `_` escaped, wrapped as a contains pattern. Empty means no text filter | no filter |
| `from`, `to` | `YYYY-MM-DD` | Inclusive on the `Asia/Kolkata` calendar date of `recorded_at`. If both are set, `from` must not be after `to` | open ended |
| `type` | string | Blank means both. Otherwise exactly `sale` or `return` | both |
| `channel` | string | Blank means both. Otherwise exactly `counter` or `online` | both |

`PageQuery.java:7-22` and `:32-37`. `DayRange.java:13-19`. `SaleService.java:284-293`. `BillStore.java:414-437`.

Success body:

| Field | Type |
| --- | --- |
| `sales[]` | rows, ordered by `recorded_at` descending, then `id` descending |
| `sales[].id` | bill number, or return code |
| `sales[].type` | `sale` or `return` |
| `sales[].invoiceNumber` | bill number (for a return, the original bill) |
| `sales[].patientName`, `patientPhone`, `payMode`, `channel` | strings. `channel` is `counter` or `online` |
| `sales[].recordedAt` | timestamp (`sold_at` or `recorded_at`) |
| `sales[].items` | sum of line quantities, not line count |
| `sales[].amount` | string. Sale uses `payable`. Return uses refund `amount` |
| `stats.salesThisMonth`, `returnsThisMonth`, `netThisMonth` | string money |
| `stats.saleCount`, `returnCount` | numbers |
| `page`, `size`, `total` | numbers. `total` is the filtered count, not the page length |

Month stats ignore `page`, `q`, `from`, `to`, `type`, and `channel`. They cover the current Kolkata calendar month, half-open from the first instant of the month to the first instant of the next (`SaleService.java:69-85`, `BillStore.java:318-337`). Net is sales minus returns and can be negative. `SaleIT` backdates a bill out of the current month and expects `salesThisMonth` `0.00` with a negative net after a return posted now (`SaleIT.java:86-97`).

Errors: 401 and 403 as in the auth section, with detail `Sales cannot be read` for a missing `sales:read` (`SaleService.java:44`). 400 `Page is not valid` (`PageQuery.java:55-56`). 400 `The date range is not valid.` (`DayRange.java:33-34`). 400 `Type is not valid.` (`SaleService.java:296`). 400 `Channel is not valid.` (`SaleService.java:307`).

No client sort parameter. No idempotency. No rate limit.

Example: `GET /pharmacy/sales?page=2&size=25&q=batch001&from=2025-05-13&to=2025-05-13&type=sale&channel=online` reaches the store as pattern `%batch001%`, type `sale`, channel `online`, those dates, limit 25, offset 0 (`SaleControllerTest.java:129-146`). Page 2 with no size is page 2, size 25 (`SaleControllerTest.java:105-110`).

### GET /pharmacy/sales/{id}

`SaleController.read` (`SaleController.java:41-44`). Status 200. Key `sales:read`. `{id}` is a bill number or a return code, scoped to the caller's pharmacy. A bill is tried first, without a row lock. If none, a return code is tried (`SaleService.java:87-100`). Another pharmacy's number is 404 `Sale was not found` (`SaleIT.java:123-129`).

Success: `{ "sale": DocumentView }`.

Shared fields: `type` (`sale` or `return`), `id`, `invoiceNumber`, `patientName`, `patientPhone`, `channel`, `recordedAt`, `lines`, `amount`.

Sale-only fields, null on a return: `prescribedBy`, `prescriptionNumber`, `payMode`, `subtotal`, `discount`, `payable`, `extraType`, `extraValue`, `extraAmount`. For a sale, `id` and `invoiceNumber` are both the bill number, and `amount` equals `payable` (`SaleService.java:208-226`).

Sale line: `position` (stored bill position), `productId`, `name`, `composition`, `batchNo`, `expiry`, `qty`, `returnedQty`, `mrp`, `unitPrice`, `gst`, `amount`. `amount` is that line's net after its share of the bill extra discount (`SaleService.java:185-206`).

Return line: `position` is the position on the return, starting at 0 for this return, not the original bill position (`SaleService.java:145-162` and `:229-245`). `productId`, `composition`, `returnedQty`, `mrp`, `unitPrice`, and `gst` are null. `name`, `batchNo`, `expiry`, `qty`, and `amount` are set. Header money fields other than `amount` are null. `payMode` is null. `channel` is copied from the original bill, or `counter` if that bill row is gone (`SaleService.java:94-96`).

Errors: the list's 401 and 403 (`Sales cannot be read`). 404 `Sale was not found`.

Example: `GET /pharmacy/sales/INV-0001` returns `sale.type` `sale` and `lines[0].returnedQty` after a one-unit return (`SaleIT.java:83-84`). `GET /pharmacy/sales/RET-001` returns the return document.

### POST /pharmacy/sales/{invoiceNumber}/returns

`SaleController.createReturn` (`SaleController.java:46-51`). Status 201. Key `sales:return`. `{invoiceNumber}` is the bill number. The bill row is locked `FOR UPDATE` (`BillStore.java:171-177`, `SaleService.java:110-111`).

Body:

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `lines` | array | required | At least one object, and at least one line with qty ≥ 1 |
| `lines[].position` | integer | required | Bill line position. Missing or non-integral fails as `Return is more than the quantity sold`. Duplicate position fails the same way |
| `lines[].qty` | integer | required | Integral, ≥ 0. Zero is skipped. Negative is `Quantity is not valid` |

(`SaleReturnRules.java:53-93`).

Success 201: `{ "sale": DocumentView }` with `type` `return`, `id` the new code such as `RET-001`, `invoiceNumber` the bill, `amount` the refund, and lines as in the return shape above (`SaleService.java:164-182`).

Errors:

| Status | Detail | When |
| --- | --- | --- |
| 401 / 403 gate | same as the other routes | filter |
| 403 | `Sales cannot be returned` | no `sales:return` and not owner (`SaleService.java:105`) |
| 404 | `Pharmacy was not found` | pharmacy lock misses (`SaleService.java:107-108`) |
| 404 | `Sale was not found` | no bill with that number for this pharmacy (`SaleService.java:110-111`) |
| 404 | `Batch was not found` | stock restore updates no batch row (`SaleService.java:134-136`) |
| 400 | `A line is required` | body, lines, or all-zero qty (`SaleReturnRules.java:54-92`) |
| 400 | `Quantity is not valid` | qty missing, not integral, or negative (`SaleReturnRules.java:71-78`) |
| 400 | `Return is more than the quantity sold` | bad position, duplicate position, qty above remaining, or the `returned_qty` update changes no row (`SaleReturnRules.java:64-85`, `:113-117`, `SaleService.java:137-139`) |

`SaleService.problem` maps every quote failure to 400 (`SaleService.java:301-303`). It does not use 409.

Example from `SaleIT.java:64-80`: a three-unit cash bill with payable 72.00, return one unit, response `id` `RET-001`, `amount` `24.00`, stock increased by one. A later return of the original three units is 400 and does not change stock (`SaleIT.java:109-114`). Deleting the batch makes the next return 404 `Batch was not found` and rolls back the return insert (`SaleIT.java:116-121`).

### OnlineInvoiceService.create (orders, not HTTP)

`OnlineInvoiceService.create` (`OnlineInvoiceService.java:47-110`). Called inside the order-approval transaction (`StaffOrderService.java:172-173`). Returns the new bill number. Throws `ApiProblem`.

`Request` (`OnlineInvoiceService.java:36-45`): `pharmacyId`, `orderId`, `patientName`, `patientPhone`, `paymentMethod`, `merchandise`, `discount`, `payable` (the orders caller replaces the pharmacy payable with `invoicePayable` before the call, `StaffOrderService.java:249-258`), `lines` of `productId`, `name`, `qty`, `unitPrice`.

Behavior that differs from the counter post is in section 5. Failures: 404 `Pharmacy was not found`; 400 `Phone is not valid`; 400 `Payment type is not available`; 400 `A line is required`; 400 `Quantity is not valid`; 409 `Not enough stock`; 404 `Batch was not found` if the quote ever emits that detail (`OnlineInvoiceService.java:120-139`). The quote method itself returns `Not enough stock` rather than `Batch was not found` when stock is short (`OnlineInvoiceRules.java:146-148`). A second bill for the same pharmacy and order violates the unique index and is an unmapped 500 (`V52__bill_channel.sql:19-21`).

### OnlineInvoiceRules.invoicePayable (orders)

`invoicePayable(pharmacyPayable, pharmacyMerchandise, orderMerchandise, orderFees)` (`OnlineInvoiceRules.java:67-73`). Orders passes the pharmacy checkout payable and merchandise, the order merchandise, and the sum of tax, platform, handling, COD, and instant fees (`StaffOrderService.java:257-267`). The result is what gets stored as `bill.payable`. `feeShare` is public and is what `invoicePayable` adds (`OnlineInvoiceRules.java:75-87`). No HTTP wrapper.

### PatientBills (crm)

`sales(pharmacyId)` and `refunds(pharmacyId)` (`PatientBills.java:10-24`, `JdbcPatientBills.java:24-51`). No permission check inside billing. CRM checks `patients:read` before it loads (`PatientService.java:205`).

`Sale`: bill `number`, patient `name` and `phone`, `payMode`, `soldAt`, `payable`, sum of line `qty` as `units`, `prescription` true when `prescribed_by` is not null. `Refund`: return `code`, `billNumber`, `amount`, `at`. Every row for the pharmacy is returned. No paging.

CRM treats `payMode` `credit` as money the patient owes, and subtracts refunds of those bills (`PatientRules.java:264-268` and `:272-284`). Names `Walk-in` and `Kiosk (self-order)` are dropped from the directory. `Online customer` is not (`PatientRules.java:121-123`).

## 5. Business Rules and Validations

Money is half-up to two decimal places at each `money` call (`BillRules.java:360-362`, `OnlineInvoiceRules.java:153-158`, `SaleReturnRules.java:189-191`). GST is stored on the line and is not used to add or remove tax. The customer price starts from MRP.

Counter price, in order (`BillRules.price`, `BillRules.java:153-238`):

1. Lines with the same `productId` and `batchNo` become one line. Quantities add. The discount kept is the first line's, not the later one (`BillRules.java:154-161`).
2. The batch must be in the stock list. Prescription flag and GST must be non-null. Expiry must parse as a year-month and must not be before the current Kolkata month. The current month is still sellable (`BillRules.java:294-299`). Quantity cannot exceed stock.
3. One offer wins per line. Only active offers are loaded (`JdbcActiveOffers.java:24-28`). Scope `product` matches when `target` is the product id. Scope `all` matches everything else that is exactly `all` (`BillRules.java:322-327`). A percent offer saves `mrp * value / 100`. Any other type saves `min(value, mrp)` (`BillRules.java:353-358`). Zero or negative saving is skipped. The largest saving wins. A tie prefers scope `product` over `all`, then the larger integer after the last hyphen in the offer code. A code with no such integer counts as 0, and an equal number keeps the earlier row (`BillRules.java:302-350`). Offer rows are ordered by `created_at` descending, then `code` descending (`OfferStore.java:65-75`), so a newer equal offer is seen first and stays unless the later one is strictly preferred.
4. Line discount applies to the post-offer unit price. Percent is that price times value over 100. Flat is capped at that price. Unit price cannot go below zero by this cap (`BillRules.java:188-191`, `:275-283`).
5. Line net is unit price times qty. Subtotal is MRP times qty, summed. Line discount amount is `(offer saving + line extra) * qty`.
6. If any line requires a prescription, doctor and prescription number must both be non-empty and are stored. Otherwise both are stored as null even if the request sent them (`BillRules.java:212-223`, `BillService.java:71-72`).
7. The bill discount then applies to the sum of line nets, with the same percent and flat cap. Payable is that sum minus the extra. Reported discount is line discounts plus the extra (`BillRules.java:224-227`).

Worked counter case, no bill extra: MRP 30.00, qty 2, winning flat 6.00. Unit 24.00, subtotal 60.00, discount 12.00, payable 48.00 (`BillRulesTest.java:27-39`). A further 10 percent line discount on a 10 percent offer yields unit 24.30. A bill flat of 100 is capped at that 24.30, so payable is 0.00 and discount is 30.00 (`BillRulesTest.java:185-202`).

Online invoice (`OnlineInvoiceRules.quote`, `OnlineInvoiceRules.java:89-151`, persisted in `OnlineInvoiceService.java:77-109`):

- Pay method `COD` becomes `cash`. `CARD` and `UPI` become `credit`. Anything else fails (`OnlineInvoiceRules.java:40-47`).
- Batches with qty under 1 are skipped. Remaining batches for a product are sorted by expiry text, then batch number, and consumed first-expiry-first. The order's unit price is copied onto every slice. Offer id, offer title, and line discount are null or zero. Null GST is stored as 0. A blank stock name falls back to the order line name. There is no expiry check and no prescription check.
- Header `subtotal`, `discount`, and `payable` are the request amounts, not the sum of priced lines. Extra type is `none` and extra amounts are 0. Channel is `online`. `order_id` is the order. Name blank becomes `Online customer`. Phone keeps the last ten digits after stripping non-digits (`OnlineInvoiceService.java:52-104`, `OnlineInvoiceRules.java:50-59`).
- Fee share: if fees, pharmacy merchandise, or order merchandise is zero or negative, the share is 0. If pharmacy merchandise is greater than or equal to order merchandise, the pharmacy takes every fee. Otherwise the share is pharmacy merchandise times fees divided by order merchandise, half-up to two decimals (`OnlineInvoiceRules.java:75-87`). A single-pharmacy checkout of 270.00 plus fees 15.00 stores 285.00. A 100.00 share of a 400.00 order takes 3.75 of a 15.00 fee (`OnlineInvoiceRulesTest.java:39-57`). Each pharmacy is rounded alone. The comment says the invoices add up to the customer total (`OnlineInvoiceRules.java:61-66`). They do not when the rounded shares overshoot: two pharmacies of merchandise 100.00 against order merchandise 200.00 and fees 0.01 each compute `100.00 * 0.01 / 200.00 = 0.005`, which half-up to two decimals is 0.01, so the shares sum to 0.02.

Return money (`SaleReturnRules.java:96-164`):

- Each sold line's net is `unitPrice * original qty`. The bill extra is spread across lines with a positive net, in position order, in proportion to those nets. All but the last positive line are rounded half-up. The last positive line gets whatever extra remains, so the shares add up to the extra (`SaleReturnRules.java:125-149`). A one-paisa extra on two equal positive lines gives the first line 0.01 and the last 0.00 (`SaleReturnRulesTest.java:12-19`).
- The line payable is net minus that share. The refund converts that payable to paise and walks original unit indexes. The remainder paise go to the earliest indexes. A partial return therefore takes the earliest units' paise, and a later return takes what is left.

```153:162:apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/SaleReturnRules.java
        int paise = linePayable
                .movePointRight(2)
                .setScale(0, RoundingMode.UNNECESSARY)
                .intValueExact();
        int base = Math.floorDiv(paise, qty);
        int remainder = Math.floorMod(paise, qty);
        int sum = 0;
        for (int index = alreadyReturned; index < alreadyReturned + take; index++) {
            sum += base + (index < remainder ? 1 : 0);
        }
```

Three units at 4.00 with a 2.00 extra have line payable 10.00. The first returned unit is 3.34 and the other two together are 6.66 (`SaleReturnRulesTest.java:22-33`). A full return of every unit equals the bill payable (`SaleReturnRulesTest.java:36-46`). A line whose net is zero refunds zero even if an extra amount was passed (`SaleReturnRulesTest.java:48-54`).

Return codes are `RET-` plus the max existing suffix plus one. Gaps are not reused. Numbers under 1000 are zero-padded to three digits (`SaleReturnRules.java:40-51`, `:166-187`). `RET-001` then `RET-004` if `RET-003` is the current max (`SaleReturnRulesTest.java:64-68`).

Stock and numbers:

- Creates and returns lock `pharmacy` with `SELECT id FROM pharmacy WHERE id = :id FOR UPDATE` before reading stock or allocating (`StockStore.java:91-96`, `BillService.java:47`, `SaleService.java:107`, `OnlineInvoiceService.java:49`). Purchases use the same lock (`DistributorStore.java:73`). The bill counter row is also `FOR UPDATE` (`BillStore.java:30-47`). The first counter value is 1.
- Decrement updates only when `qty >= units` (`StockStore.java:420-431`). Failure is 409 and the transaction rolls back. Restore adds qty only when the batch row exists (`StockStore.java:406-417`).
- `returned_qty` increases only when the new total is still ≤ qty (`BillStore.java:378-390`). The quote checks the same limit first.

List rules are in section 4. Authorization rules are in section 4. Database checks are in section 6.

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-BILLING-001 | Counter patient name is trimmed and must be non-empty | validation | `BillRules.java:95-98` | 400 `Patient name is required` |
| BR-BILLING-002 | Counter phone is exactly ten digits. Online phone keeps the last ten digits of a stripped number, then the same ten-digit check | validation | `BillRules.java:99-102`; `OnlineInvoiceRules.java:50-59`; `OnlineInvoiceService.java:56-58`. Database `bill_phone` in `V15__bills.sql:21` | 400 `Phone is not valid`. A value that bypassed Java would fail the check constraint |
| BR-BILLING-003 | Counter pay mode is `cash` or `credit`. Credit under the exact names `Walk-in` and `Kiosk (self-order)` is refused | validation | `BillRules.java:103-109` | 400 `Payment type is not available` or `Credit needs a customer name` |
| BR-BILLING-004 | At least one counter line. Each line is an object with a batch, a product id, and an integer qty of at least 1. A blank product id uses the detail `Batch was not found` | validation | `BillRules.java:110-136` | 400 for a bad line, batch, or qty. 404 when the product id is blank |
| BR-BILLING-005 | A discount is `none`, `percent`, or `flat`. Missing means none and zero. Value is a non-negative number. Percent cannot exceed 100. Type `none` stores zero | validation | `BillRules.java:241-272`. Database `V16__bill_extra_discount.sql:5-7` | 400 `Discount is not valid` |
| BR-BILLING-006 | Same product and batch on one bill are merged. Quantities add. The first line's discount is kept | calculation | `BillRules.java:154-161` | No error. Later discounts are dropped |
| BR-BILLING-007 | Counter batch must exist, with a known prescription flag and GST, unexpired relative to the Kolkata month, and enough qty | validation | `BillRules.java:167-183`, `:294-299` | 404 batch missing, 409 short stock, 400 for the other three |
| BR-BILLING-008 | A prescription line requires doctor and prescription number. Those fields are stored only then | constraint | `BillRules.java:212-223` | 400 `Prescribed by is required` or `Prescription number is required` |
| BR-BILLING-009 | The winning active offer is the greatest positive unit saving. Ties prefer a product offer, then a higher numeric code suffix | calculation | `BillRules.java:302-358`; `JdbcActiveOffers.java:24-28` | No offer means zero offer saving |
| BR-BILLING-010 | Offer percent is of MRP. Any other offer type is a flat amount capped at MRP. Line percent or flat then applies to the post-offer price and cannot push the unit below zero | calculation | `BillRules.java:187-194`, `:275-283`, `:353-358` | No error when a flat is capped |
| BR-BILLING-011 | Subtotal is MRP times qty. Payable starts as unit price times qty. The bill discount is taken from that payable and capped the same way. Discount reported is line savings plus the bill extra | calculation | `BillRules.java:202-238` | Payable stays ≥ 0 because the flat extra is capped |
| BR-BILLING-012 | Every money step is half-up to two decimal places | calculation | `BillRules.java:360-362` | Not a client error |
| BR-BILLING-013 | Bill number is the pharmacy prefix plus a four-digit counter, starting at 1, allocated under the pharmacy row lock | default | `BillRules.java:86-89`; `BillStore.java:30-47`; `JdbcInvoiceNumbers.java:19-26` | A null prefix becomes an empty prefix |
| BR-BILLING-014 | Counter stock is decremented only if the batch still has the units. The write is one transaction with the insert | constraint | `BillService.java:43-63`; `StockStore.java:420-431` | 409 `Not enough stock`, transaction rolls back |
| BR-BILLING-015 | Counter create requires `billing:create` unless the caller is the pharmacy owner. The pharmacy id comes only from the principal | authorization | `BillService.java:45-46`, `:156-171`; `Access.java:30-48` | 403 `Bills cannot be created` |
| BR-BILLING-016 | Online `COD` is cash. Online `CARD` and `UPI` are credit. Other methods are refused | calculation | `OnlineInvoiceRules.java:40-47` | 400 `Payment type is not available` |
| BR-BILLING-017 | Online lines are filled from earliest expiry, then batch number. Short stock fails. Null GST is stored as 0. Expired batches are not rejected | calculation | `OnlineInvoiceRules.java:89-151` | 409 `Not enough stock` |
| BR-BILLING-018 | Online header merchandise, discount, and payable are the caller's figures. Line discount is zero and the bill extra is none. Channel is `online` and `order_id` is set | calculation | `OnlineInvoiceService.java:88-104`; `V52__bill_channel.sql:14-21` | Unique `(pharmacy_id, order_id)` is an unmapped database error on a duplicate |
| BR-BILLING-019 | A pharmacy that supplies the whole order takes every order-level fee. A split order takes a merchandise share. Empty fees or non-positive merchandise add nothing | calculation | `OnlineInvoiceRules.java:67-87`; caller `StaffOrderService.java:249-267` | Not a client error on the billing side |
| BR-BILLING-020 | A return needs a positive total qty. Zero lines are skipped. Duplicate or non-integral positions are refused. Qty must be an integer ≥ 0 | validation | `SaleReturnRules.java:53-93` | 400, details in section 4 |
| BR-BILLING-021 | Returned qty cannot exceed qty still out. The quote and the `returned_qty` update both enforce it | constraint | `SaleReturnRules.java:113-117`; `BillStore.java:378-390`; `V17__sale_returns.sql:3` | 400 `Return is more than the quantity sold` |
| BR-BILLING-022 | Bill extra is shared across positive line nets. The last positive line absorbs the rounding remainder | calculation | `SaleReturnRules.java:125-149`; also when a sale is read, `SaleService.java:185-206` | A zero net does not absorb extra (`SaleReturnRules.java:137-138`) |
| BR-BILLING-023 | Refund paise are the line payable split across the original units, remainder to the earliest units, and a later return continues at `returnedQty` | calculation | `SaleReturnRules.java:152-164` | `intValueExact` throws if the payable is not already two decimals, which the quote's `money` call prevents for values it just scaled |
| BR-BILLING-024 | The next return code is one past the highest `RET-` number. Gaps are not reused | default | `SaleReturnRules.java:40-51`, `:166-187`; `BillStore.java:342-347` | Insert collision would be a database error. The pharmacy row lock makes same-pharmacy writers queue |
| BR-BILLING-025 | A return restores stock before it records `returned_qty`. A missing batch fails the whole transaction | state transition | `SaleService.java:103-143` | 404 `Batch was not found` |
| BR-BILLING-026 | List and read require `sales:read`. Return requires `sales:return`. Owner bypasses both | authorization | `SaleService.java:44`, `:89`, `:105`; `SaleReturnRules.java:14-15` | 403 `Sales cannot be read` or `Sales cannot be returned` |
| BR-BILLING-027 | Page defaults to 1 and size to 25, maximum 100. Text search is a case-insensitive contains on id, invoice, patient, type, and line name, product, and batch. Type is `sale`, `return`, or blank. Channel is `counter`, `online`, or blank. Dates are inclusive Kolkata dates and must be ordered | validation | `PageQuery.java:7-37`; `DayRange.java:13-19`; `SaleService.java:288-307`; `BillStore.java:423-447` | 400 as in section 4 |
| BR-BILLING-028 | The list is newest first. Month stats are the current Kolkata month and ignore the list filters. Net is sales minus returns | calculation | `BillStore.java:285-290`, `:309-328`; `SaleService.java:68-81` | Net may be negative |
| BR-BILLING-029 | A sale id is a bill number first, then a return code, only inside the caller's pharmacy | constraint | `SaleService.java:91-100` | 404 `Sale was not found` |
| BR-BILLING-030 | HTTP beans and stores are created only on `local`, `prod`, and `identity-it` | constraint | `BillController.java:14`; `BillStore.java:21`; `IdentityConfiguration.java:33-34` | Other profiles do not map these routes |
| BR-BILLING-031 | `billing:read` does not authorize any billing route | authorization | Defined at `BillRules.java:15`. No use under `pharmacy_server_billing/src/main` | A staff user with only `billing:read` cannot post a bill (`BillControllerTest.java:42-49`) |

The phone check, non-negative money, GST membership, extra percent cap, and return quantity cap are enforced again in SQL (section 6). Those checks match the Java rules for values Java is willing to insert, except GST: Java accepts any non-null integer on the counter and turns a null online GST into 0, while SQL allows only 0, 5, 12, and 18. Pay mode `credit` is allowed in Java and, after the CRM migration, in SQL. It was not allowed by this module's original check.

## 6. Data Used and Produced

Reads:

- `pharmacy` row lock and `invoice_prefix` (`StockStore.java:91-96`, `JdbcInvoiceNumbers.java:19-26`).
- Stock batches joined to products: product id, name, composition, prescription flag, batch, expiry, qty, MRP, GST (`JdbcCounterStock.java:28-49`).
- Active offer code, title, type, value, scope, product id (`JdbcActiveOffers.java:21-29`).
- For a return: the bill, its lines, and existing return codes (`SaleService.java:110-141`).
- For CRM: every bill's header, unit sum, and whether `prescribed_by` is set; every refund (`JdbcPatientBills.java:24-51`).

Writes, all inside the service transaction:

- Counter create inserts `bill` (`channel` `counter`, `order_id` null) and one `bill_line` per priced line, and increments `bill_counter` (`BillService.java:64-87`, `BillStore.java:50-157`).
- Online create inserts `bill` with `channel` `online` and `order_id`, plus lines (`OnlineInvoiceService.java:86-109`).
- Return inserts `sale_return` and `sale_return_line`, and adds to `bill_line.returned_qty` (`SaleService.java:133-148`, `BillStore.java:349-391`).
- Stock qty goes down on create and up on return. No bill or return is deleted or updated in place, other than `returned_qty` and the counter.

Models after all five migrations:

- `bill_counter`: `pharmacy_id` PK references `pharmacy` on delete cascade, `last_number` > 0 (`V15__bills.sql:1-5`).
- `bill`: PK `(pharmacy_id, number)`. Patient name and phone required. Doctor and prescription nullable. `pay_mode` required. `sold_at` timestamptz. `subtotal`, `discount`, `payable` numeric(12,2) ≥ 0. Phone must match ten digits (`V15__bills.sql:7-23`). Extra type `none`, `percent`, or `flat`, values ≥ 0, percent value ≤ 100 (`V16__bill_extra_discount.sql:1-7`). `channel` `counter` or `online`. A counter row must have a null `order_id`. An online row must have one. `order_id` references `customer_order`. Unique `(pharmacy_id, order_id)` where `order_id` is not null (`V52__bill_channel.sql:1-21`). Original `bill_pay` allowed only `cash` (`V15__bills.sql:20`). CRM migration replaces it with `cash` or `credit` (`apps/pharmacy_server/pharmacy_server_crm/src/main/resources/db/migration/V19__crm.sql:1-4`) and adds index `bill_patient_phone`.
- `bill_line`: PK `(pharmacy_id, bill_number, position)`, cascade from the bill. Qty ≥ 1. GST in `0, 5, 12, 18`. MRP, unit price, and discount ≥ 0 (`V15__bills.sql:25-46`). `returned_qty` between 0 and qty (`V17__sale_returns.sql:1-3`).
- `sale_return`: PK `(pharmacy_id, code)`, cascade from the bill, amount ≥ 0 (`V17__sale_returns.sql:5-14`).
- `sale_return_line`: PK `(pharmacy_id, return_code, position)`, cascade from the return, qty ≥ 1, amount ≥ 0 (`V17__sale_returns.sql:16-27`). There is no foreign key from `bill_position` to `bill_line`.
- Indexes: `bill_sold` on `(pharmacy_id, sold_at desc, number desc)`, `sale_return_recorded` on `(pharmacy_id, recorded_at desc, code desc)` (`V18__list_pages.sql:1-3`). The same script also indexes `purchase_return`, `inventory_product`, and `pharmacy`, which this module does not own (`V18__list_pages.sql:5-11`).

Transactions: `BillService.create`, `SaleService.createReturn`, and `OnlineInvoiceService.create` are `@Transactional`. List and read are `@Transactional(readOnly = true)` (`SaleService.java:41`, `:87`). `ApiProblem` is a `RuntimeException`, so a thrown failure rolls the transaction back (`ApiProblem.java:5`). The bill row lock is held for the return. The pharmacy row lock is held for creates and returns. Read of a sale does not lock.

Events published or consumed: none in this module.

Sensitive data: patient name, phone, prescribing doctor, and prescription number, plus amounts. Stored in the clear. Returned to any caller who passes the route's permission check. This module does not encrypt them and does not log them. Phones are also a CRM join key.

Lineage, counter: JSON body → `BillRules.prepare` → stock and offers → `BillRules.price` → decrement batches → `bill` and `bill_line` → `BillView`. Online: order lines and caller totals → FIFO quote → decrement → `bill` and `bill_line` → bill number. Return: sold lines and extra → quote → restore stock and `returned_qty` → `sale_return` → return document. CRM and reports read those rows later without going back through the pricing types.

## 7. Logging, Monitoring and Error Handling

This module has no logger and no log call. The app log line includes `requestId` from the MDC pattern (`application.yml:25-27`). `ApiExceptionHandler` logs a warning with the request id for `IllegalArgumentException`, and an error with the stack for an unexpected exception (`ApiExceptionHandler.java:26-40`). It does not log `ApiProblem` at all, so a refused bill or a short-stock conflict is not logged by the handler.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| warn | `Rejected request` plus request id | `ApiExceptionHandler.java:27` | request id only | `IllegalArgumentException`. Billing rules do not throw that type |
| error | `Unhandled error` plus request id | `ApiExceptionHandler.java:40` | request id and the exception | Any other exception that is not an `ErrorResponse`, including database check failures |
| none | business refusals | `BillService.java:174-181`, `SaleService.java:301-306`, `OnlineInvoiceService.java:120-139` | not logged | `ApiProblem` |

Audit logging of who created a bill or a return: absent. The bill stores patient and amounts, not the cashier account id. `sold_at` and `recorded_at` are the only times.

Metrics and tracing: none in this module. Correlation is the request id on the error body and on the log pattern. Actuator exposure is health and info at the app (`application.yml:29-33`), not billing-specific.

No try/catch in the module. No retries, no fallbacks. Domain failures are `ApiProblem` mapped as in section 4. `OnlineInvoiceRules.expired` is not a method. `BillRules.expired` catches any parse failure and treats the batch as expired (`BillRules.java:294-299`). `offerNumber` catches a non-numeric suffix and uses 0 (`BillRules.java:346-349`).

Sensitive data in logs: billing code does not put name, phone, or amounts in a log line. An unexpected database exception can include SQL text in the stack that the handler logs at error (`ApiExceptionHandler.java:40`). That is outside this module's messages. Severity: Low for the module's own code, because it does not log the patient fields. The error response `detail` strings are fixed phrases and do not echo the phone.

## 8. Security Considerations

Authentication and authorization are the identity filters plus `Access.pharmacy`, described in section 4. Staff cannot act on another pharmacy: the id is taken from the principal, and queries always bind that id (`BillStore.java:171-187`). A cross-pharmacy read is a 404, not a 403 (`SaleIT.java:123-129`).

`billing:read` is a real permission key (`PharmacyPermissions.java:39`) and the partner console uses it to show the billing screen (`apps/partnerconsole/src/features/billing/model.ts:45`). The server never checks it on these routes. Charging requires `billing:create` only. Reading sales requires `sales:read`, which is a different key. A staff user can be allowed to charge and not to list sales, and the reverse.

Input is bound through `JdbcClient` named parameters. The sales text filter escapes `\`, `%`, and `_` and uses `LIKE ... ESCAPE` (`PageQuery.java:32-37`, `BillStore.java:417-431`). No string concatenation of the request into SQL in this module.

Injection of a second pharmacy id in the body has no effect, because the body has no pharmacy field and the principal supplies it.

Secrets: this module reads none. Local JWT and database settings live in the app profile, not here. Do not copy those values into clients.

Access-control gaps: online invoice creation does not call `Access.pharmacy`. It trusts the orders service to have authorized the pharmacy user and to pass that pharmacy's id (`OnlineInvoiceService.java:47-50`). `PatientBills` likewise trusts CRM. Both are in-process. HTTP still requires a logged-in approved pharmacy user.

Financial data and phone numbers are returned in full to anyone with `sales:read` or to the cashier who just posted. There is no field-level redaction.

The `CARD` and `UPI` to `credit` mapping is a financial-integrity issue more than an authentication issue. See GAP-BILLING-001.

## 9. Testing and Quality

In this module:

- `BillRulesTest` covers offer choice, the MRP percent, tie-break, expiry, null GST, null prescription, the current month still selling, prescription fields, phone, pay mode, credit names, empty lines, qty, a percent over 100, invoice numbers, and the stacked line and bill discount (`BillRulesTest.java:16-203`).
- `SaleReturnRulesTest` covers extra shares, earliest paise, a full return equaling payable, a zero net, an over-return, and return codes (`SaleReturnRulesTest.java:11-68`).
- `OnlineInvoiceRulesTest` covers FIFO, short stock, the full fee, the split fee, `CARD` to credit, and the last ten phone digits (`OnlineInvoiceRulesTest.java:11-63`).
- `BillStoreLookupTest` asserts the search SQL mentions batch, product, name, Kolkata, and the sale-versus-return bill number (`BillStoreLookupTest.java:9-16`). It does not run the query.
- `BillControllerTest` asserts `billing:read` cannot post, and a missed pharmacy lock is 404 before a number is allocated (`BillControllerTest.java:41-63`).
- `SaleControllerTest` asserts `sales:return` cannot list, `sales:read` cannot return, size 101 and a reversed date fail before the store, and page, type, date, and `q` are passed through (`SaleControllerTest.java:45-161`).

`BillIT` and `SaleIT` in `pharmacy_server_app` boot the `identity-it` profile. They show a cash bill `INV-0001` at 48.00 payable with stock reduced, a credit bill, walk-in credit refused without a stock change, prescription and `upi` refused, a foreign pharmacy getting 404 for a missing batch, a return restoring stock, month stats ignoring a backdated sale, an over-return refused, and a deleted batch refusing the return. Those tests match the production rules above.

Untested critical paths:

- `OnlineInvoiceService.create` has no test in this module. FIFO and fees are tested only as pure functions. The insert of caller totals, channel `online`, and null GST stored as 0 are not asserted here.
- Duplicate lines on one bill keeping the first discount (`BillRules.java:154-161`) have no test.
- `SaleReturnRules.prepare` failures (duplicate position, zero qty, bad qty) have no direct test. The over-qty quote is tested.
- Happy-path HTTP JSON for a priced bill is not in `BillControllerTest`. `BillIT` covers that path outside this module.
- No test that a `CARD` or `UPI` invoice becomes patient credit in CRM. That consequence is in `PatientRules`, not in a billing test.

Code smells: `BillStore.bills`, `billItems`, `returns`, and `returnItems` have no production caller (`BillStore.java:159-169`, `:205-227`, `:331-340`). `SaleControllerTest` only asserts `bills` is not called. `BillRules.READ` is unused. `allowed` is copied in `BillService` and `SaleService`. `BillStore.saleUnion` is a large SQL string. No `TODO` or `FIXME`.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-BILLING-001 | data integrity | Online `CARD` and `UPI` are stored as `pay_mode` `credit`. CRM adds every credit payable to that phone's amount owed, and the default online name `Online customer` is not one of the names CRM ignores | `OnlineInvoiceRules.java:40-47`; `OnlineInvoiceService.java:98-102`; `PatientRules.java:121-123`, `:264-268` | Critical | A prepaid card or UPI order becomes patient debt and a credit segment | Confirm the intended tender. If the patient already paid, do not store `credit` |
| GAP-BILLING-002 | rule inconsistency | The counter refuses an expired batch and a null GST. The online quote sorts by expiry but never rejects it, and stores null GST as 0, which passes the GST check | `BillRules.java:175-180`; `OnlineInvoiceRules.java:106-142` | High | An online approval can sell an expired batch and record 0 percent GST | Use the same expiry and GST checks as the counter before decrementing |
| GAP-BILLING-003 | data integrity | Online `subtotal`, `discount`, and `payable` are whatever orders passed in. Priced lines store the order unit price and a zero line discount, so line amounts do not explain the header once fees or an order discount exist | `OnlineInvoiceService.java:88-104`; `OnlineInvoiceRules.java:130-142`; fee add `OnlineInvoiceRules.java:67-73` | High | A report that sums `bill_line` will not match `bill.payable` for an online invoice | Store the fee and the order discount in fields that add up to `payable`, or persist line shares |
| GAP-BILLING-004 | resilience | `POST /pharmacy/bills` has no idempotency key. A double submit creates two bills and decrements stock twice. Online create is protected only by the unique order index, and a duplicate there is an unmapped 500 | `BillController.java:23-26`; `V52__bill_channel.sql:19-21`; `ApiExceptionHandler.java:34-44` | Medium | Duplicate counter sales. A retried online approval that inserts twice surfaces as an unexpected error | A client key for the counter. Map the unique-order failure to a conflict |
| GAP-BILLING-005 | error-handling | GST other than 0, 5, 12, or 18 is accepted by `BillRules` and fails the check constraint as 500. The same is true of any other check Java does not preflight | `V15__bills.sql:44`; `BillRules.java:175-177` only rejects null; `BillService.java:174-181` | Medium | The cashier sees `Unexpected error` instead of a validation detail | Reject a GST outside the allowed set in `BillRules` before insert |
| GAP-BILLING-006 | calculation | Two request lines for the same product and batch keep the first discount and add the quantities | `BillRules.java:154-161` | Medium | A second line discount is silently ignored and the patient is charged the first line's price for the combined qty | Reject the duplicate or define which discount wins, and test it |
| GAP-BILLING-007 | contract mismatch | A return response line's `position` is the index on that return, starting at 0. The request `position` is the bill line. The response does not echo the bill position | `SaleService.java:145-162` | Medium | A client that posts the response position back on the next return can target the wrong line or get an over-return error | Return the bill position as its own field |
| GAP-BILLING-008 | rule inconsistency | Online create does not require doctor or prescription number, and does not read the prescription flag | `OnlineInvoiceRules.quote` has no prescription branch (`OnlineInvoiceRules.java:89-151`); counter rule `BillRules.java:212-223` | Medium | A prescription product can be invoiced online with a null doctor | Apply the counter prescription rule, or record that online orders already enforced it |
| GAP-BILLING-009 | dead code | `billing:read` is not checked by any billing handler. Stock treats that same string as permission to read inventory. `BillStore.bills`, `billItems`, `returns`, and `returnItems` have no production caller | `BillRules.java:15`; `StockService.java:839-844`; `BillStore.java:159-169`, `:205-227`, `:331-340` | Low | A billing-read grant opens inventory and still cannot list sales. Dead queries invite a second list path | Check `billing:read` on a sales read, or stop using it as an inventory key. Delete the unused queries |
| GAP-BILLING-010 | naming drift | This module's `V15` check allows only `cash`. Credit works only after CRM `V19` replaces that check. `V18` in this module indexes purchase returns, inventory products, and pharmacies | `V15__bills.sql:20`; `V19__crm.sql:1-2`; `V18__list_pages.sql:5-11` | Low | Credit inserts fail if the CRM migration is absent. Billing's migration history owns other modules' indexes | Move the pay-mode change next to billing, and leave other tables' indexes in their modules |
| GAP-BILLING-011 | logging | No audit of cashier, and no log line for a refused or successful money write | Section 7. Inserts in `BillService.java:66-80` do not store an account id | Low | A disputed bill cannot be tied to a staff account from this module's tables | Store the actor id if the business needs an audit |
| GAP-BILLING-012 | performance | `PatientBills.sales` and `refunds` load every bill and return for the pharmacy on each CRM read. The sales list also runs a union over all of that pharmacy's history for every page | `JdbcPatientBills.java:24-51`; `BillStore.java:393-411` | Low | A busy pharmacy's patient page and sales page grow without a bound | Page the CRM load, or aggregate in SQL |
| GAP-BILLING-013 | contract mismatch | A blank `productId` is given the detail `Batch was not found`, and that string is mapped to 404. A blank batch number on the same line is 400 `Batch is required` | `BillRules.java:119-126`; `BillService.java:174-176` | Low | The client treats a missing product id as a missing bill resource | Use a 400 detail for a blank product id |

Route appendix check: the four rows match `BillController.java:23` and `SaleController.java:28`, `:41`, `:46`. No appendix row is missing in code. No controller route is missing from the appendix.

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-BILLING-001 | Should a card or UPI online order be patient credit? The code stores it as `credit`, and CRM then treats the payable as money the patient still owes. |
| OQ-BILLING-002 | Should an online invoice refuse expired stock and an unknown GST rate the way the counter does? |
| OQ-BILLING-003 | GST is stored and never turned into a tax amount. Is the patient price tax-inclusive MRP, with GST only a label? |
| OQ-BILLING-004 | Who owns this module? No code owner file names a team. |
| OQ-BILLING-005 | A repeated counter post is a second sale. Is that acceptable, or does the till need a retry key? |
| OQ-BILLING-006 | Month totals ignore the list's date and text filters, by design of `SaleService` and `SaleIT`. Should the counter label that strip as the calendar month even when the table is filtered to another day? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Bill | One invoice in `bill`, counter or online |
| Line net | Unit price times qty, after offer and line discount, before the bill extra |
| Extra | The bill-level discount in `extra_type`, `extra_value`, and `extra_amount` |
| Offer | An active row from `offer`. Type `pct` is a percent of MRP. Any other type is treated as rupees off MRP |
| Payable | What the header says the patient paid or owes. Counter: sum of line nets minus extra. Online: the caller's payable, which orders sets to the pharmacy share plus fee share |
| Channel | `counter` or `online` |
| Return code | `RET-` plus a number, unique per pharmacy |
| Paise split | The line payable in paise, divided across the original units, remainder to the earliest units |
| Fee share | This pharmacy's portion of order-level tax, platform, handling, COD, and instant fees |

### Files reviewed

Module main and test sources, and all five SQL migrations:

- `apps/pharmacy_server/pharmacy_server_billing/pom.xml`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/BillRules.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/OnlineInvoiceRules.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/SaleReturnRules.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/PatientBills.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/BillController.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/BillService.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/BillViews.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/SaleController.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/SaleService.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/SaleViews.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/OnlineInvoiceService.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/store/BillStore.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/store/JdbcPatientBills.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/resources/db/migration/V15__bills.sql`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/resources/db/migration/V16__bill_extra_discount.sql`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/resources/db/migration/V17__sale_returns.sql`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/resources/db/migration/V18__list_pages.sql`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/resources/db/migration/V52__bill_channel.sql`
- `apps/pharmacy_server/pharmacy_server_billing/src/test/java/in/medmate/pharmacy_server/billing/BillRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/test/java/in/medmate/pharmacy_server/billing/OnlineInvoiceRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/test/java/in/medmate/pharmacy_server/billing/SaleReturnRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/test/java/in/medmate/pharmacy_server/billing/store/BillStoreLookupTest.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/test/java/in/medmate/pharmacy_server/billing/web/BillControllerTest.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/test/java/in/medmate/pharmacy_server/billing/web/SaleControllerTest.java`

Called or read far enough to support a claim, not documented in full:

- `apps/pharmacy_server/pom.xml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/billing/BillIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/billing/SaleIT.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/PharmacyPermissions.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/pharmacy/JdbcInvoiceNumbers.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/PageQuery.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/DayRange.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/CounterStock.java`
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/JdbcCounterStock.java`
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/store/StockStore.java` (lock, reduce, restore)
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockService.java` (`billing:read` on inventory, line 839)
- `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/JdbcActiveOffers.java`
- `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/store/OfferStore.java` (list and lock)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderService.java` (invoice path)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/store/OrderStore.java` (`billsForOrder`)
- `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientService.java` (load)
- `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/PatientRules.java` (included names and credit)
- `apps/pharmacy_server/pharmacy_server_crm/src/main/resources/db/migration/V19__crm.sql`
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/store/ReportStore.java` (bill load)
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/store/InsightStore.java` (bill counts)
- `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/web/DashboardService.java` (constructor)
- `apps/partnerconsole/src/features/billing/billing.api.ts`
- `apps/partnerconsole/src/features/sales/sales.api.ts`
- `docs/modules/_module-inventory.md` (billing routes)

`target/` and generated sources were not read.
