# Module: Dashboard

Evidence date: 2026-12-08. Source of truth is the working tree. `git status` and `git diff` for `apps/pharmacy_server/pharmacy_server_dashboard` were empty, so this file matches commit `03e8254`. The assignment note that `DashboardRules.java` was modified is not true of this checkout.

## 1. Overview

The dashboard is the pharmacy home screen in numbers. An approved pharmacy owner or staff member asks for one date window and receives today's sales, this calendar month, outstanding credit, stock alerts, the latest bills, and a window of sales, purchases, profit, expenses, collections, and top sellers. It does not post bills, change stock, or take payment. Confidence: High.

Technically it is Maven module `in.medmate:pharmacy_server_dashboard` in the Java 21 / Spring Boot 3.5.6 reactor (`apps/pharmacy_server/pom.xml:9-10`, `apps/pharmacy_server/pom.xml:52`, `apps/pharmacy_server/pom.xml:33`). The HTTP type is a thin controller. Figures are computed by the plain type `DashboardRules` from a `ReportBooks` snapshot loaded by the reports module over JDBC (`JdbcClient`). There is no JPA, no Flyway script, and no store class in this module. Beans exist only on profiles `local`, `prod`, and `identity-it`. The process that scans the controller is `MedmateServerApplication` (`apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java:5-6`).

Module owner or team: Not found in code. There is no `CODEOWNERS` file. The only commit that touches this path is `03e8254` on 2026-11-25 by Sanskar, and that commit added the whole `pharmacy_server` tree. That is the last changer, not a declared team.

Maturity: unit tests, a standalone MockMvc slice, and one full-process `DashboardIT` are present. A search of this module's Java for `TODO`, `FIXME`, and `HACK` found none. The module has no logger and no database migration of its own.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound:

- `GET /pharmacy/dashboard` is the only production route. The inventory appendix row matches the controller (`apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/web/DashboardController.java:21-23`). No second mapping was found. No scheduler, listener, or message consumer exists in this module.
- Partner console page `/dashboard` calls that route with `range` of `7d`, `30d`, or `12m` (`apps/partnerconsole/src/features/dashboard/dashboard.api.ts:9-13`, `apps/partnerconsole/src/features/dashboard/pages/DashboardPage/DashboardPage.tsx:17-28`, `apps/partnerconsole/src/app/routes/routeConfig.tsx:46-52`). A search of `apps/admin` for `/pharmacy/dashboard` found no caller.
- Bruno request `bruno/pharmacy-server/dashboard/get-dashboard.bru` calls `GET {{baseUrl}}/pharmacy/dashboard?range=7d`. The collection pre-request script adds `Authorization: Bearer <access token>` when a session exists (`bruno/pharmacy-server/collection.bru:109-118`). The request file itself sets `auth: none`.
- Oversight does not call the HTTP route. It calls `DashboardRules.parse`, `DashboardRules.build`, and `DashboardRules.ZONE` in-process (`apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightService.java:36-73`, `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/InsightRules.java:150-262`). Maven: `pharmacy_server_oversight/pom.xml:34-35`. Fleet scoring always parses `"30d"`. Insight detail turns a blank range into `"30d"` before `parse`, so a missing range there is 30 days. This HTTP route turns a missing range into `7d` inside `parse`.

Outbound:

- `shared`: `ApiProblem` for 400 and 403 (`DashboardService.java:35-40`). Errors are rendered by `ApiExceptionHandler`.
- `identity`: `Current.require`, `Access.pharmacyMember`, and, on the live chain, `JwtFilter` plus `PharmacyGateFilter`. The clock bean is `Clock.systemUTC()` (`IdentityConfiguration.java:39-41`). This module then switches that clock to `Asia/Kolkata`.
- `reports`: `ReportStore.load(pharmacyId)` and the `ReportBooks` records. `ReportStore` is also profile-gated to `local`, `prod`, and `identity-it` (`ReportStore.java:20-21`). Sold-on dates are the timestamp in `ReportRules.ZONE`, which is also `Asia/Kolkata` (`ReportRules.java:23`, `ReportStore.java:382-383`).
- Database: Postgres tables read inside `ReportStore.load`. This module does not open SQL of its own. No cache, queue, or third-party HTTP client is used here.
- `DashboardRules` never reads `ReportBooks.offers()` or `ReportBooks.payments()`. `load` still queries `offer` and distributor payments (`ReportStore.java:91-119`).

| Direction | Counterpart | Mechanism (HTTP/function/event/DB) | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Partner console | HTTP GET | Home figures for the signed-in pharmacy | `dashboard.api.ts:9-13` |
| Inbound | Bruno `get-dashboard` | HTTP GET | Manual call with `range=7d` | `bruno/pharmacy-server/dashboard/get-dashboard.bru:7-8` |
| Inbound | Oversight `InsightService` / `InsightRules` | In-process function | Fleet scores and insight detail reuse `parse`, `build`, and `ZONE` | `InsightService.java:36-73`, `InsightRules.java:150-262` |
| Outbound | `identity` `Current` and `Access` | Function | Require a principal; allow an approved owner or staff member | `DashboardService.java:27-35`, `Access.java:51-65` |
| Outbound | `identity` `JwtFilter`, `PharmacyGateFilter` | Servlet filter | Bearer session and approval gate on `local`, `prod`, `identity-it` | `IdentityConfiguration.java:90-127` |
| Outbound | `reports` `ReportStore` | Function, then JDBC | Load one pharmacy's books | `DashboardService.java:42`, `ReportStore.java:30-121` |
| Outbound | `shared` `ApiProblem` / `ApiExceptionHandler` | Function | 400 and 403 as `ProblemDetail` | `DashboardService.java:35-40`, `ApiExceptionHandler.java:17-22` |
| Outbound | Postgres via `ReportStore` | DB read | Bills, returns, purchases, expenses, repayments, stock | `ReportStore.java:34-119` |

```mermaid
flowchart LR
  partner["Partner console /dashboard"] --> http["GET /pharmacy/dashboard"]
  bruno["Bruno get-dashboard"] --> http
  http --> filters["JwtFilter then PharmacyGateFilter"]
  filters --> controller["DashboardController"]
  controller --> service["DashboardService"]
  service --> access["Access.pharmacyMember"]
  service --> rules["DashboardRules.parse and build"]
  service --> store["ReportStore.load"]
  store --> db["Postgres books for one pharmacy"]
  oversight["InsightService"] --> rules
  oversight --> store
```

## 3. What It Contains

```text
apps/pharmacy_server/pharmacy_server_dashboard/
  pom.xml
  src/main/java/in/medmate/pharmacy_server/dashboard/DashboardRules.java
  src/main/java/in/medmate/pharmacy_server/dashboard/web/DashboardController.java
  src/main/java/in/medmate/pharmacy_server/dashboard/web/DashboardService.java
  src/test/java/in/medmate/pharmacy_server/dashboard/DashboardRulesTest.java
  src/test/java/in/medmate/pharmacy_server/dashboard/web/DashboardControllerTest.java
```

The full-process test lives in the app module: `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/dashboard/DashboardIT.java`. There is no `src/main/resources`, no `db/migration`, and no `package-info.java`.

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `DashboardController` | `GET /pharmacy/dashboard`. Reads the principal and optional `range`. Registered only on `local`, `prod`, `identity-it`. | `DashboardController.java:11-24` |
| `DashboardService` | Rejects a non-member, parses the range, loads books, builds the snapshot. Same profile gate. | `DashboardService.java:14-43` |
| `DashboardRules` | Pure date windows and every figure. Public surface other modules use: `ZONE`, `parse`, `build`, and the records below. | `DashboardRules.java:17-121` |
| `Snapshot` and nested records | JSON body. See section 4. | `DashboardRules.java:28-91` |

Configuration this module reads: none. No `@Value`, `@ConfigurationProperties`, feature flag, or environment variable appears in its sources. The zone `Asia/Kolkata` is a constant (`DashboardRules.java:19`). The clock comes from identity's `Clock.systemUTC()` bean and is re-zoned in the service (`DashboardService.java:37`).

Scheduled jobs, listeners, and consumers owned here: none.

## 4. Interfaces: Requests and Responses

### GET /pharmacy/dashboard

Auth, on profiles `local`, `prod`, and `identity-it`. Confidence: High.

The security chain permits only the listed public paths and then requires an authenticated request (`IdentityConfiguration.java:97-115`). `/pharmacy/dashboard` is not public. `OpenSecurityConfig` permits every request, and that bean is absent on `local`, `prod`, and `identity-it` (`OpenSecurityConfig.java:12-20`). Those three profiles are the only ones that register this controller, so the permit-all chain and this route are not on together.

Effective checks, in order:

1. `JwtFilter` (`JwtFilter.java:32-81`). A missing `Authorization: Bearer` header is left anonymous, and the chain then returns 401. A bearer that does not parse to an account, an unknown account, or a disabled account returns 401 `Session was not accepted`, except the filter's auth-credential paths, which do not include this route. Staff of a pharmacy whose owner account is disabled returns 401 `This pharmacy is restricted.`
2. `PharmacyGateFilter` (`PharmacyGateFilter.java:20-34`). A pharmacy account that is not `APPROVED` is 403 `Pharmacy is not approved` unless the path is on the filter's allow-list. This path is not (`PharmacyGateFilter.java:36-64`).
3. `Current.require` (`Current.java:12-17`). The principal must be an `AccountPrincipal`, or the controller throws 401 `Sign in is required`. On the real chain, step 1 already stops an anonymous call, so this branch is the backup and the path the slice test exercises.
4. `Access.pharmacyMember` (`Access.java:51-65`, called at `DashboardService.java:27-36`). The account must be a non-disabled `PHARMACY` account, `verificationStatus` `APPROVED`, with a non-null role of `OWNER` or `STAFF`, and `pharmacyId` equal to itself (the service passes the same id twice). No permission key is consulted. Failure is 403 `The dashboard cannot be read.`

There is no pharmacy id parameter. Books are loaded for `actor.pharmacyId()` only (`DashboardService.java:42`).

Request:

| Field | In | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- | --- |
| `Authorization` | Header | `Bearer <access token>` | Required on `local` / `prod` / `identity-it` | See the filter above | None |
| `Accept` | Header | media type | Optional | Controller declares no `produces`. Records are written as JSON. | JSON for an object return |
| `X-Request-Id` | Header | string | Optional | Kept when it matches `^[A-Za-z0-9._-]{1,64}$`; otherwise a random UUID | Generated (`RequestIds.java:7-18`) |
| `range` | Query | string | Optional | Trimmed. Exact `7d`, `30d`, or `12m`. Any other non-blank value is 400. | `7d` when null or blank (`DashboardRules.java:93-100`) |

No body. No path parameters.

Success: HTTP 200. Body is `DashboardRules.Snapshot`. Money fields are strings with scale 2 (`toPlainString`), not JSON numbers. Dates `from` and `to` are ISO-8601 local dates (`LocalDate.toString()`). Counts are JSON numbers. No nulls are written for the snapshot fields themselves; empty lists are empty.

| Field | Type | Meaning |
| --- | --- | --- |
| `range` | string | `7d`, `30d`, or `12m` |
| `from`, `to` | string | Inclusive window. For `12m`, `to` is the last day of the current month, not today. |
| `today.netSales`, `today.cash`, `today.credit`, `today.averageBill`, `today.returns` | string | Today in `Asia/Kolkata`. See section 5. |
| `today.bills`, `today.units`, `today.returnCount` | number | Bill headers, net units, return documents |
| `today.spark` | string[7] | Net sales for today and the six days before it. Independent of `range`. |
| `month.netSales`, `month.purchases`, `month.expenses` | string | Calendar month of today, from day 1 through the last day. Independent of `range`. |
| `dues.bills` | number | Credit bills that still have a balance. Not limited to `range`. |
| `dues.outstanding` | string | Sum of those balances |
| `stock.low`, `stock.expiring`, `stock.out` | number | Product and batch counts. `low` and `out` overlap. `expiring` is the full count; the list below is capped. |
| `stock.cost`, `stock.retail` | string | On-hand valuation |
| `stock.attention[]` | `{name, onHand, reorder}` | Up to 5 products at or under reorder, alphabetical |
| `stock.expiringSoon[]` | `{name, batchNo, expiry, qty, months, expired}` | Up to 5 batches, soonest first |
| `recent[]` | `{number, patient, payMode, payable}` | Up to 6 newest bills. `payable` is the bill header, not net of returns. |
| `window.buckets[]` | `{label, cash, credit, cashBills, creditBills, sales, purchases}` | One entry per day (`7d`, `30d`) or per month (`12m`) |
| `window.profit` | `{taxable, cogs, gross}` | Window profit |
| `window.expenses[]` | `{category, amount}` | Every category in the window, largest first. No cap. |
| `window.collected` | `{cash, upi, card}` | See BR-DASHBOARD-023. Not a split of bill tender types. |
| `window.topSellers[]` | `{name, qty, revenue}` | Up to 5. No product id. |
| `window.returns`, `window.margin` | string | Return header total, and margin as a percent number without a `%` sign |

Errors this code can return:

| Status | Title | Detail | When | Body |
| --- | --- | --- | --- | --- |
| 401 | Unauthorized | `Sign in is required` | No authenticated principal reaches the chain entry point (`IdentityConfiguration.java:116-122`) or `Current.require` (`Current.java:16`) | Filter writer: `type`, `title`, `status`, `detail`, `requestId` (`ProblemResponses.java:21-28`), `Content-Type: application/problem+json`. Advice writer: `ProblemDetail` with that title, the detail, and `requestId` (`ApiExceptionHandler.java:17-22`). |
| 401 | Unauthorized | `Session was not accepted` | Bad, unknown, or disabled bearer (`JwtFilter.java:51-72`) | `ProblemResponses` shape |
| 401 | Unauthorized | `This pharmacy is restricted.` | Staff whose pharmacy owner is disabled (`JwtFilter.java:75-78`) | `ProblemResponses` shape |
| 403 | Forbidden | `Pharmacy is not approved` | Pharmacy account not approved. This fires before the service (`PharmacyGateFilter.java:33`). | `ProblemResponses` shape |
| 403 | Forbidden | `The dashboard cannot be read.` | `pharmacyMember` is false after the gate has allowed the call: not a pharmacy account, null pharmacy id, null role, or role other than owner or staff (`DashboardService.java:35`) | `ProblemDetail` via `ApiExceptionHandler` |
| 400 | Bad request | `The date range is not valid.` | Authenticated member sends a `range` other than `7d`, `30d`, or `12m` (`DashboardRules.java:99`, thrown at `DashboardService.java:39-40`) | `ProblemDetail`. A caller who already failed step 3 or 4 never reaches this check. |
| 500 | Unexpected error | `Unexpected error` | Any other exception, including a database failure inside `ReportStore.load` (`ApiExceptionHandler.java:34-44`) | `ProblemDetail`. The handler logs the stack and the request id. The response detail is the fixed string, not the exception message. |
| 404 | Not found in this module | Spring MVC default when the controller bean is absent | Profiles other than `local`, `prod`, and `identity-it` | Not a body this module builds |

The chain's access-denied text `This action is not allowed` (`IdentityConfiguration.java:123-124`) is not the 403 this route uses. The route has no role matcher beyond "authenticated".

Pagination, idempotency key, rate limit, and API version: Not found in code. Caps that do exist are inside the body: 7 spark points, 5 attention rows, 5 expiring rows, 5 sellers, 6 recent bills, and 7, 30, or 12 buckets. Sorting is fixed in section 5. `GET` has no idempotency key.

Example. Empty books, clock instant `2026-11-13T08:00:00Z`, which is still 13 Nov 2026 in Kolkata. This is the body `DashboardControllerTest` locks (`DashboardControllerTest.java:31-54`). Weekday labels follow from that date: the rules test treats 2 Dec 2026 as `Wed` (`DashboardRulesTest.java:50-51`), so 13 Nov 2026 is a Friday and the seven labels run Sat through Fri. Confidence: High.

```http
GET /pharmacy/dashboard?range=7d
Authorization: Bearer <access token>
Accept: application/json
```

```json
{
  "range": "7d",
  "from": "2026-11-07",
  "to": "2026-11-13",
  "today": {
    "netSales": "0.00",
    "bills": 0,
    "averageBill": "0.00",
    "units": 0,
    "cash": "0.00",
    "credit": "0.00",
    "spark": ["0.00", "0.00", "0.00", "0.00", "0.00", "0.00", "0.00"],
    "returns": "0.00",
    "returnCount": 0
  },
  "month": { "netSales": "0.00", "purchases": "0.00", "expenses": "0.00" },
  "dues": { "bills": 0, "outstanding": "0.00" },
  "stock": {
    "low": 0, "expiring": 0, "out": 0, "cost": "0.00", "retail": "0.00",
    "attention": [], "expiringSoon": []
  },
  "recent": [],
  "window": {
    "buckets": [
      { "label": "Sat", "cash": "0.00", "credit": "0.00", "cashBills": 0, "creditBills": 0, "sales": "0.00", "purchases": "0.00" }
    ],
    "profit": { "taxable": "0.00", "cogs": "0.00", "gross": "0.00" },
    "expenses": [],
    "collected": { "cash": "0.00", "upi": "0.00", "card": "0.00" },
    "topSellers": [],
    "returns": "0.00",
    "margin": "0.00"
  }
}
```

The live response has seven buckets, not one. The snippet shows the shape. A stocked fixture for `range=30d` on the same day is locked by `DashboardRulesTest`: month net sales `354.00`, purchases `112.00`, expenses `118.00`, dues `2` / `186.00`, margin `53.33`, taxable `300.00`, COGS `140.00`, gross `160.00` (`DashboardRulesTest.java:16-76`). Patient names in `recent` come from the bills. The test fixture names are not repeated here.

Bad range, after a member is allowed:

```json
{ "title": "Bad request", "status": 400, "detail": "The date range is not valid.", "requestId": "<id>" }
```

### In-process functions oversight calls

| Function | Input | Output | Failure |
| --- | --- | --- | --- |
| `DashboardRules.ZONE` | none | `Asia/Kolkata` | none |
| `DashboardRules.parse(raw, today)` | raw string, Kolkata date | `Parsed` with `problem` set or with `from`, `to`, and buckets | Does not throw. Caller throws 400 when `problem` is non-null. |
| `DashboardRules.build(books, parsed, today)` | books, a successful parse, today | `Snapshot` | Assumes `parsed.from` and `parsed.to` are non-null. `build` is not called after a failed parse on either caller. |

Oversight's detail response copies today, month sales/purchases/expenses, collected, returns, dues, stock cost/retail/low/out, attention, and expiring-soon from the snapshot (`InsightRules.java:187-262`). It takes window net sales, taxable, COGS, gross, and margin from `ReportRules.run`, not from `snapshot.window().profit()` or `snapshot.window().margin()`. The GST back-out helper matches (`DashboardRules.java:630-636` and `ReportRules.java:1384-1389`). Sale-move construction was not diffed line by line. Confidence: High on the cited copy; Low on full numeric equality of the two profit paths.

## 5. Business Rules and Validations

Money is half-up to scale 2 at each step (`DashboardRules.java:642-646`). A null `BigDecimal` becomes `0.00` (`DashboardRules.java:649-650`). Text form is `toPlainString` (`DashboardRules.java:638-639`).

GST is removed from an inclusive amount like this. Confidence: High.

```java
if (gst <= 0) {
    return money(inclusive);
}
BigDecimal divisor = BigDecimal.ONE.add(BigDecimal.valueOf(gst).movePointLeft(2));
return money(inclusive.divide(divisor, 2, RoundingMode.HALF_UP));
```

`DashboardRules.java:630-635`. Margin is `gross * 100 / taxable` at scale 2, half-up, or `0.00` when taxable is zero (`DashboardRules.java:190-192`).

The same extra-share arithmetic is copied in `SaleReturnRules.extraShares` (`SaleReturnRules.java:125-149`) and `ReportRules.extraShares` (`ReportRules.java:1268-1291`). The three copies match. The same profit accumulation shape is in `ReportRules.pnl` (`ReportRules.java:202-217`).

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-DASHBOARD-001 | Controller and service exist only on profiles `local`, `prod`, and `identity-it`. | constraint | `DashboardController.java:12`, `DashboardService.java:15` | Other profiles have no mapping. |
| BR-DASHBOARD-002 | The caller must already be an `AccountPrincipal`. | authorization | `Current.java:12-16`, chain `IdentityConfiguration.java:114-122` | 401. Filter detail depends on the bearer. See section 4. |
| BR-DASHBOARD-003 | After that, the caller must be a non-disabled approved pharmacy owner or staff of that same pharmacy. No permission key is read. | authorization | `DashboardService.java:27-36`, `Access.java:51-65` | 403 `The dashboard cannot be read.` |
| BR-DASHBOARD-004 | An unapproved pharmacy account is stopped by the gate before the service, because this path is not allow-listed. | authorization | `PharmacyGateFilter.java:27-33` | 403 `Pharmacy is not approved`. The service detail is not returned for that case. |
| BR-DASHBOARD-005 | A disabled account, or staff of a restricted pharmacy, is rejected in `JwtFilter` and does not reach the service. The service still checks `disabled` if it is called. | authorization | `JwtFilter.java:65-78`, `Access.java:58` | 401 from the filter. The service would 403. |
| BR-DASHBOARD-006 | `range` is trimmed. Null or blank becomes `7d`. Only `7d`, `30d`, and `12m` are accepted. Membership is checked before the range, so a forbidden caller with a bad range gets 403, not 400. | validation | `DashboardRules.java:93-100`, `DashboardService.java:27-40` | 400 `The date range is not valid.` |
| BR-DASHBOARD-007 | "Today" is the local date of the injected clock in `Asia/Kolkata`. The bean is UTC; the service applies the zone. | calculation | `DashboardService.java:37`, `DashboardRules.java:19`, `IdentityConfiguration.java:40-41` | None. A fixed test clock is honored. |
| BR-DASHBOARD-008 | `7d` is today and the previous 6 days, one bucket per day, label `EEE` in English (`Sat`). | calculation | `DashboardRules.java:96`, `123-128` | `from`/`to` are those dates. |
| BR-DASHBOARD-009 | `30d` is today and the previous 29 days, label `d MMM` in English (`2 Nov`). | calculation | `DashboardRules.java:97` | 30 buckets. |
| BR-DASHBOARD-010 | `12m` is the current month and the 11 months before it. `from` is day 1 of the first month. `to` is the last day of the current month, not today. Labels are `MMM` (`Nov`). | calculation | `DashboardRules.java:131-140` | 12 buckets. Days after today in the current month are inside the window. |
| BR-DASHBOARD-011 | The month card ignores `range`. It sums sales, purchases, and expenses from day 1 through the last day of today's month. | calculation | `DashboardRules.java:106-116` | Future-dated rows later in the month are included. |
| BR-DASHBOARD-012 | Net sales are the sum of sale-move inclusive amounts whose day is in the window. A null day is out of range. | calculation | `DashboardRules.java:376-383`, `626-627` | None |
| BR-DASHBOARD-013 | A bill line's inclusive amount is `unitPrice * qty` minus a share of `bill.extra`. Shares go only to lines with a positive net, in proportion, half-up. The last positive line gets the remainder so the shares add up to `extra`. Zero extra, or no positive line, allocates nothing. Line-level discount is already inside `unitPrice` when billing saved the line (`BillRules.java:190-210`, `224-225`). This allocation is the bill-level discount only. | calculation | `DashboardRules.java:568-606` | Sum of line inclusives equals sum of line nets minus extra, which is how billing builds `payable` when the lines are complete. |
| BR-DASHBOARD-014 | Pay mode is credit only when it is exactly `credit`. Every other value, including null, is treated as cash. The check is case-sensitive. | calculation | `DashboardRules.java:392`, `423` | `Credit` or `upi` on a bill counts as cash. |
| BR-DASHBOARD-015 | Bill counts are bill headers with `soldOn` in range, not sale moves. The optional credit flag uses the same `credit` string. Average bill is net sales divided by that count, half-up. When the count is 0 the average is `0.00`, even if returns made net sales negative. | calculation | `DashboardRules.java:410-427`, `152` | Returns do not change the bill count. |
| BR-DASHBOARD-016 | Units are the sum of move quantities, so a return reduces them and can go negative. Spark is seven net-sales strings ending today, whatever `range` was. | calculation | `DashboardRules.java:400-407`, `147-151` | None |
| BR-DASHBOARD-017 | Return money on `today.returns` and `window.returns` is the sum of sale-return header amounts in range. `returnCount` is the number of those return rows. It is not the sum of return lines. | calculation | `DashboardRules.java:348-358`, `153`, `199` | Header and lines can disagree. See GAP-DASHBOARD-002. |
| BR-DASHBOARD-018 | Each bill line becomes a sale move: day, pay mode, product, name, qty, inclusive, GST, and COGS. A return with no lines becomes one move on the return date: qty 0, header amount negated, COGS 0, product id blank, pay mode copied from the bill or `cash` if that bill number is missing. A return with lines negates each line's qty, line amount, and COGS. A missing original line yields a blank product, GST 0, and rate 0. | calculation | `DashboardRules.java:440-488` | Blank product ids are dropped from top sellers. |
| BR-DASHBOARD-019 | A purchase line total is `rate * qty`, plus `taxable * gst / 100` half-up when `gst > 0`. A purchase return negates that total for the matching source line. A return line with no source line is skipped. | calculation | `DashboardRules.java:491-527` | Skipped lines change no total and raise no error. |
| BR-DASHBOARD-020 | Expense money is `expense.amount` whose `spentOn` is in range. The month card null-guards the amount. Window bars group by category, sort by amount descending then category name, and return every category. | calculation | `DashboardRules.java:224-239`, `338-345` | A null amount on the bar path throws. The month path treats null as zero. |
| BR-DASHBOARD-021 | Window taxable value backs GST out of each in-range move with the formula above. COGS is the sum of move COGS. Gross is taxable minus COGS. Margin is the percent in BR-DASHBOARD's opening formula. Returns reduce taxable and COGS because their moves are negative. | calculation | `DashboardRules.java:180-200`, `630-636` | Margin is `0.00` when taxable is 0, including a window of only zero-GST returns that net to zero. |
| BR-DASHBOARD-022 | COGS rate is the current `inventory_batch.rate` for `productId` + `batchNo` at read time, multiplied by qty. The bill-line query does not select a stored cost. A missing batch leaves the rate null, and null becomes 0. | calculation | `ReportStore.java:128-184`, `DashboardRules.java:457`, `484-485` | Later rate edits rewrite old profit. See GAP-DASHBOARD-004. |
| BR-DASHBOARD-023 | Collected cash is non-credit sale moves in the window plus repayments whose mode is `cash`. Collected UPI is repayments whose mode is `upi`. Collected card is repayments whose mode is `card`. Any other repayment mode is ignored. A bill paid by UPI or card is not credit, so it sits in cash, not in UPI or card. | calculation | `DashboardRules.java:203-221`, `386-397` | The three fields are not a tender split of counter sales. |
| BR-DASHBOARD-024 | Top sellers group by product id, skip a blank id, add inclusive amount (returns reduce it), drop a non-positive revenue, sort by revenue descending then name, and keep 5. A blank name is stored as `—`. | calculation | `DashboardRules.java:242-267`, `669-676` | Two products with the same name stay two rows. The row has no product id. |
| BR-DASHBOARD-025 | Dues ignore `range`. Only `credit` bills count. They are grouped by phone, ordered by `soldAt` then bill number, and repayments for that phone are applied oldest first. A return reduces that bill: header amount when the return has no lines, otherwise the sum of line amounts. Net is at least zero. A bill remains open when something is left. The pool is not filtered by repayment mode. | calculation | `DashboardRules.java:270-277`, `529-565` | Two credit patients who share a phone share one repayment pool. Phones are not in the response. |
| BR-DASHBOARD-026 | On-hand units are the sum of `max(batch qty, 0)`. Low means on-hand is less than or equal to reorder, so zero is low whenever reorder is at least zero. Out means on-hand is 0. Attention is the first 5 low products after sorting products by name, nulls last, not the five shortest. | calculation | `DashboardRules.java:280-294`, `319-324`, `609-614` | `low` and `out` both include an empty product. Alphabetical attention can hide a worse product. |
| BR-DASHBOARD-027 | A batch with qty greater than 0 is expiring when the month difference from its `YYYY-MM` expiry to the current month is 4 or less. That includes already expired batches. `expired` is months less than 0. A blank or unparseable expiry becomes `Integer.MIN_VALUE` and is therefore expired. The displayed expiry text is `—` when blank. `stock.expiring` is the full count. `expiringSoon` is the first 5 after sorting by months, then name, then batch number. | calculation | `DashboardRules.java:296-317`, `617-623` | A bad expiry sorts to the top of the soon list. |
| BR-DASHBOARD-028 | Stock cost is `rate * qty` and retail is `mrp * qty` for batches with qty greater than 0, half-up on each add. Negative quantities are excluded. | calculation | `DashboardRules.java:326-334` | Uses the batch's current rate and MRP, not purchase history. |
| BR-DASHBOARD-029 | Recent bills are the 6 newest by `soldAt` descending, then bill number descending. Fields are number, patient name, pay mode, and header `payable`. Returns are not subtracted from `payable`. | calculation | `DashboardRules.java:361-373` | Patient name is returned as stored, including null. |
| BR-DASHBOARD-030 | Every money string uses scale 2, half-up. Null money is `0.00`. | default | `DashboardRules.java:638-650` | None |
| BR-DASHBOARD-031 | The HTTP read loads books only for the caller's pharmacy id and writes nothing. | constraint | `DashboardService.java:42` | Another pharmacy's id cannot be passed to this route. |

`DashboardRulesTest` locks BR-DASHBOARD-006 through BR-DASHBOARD-029 for one fixture: a November cash bill, an October credit bill, a November credit bill, a December return of part of the cash bill, one purchase, one expense, one UPI repayment, and four products (`DashboardRulesTest.java:16-90`). `DashboardIT` locks a live 7-day read after two counter bills, one purchase, one expense, and one UPI repayment, including a staff member with an empty permission list (`DashboardIT.java:130-157`).

The same membership rule is not re-checked inside `DashboardRules`. Oversight uses `build` under its own reader check (`InsightService.java:76-79`), so these figures are not pharmacy-member-only when called from oversight.

## 6. Data Used and Produced

Reads, through `ReportStore.load`, all rows for one pharmacy id. Named parameters are bound. This module adds no SQL.

| Table | Fields the store maps that dashboard then uses | Dashboard use |
| --- | --- | --- |
| `bill` | number, patient name, phone, pay mode, sold_at, extra_amount, payable | Sales, counts, dues, recent bills. `sold_at` becomes a Kolkata date. |
| `bill_line` | bill number, position, product id, name, batch, qty, returned qty, unit price, GST | Line nets and seller names. `returned_qty` is loaded and not read by `DashboardRules`. |
| `inventory_batch` | product, batch, rate | COGS rate joined onto lines by product and batch (`ReportStore.java:151-183`) |
| `sale_return`, `sale_return_line` | code, bill number, recorded_at, amount; line position, qty, amount | Return moves and return totals |
| `purchase` joined to `distributor` | code, distributor name, invoice, recorded_at, ledger; lines position, product, name, qty, rate, MRP, GST | Purchase totals. Inner join drops a purchase with no distributor row (`ReportStore.java:54-64`). Ledger and supplier name are not read by dashboard rules. |
| `purchase_return`, `purchase_return_line` | code, purchase code, recorded_at; line position, qty | Purchase-return reductions |
| `expense` | number, spent_on, party, category, payment mode, amount, GST | Category bars and month total. Party, mode, and GST are not read by dashboard rules. |
| `credit_repayment` | code, phone, amount, mode, recorded_at | Dues pool and collected UPI/card/cash |
| `inventory_product` | product id, name, reorder; batches batch, expiry, qty, rate, MRP | Stock counts and valuation. Pack, type, and rack are loaded and not used here. |
| `offer`, `distributor_transaction` | full rows in `ReportBooks.offers` and `payments` | Not read by `DashboardRules`. Still queried. |

Writes: none. This module does not insert, update, or delete.

Data model owned here: the response records in section 4. They are not tables. Constraints and indexes for the source tables are not in this module. Not found in this module's code.

Transactions and consistency: `DashboardService.read` and `ReportStore.load` have no `@Transactional`. `load` runs many statements (`ReportStore.java:30-121`). A bill committed between those statements can appear in one part of the snapshot and not another. No lock and no rollback exist on this path. Confidence: High.

Events and messages: none published or consumed.

Sensitive data: `recent[].patient` is the bill's patient name. Dues are grouped by phone, and the phone is not returned. Amounts are commercial figures for that pharmacy. No credential, token, or document bytes are read. Logs in this module do not exist, so this module does not write those values to a log line. The 500 handler logs the exception, which could include a database message. Confidence: Medium on what a driver puts in the exception text.

Lineage: bearer session to pharmacy id; `ReportStore.load` to `ReportBooks`; `DashboardRules.build` to the JSON snapshot. Nothing is stored.

## 7. Logging, Monitoring and Error Handling

This module has no logger, no `log.` call, and no audit write. Confidence: High.

The process log line includes the MDC key `requestId` (`application.yml:25-27`). `RequestIdFilter` sets that MDC value and echoes `X-Request-Id` (`RequestIdFilter.java:16-32`). Profile `prod` switches the console to ECS JSON (`application-prod.yml:1-4`). No metric, span, or health indicator is declared in this module. Actuator exposure stays `health` and `info` at the process (`application.yml:29-38`).

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| none | No module message | dashboard sources | none | every dashboard call, including 200, 400, and 403 |
| warn | `Rejected request <requestId>` | `ApiExceptionHandler.java:27` | request id only | `IllegalArgumentException`. This module does not throw that type. |
| error | `Unhandled error <requestId>` plus the stack | `ApiExceptionHandler.java:40` | request id and exception | any other exception during the request |

`ApiProblem` (the 400 and the service 403) is not logged (`ApiExceptionHandler.java:17-22`). Filter 401 and gate 403 are written straight to the response and are not logged in `ProblemResponses`.

Error handling in this module: no try/catch, no retry, no fallback. Failed membership and a bad range throw `ApiProblem`. A purchase-return line with no source line is skipped (`DashboardRules.java:510-512`). An unparseable expiry is swallowed and treated as a far-past month (`DashboardRules.java:617-623`). Anything else escapes to the 500 handler.

Sensitive data in logs: this module writes none. Patient names are in the JSON body, not in a log line here. Severity if a 500 stack contains a SQL exception: Low, because the handler logs the exception object and this path's SQL uses a bound pharmacy id, not a name. Confidence: Medium.

## 8. Security Considerations

Authentication is the bearer access token on `local`, `prod`, and `identity-it`, as section 4 describes. There is no second pharmacy-id check against a client-supplied id, because the client cannot supply one. That closes cross-pharmacy reads on this route. Oversight can build the same snapshot for any pharmacy it is allowed to see; that authorization is oversight's `BlockRules.directoryReader`, not this module (`InsightService.java:76-79`).

Authorization does not use `PharmacyPermissions`. `Access.pharmacy` is the method that takes a permission key (`Access.java:30-48`). This route calls `pharmacyMember` instead. An approved staff member with an empty permission set is allowed. The slice test and the IT both assert that (`DashboardControllerTest.java:37-57`, `DashboardIT.java:152-157`). The Bruno note says the same (`get-dashboard.bru:44`). The response includes patient names, dues, margins, and stock value.

The unapproved-pharmacy 403 that a client of the running server receives is `Pharmacy is not approved`, not the service sentence. See GAP-DASHBOARD-001.

Input: `range` is a closed set of strings and is not concatenated into SQL. Pharmacy id is a bound JDBC parameter (`ReportStore.java:40`). Patient names and bill numbers are echoed in JSON as stored; they are not interpreted as markup by this server.

CSRF is disabled on the identity chain (`IdentityConfiguration.java:93`). This route is a stateless `GET` with a bearer token. Session creation policy is stateless (`IdentityConfiguration.java:96`).

Secrets: this module reads none. Production JWT and database passwords live in the app profile as environment references (`application-prod.yml:6-19`). They are not copied here.

## 9. Testing and Quality

| Test | What it locks | What it does not boot |
| --- | --- | --- |
| `DashboardRulesTest` | Range defaults, 7-day and 12-month windows, net sales staying in the sale month until the return, cash versus credit buckets, profit and margin, collections, one expense category, dues FIFO across two credit bills, low/out/expiring stock, recent-bill order. | Spring, JDBC, filters |
| `DashboardControllerTest` | Empty-book HTTP body for the default range, staff with no permissions, pending pharmacy 403 with the service detail, `range=year` 400. Standalone MockMvc, not `@WebMvcTest`. Clock fixed at `2026-11-13T08:00:00Z`. | `JwtFilter`, `PharmacyGateFilter`, database |
| `DashboardIT` | Profile `identity-it`, real Postgres via `BillDatabase`. Owner signup, approval, purchase, expense, cash bill, credit bill, UPI repayment, then `range=7d`. Asserts bills 2, net sales `60.00`, cash `30.00`, credit `30.00`, dues `1` / `20.00`, collected cash `30.00` and UPI `10.00`, gross `33.58`, margin `62.67`, purchases and expenses `10.00`, and the same net sales for a staff member with no permissions. | 401, 403, bad range, `12m`, returns, purchase returns |

Untested paths that change money or who gets in:

- The gate's 403 text for an unapproved pharmacy on the real chain.
- 401 for a missing or rejected bearer.
- Purchase returns, including a return line whose purchase line is missing.
- A sale return with no lines, and a return whose header amount differs from its lines.
- A non-zero bill `extra`, so the extra-share remainder is never executed in these tests. The fixture sets extra to zero (`DashboardRulesTest.java:191`).
- A missing inventory batch, so COGS falls to zero.
- `12m` through HTTP. The unit test only checks bucket count and `from`.
- A platform admin or a null pharmacy role.
- Expense bars when `amount` is null.

Smells: `extraShares` and `taxableOf` are copied rather than shared (section 5). The slice test does not use `@WebMvcTest`, so it never runs the filters the production profiles install. `DashboardIT` builds two SQL statements by concatenating the pharmacy id (`DashboardIT.java:172-177`). That id comes from the server's own session in the test. It is not the production path. No `TODO` or `FIXME` in the module. No dead type: `parse` and `build` have callers, and the private records are used by `build`.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-DASHBOARD-001 | contract mismatch | The slice test expects 403 detail `The dashboard cannot be read.` for a pending pharmacy. On `local`, `prod`, and `identity-it` the gate answers first with `Pharmacy is not approved`. | `DashboardControllerTest.java:61-64`; `PharmacyGateFilter.java:27-33` | High | Clients and the slice test disagree about the unapproved-pharmacy error. | Assert the gate response in `DashboardIT`, and keep the service sentence for callers the gate allows through. |
| GAP-DASHBOARD-002 | rule inconsistency | Return tiles sum the sale-return header. Net sales subtract return line amounts when lines exist. | `DashboardRules.java:348-357`; `DashboardRules.java:474-486` | High | The returns figure and the sales figure can move by different amounts on the same return. | Use one amount: header or lines. |
| GAP-DASHBOARD-003 | naming | Cash means "not the string `credit`". UPI and card collected are only credit repayments in those modes. A counter UPI or card sale is added to cash. Other repayment modes are dropped. | `DashboardRules.java:203-221`; `DashboardRules.java:386-397` | High | The Cash / UPI / Card tiles do not match how the bill was paid. | Split sale pay modes the same way as repayments, or rename the fields to what they sum. |
| GAP-DASHBOARD-004 | data integrity | COGS uses the batch rate stored on `inventory_batch` at read time. The bill line has no cost attached. A missing batch becomes zero COGS. | `ReportStore.java:128-184`; `DashboardRules.java:457` | High | Editing or deleting a batch rate rewrites historical gross profit. | Persist the cost on the sold line and read that. |
| GAP-DASHBOARD-005 | performance | Every dashboard read loads the pharmacy's full bill, return, purchase, expense, repayment, payment, product, batch, and offer history, with no date predicate. Offers and distributor payments are never used by these rules. Oversight repeats `load` once per pharmacy. | `ReportStore.java:30-121`; `DashboardRules` has no `offers()` or `payments()` call; `InsightService.java:42-43` | High | Home-page cost grows with history, and the fleet view multiplies it. | Bound the queries to the dates the snapshot needs, and stop loading unused collections for this caller. |
| GAP-DASHBOARD-006 | data integrity | Purchases are inner-joined to `distributor`. A purchase whose distributor row is gone is omitted from the books. | `ReportStore.java:54-64` | Medium | Purchase totals on the dashboard can be short of the purchase ledger. | Left join, or keep the purchase when the distributor is missing. |
| GAP-DASHBOARD-007 | naming | `stock.low` includes on-hand of zero when reorder is at least zero. `stock.out` is also on-hand of zero. The rules test expects the empty Zinc product in both. | `DashboardRules.java:286-294`; `DashboardRules.java:319-324`; `DashboardRulesTest.java:63-69` | Medium | Adding low and out double-counts empty products. The partner page shows them as separate counts. | Define low as above zero and at or under reorder, or document the overlap on the field. |
| GAP-DASHBOARD-008 | data integrity | A blank or unparseable expiry is treated as `Integer.MIN_VALUE`, so the batch is expired, counted in `expiring`, and sorted first. | `DashboardRules.java:302-306`; `DashboardRules.java:617-623` | Medium | A bad expiry string looks like a long-expired batch at the top of "expiring soon". | Skip unparseable expiries, or mark them as unknown instead of expired. |
| GAP-DASHBOARD-009 | error handling | A purchase-return line with no matching purchase line is skipped. No error and no log. | `DashboardRules.java:508-515` | Medium | Returned quantity can stay inside purchase totals. | Count the skip or fail the read when the source line is missing. |
| GAP-DASHBOARD-010 | security | Any approved staff member can read patient names, dues, and margins. An empty permission set is enough. Tests lock that behavior. | `DashboardService.java:27-36`; `Access.java:51-65`; `DashboardIT.java:152-157` | Medium | A counter login with no other rights still sees the financial home screen. | Confirm with the business. If it should be narrower, require a `PharmacyPermissions` key. |
| GAP-DASHBOARD-011 | logging | The module logs nothing. `ApiProblem` is not logged, so the 400 and the service 403 leave no log line. There is no audit of who read the dashboard. | dashboard sources have no logger; `ApiExceptionHandler.java:17-22` | Medium | Rejected ranges and forbidden reads are invisible. Financial reads have no audit trail. | Log pharmacy id, range, and status. Do not log patient names or amounts. |
| GAP-DASHBOARD-012 | resilience | The read is many statements and is not one transaction. | `DashboardService.java:26-42`; `ReportStore.java:30` has no `@Transactional` | Medium | A bill committed mid-read can appear in one figure and not another. | Wrap `load` in a read-only transaction. |
| GAP-DASHBOARD-013 | rule inconsistency | Average bill stays `0.00` when no bill was sold that day, even if returns made net sales negative. The return-day test asserts net sales `-118.00` and zero bills, and does not assert the average. | `DashboardRules.java:152`; `DashboardRulesTest.java:39-42` | Low | The average tile hides a return-only day. | Define the average when the bill count is zero. |
| GAP-DASHBOARD-014 | naming | `12m` ends on the last day of the current month. The month card uses that same full month. Neither window stops at today. | `DashboardRules.java:106-107`; `DashboardRules.java:131-140` | Low | Future-dated rows later this month are included, and `to` is not today. | Confirm the window. If it should be month-to-date, stop at today. |
| GAP-DASHBOARD-015 | rule inconsistency | `extraShares` is copied in dashboard, reports, and billing. The copies match today. | `DashboardRules.java:583-606`; `ReportRules.java:1268-1291`; `SaleReturnRules.java:125-149` | Low | A later edit can make line nets disagree across the dashboard, reports, and the sale screen. | Keep one shared function. |
| GAP-DASHBOARD-016 | contract mismatch | A top seller has name, qty, and revenue, and no product id. A blank name becomes `—`. | `DashboardRules.java:69`; `DashboardRules.java:674-676` | Low | Two products with the same name cannot be told apart by a client. | Add the product id. |
| GAP-DASHBOARD-017 | data integrity | Bills are indexed by bill number in a map. A repeated number keeps the later row, and a return looks up that row. | `DashboardRules.java:442-445` | Low | A colliding invoice number attaches the return to one bill. | Key returns by a unique id if numbers can repeat. |
| GAP-DASHBOARD-018 | missing functionality | Attention is the first five low products in name order, not the five most below reorder. Expiring rows are sorted by urgency. Attention is not. | `DashboardRules.java:282-294` versus `DashboardRules.java:309-311` | Medium | With more than five low products, the worst one can be left off the list the page titles "Needs your attention". | Rank by how far on-hand is below reorder, then cap at five. |
| GAP-DASHBOARD-019 | error handling | Window expense bars add `expense.amount` with no null guard. The month total uses `nz`. | `DashboardRules.java:228`; `DashboardRules.java:342` | Low | A null amount, if the store can load one, turns the whole dashboard into a 500 instead of `0.00`. Nullability of the column was not checked in Flyway. | Use the same null guard on both paths. |

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-DASHBOARD-001 | Should every approved staff member, including one with no permission keys, see dues, patient names, and profit? The code and both HTTP tests allow it. |
| OQ-DASHBOARD-002 | Should collected Cash, UPI, and Card follow the bill's pay mode, or are UPI and Card only credit repayments, as the code does? |
| OQ-DASHBOARD-003 | Should "this month" and `12m` end today, or on the last calendar day of the month? |
| OQ-DASHBOARD-004 | When a sale return's header amount and its line amounts differ, which figure should net sales and the returns tile use? |
| OQ-DASHBOARD-005 | Should historical cost of goods stay at the rate captured on the sale, or track the batch rate as it stands today? |
| OQ-DASHBOARD-006 | Oversight turns a missing range into 30 days before calling `parse`. This route turns a missing range into 7 days. Is that split intentional? |
| OQ-DASHBOARD-007 | `stock.low` includes products with nothing on hand, and `stock.out` counts those too. Should the home screen treat "low" as still in stock? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Inclusive | Line amount after the bill-level extra share. This is what net sales add up. |
| Extra | `bill.extra`, the bill-level adjustment billing stored separately from unit price. |
| Cash | Not the exact pay mode `credit`. It is not "notes and coins only". |
| COGS | Current batch rate times quantity, negated on a line return. |
| Margin | `gross / taxable * 100`, scale 2. The `%` sign is not in the JSON. |
| Dues | All-time remaining credit by phone, oldest bill first, not limited to `range`. |
| Low | On-hand at or under the product reorder level, including zero. |
| Expiring | Batch qty above zero whose expiry month is within four months, or already past, or unparseable. |
| Spark | Seven daily net-sales strings ending today. |
| Bucket | One day or one calendar month inside the selected window. |
| Kolkata day | A local date in `Asia/Kolkata`, for both "today" and the dates `ReportStore` derives from timestamps. |

### Route check against the inventory appendix

The appendix lists one dashboard route, `GET /pharmacy/dashboard`, at `DashboardController.java:21`. That method is the only mapping in the module. No appendix row for this module is missing, and no extra route was found.

### Files reviewed

- `apps/pharmacy_server/pharmacy_server_dashboard/pom.xml`
- `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/DashboardRules.java` (entire)
- `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/web/DashboardController.java` (entire)
- `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/web/DashboardService.java` (entire)
- `apps/pharmacy_server/pharmacy_server_dashboard/src/test/java/in/medmate/pharmacy_server/dashboard/DashboardRulesTest.java` (entire)
- `apps/pharmacy_server/pharmacy_server_dashboard/src/test/java/in/medmate/pharmacy_server/dashboard/web/DashboardControllerTest.java` (entire)
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/dashboard/DashboardIT.java` (entire)
- `apps/pharmacy_server/pom.xml` (parent version, Java version, module list)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml` (lines 1-44)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (lines 1-19; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java` (clock and security chain)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/ReportBooks.java`
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/store/ReportStore.java`
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/ReportRules.java` lines 21-27, 202-217, 1268-1291, 1384-1389
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/BillRules.java` lines 153-239
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/SaleReturnRules.java` lines 125-149
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/SaleService.java` lines 185-226
- `apps/pharmacy_server/pharmacy_server_oversight/pom.xml` (dashboard dependency)
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightService.java`
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/InsightRules.java` lines 150-265
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/partnerconsole/src/features/dashboard/dashboard.api.ts`
- `apps/partnerconsole/src/features/dashboard/model.ts`
- `apps/partnerconsole/src/features/dashboard/pages/DashboardPage/DashboardPage.tsx`
- `apps/partnerconsole/src/app/routes/routeConfig.tsx` (dashboard route)
- `bruno/pharmacy-server/dashboard/get-dashboard.bru`
- `bruno/pharmacy-server/dashboard/folder.bru`
- `bruno/pharmacy-server/collection.bru` lines 1-120
- `docs/modules/_module-inventory.md` (dashboard rows only)
- `docs/modules/_analyst-brief.md` (section template)

### Files not reviewed

- `target/` and any generated sources. The dashboard glob returned no `target` sources.
- The rest of `ReportRules.java` (about 1,725 lines), including `saleMoves` and `purchaseMoves`. Numeric equality with dashboard profit was not fully diffed.
- Flyway SQL that creates `bill`, `inventory_batch`, `expense`, and the other tables.
- `apps/partnerconsole/src/features/dashboard/components/Charts.tsx` and `DashboardPage.test.tsx`.
- The admin dashboard page. A search showed it does not call `/pharmacy/dashboard`.
- `bruno/pharmacy-server/collection.bru` after line 120 (post-response session handling).
- `application-local.yml`.
