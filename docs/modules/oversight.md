# Module: Oversight

## 1. Overview

Platform staff use this module to see the whole pharmacy fleet in one place, and to open one pharmacy and read its sales, stock, people, and support cases. The fleet view ranks pharmacies and counts how they are progressing through approval. The pharmacy view is a read-only snapshot. Nothing in this module creates or changes a pharmacy, a bill, a case, or a stock row.

The module is a Spring Boot 3.5.6 / Java 21 library, `pharmacy_server_oversight`, loaded by the only process, `pharmacy_server_app`. HTTP controllers delegate to a service. Calculations live in a plain `InsightRules` type. Reads use JDBC (`JdbcClient`), not JPA. Figures are built by calling the reports module (`sales-summary`, `pnl`, `gstr3b`, `receivable-ageing`) and the dashboard module's snapshot rules. There is no Flyway script in this module.

Module owner or team: Not found in code. There is no `CODEOWNERS` file.

Maturity: five rule tests, two controller-slice tests, and one full-process test in the app module. No `TODO`, `FIXME`, or `HACK` in this module. `git log -1` for this path is `03e8254` on 2026-11-25, "Add pharmacy_server so the pharmacy API can deploy with Garage uploads." That commit is the only history for the path.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound:

- `pharmacy_server_app` depends on this jar and component-scans `in.medmate.pharmacy_server`, so `InsightController` is registered in the server process. Evidence: `apps/pharmacy_server/pharmacy_server_app/pom.xml:102-106`, `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java:5-6`.
- The admin app calls both routes. The fleet dashboard calls `GET /pharmacy-insights`. The pharmacy activity screen calls `GET /pharmacy-insights/{id}` with `range`. The dev server proxies that prefix to port 8080. Evidence: `apps/admin/src/features/pharmacies/services/pharmacies.api.ts:18-22`, `apps/admin/src/features/dashboard/pages/DashboardPage/DashboardPage.tsx:73-74`, `apps/admin/src/features/pharmacies/components/PharmacyActivity/PharmacyActivity.tsx:11-15`, `apps/admin/src/features/pharmacies/components/PharmacyActivity/PharmacyActivity.tsx:221-222`, `apps/admin/vite.config.ts:39-42`.
- No other Maven module depends on `pharmacy_server_oversight`. No event or scheduled job invokes it.

Outbound:

- Identity, for the signed-in account and the directory-reader check: `Current.require` and `BlockRules.directoryReader`.
- Reports, for `ReportStore.load` and `ReportRules.run` of four report ids.
- Dashboard, for `DashboardRules.parse`, `DashboardRules.build`, and `DashboardRules.ZONE`.
- Shared, for `ApiProblem`, which `ApiExceptionHandler` turns into `ProblemDetail`.
- The primary Postgres datasource. This module does not declare a datasource. On `local`, `prod`, and `identity-it`, `LocalDataSourceConfig` builds the `@Primary` `DataSource` from `spring.datasource.url`, `spring.datasource.username`, and `spring.datasource.password`. Evidence: `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/LocalDataSourceConfig.java:12-24`. The default profile excludes JDBC auto-configuration, so the main datasource is not opened then. Evidence: `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:7-10`.
- No cache, queue, or third-party HTTP call.

The route appendix in `docs/modules/_module-inventory.md` lists both routes and no others. Both exist. No route in this module is missing from that appendix.

| Direction | Counterpart | Mechanism (HTTP/function/event/DB) | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | `apps/admin` fleet dashboard | HTTP GET | Fleet totals, rankings, dormant list | `apps/admin/src/features/dashboard/pages/DashboardPage/DashboardPage.tsx:73-74` |
| Inbound | `apps/admin` pharmacy activity | HTTP GET | One pharmacy snapshot for `7d`, `30d`, or `12m` | `apps/admin/src/features/pharmacies/components/PharmacyActivity/PharmacyActivity.tsx:11-15` |
| Inbound | `pharmacy_server_app` | Maven dependency and component scan | Hosts the controller | `apps/pharmacy_server/pharmacy_server_app/pom.xml:102-106` |
| Outbound | `pharmacy_server_identity` | Function | Require an account; allow admin or staff with a subtype | `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightService.java:76-79` |
| Outbound | `pharmacy_server_reports` | Function | Load one pharmacy's books; run four reports | `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightService.java:43-71` |
| Outbound | `pharmacy_server_dashboard` | Function | Parse the range and build today, month, dues, stock, and window pieces | `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightService.java:38-62` |
| Outbound | `pharmacy_server_shared` | Function | `ApiProblem` to `ProblemDetail` | `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightService.java:52-78` |
| Outbound | Primary Postgres | JDBC read | Pharmacy profile, support, stock, people, offers | `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/store/InsightStore.java:92-260` |

```mermaid
flowchart LR
  admin[Admin app]
  app[pharmacy_server_app]
  controller[InsightController]
  service[InsightService]
  rules[InsightRules]
  store[InsightStore]
  identity[identity Current and BlockRules]
  reports[reports ReportStore and ReportRules]
  dashboard[dashboard DashboardRules]
  db[(Primary Postgres)]

  admin -->|GET /pharmacy-insights| app
  app --> controller
  controller --> service
  service --> identity
  service --> rules
  service --> store
  service --> reports
  service --> dashboard
  store --> db
  reports --> db
```

## 3. What It Contains

Maven module `apps/pharmacy_server/pharmacy_server_oversight`. Parent `pharmacy_server` is Spring Boot `3.5.6` and Java `21`. Evidence: `apps/pharmacy_server/pom.xml:7-10`, `apps/pharmacy_server/pom.xml:52`.

Dependencies in `apps/pharmacy_server/pharmacy_server_oversight/pom.xml:16-49`:

- `pharmacy_server_shared`, `pharmacy_server_identity`, `pharmacy_server_reports`, `pharmacy_server_dashboard` at the reactor version
- `spring-boot-starter-web`
- `spring-boot-starter-jdbc`
- `spring-boot-starter-test` (test scope)

No `src/main/resources`. No Flyway. No feature flag. No `@Scheduled`, listener, or message consumer. The module reads no environment variable itself.

| File | Purpose |
| --- | --- |
| `pom.xml` | Module coordinates and dependencies |
| `src/main/java/.../oversight/InsightViews.java` | JSON response records |
| `src/main/java/.../oversight/InsightRules.java` | Fleet counts, rankings, and the one-pharmacy snapshot |
| `src/main/java/.../oversight/web/InsightController.java` | Two GET routes |
| `src/main/java/.../oversight/web/InsightService.java` | Auth, range, report calls, store calls |
| `src/main/java/.../oversight/store/InsightStore.java` | JDBC reads and row records |
| `src/test/java/.../oversight/InsightRulesTest.java` | Rule tests without Spring |
| `src/test/java/.../oversight/web/InsightControllerTest.java` | MockMvc slice with a mocked store and report store |

Beans `InsightController`, `InsightService`, and `InsightStore` are annotated `@Profile({"local", "prod", "identity-it"})`. Outside those profiles the routes are not registered. The same profiles own the real security chain and the primary datasource. `OpenSecurityConfig` permits every request only on `@Profile("!local & !prod & !identity-it")`, which is the opposite set, and these controllers are absent there. Evidence: `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightController.java:13-15`, `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java:11-19`.

`InsightService` takes a `Clock` from `IdentityConfiguration`, which returns `Clock.systemUTC()` on the same three profiles. Evidence: `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java:39-42`.

| Class | Responsibility | Evidence |
| --- | --- | --- |
| `InsightController` | Maps the two GETs and passes `Current.require(authentication)` into the service | `InsightController.java:23-31` |
| `InsightService` | Rejects non-readers, checks the pharmacy, parses the range, loads books, returns the view | `InsightService.java:36-80` |
| `InsightStore` | Reads fleet profiles, support timing, and one pharmacy's activity | `InsightStore.java:92-285` |
| `InsightRules` | Counts, ranks, and shapes commercial, stock, and people views | `InsightRules.java:37-265` |
| `InsightViews` | Response records. Jackson uses the record component names | `InsightViews.java:11-150` |

Scheduled jobs, listeners, and consumers: none.

## 4. Interfaces: Requests and Responses

Both routes are unversioned, have no request body, and are not paginated. There is no idempotency key and no rate limit in this module. Success is HTTP 200 and `Content-Type: application/json`. Money fields are strings with two decimal places. Instants are JSON strings. The app's `application.yml` does not override Jackson date writing, and it enables MVC problem details (`apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:21-23`). There is no servlet `context-path`; the paths below are at the server root (`application.yml:1-3`).

Auth on `local`, `prod`, and `identity-it` has two layers. Confidence: High.

1. The identity filter chain requires an authenticated request. These paths are not in the `permitAll` list. A missing or non-Bearer `Authorization` header continues as anonymous and the entry point returns 401. A Bearer token that does not parse, a missing account, or a disabled account returns 401 before the controller. Evidence: `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java:97-124`, `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java:38-78`.
2. The controller then requires an `AccountPrincipal`, and the service allows only an enabled admin, or an enabled staff account that has at least one subtype. Evidence: `InsightController.java:24-31`, `InsightService.java:76-79`, `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/BlockRules.java:38-46`.

Staff subtypes in code are `FINANCE`, `SUPPORT`, `SALES`, `COMPLIANCE`, and `PHARMACIST`. Any non-empty set qualifies. The controller test allows `STAFF` with `SALES`. Evidence: `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/StaffSubtype.java:5-10`, `apps/pharmacy_server/pharmacy_server_oversight/src/test/java/in/medmate/pharmacy_server/oversight/web/InsightControllerTest.java:56-58`.

`reports:read` is not checked. Pharmacy membership and pharmacy permission keys are not checked.

### GET /pharmacy-insights

Name: fleet. Method and path: `GET /pharmacy-insights`. No path or query parameters. No body.

Auth: directory reader, as above. Roles: enabled `ADMIN`, or enabled `STAFF` with a non-empty subtype set. Pharmacy and customer accounts are forbidden by the service. An unapproved pharmacy account is rejected earlier by `PharmacyGateFilter` with a different 403. Evidence: `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java:27-33`.

Success 200 body: `InsightViews.Fleet`.

| Field | Type | Required | Notes |
| --- | --- | --- | --- |
| `total` | number | always | Count of pharmacy rows |
| `status.approved` | number | always | `verification_status = approved` |
| `status.blocked` | number | always | Owner account `disabled`. Independent of verification status |
| `status.complianceReview` | number | always | `pending_compliance` |
| `status.finalReview` | number | always | `pending_admin` |
| `status.incomplete` | number | always | Every other status, including the wire value `incomplete` |
| `status.rejected` | number | always | `rejected` |
| `byStatus`, `byType`, `byCity`, `byState`, `byIndustry`, `byRegistration`, `byBusinessType` | array of `{label, count}` | always | See rules. Empty fleet returns `[]` |
| `features.pharmacies` | number | always | Same as `total` |
| `features.onlineOrders`, `kiosk`, `eInvoicing`, `looseSelling`, `lowStockAlerts` | number | always | Pharmacies with that flag true |
| `timing.daysToSubmit`, `timing.daysToDecision` | string or null | always | Median, one decimal, or null when there are no pairs |
| `dormant.total` | number | always | Approved pharmacies that qualify |
| `dormant.pharmacies[]` | `{pharmacyId, name, approvedAt}` | always | At most 8. `approvedAt` is an instant string, or the created instant when approval time is missing |
| `support.open` | number | always | Cases whose status is not `resolved` |
| `support.medianResolveHours` | string or null | always | Median hours, one decimal |
| `rankingRange` | string | always | Always `30d` |
| `rankings.sales`, `credit`, `returns`, `expiring` | array of `{pharmacyId, name, value}` | always | At most 5, value is a decimal string |
| `rankings.tickets` | array of `{pharmacyId, name, value}` | always | At most 5, value is an integer string of open cases |

The range is fixed. `DashboardRules.parse("30d", today)` is today minus 29 days through today, in `Asia/Kolkata`. Evidence: `InsightService.java:38-46`, `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/DashboardRules.java:19`, `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/DashboardRules.java:93-97`.

Errors:

| Status | Title | Detail | Trigger |
| --- | --- | --- | --- |
| 401 | Unauthorized | Sign in is required | No authenticated `AccountPrincipal`. Also the filter entry point when the caller is anonymous. Evidence: `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java:12-17`, `IdentityConfiguration.java:116-122` |
| 401 | Unauthorized | Session was not accepted | Bearer token rejected, account missing, or account disabled. Filter, before the controller. `JwtFilter.java:44-72` |
| 401 | Unauthorized | This pharmacy is restricted. | Pharmacy staff whose owner account is disabled. `JwtFilter.java:75-78` |
| 403 | Forbidden | Pharmacy is not approved | Pharmacy account whose verification is not approved, and the path is not on the gate allow list. This path is not. `PharmacyGateFilter.java:27-33` |
| 403 | Forbidden | Pharmacy insights are not available | Principal is missing, disabled, not admin, or staff with no subtype. `InsightService.java:76-79`. The controller test and `InsightIT` both assert this detail for a pharmacy owner |

`ApiExceptionHandler` builds `ProblemDetail` with the exception status, title, message as `detail`, and `requestId`. Evidence: `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java:16-22`. Filter responses write `type`, `title`, `status`, `detail`, and `requestId`. Evidence: `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java:22-26`.

Example, empty fleet, as asserted by the controller test:

```http
GET /pharmacy-insights
Authorization: Bearer <access token>
```

```json
{
  "total": 0,
  "status": {
    "approved": 0,
    "blocked": 0,
    "complianceReview": 0,
    "finalReview": 0,
    "incomplete": 0,
    "rejected": 0
  },
  "byStatus": [],
  "byType": [],
  "byCity": [],
  "byState": [],
  "byIndustry": [],
  "byRegistration": [],
  "byBusinessType": [],
  "features": {
    "pharmacies": 0,
    "onlineOrders": 0,
    "kiosk": 0,
    "eInvoicing": 0,
    "looseSelling": 0,
    "lowStockAlerts": 0
  },
  "timing": { "daysToSubmit": null, "daysToDecision": null },
  "dormant": { "total": 0, "pharmacies": [] },
  "support": { "open": 0, "medianResolveHours": null },
  "rankingRange": "30d",
  "rankings": {
    "sales": [],
    "credit": [],
    "returns": [],
    "expiring": [],
    "tickets": []
  }
}
```

### GET /pharmacy-insights/{id}

Name: one pharmacy. Method and path: `GET /pharmacy-insights/{id}`.

| Input | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `id` | path UUID | required | Spring converts the segment to `UUID` | none |
| `range` | query string | optional | After trim, `7d`, `30d`, or `12m` | `30d` when null or blank |

No body. Auth is the same directory-reader rule.

The service checks that `pharmacy.id` exists before it validates `range`. A bad range for an unknown id is 404, not 400. Evidence: `InsightService.java:49-59`, `InsightControllerTest.java:68-81`.

Range meanings come from `DashboardRules.parse`. Confidence: High.

| `range` | Window |
| --- | --- |
| `7d` | Today minus 6 days through today |
| `30d` | Today minus 29 days through today |
| `12m` | First day of the month 11 months ago through the last day of today's month |
| anything else | 400, detail `The date range is not valid.` |

`today` is `LocalDate.now(clock.withZone(ZoneId.of("Asia/Kolkata")))`. Evidence: `InsightService.java:54-56`, `DashboardRules.java:93-100`.

Reports this method runs, all on the books from `ReportStore.load(pharmacyId)`:

| Report id | Dates passed | What oversight reads |
| --- | --- | --- |
| `sales-summary` | Selected `from`/`to` | Rows labeled `Total sales`, `Average bill`, `Cash sales`, `Credit sales`. The note `N bills · M units` supplies bill and unit counts. `ReportRules.java:230-262`, `InsightRules.java:174-211` |
| `pnl` | Selected `from`/`to` | `Taxable sales`, `COGS`, `Gross profit`, `Expenses`, `Net profit`. `ReportRules.java:202-225` |
| `pnl` | First through last day of today's Kolkata month | `Net profit` only, for the month card. `InsightService.java:62-69` |
| `gstr3b` | Selected `from`/`to` | Row 0 column 2 is outward tax, row 1 column 2 is inward tax. Totals label containing `credit` sets position `credit`; otherwise `payable`. Totals column 2 is the amount. `ReportRules.java:175-199`, `InsightRules.java:362-382` |
| `receivable-ageing` | Selected dates are passed but the builder ignores them and ages open bills as of `today` | Column index 2 is outstanding, column index 4 is the bucket. `ReportRules.java:108`, `ReportRules.java:916-938`, `InsightRules.java:385-407` |

`DashboardRules.build` supplies today, calendar-month sales/purchases/expenses, all-time dues, stock cost/retail/low/out, the first five low-stock rows, the first five expiring batches, window returns, collected cash/UPI/card, and expense bars. Oversight keeps the first five expense bars. Evidence: `InsightService.java:60-68`, `InsightRules.java:180-185`, `DashboardRules.java:103-120`.

Success 200 body: `InsightViews.One`.

| Field | Type | Meaning |
| --- | --- | --- |
| `range`, `from`, `to` | string | Echo of the parsed range and inclusive dates (`YYYY-MM-DD`) |
| `commercial.today.*` | strings and numbers | That Kolkata calendar day, from the dashboard snapshot. `netSales`, `bills`, `averageBill`, `units`, `cash`, `credit`, `returns`, `returnCount`. The dashboard sparkline is not returned |
| `commercial.month.netSales`, `purchases`, `expenses` | string | Dashboard totals for the calendar month, not the selected range |
| `commercial.month.netProfit` | string | Month `pnl` row `Net profit` |
| `commercial.window.netSales`, `averageBill`, `cash`, `creditSales` | string | `sales-summary` rows for the selected range |
| `commercial.window.bills`, `units` | number | Parsed from the sales-summary note |
| `commercial.window.collected.cash`, `upi`, `card` | string | Dashboard window collection |
| `commercial.window.taxable`, `cogs`, `gross`, `expenses`, `netProfit` | string | Window `pnl` |
| `commercial.window.margin`, `returnRate` | string | Computed percents, two decimals |
| `commercial.window.returns` | string | Dashboard window return amount |
| `commercial.window.returnCount` | number | Sale returns whose date falls in the range |
| `commercial.window.topExpenses[]` | `{category, amount}` | At most 5 |
| `commercial.window.gst` | `{outward, inward, position, amount}` | From `gstr3b`. `position` is `payable` or `credit` |
| `commercial.window.dues.bills`, `outstanding` | number, string | All open receivables as of the snapshot, not the range |
| `commercial.window.dues.buckets[]` | `{bucket, bills, amount}` | Always four buckets: `0–30`, `31–60`, `61–90`, `90+` |
| `commercial.window.distributorOutstanding` | string | All-time distributor balance |
| `commercial.window.lastSale`, `lastPurchase` | string or null | Latest date in the loaded books, not clipped to the range |
| `stock.*` | mixed | Current stock. See rules |
| `people.*` | mixed | Lifetime people counts. See rules |
| `cases[]` | support rows | Every case for the pharmacy |

`stock` fields: `products`, `batches`, `cost`, `retail`, `low`, `out`, `expiring`, `expiredQty`, `expiredValue`, `expiringValue`, `prescriptionShare` (percent string), `racksInUse`, `emptyRacks`, `attention[]` (`name`, `onHand`, `reorder`), `expiringSoon[]` (`name`, `batchNo`, `expiry`, `qty`, `months`, `expired`).

`people.staff`: `count`, `disabled`, `members[]` (`name`, `disabled`, `permissions`). `people.employees`: `active`, `inactive`, `fullTime`, `partTime`, `contract`. `people.patients`: `buyers`, `repeat`, `consented`. `people.crm`: `reminders[]` (`kind`, `count`), `pointsRedeemed`, `campaigns`, `reach`, `rating` (string or null), `nps` (string or null). `people.offers`: `percent`, `flat`, `stampedLines`.

`cases[]`: `ticketNumber` (number), `category`, `status`, `assignee`, `createdAt` (instant), `resolvedAt` (instant or null).

Errors: the 401 and 403 rows from the fleet route, plus:

| Status | Title | Detail | Trigger |
| --- | --- | --- | --- |
| 404 | Not found | Pharmacy was not found | No `pharmacy` row for `id`. Checked before the range. `InsightService.java:51-53` |
| 400 | Bad request | The date range is not valid. | `range` is not `7d`, `30d`, or `12m`. `InsightService.java:57-59` |
| 400 | Framework problem detail | Not found in a test | Path `id` is not a UUID. `ApiExceptionHandler` rethrows `ErrorResponse`, and problem details are enabled. The exact body was not executed. `ApiExceptionHandler.java:34-38` |
| 500 | Unexpected error | Unexpected error | Any other exception, including a database error. The handler logs it with the request id. `ApiExceptionHandler.java:34-44` |

Example for an empty pharmacy on the controller-test clock `2026-11-14T08:00:00Z`, which is still 14 Nov 2026 in Kolkata. `30d` is 16 Oct 2026 through 14 Nov 2026. The test asserts `range`, today `netSales` `0.00`, month `netProfit` `0.00`, `stock.out` 0, `people.patients.buyers` 0, and that `cases` is an array.

```http
GET /pharmacy-insights/00000000-0000-4000-8000-000000000010?range=30d
Authorization: Bearer <access token>
```

```json
{
  "range": "30d",
  "from": "2026-10-16",
  "to": "2026-11-14",
  "commercial": {
    "today": {
      "netSales": "0.00",
      "bills": 0,
      "averageBill": "0.00",
      "units": 0,
      "cash": "0.00",
      "credit": "0.00",
      "returns": "0.00",
      "returnCount": 0
    },
    "month": {
      "netSales": "0.00",
      "purchases": "0.00",
      "expenses": "0.00",
      "netProfit": "0.00"
    },
    "window": {
      "netSales": "0.00",
      "bills": 0,
      "averageBill": "0.00",
      "units": 0,
      "cash": "0.00",
      "creditSales": "0.00",
      "collected": { "cash": "0.00", "upi": "0.00", "card": "0.00" },
      "taxable": "0.00",
      "cogs": "0.00",
      "gross": "0.00",
      "margin": "0.00",
      "expenses": "0.00",
      "netProfit": "0.00",
      "returns": "0.00",
      "returnCount": 0,
      "returnRate": "0.00",
      "topExpenses": [],
      "gst": { "outward": "0.00", "inward": "0.00", "position": "payable", "amount": "0.00" },
      "dues": {
        "bills": 0,
        "outstanding": "0.00",
        "buckets": [
          { "bucket": "0–30", "bills": 0, "amount": "0.00" },
          { "bucket": "31–60", "bills": 0, "amount": "0.00" },
          { "bucket": "61–90", "bills": 0, "amount": "0.00" },
          { "bucket": "90+", "bills": 0, "amount": "0.00" }
        ]
      },
      "distributorOutstanding": "0.00",
      "lastSale": null,
      "lastPurchase": null
    }
  },
  "stock": {
    "products": 0,
    "batches": 0,
    "cost": "0.00",
    "retail": "0.00",
    "low": 0,
    "out": 0,
    "expiring": 0,
    "expiredQty": 0,
    "expiredValue": "0.00",
    "expiringValue": "0.00",
    "prescriptionShare": "0.00",
    "racksInUse": 0,
    "emptyRacks": 0,
    "attention": [],
    "expiringSoon": []
  },
  "people": {
    "staff": { "count": 0, "disabled": 0, "members": [] },
    "employees": { "active": 0, "inactive": 0, "fullTime": 0, "partTime": 0, "contract": 0 },
    "patients": { "buyers": 0, "repeat": 0, "consented": 0 },
    "crm": {
      "reminders": [
        { "kind": "refill", "count": 0 },
        { "kind": "adherence", "count": 0 },
        { "kind": "followup", "count": 0 },
        { "kind": "winback", "count": 0 }
      ],
      "pointsRedeemed": 0,
      "campaigns": 0,
      "reach": 0,
      "rating": null,
      "nps": null
    },
    "offers": { "percent": 0, "flat": 0, "stampedLines": 0 }
  },
  "cases": []
}
```

The unit test asserts the four buckets, `gst.position` `payable`, four reminders, and `prescriptionShare` `0.00` for an empty pharmacy. Evidence: `InsightRulesTest.java:36-48`.

## 5. Business Rules and Validations

The same directory-reader rule is enforced in the service. The filter chain enforces "someone is signed in" and, for pharmacy accounts only, approval and a restricted-owner block. Those layers do not repeat the admin-or-staff check. A disabled account is rejected by the JWT filter with 401, so the service's disabled check (403) is not what a normal Bearer client hits.

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-OVERSIGHT-001 | The controller, service, and store exist only on profiles `local`, `prod`, and `identity-it` | constraint | `InsightController.java:14`, `InsightService.java:23`, `InsightStore.java:19` | Other profiles do not map these paths |
| BR-OVERSIGHT-002 | The caller must already be an `AccountPrincipal` | authorization | `Current.java:12-17`, called at `InsightController.java:25` and `:31` | 401 `Sign in is required` |
| BR-OVERSIGHT-003 | An enabled admin may read. An enabled staff account may read only when its subtype set is non-empty. Everyone else may not | authorization | `BlockRules.java:38-46`, `InsightService.java:76-79` | 403 `Pharmacy insights are not available` |
| BR-OVERSIGHT-004 | On those three profiles the security chain authenticates every path except a public list. These paths are not on that list | authorization | `IdentityConfiguration.java:97-115` | Anonymous callers get 401 `Sign in is required` from the entry point |
| BR-OVERSIGHT-005 | A pharmacy account that is not approved cannot call these paths | authorization | `PharmacyGateFilter.java:27-33` | 403 `Pharmacy is not approved`, before the insight detail |
| BR-OVERSIGHT-006 | A disabled account, a bad Bearer token, or a missing account is rejected in the JWT filter | authorization | `JwtFilter.java:44-72` | 401 `Session was not accepted` |
| BR-OVERSIGHT-007 | Detail returns 404 when no pharmacy row exists, and that check runs before the range check | validation | `InsightService.java:51-59`, `InsightStore.java:155-160` | 404 `Pharmacy was not found` |
| BR-OVERSIGHT-008 | Detail `range` is trimmed. Null or blank becomes `30d`. Only `7d`, `30d`, and `12m` are valid. Dashboard's own blank default of `7d` is not used, because the service substitutes `30d` first | validation / default | `InsightService.java:55-59`, `DashboardRules.java:93-100` | 400 `The date range is not valid.` |
| BR-OVERSIGHT-009 | "Today" is the clock's date in `Asia/Kolkata`, not the UTC date | calculation | `InsightService.java:38` and `:54`, `DashboardRules.java:19` | No error. A UTC evening can be the next Kolkata day |
| BR-OVERSIGHT-010 | The fleet always scores pharmacies on `30d` and returns `rankingRange` `30d` | default | `InsightService.java:38-46` | No error. The client cannot choose another fleet window |
| BR-OVERSIGHT-011 | Verification counts match the identity wire values `approved`, `pending_compliance`, `pending_admin`, and `rejected`. `incomplete` and any other string increment `status.incomplete` | calculation | `InsightRules.java:96-102`, `VerificationStatus.java:5-14` | No error. An unknown status is also labeled with its raw text in `byStatus` |
| BR-OVERSIGHT-012 | `status.blocked` counts owner accounts with `disabled` true, in addition to the verification bucket | calculation | `InsightRules.java:93-95`, `InsightStore.java:98` | No error. An approved pharmacy with a disabled owner increments both `approved` and `blocked` |
| BR-OVERSIGHT-013 | Status labels are Approved, Compliance review, Final review, Rejected, and Incomplete. Type `pharmacy` is Pharmacy and `hospital` is Hospital. Blank text is an em dash. Any other type is returned trimmed | default | `InsightRules.java:541-562` | No error |
| BR-OVERSIGHT-014 | Each business-type string on a pharmacy is counted on its own. A pharmacy with an empty list contributes one em dash. The business-type total can exceed the pharmacy count | calculation | `InsightRules.java:73-77` | No error. Unreadable JSON becomes an empty list first (`InsightStore.java:395-404`) |
| BR-OVERSIGHT-015 | Feature counts are pharmacies with the matching boolean true. `features.pharmacies` is the fleet size, the denominator | calculation | `InsightRules.java:78-91` and `:134` | No error |
| BR-OVERSIGHT-016 | Days to submit are between `created_at` and `submitted_at`. Days to decision are between `submitted_at` and the latest `review_decision.created_at`. The median ignores null and NaN, averages the two middle values when the count is even, and uses one decimal | calculation | `InsightRules.java:103-108` and `:135`, `InsightRules.java:276-290`, `InsightRules.java:565-567` | No error. No pairs yields null. Inverted timestamps yield a negative median |
| BR-OVERSIGHT-017 | A pharmacy is dormant only when it is approved and it has no sale, or its last sale is strictly before the approval time (or `created_at` when approval time is missing) | state transition | `InsightRules.java:267-274` | No error. A sale at the exact approval instant is not dormant. The unit test covers all four cases (`InsightRulesTest.java:68-77`) |
| BR-OVERSIGHT-018 | The dormant list is sorted by raw name, nulls last, and only the first 8 are returned. `dormant.total` is the full count | constraint | `InsightRules.java:113-123` | No error |
| BR-OVERSIGHT-019 | Sales, credit, return-rate, and expiring ranks include only values greater than zero, sort by that value descending then by label, and keep 5 | calculation | `InsightRules.java:514-531` | No error. Zero and negative values are omitted |
| BR-OVERSIGHT-020 | Ticket ranks are the five pharmacies with the most cases whose status is not `resolved`, ordered by that count then by name. The name is the trimmed pharmacy name, or the owner phone when the name is blank | calculation | `InsightStore.java:138-149` | No error |
| BR-OVERSIGHT-021 | Open support is the count of `support_case` rows with status other than `resolved`. Median resolve hours use `(resolved_at - created_at)` in hours for every resolved case on the platform | calculation | `InsightStore.java:123-136`, `InsightRules.java:137` | No error. No resolved cases yields null |
| BR-OVERSIGHT-022 | A displayed pharmacy name is the trimmed name, otherwise the owner phone, otherwise an em dash | default | `InsightRules.java:534-538` | No error. The phone is then visible on ranks and the dormant list |
| BR-OVERSIGHT-023 | Breakdown rows group blank labels as an em dash, then sort by count descending and label ascending | calculation | `InsightRules.java:293-305` | No error |
| BR-OVERSIGHT-024 | Return rate is `returns / (net sales + returns) * 100`, half up to two decimals. The base is net sales plus returns. Zero or negative base yields `0.00` | calculation | `InsightRules.java:422-431` | No error. Net sales here is the sales-summary total, which does not subtract returns |
| BR-OVERSIGHT-025 | Margin is `gross / taxable * 100`, half up to two decimals. Taxable of zero yields `0.00` | calculation | `InsightRules.java:434-442` | No error |
| BR-OVERSIGHT-026 | Money results are scaled to two decimals, half up | calculation | `InsightRules.java:591-593` | No error |
| BR-OVERSIGHT-027 | For on-hand quantity above zero, expiry month minus today's month classifies the batch. Negative months are expired. Zero through four are expiring. A blank or unparseable expiry is treated as expired | calculation | `InsightRules.java:449-478` | No error. The unit test values a blank expiry as expired (`InsightRulesTest.java:107-126`) |
| BR-OVERSIGHT-028 | The fleet "expiring" rank value is expired value plus expiring value. The detail response reports those two amounts separately | calculation | `InsightRules.java:161` and `:445-446` | No error |
| BR-OVERSIGHT-029 | GST outward and inward come from `gstr3b` row 0 and row 1, third cell. Position is `credit` when the totals label contains `credit`, otherwise `payable`. A zero net is payable | calculation | `InsightRules.java:362-382`, `ReportRules.java:188-198` | Missing cells stay `0.00` and `payable` |
| BR-OVERSIGHT-030 | Age buckets are always `0–30`, `31–60`, `61–90`, and `90+`. They sum receivable-ageing rows as of today. Age 0–30, 31–60, 61–90, and older match those labels in the report | calculation | `InsightRules.java:25` and `:385-407`, `ReportRules.java:1410-1420` | No error. The selected range does not filter them |
| BR-OVERSIGHT-031 | Distributor outstanding is the sum of distributor `opening_balance`, plus purchase ledger, minus purchase-return ledger, minus distributor payments | calculation | `InsightRules.java:307-318`, `InsightStore.java:164-165` | No error. The unit test expects `125.00` from opening 100, purchase 40, return 5, and payment 10 (`InsightRulesTest.java:52-64`) |
| BR-OVERSIGHT-032 | The month card is the Kolkata calendar month of today, including days still ahead in that month for the date window of month profit. It does not follow `range` | calculation | `InsightService.java:62-69`, `DashboardRules.java:106-116` | No error |
| BR-OVERSIGHT-033 | The today card is that single Kolkata date. Cash is sale moves whose pay mode is not `credit`. Credit is pay mode `credit` | calculation | `InsightRules.java:192-200`, `DashboardRules.java:143-163`, `DashboardRules.java:386-397` | No error. `range` does not change it |
| BR-OVERSIGHT-034 | Window bill and unit counts are parsed from a sales-summary note of the form `N bills · M units`. Any other note yields zeros | calculation | `InsightRules.java:24` and `:503-511`, `ReportRules.java:262` | No error. The report builder produces that note, so the parser matches production |
| BR-OVERSIGHT-035 | At most five expense bars are returned, in the dashboard's order (amount descending, then category) | constraint | `InsightRules.java:180-185`, `DashboardRules.java:224-239` | No error. Further categories are dropped |
| BR-OVERSIGHT-036 | Low-stock attention and expiring-soon lists are the dashboard lists, which already stop at five | constraint | `InsightRules.java:251-261`, `DashboardRules.java:292-317` | No error |
| BR-OVERSIGHT-037 | Prescription share is `prescription products / products * 100`, two decimals. Zero products yields `0.00` | calculation | `InsightRules.java:248` and `:569-576` | No error |
| BR-OVERSIGHT-038 | Employees with status `active` are active; every other status is inactive. Employment `Full-time`, `Part-time`, and `Contract` fill those three counters. Those three strings are the employee module's allowed values | calculation | `InsightStore.java:287-314`, `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/EmployeeRules.java:31` | No error. The database check allows only `active` and `inactive` (`V7__employees.sql:30`) |
| BR-OVERSIGHT-039 | Buyers are distinct non-blank `bill.patient_phone`. Repeat buyers are phones with more than one bill. Consented is `patient_profile.consent` true. None of these follow `range` | calculation | `InsightStore.java:205-222` | No error. The phone itself is not returned |
| BR-OVERSIGHT-040 | Reminder counts always include `refill`, `adherence`, `followup`, and `winback`, using zero when absent. The CRM check allows only those four kinds | default | `InsightRules.java:26` and `:321-332`, `apps/pharmacy_server/pharmacy_server_crm/src/main/resources/db/migration/V19__crm.sql:51` | No error |
| BR-OVERSIGHT-041 | Offer counts include only `active` offers. `pct` and `flat` are the only allowed discount types. Stamped lines are `bill_line` rows with a non-blank `offer_id`, with no date filter | calculation | `InsightStore.java:236-241` and `:344-353`, `V11__offers.sql:11-14` | No error |
| BR-OVERSIGHT-042 | Cases for one pharmacy are every `support_case` for that id, newest `created_at` then `id`, with no limit. Assignee is the account display name, or empty | constraint | `InsightStore.java:242-259` | No error |
| BR-OVERSIGHT-043 | A staff member's permission count is every `pharmacy_permission` row for that account. Membership is one pharmacy per account, and permissions are stored per account, not per pharmacy | calculation | `InsightStore.java:191-199`, `apps/pharmacy_server/pharmacy_server_identity/src/main/resources/db/migration/V1__identity.sql:54-68` | No error |
| BR-OVERSIGHT-044 | A blank staff display name is shown as an em dash | default | `InsightRules.java:341` | No error |
| BR-OVERSIGHT-045 | Racks in use are distinct non-blank `inventory_product.rack` and `rack_alt` values. Empty racks are `rack` codes for that pharmacy that no product uses as `rack` or `rack_alt` | calculation | `InsightStore.java:170-190` | No error |
| BR-OVERSIGHT-046 | Batch count includes every batch on the loaded products, including quantity zero. Expired and expiring value skip quantity zero or below | calculation | `InsightRules.java:452-457` | No error |
| BR-OVERSIGHT-047 | Last sale, last purchase, distributor outstanding, stock, people, and cases ignore the selected range. Collected cash is non-credit sales in the window plus cash repayments; UPI and card are repayments only | calculation | `InsightRules.java:230-235` and `:481-488`, `DashboardRules.java:220-221`, `InsightStore.java:163-260` | No error |

Dormant rule, which a paraphrase can drop the "strictly before" boundary:

```java
public static boolean dormant(InsightStore.Profile profile) {
    if (!"approved".equals(profile.status())) {
        return false;
    }
    Instant since = profile.approvedAt() == null ? profile.createdAt() : profile.approvedAt();
    return profile.lastSale() == null
            || (since != null && profile.lastSale().isBefore(since));
}
```

Evidence: `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/InsightRules.java:267-274`.

## 6. Data Used and Produced

Reads. This module never writes.

Fleet profile query (`InsightStore.java:92-120`) reads `pharmacy` (`id`, `name`, `verification_status`, `pharmacy_type`, `city`, `state`, `industry`, `registration_type`, `business_types`, `accept_online_orders`, `self_order_kiosk`, `e_invoicing`, `loose_selling`, `low_stock_alerts`, `created_at`, `submitted_at`), the owner `account` (`phone`, `disabled`), the latest `review_decision.created_at`, the latest `review_decision` with `decision = 'approve'`, and `MAX(bill.sold_at)`. Ordered by `pharmacy.created_at`, `pharmacy.id`. `business_types` is text defaulting to `[]` (`V1__identity.sql:24`). `review_decision` columns are in `V1__identity.sql:94-102`.

Support reads (`InsightStore.java:123-153`): `support_case.resolved_at`, `created_at`, `status`, `pharmacy_id`. Status check allows `waiting`, `open`, and `resolved` (`apps/pharmacy_server/pharmacy_server_support/src/main/resources/db/migration/V5__support.sql:11-23`).

Existence: `pharmacy.id`.

Activity (`InsightStore.java:163-260`), all scoped by `pharmacy_id` except where noted:

| Table | Fields used |
| --- | --- |
| `distributor` | `SUM(opening_balance)`. Integer, must be ≥ 0 (`V9__distributors.sql:14-18`) |
| `inventory_product` | Count, `prescription_required`, `rack`, `rack_alt` |
| `rack` | `code` compared with product racks |
| `pharmacy_membership`, `account`, `pharmacy_permission` | Staff name, `disabled`, permission-key count |
| `employee` | `status`, `employment` |
| `bill` | Distinct `patient_phone` for buyers and repeat buyers |
| `patient_profile` | `consent` |
| `patient_reminder` | `kind` |
| `loyalty_redemption` | `SUM(points)` into an int. Points are a positive integer (`V19__crm.sql:56-63`) |
| `crm_campaign` | `COUNT(*)`, `SUM(reach)` |
| `patient_feedback` | `COUNT(*)`, `AVG(rating)`, `AVG(nps)`. Zero rows become null rating and NPS |
| `offer` | Active rows with `discount_type` `pct` or `flat` |
| `bill_line` | Count where `offer_id` is non-blank |
| `support_case`, `account` | Ticket number, category, status, assignee display name, created and resolved times |

`ReportStore.load` reads that pharmacy's bills, bill lines, sale returns, purchases, purchase returns, expenses, credit repayments, distributor payments, products, batches, and active offers. Oversight does not query those tables itself except `bill`, `bill_line`, `inventory_product`, `distributor`, and `offer`, which it also touches for the activity counts. Evidence: `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/store/ReportStore.java:30-120`. Purchases whose distributor join fails are absent from the books, so they are absent from distributor outstanding. Confidence: High for the join in that query.

`business_types` is parsed as a JSON array of strings. Null, blank, or any parse exception becomes an empty list. The exception is not logged. Evidence: `InsightStore.java:395-404`.

Writes: none. No insert, update, or delete.

Transactions: no `@Transactional` on the service or the store. Each `JdbcClient` call is its own statement. The fleet response is not one snapshot. A sale committed between the profile query and a pharmacy's `ReportStore.load` can appear in one part and not the other. Confidence: High that there is no transaction; Medium that the practical effect matters only under concurrent writes.

Events published or consumed: none.

Sensitive data:

- Owner phone is selected and becomes the display name when the pharmacy name is blank.
- Staff display names and support assignee names are returned.
- Patient phone numbers are used only as grouping keys. They are not in the JSON.
- Employee PAN, Aadhaar, bank fields, and pharmacy GSTIN/PAN columns are not selected.
- Commercial, GST, dues, and stock values are financial data returned to every directory reader.
- This module does not log those values.

Lineage:

- Fleet: pharmacy, account, review, bill, and support rows → counts, medians, and per-pharmacy report books for a fixed 30-day window → `Fleet` JSON.
- Detail: one pharmacy id plus a range → books from `ReportStore.load` and activity SQL → dashboard snapshot plus four reports → `One` JSON.
- Money stays in decimal strings. Counts stay integers.

## 7. Logging, Monitoring and Error Handling

This module has no logger and no log call. The process log pattern includes `requestId` from MDC (`application.yml:25-27`). `RequestIdFilter` accepts `X-Request-Id` when it matches `^[A-Za-z0-9._-]{1,64}$`, otherwise generates a UUID, stores it, echoes it, and puts it in MDC. Evidence: `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java:16-32`, `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java:8-19`.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| none | This module does not log | oversight sources | none | n/a |
| warn | `Rejected request` plus the request id | `ApiExceptionHandler.java:27` | request id only | `IllegalArgumentException`. Oversight does not throw that type |
| error | `Unhandled error` plus the request id and the stack | `ApiExceptionHandler.java:40` | request id, exception | Any exception that is not `ApiProblem` or `ErrorResponse` |

`ApiProblem` responses (400, 401, 403, 404 from this service) are not logged.

Audit logging of who opened the fleet or a pharmacy: absent.

Metrics and tracing in this module: absent. The app exposes actuator `health` and `info` only (`application.yml:29-33`). Those are not oversight metrics.

Error handling:

- Expected failures throw `ApiProblem`. The shared handler maps status, title, and detail.
- `businessTypes` catches `Exception` and returns an empty list. That is a swallowed error.
- `months` catches `RuntimeException` on a bad expiry and returns `Integer.MIN_VALUE`, which the caller treats as expired.
- No retries and no fallbacks.
- There is no second error JSON shape in this module.

Sensitive data in logs: this module writes none. An unexpected SQL exception can include the statement in the stack logged by `ApiExceptionHandler`. Severity: Low. The queries use bound parameters for the pharmacy id (`InsightStore.java:155-160`).

## 8. Security Considerations

Authentication is the identity JWT filter plus an authenticated matcher, on `local`, `prod`, and `identity-it` only. CSRF is disabled on that chain because the session policy is stateless (`IdentityConfiguration.java:92-96`). These routes are not public.

Authorization is coarse. Any enabled staff subtype, including sales and pharmacist, can read every pharmacy's sales, GST, dues, staff names, and patient counts. The reports permission `reports:read` is not consulted. There is no pharmacy scope, because the caller is platform staff rather than a pharmacy member. The controller test treats `STAFF` plus `SALES` as allowed. Confidence: High that the code does this. Whether that is the intended audience is `OQ-OVERSIGHT-001`.

An approved pharmacy owner reaches the service and gets 403 `Pharmacy insights are not available`. `InsightIT` asserts that. An unapproved pharmacy account is stopped by the gate with 403 `Pharmacy is not approved`. A customer who is signed in passes the gate (the gate only special-cases pharmacy accounts) and then fails the directory-reader check. Confidence: High for the branch; the customer path is not in an oversight test.

Input: `id` must convert to a UUID. `range` is compared to three literals after trim. SQL parameters are bound. Pharmacy ids are not concatenated in production code. The integration test does concatenate ids into its own setup SQL; that is test-only (`InsightIT.java:114-120`).

`business_types` is parsed as JSON and never executed. A parse failure becomes "no business types" rather than a 500.

Secrets: this module reads none. Datasource credentials are read by `LocalDataSourceConfig` in the app module. They are not repeated here.

Access-control gaps: no audit of reads, no rate limit, and the fleet endpoint loads every pharmacy's full books for any directory reader. See `GAP-OVERSIGHT-001` and `GAP-OVERSIGHT-007`.

The permit-all chain in `OpenSecurityConfig` does not apply to these controllers, because the profiles do not overlap.

## 9. Testing and Quality

| Test | What it covers |
| --- | --- |
| `InsightRulesTest.anEmptyPharmacyStillHasTheBuckets` | Empty books: range `30d`, zero sales, zero return rate, four age buckets, GST `payable`, four reminder kinds, prescription share `0.00` |
| `InsightRulesTest.distributorOutstandingUsesOpeningPurchasesPaymentsAndReturns` | `100 + 40 - 5 - 10 = 125.00` |
| `InsightRulesTest.anApprovedPharmacyWithNoSaleAfterApprovalIsDormant` | No sale and a sale before approval are dormant. A sale at the approval instant is not. A non-approved pharmacy is not |
| `InsightRulesTest.medianAndCountsIgnoreBlanks` | Empty median is null. Even median of 1 and 3 is `2.0`. Blank labels become an em dash |
| `InsightRulesTest.expiredAndSoonBatchesAreValuedApart` | Blank expiry is expired value `12.00`. Current-month batch is expiring value `20.00`. Prescription share `100.00`. Offer counters pass through |
| `InsightControllerTest.anAdminReadsTheFleetAndOnePharmacy` | Admin fleet 200 with `total` 0 and `rankingRange` `30d`. Staff with `SALES` detail 200 and zero commercial, stock, and patient figures |
| `InsightControllerTest.aPharmacyAccountAndABadRangeAndAMissingPharmacyAreRefused` | Pharmacy principal 403. Range `year` 400 with the dashboard message. Missing pharmacy 404 |
| `InsightIT.anAdminSeesFleetAndPharmacyActivityFromPostedRows` | On profile `identity-it`, an approved pharmacy owner is 403. An admin sees fleet total 1, approved 1, a sales rank of `30.00`, dormant total 0, and a detail with one bill, `30.00` today sales, one unit, one product, one buyer, and no cases. File: `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/oversight/InsightIT.java:58-101` |

The rule tests match the production methods they call. One fixture does not match production's month window: `expiredAndSoonBatchesAreValuedApart` builds the month `pnl` from the first of the month through `TODAY`, while `InsightService` uses the last day of the month (`InsightRulesTest.java:116`, `InsightService.java:62-63`). That test does not assert month profit, so it does not contradict the service. The empty-pharmacy test uses the full month and matches the service.

Untested critical paths:

- HTTP for `7d` and `12m`, and a blank `range` (the default is only implied by the controller test omitting the parameter, which does expect `30d`)
- A non-zero return rate, margin, GST credit position, or age-bucket amount through the service
- Fleet caps of 5 ranks and 8 dormant rows
- Customer, empty-subtype staff, disabled admin, and unapproved pharmacy through these paths
- A path id that is not a UUID
- Corrupt `business_types`
- Phone fallback when the pharmacy name is blank

Code smells:

- `InsightService.fleet` calls `ReportStore.load` once per pharmacy, and each load runs many queries (`InsightService.java:41-44`, `ReportStore.java:30-120`).
- `InsightRules.expiringValue` calls `held` twice (`InsightRules.java:445-446`).
- `InsightStore.activity` is one long sequence of queries (`InsightStore.java:163-285`).
- `businessTypes` swallows every exception (`InsightStore.java:402-404`).
- Several counts cast a SQL `long` to `int` (`InsightStore.java:166-167`, `:231-232`).
- No `TODO` or `FIXME`. No dead controller. `InsightRules` public helpers are used by the service or by tests in this module, not by another production module.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence (file:line) | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-OVERSIGHT-001 | performance | Every fleet request loads every pharmacy and then each pharmacy's full report books. There is no page, cache, or aggregate table | `InsightService.java:40-44`, `ReportStore.java:30-120` | High | The admin home page gets slower as bills and pharmacies grow, and one staff user can trigger that read | Pre-aggregate the 30-day scores, or stop loading full books for pharmacies that cannot enter the top five |
| GAP-OVERSIGHT-002 | contract mismatch | `rankingRange` and the detail `range` do not apply to outstanding credit, ageing, stock, people, cases, distributor balance, the today card, or the calendar-month card | `InsightService.java:38-46` and `:62-73`, `ReportRules.java:108`, `DashboardRules.java:270-277` | Medium | A reader can treat all-time dues or current stock as the selected window | Label each block with its own window, or filter the figures that sit inside `window` |
| GAP-OVERSIGHT-003 | naming drift | `netSales` is the sum of sale amounts. Returns are a separate field and are not subtracted | `InsightRules.java:154-158` and `:206`, `ReportRules.java:240-262`, `DashboardRules.java:143-163` | Medium | "Net sales" overstates sales when the period has returns | Name it as the sales-summary total, or subtract returns before labeling it net |
| GAP-OVERSIGHT-004 | calculation | The fleet expiring rank adds expired value to expiring value. The detail page shows those amounts apart | `InsightRules.java:161`, `InsightRules.java:445-466` | Medium | A pharmacy with only expired stock still ranks as "expiring" | Rank the same number the detail calls `expiringValue`, or rename the rank |
| GAP-OVERSIGHT-005 | error-handling | `business_types` that is not a JSON string array becomes an empty list. The pharmacy is counted as having no type, and nothing is logged | `InsightStore.java:395-404`, `InsightRules.java:73-77` | Medium | A bad row disappears from the business-type breakdown | Fail that pharmacy's row visibly, or log the pharmacy id and keep the raw text |
| GAP-OVERSIGHT-006 | logging | Reads of cross-pharmacy financials and staff names are not audited. `ApiProblem` responses are not logged | oversight sources have no logger; `ApiExceptionHandler.java:16-22` | Medium | After a leak or a misuse of a staff login, there is no record of who opened a pharmacy | Log the actor id, path, and pharmacy id on each successful read |
| GAP-OVERSIGHT-007 | security | Any non-empty staff subtype can read every pharmacy. `reports:read` is not checked | `BlockRules.java:38-46`, `InsightControllerTest.java:56-58`, `ReportRules.java:21` | Medium | Sales or pharmacist staff see GST, dues, and staff lists for the whole fleet | Confirm the audience. If it is narrower, require admin or an explicit subtype |
| GAP-OVERSIGHT-008 | security | A blank pharmacy name is replaced with the owner phone on ranks, the dormant list, and ticket ranks | `InsightRules.java:534-538`, `InsightStore.java:141` | Medium | Platform staff see a phone number as the pharmacy's name | Show the em dash, and keep the phone on a screen that already reveals contact details |
| GAP-OVERSIGHT-009 | calculation | A blank or unparseable batch expiry is classified as expired because the month parser returns `Integer.MIN_VALUE` | `InsightRules.java:472-478`, `InsightRulesTest.java:107-126` | Low | Stock with a missing expiry inflates expired quantity and value | Treat an unparseable expiry as unknown and exclude it from both buckets |
| GAP-OVERSIGHT-010 | error-handling | A disabled directory user is 401 `Session was not accepted` at the JWT filter. The service would return 403 if that principal were passed in directly | `JwtFilter.java:65-72`, `InsightService.java:76-79` | Low | Clients that only call through the filter never see the service's 403 for a disabled admin | Leave the filter as the session check. The service check is still the right guard for a forged principal |
| GAP-OVERSIGHT-011 | data integrity | Fleet and detail are many separate statements with no transaction, so one response can mix two moments | `InsightService.java:40-73`, `InsightStore.java:163-260` | Low | A sale posted mid-request can show in stock and not in today's bills, or the reverse | Accept it for a dashboard, or run the reads on one repeatable-read transaction if the numbers must match |
| GAP-OVERSIGHT-012 | naming drift | The dormant field `approvedAt` is the approval time when present, and otherwise `created_at` | `InsightRules.java:119-122` | Low | The admin UI can show a created time under an "approved" label | Return null when there is no approval row, which the query already allows |

The route appendix matches the controller. No appendix row is missing, and the controller has no third route.

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-OVERSIGHT-001 | Should every staff subtype see fleet finances, or only admin, finance, and compliance? |
| OQ-OVERSIGHT-002 | Is return rate defined as returns divided by (sales + returns), which is what the code does, or as returns divided by sales? |
| OQ-OVERSIGHT-003 | Should the fleet "expiring" rank include stock that is already expired? |
| OQ-OVERSIGHT-004 | Is a dormant pharmacy one with no sale since approval, or one with no sale in a recent number of days? |
| OQ-OVERSIGHT-005 | Is loading every pharmacy's full books on each admin dashboard view acceptable in production? |
| OQ-OVERSIGHT-006 | When the pharmacy name is blank, should the owner phone be the label shown to every directory reader? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Fleet | All pharmacies, with counts and top-five ranks |
| Directory reader | Enabled admin, or enabled staff with at least one subtype |
| Dormant | Approved, and no sale after approval |
| Ranking range | Always the trailing 30 Kolkata days, including today |
| Window | The selected `7d`, `30d`, or `12m` on the detail route |
| Today | The clock's date in `Asia/Kolkata` |
| Net sales | The name of the sales total. Returns are not subtracted |
| Expiring | On the detail stock card, batches whose expiry month is this month through four months ahead. On the fleet rank, that value plus expired value |
| Final review | Verification status `pending_admin` |
| Compliance review | Verification status `pending_compliance` |
| Blocked | The owner account is disabled. Not a verification status |
| Books | `ReportBooks` loaded for one pharmacy by the reports module |
| Opening balance | Sum of `distributor.opening_balance`, treated as a rupee amount with two decimals |

### Files reviewed

Oversight module, every main and test Java file, plus `pom.xml`:

- `apps/pharmacy_server/pharmacy_server_oversight/pom.xml`
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/InsightRules.java`
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/InsightViews.java`
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/store/InsightStore.java`
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightController.java`
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightService.java`
- `apps/pharmacy_server/pharmacy_server_oversight/src/test/java/in/medmate/pharmacy_server/oversight/InsightRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_oversight/src/test/java/in/medmate/pharmacy_server/oversight/web/InsightControllerTest.java`

Traced for behavior this module depends on:

- `apps/pharmacy_server/pom.xml`
- `apps/pharmacy_server/pharmacy_server_app/pom.xml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/LocalDataSourceConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/oversight/InsightIT.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/BlockRules.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/StaffSubtype.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/VerificationStatus.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/resources/db/migration/V1__identity.sql`
- `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/DashboardRules.java` (parse, build, today, window collection, expenses, dues, stock, and `sumMode`)
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/ReportRules.java` (`run`, `gstr3b`, `pnl`, `salesSummary`, `ageing`, `bucket`)
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/ReportBooks.java` (record fields used by outstanding)
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/store/ReportStore.java` (`load` through the offer query)
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/resources/db/migration/V5__support.sql`
- `apps/pharmacy_server/pharmacy_server_distributors/src/main/resources/db/migration/V9__distributors.sql`
- `apps/pharmacy_server/pharmacy_server_employees/src/main/resources/db/migration/V7__employees.sql`
- `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/EmployeeRules.java` (employment constants)
- `apps/pharmacy_server/pharmacy_server_offers/src/main/resources/db/migration/V11__offers.sql`
- `apps/pharmacy_server/pharmacy_server_crm/src/main/resources/db/migration/V19__crm.sql`
- `apps/admin/src/features/pharmacies/services/pharmacies.api.ts`
- `apps/admin/src/features/pharmacies/types.ts`
- `apps/admin/src/features/pharmacies/components/PharmacyActivity/PharmacyActivity.tsx`
- `apps/admin/src/features/dashboard/pages/DashboardPage/DashboardPage.tsx`
- `apps/admin/vite.config.ts`
- `docs/modules/_module-inventory.md` (oversight rows)
