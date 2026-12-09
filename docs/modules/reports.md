# Module: Reports

Evidence date: 2026-12-08. Scope is `apps/pharmacy_server/pharmacy_server_reports` plus the callers and tables that change what a report returns. Behavior below is what the code does. Confidence is High unless a sentence says otherwise.

## 1. Overview

A pharmacy user opens one named report for their own pharmacy and either reads it as JSON or downloads the same rows as CSV. The figures cover sales, purchases, GST slabs, profit, expenses, stock, and what credit customers still owe. The report does not file a return, post a journal, or change stock.

The module is a Spring Boot 3.5.6 / Java 21 library on the single `pharmacy_server_app` process. JDBC (`JdbcClient`) loads one pharmacy into a `ReportBooks` value. `ReportRules` is a plain calculator with no Spring types. There is no JPA, no Flyway script in this module, and no message broker. The controller, service, and store beans exist only on profiles `local`, `prod`, and `identity-it` (`ReportController.java:16-17`, `ReportService.java:15-16`, `ReportStore.java:20-21`).

No `CODEOWNERS` file exists. Git history for this path is one commit, `03e8254` on 2026-11-25, author Sanskar, message "Add pharmacy_server so the pharmacy API can deploy with Garage uploads." That commit added the module (8 files, 2678 insertions). It does not name a team.

Maturity: five production Java files, about 2,306 lines, zero `TODO` / `FIXME` / `HACK`. Unit tests cover the calculator and the controller slice. One full-process test, `ReportIT`, lives in `pharmacy_server_app`. `ReportRules.java` is 1,724 lines. The only git change is the commit that introduced the module.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound HTTP is two GET routes. In-process, dashboard and oversight call `ReportStore.load`. Oversight also calls `ReportRules.run` for four report ids. The partner console and the Bruno collection call the HTTP routes. No scheduler, queue consumer, or event listener in this module invokes it.

Outbound, the module calls identity for the current account and the permission check, shared for `ApiProblem`, and Postgres through `JdbcClient`. It does not call another feature module's Java types. It reads tables those modules migrate. Maven dependencies are `pharmacy_server_shared`, `pharmacy_server_identity`, and the Spring web and JDBC starters (`pharmacy_server_reports/pom.xml:16-39`).

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Pharmacy staff HTTP client | HTTP GET | JSON report and CSV download | `ReportController.java:26-50` |
| Inbound | partnerconsole | HTTP GET | Report page and the button labeled Excel, which saves CSV | `apps/partnerconsole/src/features/reports/reports.api.ts:15-34`, `ReportPage.tsx:238-241` |
| Inbound | Bruno `reports` | HTTP GET | Example calls for `gstr1` and its export | `bruno/pharmacy-server/reports/get-report.bru:7-8`, `export-report.bru:7-8` |
| Inbound | dashboard | function | `DashboardService.read` loads books, then `DashboardRules.build` (not `ReportRules.run`) | `DashboardService.java:41-42` |
| Inbound | oversight | function | Fleet score and insight detail load books. Detail also runs `sales-summary`, `pnl` (selected range and current month), `gstr3b`, and `receivable-ageing` | `InsightService.java:43-44`, `InsightService.java:60-71`, `InsightRules.java:150-154` |
| Outbound | identity | function | `Current.require`, `Access.pharmacy` | `ReportController.java:32`, `ReportService.java:50-62` |
| Outbound | shared | function | `ApiProblem` becomes ProblemDetail | `ReportService.java:39-44`, `ApiExceptionHandler.java:17-22` |
| Outbound | Postgres | JDBC read | Bills, returns, purchases, expenses, repayments, distributor payments, stock, active offers | `ReportStore.java:30-121` |
| Outbound | Clock | function | "Today" and the default month, zone `Asia/Kolkata` | `ReportService.java:41`, `IdentityConfiguration.java:39-41` |

`apps/admin` has no call to `/pharmacy/reports`. The route appendix lists both handlers and no others (`docs/modules/_module-inventory.md` reports rows). Re-read of `ReportController` found no third route.

```mermaid
flowchart LR
  console[partnerconsole]
  bruno[Bruno examples]
  console -->|GET JSON or CSV| controller[ReportController]
  bruno -->|GET JSON or CSV| controller
  controller --> service[ReportService]
  service --> access[Access.pharmacy]
  service --> rules[ReportRules]
  service --> store[ReportStore.load]
  store --> db[(Postgres)]
  dash[DashboardService] --> store
  dash --> dashRules[DashboardRules]
  insight[InsightService] --> store
  insight --> rules
  insight --> dashRules
```

## 3. What It Contains

```text
pharmacy_server_reports/
  pom.xml
  src/main/java/.../reports/ReportBooks.java      immutable books the store fills
  src/main/java/.../reports/ReportRules.java      catalog, date window, 23 calculators, CSV
  src/main/java/.../reports/store/ReportStore.java  JDBC load for one pharmacy
  src/main/java/.../reports/web/ReportController.java
  src/main/java/.../reports/web/ReportService.java
  src/test/java/.../reports/ReportRulesTest.java
  src/test/java/.../reports/web/ReportControllerTest.java
```

No `src/main/resources`. No Flyway. No `package-info.java`.

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `ReportController` | `GET /pharmacy/reports/{id}` returns `ReportRules.Result`. Export sets `text/csv` and `Content-Disposition` | `ReportController.java:26-50` |
| `ReportService` | Permission, known id, date window, load, calculate | `ReportService.java:27-63` |
| `ReportRules` | Catalog of 23 ids, window, row math, CSV | `ReportRules.java:52-141`, `ReportRules.java:1583-1608` |
| `ReportBooks` | Bills, returns, purchases, expenses, repayments, payments, products, offers | `ReportBooks.java:8-17` |
| `ReportStore` | Fifteen parameterized reads, pharmacy id from the caller | `ReportStore.java:30-121` |

Configuration this module reads: none. No `@Value`, no feature flag, no env var. The process clock bean is `Clock.systemUTC()` (`IdentityConfiguration.java:39-41`). The service shifts it to `Asia/Kolkata` before taking today's date (`ReportService.java:41`, `ReportRules.java:23`).

Scheduled jobs, listeners, and consumers: N/A, because this module has no `@Scheduled`, `@EventListener`, Kafka, Rabbit, or JMS code.

The 23 ids in `catalog()`, in that order. `snapshot` true means the row math ignores `from` and `to` and the label is `As of today`.

| Id | Name in the JSON | snapshot |
| --- | --- | --- |
| `gstr1` | GSTR-1 (Sales) | no |
| `pnl` | Profit And Loss Report | no |
| `sales-summary` | Sales Summary | no |
| `gstr2` | GSTR-2 (Purchase) | no |
| `gstr3b` | GSTR-3b | no |
| `audit-trail` | Audit Trail | no |
| `bill-wise-profit` | Bill Wise Profit | no |
| `cash-bank` | Cash and Bank Report (All Payments) | no |
| `daybook` | Daybook | no |
| `expense-category` | Expense Category Report | no |
| `expense-transaction` | Expense Transaction Report | no |
| `purchase-summary` | Purchase Summary | no |
| `item-by-party` | Item Report By Party | no |
| `item-sales-purchase` | Item Sales and Purchase Summary | no |
| `low-stock` | Low Stock Summary | yes |
| `rate-list` | Rate List | yes |
| `stock-detail` | Stock Detail Report | yes |
| `stock-summary` | Stock Summary | yes |
| `receivable-ageing` | Receivable Ageing Report | yes |
| `party-by-item` | Party Report By Item | no |
| `party-ledger` | Party Statement (Ledger) | no |
| `party-outstanding` | Party Wise Outstanding | yes |
| `sales-category-wise` | Sales Summary - Category Wise | no |

`ReportRules.java:1584-1607`. The partner console catalog lists the same 23 ids, names, and descriptions (`apps/partnerconsole/src/features/reports/catalog.ts:11-113`). Its `SNAPSHOT_REPORTS` set matches the six snapshot ids (`model.ts:12-19`).

## 4. Interfaces: Requests and Responses

Beans and routes exist only on `local`, `prod`, and `identity-it`. On any other profile the controller is not registered. Confidence: High.

There is no list route. An id that is not in the catalog is HTTP 404, not an empty report.

### Shared request

| Input | Type | Required | Constraint | Default |
| --- | --- | --- | --- | --- |
| `Authorization` | `Bearer` JWT | Required on `local`, `prod`, `identity-it` | Identity security chain. These paths are not in `permitAll` | None. Missing or rejected session never reaches the controller |
| `id` | path string | Required | Case-sensitive catalog key | None |
| `from` | query string | Optional | ISO local date `YYYY-MM-DD`, together with `to` | If both `from` and `to` are absent or blank, the calendar month of today in `Asia/Kolkata` |
| `to` | query string | Optional | Same, and `from` must not be after `to` | Same |

Both dates must be sent together. One side only, a blank paired with a date, a value `LocalDate.parse` rejects, or `from` after `to` is 400 with detail `The date range is not valid.` (`ReportRules.java:56-76`, `ReportService.java:42-44`). There is no maximum span. `all` in the partner console sends `2000-01-01` through today (`model.ts:88`).

No body. No page, sort, party, or item query. No idempotency key. No rate limit in this module. No `/v1` prefix. Pagination and row search in the partner console happen in the browser after the full payload (`ReportPage.tsx:59-61`, page size 25).

### Shared success body (`GET /pharmacy/reports/{id}`)

HTTP 200. Jackson serializes the `Result` record. No `JsonInclude` on that type and no `spring.jackson.default-property-inclusion` in `application.yml`, so null `totals` and `note` are sent as JSON null. Confidence: High.

| Field | JSON type | Meaning |
| --- | --- | --- |
| `id`, `name`, `description` | string | Catalog id and the name and description in the table above |
| `from`, `to` | string | The window that was applied, `YYYY-MM-DD`, including snapshot reports |
| `label` | string | `As of today` when snapshot, else `dd MMM yyyy` or `dd MMM yyyy – dd MMM yyyy` in English (`ReportRules.java:84-86`) |
| `columns` | array of `{key, label, money, num}` | `money` means a 2-decimal string amount. `num` means a JSON number that is a count |
| `rows` | array of arrays | Mixed strings and numbers. Amounts are strings from `BigDecimal` scale 2, half up |
| `totals` | array or null | A total row, or null when the report has no total line |
| `note` | string or null | A fixed sentence, an empty-period sentence, or null |

### Shared errors

Filter and security responses are `application/problem+json` with `type`, `title`, `status`, `detail`, `requestId` (`ProblemResponses.java:18-28`). `ApiExceptionHandler` sets `title`, status, `detail`, and `requestId` on `ProblemDetail` (`ApiExceptionHandler.java:17-22`).

| HTTP | Title | Detail | When |
| --- | --- | --- | --- |
| 401 | Unauthorized | `Sign in is required` | No authenticated principal. Entry point (`IdentityConfiguration.java:116-122`) or `Current.require` (`Current.java:12-16`) |
| 401 | Unauthorized | `Session was not accepted` | Bearer token did not parse, account missing, or account disabled (`JwtFilter.java:44-72`) |
| 401 | Unauthorized | `This pharmacy is restricted.` | Staff of a pharmacy whose owner account is disabled (`JwtFilter.java:75-78`) |
| 403 | Forbidden | `Pharmacy is not approved` | Pharmacy account whose verification is not `APPROVED`. Gate runs before the service (`PharmacyGateFilter.java:27-33`) |
| 403 | Forbidden | `Reports cannot be read` | Read route. `Access.pharmacy` failed: not an approved pharmacy user of this pharmacy, or staff without `reports:read` (`ReportService.java:27-28`, `Access.java:30-48`) |
| 403 | Forbidden | `Reports cannot be exported` | Export route, same check with `reports:export` |
| 404 | Not found | `This report is not available.` | Id not in the catalog. Checked after the permission (`ReportService.java:38-39`) |
| 400 | Bad request | `The date range is not valid.` | Window problem above |
| 500 | Unexpected error | `Unexpected error` | Any other exception, including a SQL failure (`ApiExceptionHandler.java:35-44`) |

Owner role skips the permission key and still must be an approved pharmacy user (`Access.java:45-46`). Staff need the exact key. The two keys are independent (`ReportControllerTest.java:49-58`). A platform admin is authenticated and passes the pharmacy gate (the gate only blocks unapproved pharmacy accounts) and then gets 403 from `Access.pharmacy` because the account type is not `PHARMACY`. Confidence: High.

### `GET /pharmacy/reports/{id}`

Auth: shared table, permission `reports:read` (`ReportRules.READ`, `ReportRules.java:21`).

Example that the controller test locks, empty books, clock `2026-11-13T08:00:00Z` (still 13 Nov in Kolkata):

`GET /pharmacy/reports/gstr1` with a staff principal that has `reports:read`.

```json
{
  "id": "gstr1",
  "name": "GSTR-1 (Sales)",
  "from": "2026-11-01",
  "to": "2026-11-30",
  "note": "No outward supplies in this period."
}
```

`ReportControllerTest.java:42-48`. Columns and description are also on the body. The test does not assert them.

### `GET /pharmacy/reports/{id}/export`

Auth: `reports:export`. Same query rules. Same calculator. HTTP 200, `Content-Type: text/csv`, `Content-Disposition: attachment; filename="{id}.csv"` (`ReportController.java:35-50`). The controller test expects `attachment; filename="gstr1.csv"` (`ReportControllerTest.java:52-55`).

CSV is the column labels, then each row, then the totals row when `totals` is not null. `name`, `from`, `to`, `label`, and `note` are not in the file (`ReportRules.java:128-141`). Cells containing comma, quote, or newline are quoted, and quotes are doubled (`ReportRules.java:1474-1479`). No UTF-8 BOM.

Example first line for `gstr1`: `GST slab,Qty,Taxable,CGST,SGST,Total tax,Total` (`ReportRulesTest.java:112-113`).

The partner console saves that body as `{id}.csv` and labels the button Excel (`ReportPage.tsx:95-101`, `ReportPage.tsx:238-241`). PDF on that page is `window.print()`, not this route.

### Variant contract

Every id below uses the shared auth, query, and errors. Read needs `reports:read`. Export needs `reports:export` and returns the CSV of the same columns. Snapshot ids still 400 on a bad window. The partner console omits `from` and `to` for snapshot ids, so the server fills the current month and the label stays `As of today` (`ReportPage.tsx:35-45`).

Amounts in examples are the synthetic `ReportRulesTest` fixture for 1–30 Nov 2026 unless noted. Phones from that fixture are not copied here.

#### `gstr1`

Outward supplies grouped by HSN and GST percent. Columns: HSN, GST slab, Qty, Taxable, CGST, SGST, Total tax, Total. A missing HSN is `—`. A group with quantity 0 and total 0 is dropped. Totals row label `TOTAL` when any group remains. Empty note: `No outward supplies in this period.` Period example row: `["300490", "18%", 3, "300.00", "27.00", "27.00", "54.00", "354.00"]` (`ReportRulesTest.java:18-20`).

#### `gstr2`

Same columns and total as `gstr1`, on purchases. Empty note: `No inward supplies in this period.` Period example row: `["12%", 10, "100.00", "6.00", "6.00", "12.00", "112.00"]` (`ReportRulesTest.java:25-26`).

#### `gstr3b`

Always two rows and a totals row. Columns: Description, Taxable value, Tax. Row 0 is `3.1 Outward taxable supplies`. Row 1 is `4. Eligible ITC (inward)`. Totals label is `Net GST payable` when output tax minus input tax is >= 0, else `Net GST credit`. The amount is the absolute value. `note` is null. Period example: outward taxable `300.00` tax `54.00`, inward `100.00` / `12.00`, totals `["Net GST payable", "", "42.00"]` (`ReportRulesTest.java:31-34`). Oversight reads tax from column index 2 and treats a totals label containing `credit` as a credit position (`InsightRules.java:362-382`).

#### `pnl`

Columns: Particulars, Amount. Always five rows: Taxable sales, COGS, Gross profit, Expenses, Net profit. No totals row. Note is always `COGS uses the sold batch rate.` Period example: `300.00`, `140.00`, `160.00`, `118.00`, `42.00` (`ReportRulesTest.java:45-53`). Oversight reads those particular labels (`InsightRules.java:175-178`, `InsightRules.java:491-500`).

#### `sales-summary`

Columns: Particulars, Amount. Always four rows: Cash sales, Credit sales, Total sales, Average bill. No totals row. Note is always `{bills} bills · {units} units`, including zeros. Period example note: `2 bills · 3 units` (`ReportRulesTest.java:74`). Oversight parses that note with `(\d+) bills · (\d+) units` and reads `Total sales` (`InsightRules.java:24`, `InsightRules.java:153-154`, `InsightRules.java:503-511`).

#### `audit-trail`

Columns: Time, Document, Type, Party, Amount, Status. No totals row. Empty note: `No documents in this period.` Sort: timestamp descending, then document id ascending. Types the builder emits: Sale, Sale return, Purchase, Purchase return, Expense, Repayment, Distributor payment. No row fixture in `ReportRulesTest` or `ReportIT`.

#### `bill-wise-profit`

Columns: Invoice, Date, Party, Sale (ex-GST), COGS, Profit, Margin. One row per bill whose sale date is in the window, date then invoice number. Totals: `TOTAL` and the three money columns when any row exists. Empty note: `No sales in this period.` Margin is an integer percent string. Period example: `INV-1` / `02 Nov 2026` / `100.00` / `50.00` / `50.00` / `50%`, then `INV-3` / `100.00` / `40.00` / `60.00` / `60%` (`ReportRulesTest.java:39-43`).

#### `cash-bank`

Columns: Payment mode, Account, Bills, Collected. Always four rows and a totals row, even when every amount is zero. Rows: Cash sales / Cash, Cash repayments / Cash, UPI / Bank, Card / Bank. `note` is null. Period example: cash sales 1 bill `236.00`, cash repayments 0, UPI 1 bill `50.00`, card 0 (`ReportRulesTest.java:55-61`).

#### `daybook`

Columns: Day, Net sales, Purchases, Net cash flow. One row per date that has a sale or a purchase move, oldest first. Totals when any row exists. Empty note: `No activity in this period.` Day text is `dd MMM yy`. Period example includes `02 Nov 26` / `236.00` / `0.00` / `236.00` (`ReportRulesTest.java:63-68`).

#### `expense-category`

Columns: Category, Entries, Taxable, GST, Amount. Largest amount first, then category name. Totals when any row exists. Empty note: `No expenses recorded in this period.` Period example: `["Rent Expense", 1, "100.00", "18.00", "118.00"]` (`ReportRulesTest.java:70-71`).

#### `expense-transaction`

Columns: Expense no, Date, Paid to, Category, Mode, Amount. Newest date first, then expense number descending. Totals on the amount column. Same empty note as the category report. Period example: `EXP-1001`, `10 Nov 2026`, `Landlord`, `Rent Expense`, `Cash`, `118.00` (`ReportRulesTest.java:72-73`).

#### `purchase-summary`

Columns: GRN, Date, Supplier, Invoice no, Items, Taxable, GST, Total. Purchase date then code. Items is the number of purchase lines, not units. Totals sum line counts and money. Empty note: `No purchases in this period.` Purchase returns are not rows. No row fixture in the report tests. `ReportIT` posts a purchase but does not read this id.

#### `item-by-party`

Columns: Item, Party, Qty, Value (ex-GST). Value descending, then the first column. Totals on qty and value. Empty note: `No sales in this period.` Lines with an empty product id are skipped. No row fixture in the report tests.

#### `party-by-item`

Same math as `item-by-party` with the columns swapped to Party, Item, Qty, Value (ex-GST). Same sort, totals, and empty note. No row fixture in the report tests.

#### `item-sales-purchase`

Columns: Item, Sold qty, Sold value, Purch qty, Purch value, In stock. Sold value descending, then item name. Rows whose sold and purchased qty and value are all zero are dropped. Totals leave In stock blank. Empty note: `No item movement in this period.` In stock is current units, not the period movement. No row fixture in the report tests.

#### `low-stock`

Snapshot. Columns: Item, Category, In stock, Reorder level, Rack, Status. Name order. No totals row. Empty note: `No items at or below reorder level.` Status is `Out of stock` when units are 0, otherwise `Low`. Fixture rows: Crocin, Tablet, 5, 20, `A1`, `Low`; Zinc, em dash, 0, 5, em dash, `Out of stock` (`ReportRulesTest.java:88-91`).

#### `rate-list`

Snapshot. Columns: Item, Pack, GST, MRP, Sale price, Rack. Name order. No totals row. Empty note when there are no products: `No items in stock.` A product with no batches is still a row. Fixture first row: Crocin, `10's`, `18%`, `118.00`, `112.00`, `A1` (`ReportRulesTest.java:92-93`). Sale price is MRP minus a flat 6 offer.

#### `stock-detail`

Snapshot. Columns: Item, Batch, Expiry, To expiry, Qty, MRP, PTR, Value. Product name, then batch number. Batches with qty <= 0 are skipped. Totals on qty and value. Empty note: `No batches in stock.` Fixture first row: Crocin, `B1`, `2027-06`, `7mo`, 5, `118.00`, `50.00`, `250.00`. A batch expiring before the current month shows `Expired` in To expiry (`ReportRulesTest.java:94-97`).

#### `stock-summary`

Snapshot. Columns: Item, Category, In stock, MRP, Stock value, Status. Name order. Totals on units and value. Empty note when there are no products: `No items in stock.` Zero-qty products are still rows. Fixture includes Crocin `Low`, Old `Expired`, Ok `OK`, Zinc `Out` (`ReportRulesTest.java:98-104`).

#### `receivable-ageing`

Snapshot. Columns: Party, Invoice, Outstanding, Age (days), Bucket. Oldest age first, then invoice number. Totals on outstanding. Empty note: `No outstanding receivables.` Label is `As of today` even when `from` and `to` are a month (`ReportRulesTest.java:79-80`). Fixture shape: party Beena, invoices with outstanding `68.00` age 43 bucket `31–60`, and `118.00` age 8 bucket `0–30` (`ReportRulesTest.java:81-84`). Oversight groups column index 4 and sums column index 2 (`InsightRules.java:385-406`).

#### `party-ledger`

Not a snapshot. Columns: Party, Phone, Bills, Total billed, Received, Outstanding. Billed amount descending, then name. Totals on bills and the three amounts. Empty note: `No party activity in this period.` Phone is the patient phone. No row fixture in the report tests. Outstanding is the all-time balance, not billed minus received for the window (see BR-REPORTS-032).

#### `party-outstanding`

Snapshot. Columns: Party, Phone, Outstanding, Oldest due (days). Largest outstanding first, then name. Totals on outstanding. Empty note: `No party has outstanding dues.` Fixture shape: Beena, that party's phone, `186.00`, oldest 43 (`ReportRulesTest.java:85-86`). `ReportIT` asserts one row, party name Beena, outstanding `20.00`, label `As of today`, after a credit sale and a partial repayment (`ReportIT.java:137-141`).

#### `sales-category-wise`

Columns: Category, Qty, Taxable, GST, Total. Taxable descending, then category. Totals on all four numbers. Empty note: `No sales in this period.` Category is the product type, or an em dash when the product or the type is missing. No row fixture in the report tests.

## 5. Business Rules and Validations

The same money rule is one place: `money` sets scale 2, half up, and null becomes `0.00` (`ReportRules.java:1455-1459`). GST percents are not re-checked against the database checks. A stored rate is used as an integer.

Sale and purchase movement is shared. A sale line becomes a move on the bill's Kolkata date for the full sold quantity and the line's share of the inclusive price. A sale return becomes a negative move on the return's Kolkata date. A return with no lines is one move: quantity 0, GST 0, empty product, inclusive equal to the header amount negated (`ReportRules.java:1085-1146`). Purchase lines are exclusive: taxable is rate times qty, tax is that times GST percent. A purchase return negates the matching purchase line. A return line whose position is not on the purchase is skipped (`ReportRules.java:1149-1191`). `free_qty` is never selected.

Line inclusive price is `unit_price * qty` minus that line's share of `extra_amount`. Shares go to positive lines in position order. The last positive line gets the remainder (`ReportRules.java:1253-1291`). That matches the allocation billing uses for a bill-level discount. Line discounts are already inside `unit_price` (`BillRules.java:187-194`). Confidence: High.

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-REPORTS-001 | Read requires an approved pharmacy owner, or approved staff of that same pharmacy with `reports:read`. The pharmacy id comes from the principal. | authorization | `ReportService.java:27-28`, `ReportService.java:50-62`, `Access.java:30-48` | 403 `Reports cannot be read`. Unapproved pharmacy accounts are 403 earlier from the gate |
| BR-REPORTS-002 | Export uses the same account test with `reports:export`. A read key does not export. An export key does not read. | authorization | `ReportService.java:32-34`, `PharmacyPermissions.java:49-50` | 403 `Reports cannot be exported` |
| BR-REPORTS-003 | The id must be one of the 23 catalog keys. | validation | `ReportService.java:38-39`, `ReportRules.java:52-54` | 404 `This report is not available.` |
| BR-REPORTS-004 | Both dates blank: first through last day of today's month in `Asia/Kolkata`. Both present: inclusive ISO dates, `from` not after `to`. One side only or unparseable: rejected. | validation / default | `ReportRules.java:56-76`, `ReportService.java:41-44` | 400 `The date range is not valid.` |
| BR-REPORTS-005 | Money is scale 2, half up. A null amount is `0.00`. | calculation | `ReportRules.java:1455-1459` | No error |
| BR-REPORTS-006 | A document counts on a day when the day is non-null and from <= day <= to. | calculation | `ReportRules.java:1428-1429` | Out-of-range and null dates are omitted |
| BR-REPORTS-007 | Sale and purchase dates are the timestamp in `Asia/Kolkata`, not a separate business date. Expense dates are the `spent_on` date. Purchase `invoice_date` is not read. | calculation | `ReportStore.java:382-384`, `ReportStore.java:298-306`, `ReportStore.java:54-64` | A purchase posted on a different day than its invoice date is reported on the post day |
| BR-REPORTS-008 | Inclusive GST is backed out as amount / (1 + gst/100), half up. At gst <= 0 the whole amount is taxable. CGST is half the tax, half up. SGST is the remainder. There is no IGST column. | calculation | `ReportRules.java:1384-1400`, `ReportRules.java:1355-1358` | No error |
| BR-REPORTS-009 | COGS for a sale line is the current `inventory_batch.rate` for that product and batch, times quantity. A missing batch stores a null rate, which becomes zero. The P&L note still says the sold batch rate. | calculation | `ReportStore.java:151-183`, `ReportRules.java:1102-1103` | Past profit changes when the batch rate changes or the batch row is gone |
| BR-REPORTS-010 | Credit outstanding walks that phone's credit bills from oldest sale time, subtracts sale-return amounts, then subtracts repayments as a pool. Cash bills are not receivables. The result is never negative. | calculation | `ReportRules.java:1194-1249` | Overpayment does not show as a credit balance |
| BR-REPORTS-011 | Age in days is today minus the sale date, and never negative. Buckets are `0–30`, `31–60`, `61–90`, and `90+`. Age 90 is `61–90`. | calculation | `ReportRules.java:1410-1425` | No error |
| BR-REPORTS-012 | `gstr1` sums in-window sale moves by GST rate: quantity, taxable, tax, and inclusive total. | calculation | `ReportRules.java:144-173` | Empty period: no rows, no totals, the outward-supplies note |
| BR-REPORTS-013 | `gstr2` does the same for purchase moves. Taxable is rate times paid qty, not a back-calculation from an inclusive total. | calculation | `ReportRules.java:152-158`, `ReportRules.java:1187-1191` | Empty period: the inward-supplies note |
| BR-REPORTS-014 | `gstr3b` is one outward slab and one inward slab for the window. Net tax is outward tax minus inward tax. | calculation | `ReportRules.java:175-199` | Always two rows. Expense GST is not in the inward slab |
| BR-REPORTS-015 | `pnl` taxable sales and COGS come from in-window sale moves. Expenses are the full expense amount in the window, GST included. Gross is taxable minus COGS. Net is gross minus expenses. | calculation | `ReportRules.java:202-227` | Always five rows |
| BR-REPORTS-016 | `sales-summary` adds inclusive sale-move amounts. Pay mode `credit` is credit. Every other mode is cash. Bill count is bills dated in the window, not net of returns. Average bill is total divided by that count, or `0.00` when the count is 0. Units are move quantities, so returns reduce units. | calculation | `ReportRules.java:230-262` | Always four rows and a note |
| BR-REPORTS-017 | `audit-trail` lists bills, sale returns, purchases, purchase returns, expenses, repayments, and distributor payments whose date is in the window. Purchase and purchase-return amounts are the integer `ledger_amount` rupees, shown with `.00`. Expense time is `spent_on` at 00:00 in Kolkata. Party for a repayment is the latest bill name for that phone, otherwise the phone. | calculation | `ReportRules.java:265-381`, `ReportStore.java:320-327` | Empty period: the no-documents note |
| BR-REPORTS-018 | `bill-wise-profit` keeps the bill on its sale date and reduces each line by `returned_qty` as stored now. Remaining sale and COGS use the paise refund split. It does not post a row on the return date. | calculation | `ReportRules.java:384-434`, `ReportRules.java:1294-1305` | A later return changes an earlier month. Empty: the no-sales note |
| BR-REPORTS-019 | `cash-bank` cash-sale amount is every in-window sale move whose pay mode is not `credit`. The cash-sale bill count counts bills whose pay mode is exactly `cash`. Repayments count only modes `cash`, `upi`, and `card`. | calculation | `ReportRules.java:437-483` | Always four rows. The database check currently allows bill pay modes `cash` and `credit` only (`V19__crm.sql:1-2`), so the two cash-sale tests match today |
| BR-REPORTS-020 | `daybook` net sales are inclusive sale moves. Purchases are purchase-move totals. Net cash flow is sales minus purchases, including credit sales. | calculation | `ReportRules.java:486-529` | Empty: the no-activity note |
| BR-REPORTS-021 | `expense-category` treats the expense amount as GST-inclusive and splits tax with the same back-calculation as sales. | calculation | `ReportRules.java:532-573`, `ReportRules.java:1392-1394` | Empty: the no-expenses note |
| BR-REPORTS-022 | `expense-transaction` lists each in-window expense at its full amount. Mode labels: cash, upi, card, cod, bank_transfer, otherwise the raw mode or `Recorded`. | calculation | `ReportRules.java:576-608`, `ReportRules.java:1436-1444` | The expense table check allows cash, upi, card, and cod (`V20__expenses.sql:16`) |
| BR-REPORTS-023 | `purchase-summary` is one row per purchase in the window. Taxable, GST, and total are recomputed from paid qty and rate. The stored integer ledger is not used. Returns are not subtracted. | calculation | `ReportRules.java:611-657` | Empty: the no-purchases note |
| BR-REPORTS-024 | `item-by-party` and `party-by-item` sum ex-GST sale value and quantity per item and phone. The display name is taken from the first move for that key. | calculation | `ReportRules.java:660-697` | Empty product id skipped. Empty period: the no-sales note |
| BR-REPORTS-025 | `item-sales-purchase` sums ex-GST sales and exclusive purchases per product. In stock is current units with negative batch qty treated as zero. | calculation | `ReportRules.java:700-758`, `ReportRules.java:1527-1532` | Empty: the no-movement note |
| BR-REPORTS-026 | `low-stock` lists products whose current units are less than or equal to `reorder_level`. Units ignore batches with qty <= 0. Blank type or rack becomes an em dash. | calculation | `ReportRules.java:761-788` | Zero units is `Out of stock`. Any positive units at or under reorder is `Low` |
| BR-REPORTS-027 | `rate-list` uses the earliest-expiry batch that still has qty, otherwise the earliest batch of any qty. Unparseable expiry sorts as January 1900. Sale price is that batch MRP minus the best active offer, and not below zero. An offer applies when scope is `all`, or scope is `product` and the product id matches. Percent is MRP times value over 100. Any other type is a flat amount capped at MRP. The larger saving wins. A tie prefers product scope, then the larger integer after the last hyphen of the offer code. | calculation | `ReportRules.java:791-821`, `ReportRules.java:1308-1352`, `ReportStore.java:112-118` | Inactive offers are not loaded |
| BR-REPORTS-028 | `stock-detail` values each positive batch at its current rate. To expiry is whole months until the expiry month, or `Expired` when the month is before today or the text is not a year-month. | calculation | `ReportRules.java:824-864`, `ReportRules.java:1564-1575` | Qty <= 0 is omitted |
| BR-REPORTS-029 | `stock-summary` status is `Out` when units are 0. Otherwise `Expired` when the earliest in-stock batch is expired, else `Low` when units <= reorder, else `OK`. MRP is that earliest in-stock batch, or `0.00`. Stock value sums every positive batch. | calculation | `ReportRules.java:867-913` | A product with one expired batch and one good batch is `Expired` when the expired batch expires first |
| BR-REPORTS-030 | `receivable-ageing` lists each open credit invoice from the khata walk, aged to today, not to `to`. | calculation | `ReportRules.java:916-938` | Empty: the no-receivables note |
| BR-REPORTS-031 | `party-outstanding` is one row per phone with a positive khata balance. Oldest due is the age of the oldest invoice that still has a balance after the repayment pool. | calculation | `ReportRules.java:1014-1038`, `ReportRules.java:1230-1244` | Empty: the no-dues note |
| BR-REPORTS-032 | `party-ledger` billed and received are in-window. Received is non-credit sale moves plus repayments. Outstanding is the all-time khata balance. A row is kept only when the in-window bill count is positive or that outstanding is positive. | calculation | `ReportRules.java:941-1011` | A clearing repayment with no bill dated in the window disappears |
| BR-REPORTS-033 | `sales-category-wise` groups sale moves by product type. Missing product or blank type is an em dash. | calculation | `ReportRules.java:1041-1082` | Empty: the no-sales note |
| BR-REPORTS-034 | CSV escapes comma, quote, and newline. Totals are the last line only when the JSON totals are non-null. | constraint | `ReportRules.java:128-141`, `ReportRules.java:1466-1479` | A null result is not produced by the service. `csv` would throw if it were |
| BR-REPORTS-035 | Every read loads the whole pharmacy, then filters in memory. The load is not one transaction. | constraint | `ReportStore.java:30-121`, `ReportService.java:46-47` | Concurrent posts can be mixed across the fifteen queries |
| BR-REPORTS-036 | The catalog default branch says the report is not available, but only after `known` is true. Every current catalog id has a switch case, so that branch does not run. | default | `ReportRules.java:88-114` | If a future id were catalogued without a case, HTTP would be 200 with that note, not 404 |

`bill-wise-profit` and the other sales reports do not enforce the same return rule. BR-REPORTS-018 reduces the original invoice by the current `returned_qty`. BR-REPORTS-012 and BR-REPORTS-015 keep the original sale in the sale month and put the return in the return month. The November fixture shows both: bill-wise `INV-1` is already one unit (`100.00` sale), while November P&L taxable sales are `300.00`, which still includes both units of `INV-1`. The return is dated 2 Dec (`ReportRulesTest.java:39-52`, `ReportRulesTest.java:148-154`).

`DashboardRules` repeats sale moves, purchase moves, extra shares, and a shorter open-bill walk (`DashboardRules.java:440-607`). The sale-move amounts match the reports module on a line-by-line read. The dashboard purchase move keeps only the day and the total, and its open-bill list drops party and age. They can drift because they are two copies. Confidence: High that the copy exists. Medium that the money results are equal on every edge.

## 6. Data Used and Produced

Writes: none. This module has no insert, update, or delete. Events published or consumed: none.

The store runs fifteen selects, each bound with `:id` = the caller's pharmacy UUID. There is no `@Transactional` on `ReportStore` or `ReportService`.

| Table | Columns read | Owner migration | Used for |
| --- | --- | --- | --- |
| `bill` | `number`, `patient_name`, `patient_phone`, `pay_mode`, `sold_at`, `extra_amount`, `payable` | `V15__bills.sql`, `extra_amount` in `V16__bill_extra_discount.sql` | Sales, profit, audit, khata, party reports |
| `bill_line` | `bill_number`, `position`, `product_id`, `name`, `batch_no`, `qty`, `returned_qty`, `unit_price`, `gst` | `V15__bills.sql`, `returned_qty` in `V17__sale_returns.sql` | Line value and GST. Cost is not on this table |
| `sale_return` | `code`, `bill_number`, `recorded_at`, `amount` | `V17__sale_returns.sql` | Return moves, audit, khata |
| `sale_return_line` | `return_code`, `bill_position`, `qty`, `amount` | `V17__sale_returns.sql` | Return moves. Ordered by `return_code`, `position` |
| `purchase` joined to `distributor` | `purchase.code`, `distributor.name`, `invoice_no`, `recorded_at`, `ledger_amount` | `V10__stock.sql`, `V9__distributors.sql` | Purchases. Inner join. `invoice_date` is not selected |
| `purchase_line` | `purchase_code`, `position`, `product_id`, `name`, `qty`, `rate`, `mrp`, `gst` | `V10__stock.sql` | `free_qty` is not selected |
| `purchase_return` | `code`, `purchase_code`, `recorded_at`, `ledger_amount` | `V10__stock.sql` | Audit amount and return moves |
| `purchase_return_line` | `return_code`, `position`, `qty` | `V10__stock.sql` | `free_qty` is not selected |
| `expense` | `number`, `spent_on`, `party`, `category`, `payment_mode`, `amount`, `gst` | `V20__expenses.sql` | P&L and both expense reports |
| `credit_repayment` | `code`, `phone`, `amount`, `mode`, `recorded_at` | `V19__crm.sql` | Khata, cash-bank, audit, party ledger |
| `distributor_transaction` joined to `distributor` | `txn.code`, `distributor.name`, `txn.amount`, `txn.mode`, `txn.recorded_at` where `type = 'payment'` | `V9__distributors.sql` | Audit only. `amount` is an integer rupee count (`ReportStore.java:327`) |
| `inventory_batch` | `product_id`, `batch_no`, `expiry`, `qty`, `rate`, `mrp`, `gst` | `V10__stock.sql`, `gst` in `V14__batch_gst_and_prescription.sql` | Stock reports, rate list, and the rate copied onto each bill line as COGS |
| `inventory_product` | `product_id`, `name`, `pack`, `product_type`, `reorder_level`, `rack` | `V10__stock.sql`, `rack` in `V13__racks.sql` | Names, category, reorder, rack. `rack_alt` is not read |
| `offer` | `code`, `discount_type`, `discount_value`, `scope`, `product_id` where `active = TRUE` | `V11__offers.sql` | Rate-list sale price only |

`bill.channel` (`counter` or `online`, `V52__bill_channel.sql`) is not selected, so counter and online bills are one set of sales.

Not read, though present on those tables: `subtotal`, `discount`, `prescribed_by`, line `discount`, line `mrp`, `composition`, `free_qty`, `invoice_date`, distributor GSTIN, patient profile, offer title.

Indexes exist on some of these tables (`purchase_recorded`, `expense_page`, `bill_patient_phone`). The report SQL filters only by `pharmacy_id`, so a date index would not limit these statements.

Transactions: each `JdbcClient` call commits on its own. A bill inserted between the line query and the bill query can appear without lines, or the reverse. Confidence: High that there is no transaction annotation. Medium on the exact isolation the pool uses, because this module does not set it.

Sensitive data: patient name and phone are in bill-wise profit, the audit trail, party ledger, and party outstanding, and they are included in the CSV. Expense party and distributor name are included. There is no masking. Financial amounts are included. The HTTP layer limits that to the caller's pharmacy and the permission in section 8. `ReportStore.load` itself does not check a permission.

Lineage: Postgres rows for one pharmacy → `ReportBooks` → in-memory filter and half-up money → `Result` JSON, or the same rows as CSV. Nothing is stored.

## 7. Logging, Monitoring and Error Handling

This module has no logger, no `log` call, no metric, and no trace span. Success responses do not add a request id. The process log pattern prints `requestId` from the MDC when the request-id filter has set it (`application.yml:25-27`). Prod console logs are ECS JSON (`application-prod.yml:1-4`). That pattern is process-wide, not report-specific.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| none | Report read or export | reports module | none | Every successful or rejected report call from this module |
| warn | `Rejected request {requestId}` | `ApiExceptionHandler.java:27` | request id only | An `IllegalArgumentException`. Report code does not throw that type |
| error | `Unhandled error {requestId}` plus the stack | `ApiExceptionHandler.java:40` | request id and the exception | SQL or other unexpected failure. The client detail stays `Unexpected error` |

`ApiProblem` (400, 403, 404) is not logged. Audit logging of who exported a report: absent.

Error handling in the module is throw `ApiProblem` and stop. There is no catch, retry, or fallback. `ReportRules.run` returns null for an unknown id (`ReportRules.java:81-83`). The service does not call `run` in that case. `instant()` would throw if a timestamp column were null (`ReportStore.java:377-379`). Those columns are `NOT NULL` in the migrations cited above.

Sensitive data in logs: this module writes none. A 500 stack from the JDBC driver can include SQL. The report id and the pharmacy id are not written by report code. Severity for the missing access log: Medium, because the CSV contains patient names and phones and nothing records the download.

## 8. Security Considerations

On the profiles where the routes exist, the identity chain requires an authenticated principal for `/pharmacy/reports/**` (`IdentityConfiguration.java:97-115`). CSRF is disabled. These are GET routes with no cookie session (`STATELESS`). `OpenSecurityConfig` permits every request, and it is not active on `local`, `prod`, or `identity-it` (`OpenSecurityConfig.java:11-19`).

Authorization is the pharmacy gate plus `Access.pharmacy`. Staff cannot read another pharmacy: the target id passed into `Access.pharmacy` is `actor.pharmacyId()` both times (`ReportService.java:52-58`). SQL uses a bound parameter, not the report id (`ReportStore.java:40`). The report id is not concatenated into SQL.

`Content-Disposition` uses the path id only after the catalog check, so a unknown id does not become a filename. Catalog ids are the 23 literals in section 3.

Gaps that remain:

- `ReportStore.load` will return every bill, phone, and amount for any UUID a caller passes. Dashboard allows any approved pharmacy member, with no `reports:read` check (`DashboardService.java:27-36`). Oversight loads every pharmacy for a platform directory reader (`InsightService.java:36-44`, `InsightService.java:60`). That is a different permission from `reports:read`.
- There is no rate limit and no cap on the date span. `from=2000-01-01` is accepted.
- Patient phone and name leave the server in JSON and CSV for anyone with the export key.
- GST reports can be mistaken for a filing. They are a slab total. See section 10.

No secret is read by this module. Local and prod YAML secrets were not copied into this document.

## 9. Testing and Quality

| Test | What it covers | Evidence |
| --- | --- | --- |
| `ReportRulesTest` | `gstr1`, `gstr2`, `gstr3b`, `bill-wise-profit`, `pnl`, `cash-bank`, `daybook`, `expense-category`, `expense-transaction`, the `sales-summary` note, `receivable-ageing`, `party-outstanding`, `low-stock`, the first `rate-list` row, `stock-detail`, `stock-summary`, a reversed window, unknown id `balance-sheet`, CSV header | `ReportRulesTest.java:17-114` |
| `ReportControllerTest` | Default November 2026 window, export forbidden for `reports:read`, export allowed for `reports:export`, read forbidden for the export key, 404 unknown id, 400 reversed range. Standalone MockMvc, security filters not applied | `ReportControllerTest.java:39-71` |
| `ReportIT` | Profile `identity-it`. Owner posts a purchase, an expense, a cash sale, a credit sale, and a repayment. Asserts `gstr1` slab `12%`, qty 2, total `60.00`; `party-outstanding` one row and `20.00`; staff with `reports:read` can read; that staff cannot export; owner CSV contains `GST slab` and `60.00` | `ReportIT.java:60-154` |

`ReportStore` has no test. These ids have no assertion in either test: `audit-trail`, `purchase-summary`, `item-by-party`, `party-by-item`, `item-sales-purchase`, `party-ledger`, `sales-category-wise`. Also untested: one-sided dates, equal from and to, headerless returns, bill-level `extra_amount`, a missing batch rate, offer ties, free quantity, and a purchase whose invoice date differs from `recorded_at`.

`AccessTest` only checks that `reports:read` and `reports:export` are valid keys (`AccessTest.java:93-94`). It does not call the report service.

Code smells: `ReportRules` is one 1,724-line type. `DashboardRules` copies the movement and discount split. The switch default is unreachable for the current catalog. No `TODO` or `FIXME`. The controller is thin. Tests were read and not executed in this pass.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity (Critical/High/Med/Low) | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-REPORTS-001 | data integrity | COGS uses the current `inventory_batch.rate`. The bill line has no cost column. A missing batch becomes zero COGS. The P&L note says "sold batch rate". | `ReportStore.java:174-183`, `ReportRules.java:1102-1103`, `ReportRules.java:227`, `V15__bills.sql:25-46` | High | Profit and margin change when someone edits a batch rate, or they drop to zero when the batch row is gone | Store the rate on the sale line and use that in `saleMoves` |
| GAP-REPORTS-002 | rule inconsistency | Bill-wise profit reduces the original invoice by current `returned_qty`. P&L, GSTR-1, sales summary, and daybook keep the sale in the sale month and the return in the return month. The November fixture shows both results at once. | `ReportRules.java:400-408`, `ReportRules.java:1088-1143`, `ReportRulesTest.java:39-52` | High | The same month's profit does not match across reports | Pick one return date and use it in both calculators |
| GAP-REPORTS-003 | contract mismatch | Party ledger outstanding is the all-time balance as of today. Billed and received are the window. The report is not marked snapshot, so the label is the date range. | `ReportRules.java:941-1011`, `ReportRules.java:1605` | High | Billed minus received is not the outstanding figure a user reads under that date label | Define outstanding as of `to`, or mark the column as of today |
| GAP-REPORTS-004 | performance | Every report, the dashboard, and each oversight pharmacy loads all history in fifteen queries with no date predicate. The console preset `all` starts at `2000-01-01`. | `ReportStore.java:30-121`, `InsightService.java:41-44`, `model.ts:88` | High | Response time and memory grow with the pharmacy's whole history. The fleet view multiplies that by the pharmacy count | Filter in SQL, or cache books for the request |
| GAP-REPORTS-005 | rule inconsistency | A party-ledger row is kept only when the window contains a bill date or all-time outstanding is still positive. An in-window repayment that clears the balance, or a return with no bill dated in the window, is omitted. | `ReportRules.java:974-978` | Med | Collections and returns vanish from the statement that is supposed to show them | Keep a row when billed, received, or outstanding is non-zero |
| GAP-REPORTS-006 | data integrity | Purchase day is `recorded_at` in Kolkata. `invoice_date` is stored and not selected. | `ReportStore.java:54-64`, `ReportStore.java:255-266`, `V10__stock.sql:1-8` | Med | A backdated supplier invoice appears on the day it was entered | Select `invoice_date` if that is the reporting date |
| GAP-REPORTS-007 | missing functionality | `free_qty` on purchase lines and purchase-return lines is not read. GSTR-2, daybook, purchase summary, and item movement count paid qty only. | `ReportStore.java:234-237`, `ReportStore.java:273`, `V10__stock.sql:24-31` | Med | Free units that increased stock never appear as purchases | Add free qty to the purchase move, with taxable still on paid qty |
| GAP-REPORTS-008 | missing functionality | GSTR-1 groups outward supplies by HSN and slab. GSTR-2 and GSTR-3B are still slab totals. Tax is split in half into CGST and SGST. There is no IGST, GSTIN, or invoice-level outward supply. | `ReportRules.java` `hsnOutward`, `ReportRules.java` `gstr` | Med | A user can treat the CSV as a filing file. Interstate sales are shown as CGST plus SGST | Add IGST and invoice-level outward supply, or name GSTR-2 and GSTR-3B slab summaries |
| GAP-REPORTS-009 | rule inconsistency | P&L sales are ex-GST. P&L expenses are the full amount, GST included. GSTR-3B inward tax is purchases only, so expense GST is not input credit there either. | `ReportRules.java:202-225`, `ReportRules.java:175-186` | Med | Net profit is after expense GST, and net GST payable ignores that GST | Use taxable expense in P&L, or add expense GST to the inward slab, once the business rule is chosen |
| GAP-REPORTS-010 | logging | Nothing records who read or exported a report. 400, 403, and 404 from `ApiProblem` are not logged. | reports module has no logger; `ApiExceptionHandler.java:17-22` | Med | A download of patient names and phones leaves no audit trail | Log pharmacy id, report id, actor, and window on export, without the row body |
| GAP-REPORTS-011 | rule inconsistency | Stock-summary status and MRP look only at the earliest-expiry in-stock batch. Value sums every positive batch. | `ReportRules.java:876-899` | Med | A product can be `Expired` while later batches are fine, and MRP need not match the value | Status should consider every batch, or the column should say which batch |
| GAP-REPORTS-012 | contract mismatch | Snapshot reports ignore the window for rows but still require a valid window and echo it in `from` and `to`. | `ReportRules.java:84-86`, `ReportRules.java:1599-1606`, `ReportService.java:42-44` | Med | Clients can read `from` and `to` as the stock date. Ageing cannot be requested as of an earlier day | Return today's date for snapshot reports and do not 400 when dates are omitted |
| GAP-REPORTS-013 | resilience | The fifteen reads are not one transaction. | `ReportStore.java:30-121` | Med | A report can mix a bill with lines from another moment, or a return with a purchase that was not yet visible | Wrap `load` in one read-only transaction |
| GAP-REPORTS-014 | missing functionality | `bill.channel` is not read. Counter and online sales are one total. | `ReportStore.java:34-38`, `V52__bill_channel.sql:1-8` | Med | Online GST and counter GST cannot be separated | Add the column to `ReportBooks` if the business needs the split |
| GAP-REPORTS-015 | rule inconsistency | Audit purchase and purchase-return amounts are `ledger_amount` rounded to whole rupees. Purchase summary recomputes paise from lines. Stock's `ledger` is `setScale(0, HALF_UP)`. | `ReportRules.java:306-307`, `ReportRules.java:624-638`, `PurchaseRules.java:74-84` | Med | The audit amount and the purchase-summary total for the same GRN differ by paise | Use one of the two amounts in both reports |
| GAP-REPORTS-016 | rule inconsistency | Dashboard copies sale movement, purchase movement, extra-share, and open-bill math instead of calling `ReportRules`. | `DashboardRules.java:440-607`, `ReportRules.java:1085-1291` | Med | Dashboard totals and report totals can diverge the next time one copy is edited | Call the reports calculator, or one shared movement type |
| GAP-REPORTS-017 | security | `ReportStore.load` does not check `reports:read`. Dashboard uses it for any approved member. Oversight uses it for any pharmacy a directory reader asks for. | `ReportStore.java:30-31`, `DashboardService.java:27-42`, `InsightService.java:60-71` | Med | Staff without `reports:read` still see the same sales, dues, and stock through the dashboard. Platform readers see every pharmacy | Accept that as a separate permission, or pass the report permission into the store's callers on purpose |
| GAP-REPORTS-018 | naming | Daybook's last column is labeled Net cash flow. The value is inclusive sales minus purchases and includes credit sales. | `ReportRules.java:522-526` | Low | Users can treat it as cash in the till. Cash and bank is the collection report | Rename the column to match sales minus purchases |
| GAP-REPORTS-019 | dead code | The switch default builds "This report is not available." Every catalog id has a case, and unknown ids return null before the switch. The service 404s before `run`. | `ReportRules.java:79-114` | Low | A new catalog id without a case would be HTTP 200 with a dummy column, not 404 | Delete the default or make `known` depend on the switch |
| GAP-REPORTS-020 | naming | Rate list and stock summary say "No items in stock" when the product list is empty. Products with zero units are still rows. Rate list also prices a product that has no stocked batch. | `ReportRules.java:820`, `ReportRules.java:913`, `ReportRules.java:796-801` | Low | The empty copy describes a case the rows do not use | Use the note only when the row list is empty for lack of stock, and say so |
| GAP-REPORTS-021 | missing functionality | There is no route that lists report ids. The console hardcodes the same 23. | `ReportController.java:26-35`, `catalog.ts:11-113` | Low | A new server id stays invisible until the console catalog is edited. A typo is a 404 | Return the catalog, or generate the console list from the server |
| GAP-REPORTS-022 | error handling | Bill-wise refund math converts paise with `intValueExact`. A line above 21,474,836.47 rupees throws. `bill` money columns allow a larger number. | `ReportRules.java:1294-1298`, `V15__bills.sql:16-18` | Low | That one invoice makes the whole bill-wise report a 500 | Keep the split in `BigDecimal` |
| GAP-REPORTS-023 | hardcoded | Cash-bank adds every non-`credit` sale to the row labeled Cash sales, while the bill count requires pay mode `cash`. | `ReportRules.java:441-447` | Low | Harmless while the database allows only `cash` and `credit`. A new pay mode would inflate cash sales and not the cash bill count | Count and sum the same mode |
| GAP-REPORTS-024 | contract mismatch | The console button says Excel and writes `{id}.csv`. The empty-period `note` is rendered only when the current page has rows. | `ReportPage.tsx:95-101`, `ReportPage.tsx:232-234`, `ReportPage.tsx:238-241` | Low | Users expect a spreadsheet file. An empty GSTR shows no "no outward supplies" sentence even though the server sent it | Label the button CSV, and show `note` when the row list is empty |

## 11. Open Questions for Business or Engineering

| ID | Question | Why the code cannot answer it |
| --- | --- | --- |
| OQ-REPORTS-001 | Are GSTR-1, GSTR-2, and GSTR-3B meant as filing files, or as internal slab summaries? | The names say GSTR. The rows are slabs with CGST and SGST only (`ReportRules.java:1585-1589`) |
| OQ-REPORTS-002 | On party ledger, should Outstanding be the balance at `to`, or the balance today? | The column sits on a dated report and the value ignores the window (`ReportRules.java:974-995`) |
| OQ-REPORTS-003 | Should bill-wise profit move returned units to the return date, the way P&L does? | The two calculators disagree on purpose of the code, and both are tested (`ReportRulesTest.java:39-52`) |
| OQ-REPORTS-004 | Should COGS be frozen at the rate on the day of sale? | The loader reads the live batch rate (`ReportStore.java:151-163`) |
| OQ-REPORTS-005 | Should a staff user without `reports:read` still see dashboard figures built from the same books? | Dashboard does not check that key (`DashboardService.java:27-36`) |
| OQ-REPORTS-006 | Should purchase reports use the supplier invoice date? | The column exists and the query uses `recorded_at` (`V10__stock.sql:5-7`, `ReportStore.java:56`) |
| OQ-REPORTS-007 | Should counter and online sales be separate? | `channel` exists and is not selected (`V52__bill_channel.sql:1-8`) |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Books | One pharmacy's `ReportBooks`: the lists `ReportStore.load` returns |
| Window | Inclusive `from` and `to` dates. Default is the current Kolkata month |
| Snapshot | A report whose rows ignore the window. Label is `As of today` |
| Inclusive | A sale amount that still contains GST. Taxable is backed out with `taxableOf` |
| Exclusive | A purchase amount. Taxable is rate times paid quantity. GST is added on top |
| Extra | Bill-level `extra_amount`, spread across positive lines |
| Khata | Per-phone credit balance after returns and FIFO repayments |
| COGS | Current batch rate times quantity, called the sold batch rate in the P&L note |
| PTR | The batch `rate` column, shown on stock detail |
| Ledger amount | Integer rupees stored on a purchase or purchase return |
| GRN | The purchase `code`, shown as the first column of purchase summary |

### Files reviewed

Production and tests of this module, in full:

- `apps/pharmacy_server/pharmacy_server_reports/pom.xml`
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/ReportBooks.java`
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/ReportRules.java`
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/store/ReportStore.java`
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/web/ReportController.java`
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/web/ReportService.java`
- `apps/pharmacy_server/pharmacy_server_reports/src/test/java/in/medmate/pharmacy_server/reports/ReportRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_reports/src/test/java/in/medmate/pharmacy_server/reports/web/ReportControllerTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/reports/ReportIT.java`

Callers and supporting code, the cited ranges only:

- `apps/pharmacy_server/pom.xml` (parent version and Java 21)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (log format and profile flags; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/PharmacyPermissions.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/web/DashboardService.java`
- `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/DashboardRules.java` lines 429-629
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightService.java`
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/InsightRules.java` lines 140-179 and 350-511
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/BillRules.java` lines 153-239
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/SaleReturnRules.java` lines 96-164
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/PurchaseRules.java` lines 74-85
- Flyway: `V9__distributors.sql`, `V10__stock.sql`, `V11__offers.sql`, `V13__racks.sql`, `V14__batch_gst_and_prescription.sql`, `V15__bills.sql`, `V16__bill_extra_discount.sql`, `V17__sale_returns.sql`, `V19__crm.sql`, `V20__expenses.sql`, `V52__bill_channel.sql`
- `apps/partnerconsole/src/features/reports/reports.api.ts`, `catalog.ts`, `model.ts`, `pages/ReportPage/ReportPage.tsx`
- `bruno/pharmacy-server/reports/get-report.bru`, `export-report.bru`
- `docs/modules/_module-inventory.md` (route check only)
- Git log for `apps/pharmacy_server/pharmacy_server_reports` (`03e8254`)

Skipped: `target/`, generated sources, and secret values in profile YAML. Tests were not executed.
