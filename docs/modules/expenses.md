# Module: Expenses

Evidence date: 2026-12-08. Scope is the Maven module `pharmacy_server_expenses` plus the call sites that read its `expense` table or call its HTTP routes. Claims cite repo-relative paths. Confidence is High unless a row says otherwise.

## 1. Overview

A pharmacy records money it spends (rent, salaries, bills, and any extra heading the pharmacy types). Staff with access can list those entries for a date range, see a total and the GST inside the total, and download the same rows as JSON. The screen that builds a CSV or PDF file does that in the browser. The server does not return a file.

The module is a Spring Boot 3.5.6 library on Java 21 (`apps/pharmacy_server/pom.xml:9-10`, `apps/pharmacy_server/pom.xml:52`). It is not its own process. `pharmacy_server_app` depends on it and component-scans it (`apps/pharmacy_server/pharmacy_server_app/pom.xml:69`). Persistence is `JdbcClient`, not JPA. Rules that do not need the database live in `ExpenseRules`. The controller, service, and store beans exist only on profiles `local`, `prod`, and `identity-it`.

Git history for `apps/pharmacy_server/pharmacy_server_expenses` is one commit, `03e8254` (2026-11-25), author Sanskar, message "Add pharmacy_server so the pharmacy API can deploy with Garage uploads." No `CODEOWNERS` file was found in the repo. A team owner is not declared.

Maturity: the module has a rules test and a controller slice. A full-process test lives in the app module. No `TODO`, `FIXME`, or `HACK` comments were found under the module path. The module path has not changed since `03e8254`.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound HTTP is three routes on `ExpenseController`. The route appendix in `docs/modules/_module-inventory.md` lists the same three. No fourth route was found. No scheduler, listener, or domain event was found in this module.

The partner console is the client that calls all three routes. Bruno documents the same three calls. Reports, the dashboard, and pharmacy insights do not call these routes. They read the `expense` table (reports) or the in-memory books that reports loaded (dashboard and oversight).

Outbound, this module calls identity for the current account and the permission check, shared for paging and `ProblemDetail`, and Postgres for the `expense` table and a row lock on `pharmacy`. It does not call another feature module, a cache, a queue, or an external HTTP API.

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | partnerconsole `/expenses` | HTTP JSON | List, export JSON, create | `apps/partnerconsole/src/features/expenses/expenses.api.ts:20-59`, `apps/partnerconsole/src/app/routes/AppRouter.tsx:275-276` |
| Inbound | Bruno `pharmacy-server/expenses` | HTTP JSON | The same three calls | `bruno/pharmacy-server/expenses/` |
| Inbound | `ExpenseIT`, `DashboardIT`, `ReportIT` | HTTP on the app test process | Create and list through the real stack | `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/expenses/ExpenseIT.java:61-154` |
| Outbound | `shared` | Function | `PageQuery`, `ApiProblem` | `ExpenseService.java:35`, `ExpenseService.java:142-147` |
| Outbound | `identity` | Function | `Current.require`, `Access.pharmacy` | `ExpenseController.java:35`, `ExpenseService.java:130-139` |
| Outbound | Postgres `expense`, `pharmacy` | JDBC | Read, insert, lock the pharmacy row | `ExpenseStore.java:55-91` |
| Read-only consumer | `reports` | SQL `SELECT` on `expense`, no Maven dependency on this module | Books for every report | `ReportStore.java:75-82`, `pharmacy_server_reports/pom.xml:16-24` |
| Read-only consumer | `dashboard` | In-process `ReportStore.load` then `DashboardRules` | Month total and category bars | `DashboardService.java:42`, `DashboardRules.java:113-116`, `DashboardRules.java:224-239` |
| Read-only consumer | `oversight` | Same books, then insight view | Month expenses, window total, top 5 categories | `InsightRules.java:178-186`, `InsightViews.java:59`, `InsightViews.java:88` |
| Read-only consumer | admin pharmacies UI | HTTP `GET /pharmacy-insights` and `GET /pharmacy-insights/{id}` | Displays those insight fields. Does not call `/pharmacy/expenses` | `apps/admin/src/features/pharmacies/services/pharmacies.api.ts:19-22` |

```mermaid
flowchart TD
  partner["partnerconsole /expenses"] -->|JSON| ctrl[ExpenseController]
  bruno["Bruno expenses folder"] -->|JSON| ctrl
  ctrl --> svc[ExpenseService]
  svc --> rules[ExpenseRules]
  svc --> store[ExpenseStore]
  store --> expense[(expense)]
  store --> pharmacy[(pharmacy FOR UPDATE)]
  reports[ReportStore] -->|SELECT all rows for the pharmacy| expense
  dash[DashboardService] --> reports
  insight[InsightService] --> reports
  admin["admin pharmacy insights"] -->|HTTP| insight
```

`ReportStore` does not select `note` (`ReportStore.java:75-78`). Party, category, mode, amount, GST rate, number, and date do travel into reports.

## 3. What It Contains

```
apps/pharmacy_server/pharmacy_server_expenses/
  pom.xml
  src/main/java/in/medmate/pharmacy_server/expenses/ExpenseRules.java
  src/main/java/in/medmate/pharmacy_server/expenses/store/ExpenseStore.java
  src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseController.java
  src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseService.java
  src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseViews.java
  src/main/resources/db/migration/V20__expenses.sql
  src/test/java/in/medmate/pharmacy_server/expenses/ExpenseRulesTest.java
  src/test/java/in/medmate/pharmacy_server/expenses/web/ExpenseControllerTest.java
```

There is no `package-info.java`. The full-process test is outside this artifact: `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/expenses/ExpenseIT.java`.

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `ExpenseController` | Three HTTP methods. Passes the principal and raw query or body through. | `ExpenseController.java:16-51` |
| `ExpenseService` | Permission check, date filter, summary, create transaction. | `ExpenseService.java:20-148` |
| `ExpenseRules` | Parse, number, tax, category list, date window. No Spring. | `ExpenseRules.java:14-227` |
| `ExpenseStore` | JDBC read, insert, pharmacy row lock. | `ExpenseStore.java:16-169` |
| `ExpenseViews` | JSON records for one row, a page, and an export. | `ExpenseViews.java:9-26` |

Maven dependencies declared by this module are `pharmacy_server_shared`, `pharmacy_server_identity`, `spring-boot-starter-web`, `spring-boot-starter-jdbc`, and `spring-boot-starter-test` (`pom.xml:16-39`).

Configuration this module reads: none. No `@Value`, `@ConfigurationProperties`, feature flag, or environment variable appears in its sources. The only switch is `@Profile({"local", "prod", "identity-it"})` on the controller, service, and store (`ExpenseController.java:17`, `ExpenseService.java:21`, `ExpenseStore.java:17`). The clock bean those profiles register is `Clock.systemUTC()` (`IdentityConfiguration.java:39-42`). "Today" is that clock in `Asia/Kolkata` (`ExpenseService.java:96-98`, `ExpenseRules.java:18`).

Scheduled jobs, listeners, and message consumers owned here: not found in code.

Fixed category names, in this order (`ExpenseRules.java:19-30`): Employee Salaries & Advances, Rent Expense, Electricity Bill, Telephone & Internet Expense, Printing and Stationery, Repair & Maintenance, Transportation & Travel, Raw Material, Marketing & Promotion, Bank Charges, Miscellaneous. A saved heading that is not in this list is appended. The list is not a closed set on create.

Permission keys `expenses:read` and `expenses:create` are also listed in `PharmacyPermissions.KEYS` (`PharmacyPermissions.java:47-48`).

## 4. Interfaces

All three routes use the caller's pharmacy from the access token. The client cannot pass a pharmacy id. On profiles `local`, `prod`, and `identity-it` the registered chain is stateless, CSRF off, and `anyRequest().authenticated()` except a permit list that does not include `/pharmacy/expenses` (`IdentityConfiguration.java:91-115`). `JwtFilter` and `PharmacyGateFilter` run on that chain (`IdentityConfiguration.java:125-126`).

`OpenSecurityConfig` permits every request and is active only when the profile is not `local`, not `prod`, and not `identity-it` (`OpenSecurityConfig.java:12-20`). Those are the same profiles on which the expense beans are absent, so the three routes are not registered there.

Common auth results, before a method body runs:

| Status | Title | Detail | When | Evidence |
| --- | --- | --- | --- | --- |
| 401 | Unauthorized | Sign in is required | No `Authorization: Bearer` token. The chain's entry point writes this. `Current.require` uses the same detail if the principal is missing or is not an `AccountPrincipal`. | `IdentityConfiguration.java:116-122`, `Current.java:12-17` |
| 401 | Unauthorized | Session was not accepted | Bearer token does not parse, the account is gone, or the account is disabled. | `JwtFilter.java:44-52`, `JwtFilter.java:56-72` |
| 401 | Unauthorized | This pharmacy is restricted. | Staff token whose pharmacy owner is disabled. | `JwtFilter.java:75-78` |
| 403 | Forbidden | Pharmacy is not approved | Authenticated pharmacy account whose verification is not approved. The gate returns before the controller. | `PharmacyGateFilter.java:27-33` |

Filter bodies are `application/problem+json` with `type`, `title`, `status`, `detail`, and `requestId` (`ProblemResponses.java:21-28`). Handler bodies for `ApiProblem` are a `ProblemDetail`: HTTP status, title, detail (the exception message), and `requestId` (`ApiExceptionHandler.java:17-22`). `spring.mvc.problemdetails.enabled` is true (`application.yml:21-23`). The handler does not log an `ApiProblem`.

`X-Request-Id` is optional. A value of 1 to 64 characters from `[A-Za-z0-9._-]` is kept; anything else is replaced with a random id (`RequestIds.java:8-19`). The module itself does not read the header.

There is no API version prefix, no rate limit, and no idempotency key on these routes. Not found in code.

A body that is not JSON, or a POST with no body, is not handled in this module. `ApiExceptionHandler` rethrows `ErrorResponse` (`ApiExceptionHandler.java:35-37`). The module tests do not record the status or body. Confidence Low on that exact payload.

### 4.1 GET `/pharmacy/expenses`

Auth: approved pharmacy owner, or approved pharmacy staff whose permission set contains `expenses:read`. Anyone else who passes the filters gets 403 `Expenses cannot be read` (`ExpenseService.java:34`, `ExpenseService.java:124-147`). A staff member with only `expenses:create` is forbidden (`ExpenseControllerTest.java:64-70`, `ExpenseIT.java:92-96`).

Query parameters. All are optional strings. Omitted means the default. A present but blank `page` or `size` is an error, not the default (`PageQuery.java:40-46`).

| Name | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `page` | string, parsed as a base-10 integer | optional | Integer ≥ 1 after trim. `+2` parses. `2.0` does not. | `1` |
| `size` | string, parsed as a base-10 integer | optional | Integer from 1 through 100 after trim. | `25` |
| `from` | string date `YYYY-MM-DD` | optional | Both `from` and `to` omitted, or both present and `from` ≤ `to`. See BR-EXPENSES-015. | today minus 364 days, Asia/Kolkata, when both are omitted |
| `to` | string date `YYYY-MM-DD` | optional | Same pair rule. `to` may be after today. | today, Asia/Kolkata, when both are omitted |
| `category` | string | optional | Blank, or trim equal to `all`, means no category filter. Otherwise the raw string is compared exactly, including spaces. Case-sensitive. `ALL` is not the sentinel. | no category filter |
| `q` | string | optional | Case-insensitive substring of number, party, category, or note. `%`, `_`, and `\` are escaped. Blank means no text filter. Payment mode and amount are not searched. | no text filter |

Success: `200` and `ExpenseViews.ListResponse` (`ExpenseViews.java:21-22`).

| Field | Type | Meaning |
| --- | --- | --- |
| `expenses` | array of expense rows | The page only |
| `expenses[].number` | string | `EXP-` plus `1000 + seq` |
| `expenses[].spentOn` | string | ISO local date |
| `expenses[].party` | string | Trimmed payee |
| `expenses[].category` | string | Trimmed heading |
| `expenses[].paymentMode` | string | `cash`, `upi`, `card`, or `cod` |
| `expenses[].amount` | string | Inclusive amount, two decimals, half up, no currency symbol |
| `expenses[].gst` | number | Rate percent, not rupees |
| `expenses[].note` | string or null | The view has no `@JsonInclude`. This module does not change Jackson null handling. |
| `summary.count` | number | How many rows match the filter, not the page length |
| `summary.total` | string | Sum of inclusive amounts for the whole filter |
| `summary.gst` | string | Sum of GST extracted from those inclusive amounts. This is rupees. The row field `gst` is a rate. |
| `categories` | array of strings | The 11 fixed names, then this pharmacy's other headings by earliest `seq`. Not limited to the date filter. |
| `page` | number | Echo of the page used |
| `size` | number | Echo of the size used |
| `total` | number | `COUNT(*)` for the filter. Same population as `summary.count` when no write commits between the two statements. |

Sort: `spent_on DESC, seq DESC` (`ExpenseStore.java:104-107`). There is no `sort` parameter.

Errors from this method after auth:

| Status | Title | Detail | Trigger |
| --- | --- | --- | --- |
| 400 | Bad request | Page is not valid | `page` or `size` blank, not an integer, `< 1`, or `size` > 100. Tested for `size=101`. | `PageQuery.java:16-22`, `ExpenseIT.java:143-146` |
| 400 | Bad request | Date range is not valid | Only one of `from`/`to`, either unparseable, or `from` after `to`. Tested for reversed dates. | `ExpenseRules.java:89-103`, `ExpenseService.java:87-91`, `ExpenseIT.java:148-154` |
| 403 | Forbidden | Expenses cannot be read | Passed the gate but `Access.pharmacy` is false for `expenses:read`. | `ExpenseService.java:34`, `ExpenseService.java:146-147` |
| 500 | Unexpected error | Unexpected error | Any other exception that is not an `ErrorResponse`, including a database failure. | `ApiExceptionHandler.java:33-43` |

An empty match is `200` with `expenses: []`, `summary.count: 0`, and `total: 0`. It is not a 404. The controller test shows that shape (`ExpenseControllerTest.java:47-51`).

Example. Assumes Kolkata today is 2026-11-13, no `from`/`to` (so the window is 2025-11-14 through 2026-11-13), and one row.

```http
GET /pharmacy/expenses?page=1&size=25&category=Rent%20Expense&q=vendor
Authorization: Bearer <access-token>
Accept: application/json
```

```json
{
  "expenses": [
    {
      "number": "EXP-1001",
      "spentOn": "2026-11-13",
      "party": "Example Vendor",
      "category": "Rent Expense",
      "paymentMode": "cash",
      "amount": "118.00",
      "gst": 18,
      "note": null
    }
  ],
  "summary": { "count": 1, "total": "118.00", "gst": "18.00" },
  "categories": ["Employee Salaries & Advances", "Rent Expense"],
  "page": 1,
  "size": 25,
  "total": 1
}
```

`categories` in a real response continues through all 11 fixed names and any saved extras. The snippet above is cut after the second name. The `118.00` / `18.00` split is what `ExpenseRulesTest` and `ExpenseIT` assert for amount `118.00` at 18% (`ExpenseRulesTest.java:18-19`, `ExpenseIT.java:68-74`).

### 4.2 GET `/pharmacy/expenses/export`

Auth: same as list (`expenses:read`). A create-only staff member receives 403 `Expenses cannot be read` (`ExpenseControllerTest.java:71-73`).

Query: `from`, `to`, `category`, `q` with the same rules as list. `page` and `size` are not parameters. The response has no `page`, `summary`, or `total` (`ExpenseViews.java:24`, Bruno `export-expenses.bru` asserts `page` is absent).

Success: `200` and `{ "expenses": [ ...same row shape... ] }`. Every matching row, same order as the list, no limit (`ExpenseStore.java:119-122`). `ExpenseIT` creates 30 rows and the export returns 30 (`ExpenseIT.java:141`).

Errors: the date-range 400, the read 403, the session 401s, the approval 403, and the generic 500. Page errors do not apply. There is no row-cap error.

The response is JSON. It does not set `Content-Disposition` and it is not `text/csv`. The partner console turns that JSON into `expenses.csv` or `expenses.pdf` in the browser (`expenses.api.ts:34-43`, `model.ts:195-232`). Those files have columns Expense no, Date, Paid to, Category, Mode, Amount. They omit `note` and the GST rate.

Example:

```http
GET /pharmacy/expenses/export?from=2026-11-01&to=2026-11-13
Authorization: Bearer <access-token>
```

```json
{ "expenses": [ { "number": "EXP-1001", "spentOn": "2026-11-13", "party": "Example Vendor", "category": "Rent Expense", "paymentMode": "cash", "amount": "118.00", "gst": 18, "note": null } ] }
```

### 4.3 POST `/pharmacy/expenses`

Auth: approved pharmacy owner, or approved pharmacy staff with `expenses:create`. A read-only staff member receives 403 `Expenses cannot be created` and the store is not asked to insert (`ExpenseControllerTest.java:55-61`, `ExpenseIT.java:86-90`).

Headers: `Content-Type: application/json`. The body is a Jackson `JsonNode`, not a validated bean (`ExpenseController.java:48-50`).

| Name | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `spentOn` | string | required | ISO local date, trim, on or before today in Asia/Kolkata. A date-time string fails `LocalDate.parse`. | none |
| `party` | string | required | Trimmed length 1 through 120. | none |
| `category` | string | required | Trimmed length 1 through 80. Any text. Not checked against the 11 names. | none |
| `paymentMode` | string | required | Exactly `cash`, `upi`, `card`, or `cod`. Not trimmed. `Cash` and `cash ` fail. | none |
| `amount` | JSON number or string | required | Parsed as a decimal. Must be `> 0`, at most 2 fraction digits after stripping trailing zeros, and `≤ 999999999999.99`. Stored at scale 2, half up. | none |
| `gst` | JSON integral number | required | One of `0`, `5`, `12`, `18`, `28`. A string `"18"` fails `isIntegralNumber`. | none |
| `note` | string | optional | Missing, JSON null, or blank text is stored as null. Any other non-text value is rejected. Trimmed length at most 500. | null |

Every field failure above, a non-object body, or a null `today` becomes one problem: 400 `Expense is not valid` (`ExpenseRules.java:32`, `ExpenseRules.java:60-84`). The response does not name the field.

Success: `201` and `{ "expense": { ...row... } }` (`ExpenseController.java:49-50`, `ExpenseViews.java:26`). The row is built from the parsed draft and the new number. The service does not read the row back (`ExpenseService.java:70-72`).

Other errors:

| Status | Title | Detail | Trigger |
| --- | --- | --- | --- |
| 400 | Bad request | Expense is not valid | Parse failed, including a future `spentOn`. Tested. | `ExpenseService.java:63-66`, `ExpenseIT.java:77-83` |
| 403 | Forbidden | Expenses cannot be created | `Access.pharmacy` is false for `expenses:create`. | `ExpenseService.java:62` |
| 404 | Not found | Pharmacy was not found | `SELECT id FROM pharmacy WHERE id = :id FOR UPDATE` returns no row. | `ExpenseStore.java:55-60`, `ExpenseService.java:67-69` |
| 500 | Unexpected error | Unexpected error | Uncaught exception, including a unique-constraint failure the service does not map. | `ApiExceptionHandler.java:33-43` |

A second POST with the same body inserts another row and the next number. Nothing deduplicates the body. Not found in code: an idempotency store.

Example, first expense for that pharmacy, Kolkata today on or after 2026-11-13:

```http
POST /pharmacy/expenses
Authorization: Bearer <access-token>
Content-Type: application/json

{
  "spentOn": "2026-11-13",
  "party": "Example Vendor",
  "category": "Rent Expense",
  "paymentMode": "cash",
  "amount": "118.00",
  "gst": 18,
  "note": "November rent"
}
```

```json
{
  "expense": {
    "number": "EXP-1001",
    "spentOn": "2026-11-13",
    "party": "Example Vendor",
    "category": "Rent Expense",
    "paymentMode": "cash",
    "amount": "118.00",
    "gst": 18,
    "note": "November rent"
  }
}
```

`ExpenseIT` asserts `EXP-1001` and amount `118.00` on the first create, and `EXP-1001` again for a second pharmacy (`ExpenseIT.java:68-70`, `ExpenseIT.java:100-104`).

## 5. Business Rules

Retries and timeouts owned by this module: not found in code.

The database repeats the mode set, the GST set, `amount > 0`, and `seq > 0` (`V20__expenses.sql:14-17`). It does not repeat the length limits or the "not after today" date rule. Direct SQL can store a future date or a longer party. The only application writer found is `ExpenseStore.insert`.

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-EXPENSES-001 | List and export require an approved, enabled pharmacy account whose id matches the token. An owner passes without a permission key. Staff need `expenses:read` in their set. | authorization | `ExpenseService.java:34`, `ExpenseService.java:124-139`, `Access.java:30-48` | 403 `Expenses cannot be read` |
| BR-EXPENSES-002 | Create uses the same account checks with key `expenses:create`. Read permission does not create. Create permission does not list. | authorization | `ExpenseService.java:62`, `PharmacyPermissions.java:47-48` | 403 `Expenses cannot be created`. Insert is not called. |
| BR-EXPENSES-003 | A disabled account, a bad token, or an unapproved pharmacy never reaches those checks. | authorization | `JwtFilter.java:44-78`, `PharmacyGateFilter.java:27-33` | 401 `Session was not accepted`, 401 `This pharmacy is restricted.`, or 403 `Pharmacy is not approved` |
| BR-EXPENSES-004 | Rows are always the token's `pharmacyId`. The request has no pharmacy id. | constraint | `ExpenseService.java:36-44`, `ExpenseService.java:54`, `ExpenseStore.java:20-24` | A caller cannot ask for another pharmacy. Other account types fail BR-EXPENSES-001. |
| BR-EXPENSES-005 | The number is `EXP-` plus `1000 + seq`. `seq` is `max(seq) + 1` for that pharmacy, starting at 1 so the first number is `EXP-1001`. The pharmacy row is locked first. Each pharmacy has its own sequence. | constraint | `ExpenseRules.java:56-58`, `ExpenseStore.java:55-69`, `ExpenseStore.java:82` | 404 `Pharmacy was not found` if the lock finds no pharmacy row. A clashing insert is not mapped and becomes 500. |
| BR-EXPENSES-006 | `spentOn` is a calendar date on or before today in Asia/Kolkata. There is no earliest date in Java. | validation | `ExpenseRules.java:64-72`, `ExpenseService.java:96-98` | 400 `Expense is not valid` |
| BR-EXPENSES-007 | `party` is trimmed text of length 1 through 120. | validation | `ExpenseRules.java:65`, `ExpenseRules.java:73-74`, `ExpenseRules.java:169-174` | 400 `Expense is not valid` |
| BR-EXPENSES-008 | `category` is trimmed text of length 1 through 80. It is not required to be one of the 11 names. `Canteen` and `Tea` are accepted by tests. | validation | `ExpenseRules.java:66`, `ExpenseRules.java:75-76`, `ExpenseIT.java:97`, `ExpenseIT.java:116` | 400 `Expense is not valid` |
| BR-EXPENSES-009 | `paymentMode` is exactly `cash`, `upi`, `card`, or `cod`, compared to the raw text. | validation | `ExpenseRules.java:33`, `ExpenseRules.java:67`, `ExpenseRules.java:77`, `ExpenseRules.java:176-180` | 400 `Expense is not valid`. The database check allows the same four values (`V20__expenses.sql:16`). |
| BR-EXPENSES-010 | Amount is positive, at most two fraction digits, and at most `999999999999.99`. A JSON number or a numeric string is accepted. The column is `NUMERIC(14, 2)`. | validation | `ExpenseRules.java:35`, `ExpenseRules.java:183-202`, `V20__expenses.sql:9`, `V20__expenses.sql:15` | 400 `Expense is not valid`. Zero or negative also fails the database check if it were inserted. |
| BR-EXPENSES-011 | `gst` is a JSON integer in `{0, 5, 12, 18, 28}`. | validation | `ExpenseRules.java:34`, `ExpenseRules.java:205-210`, `V20__expenses.sql:17` | 400 `Expense is not valid` |
| BR-EXPENSES-012 | `note` may be omitted. Blank text becomes null. Non-text is rejected. Trimmed text may be at most 500 characters. | validation | `ExpenseRules.java:80-85`, `ExpenseRules.java:213-226` | 400 `Expense is not valid` |
| BR-EXPENSES-013 | All of the create-field failures share one detail string. | validation | `ExpenseRules.java:32`, `ExpenseRules.java:81` | The client cannot tell which field failed. |
| BR-EXPENSES-014 | GST in the summary is taken out of an inclusive amount: tax is `amount - amount / (1 + rate/100)`, half up to paise. A 0% rate contributes `0.00`. `summary.total` is the sum of inclusive amounts. `summary.count` is the number of matching rows. | calculation | `ExpenseRules.java:113-132`, `ExpenseService.java:75-85` | No separate error. `118.00` at 18% contributes tax `18.00`. |
| BR-EXPENSES-015 | If both dates are omitted, the window is today minus 364 days through today, inclusive (365 dates). If only one is sent, or either does not parse, or `from` is after `to`, the call fails. A valid pair is used as-is, with no maximum span and no cap at today. | default | `ExpenseRules.java:89-104`, `ExpenseService.java:87-91` | 400 `Date range is not valid` |
| BR-EXPENSES-016 | A category query that is null, blank, or whose trim equals `all` does not filter. Any other value is equality on the untrimmed string. | default | `ExpenseRules.java:106-111`, `ExpenseStore.java:25` | A wrong string returns an empty page, not an error. |
| BR-EXPENSES-017 | `q` matches a lower-cased substring of number, party, category, or note. An empty needle does not filter. | default | `PageQuery.java:32-37`, `ExpenseStore.java:26-32` | No error for a query that matches nothing. |
| BR-EXPENSES-018 | Page defaults are page 1 and size 25. Size cannot exceed 100. Offset is `(page - 1) * size` in a 32-bit int. | default | `PageQuery.java:9-22` | 400 `Page is not valid` |
| BR-EXPENSES-019 | Matching rows are ordered by spend date descending, then `seq` descending. On one day, the later insert is first. | constraint | `ExpenseStore.java:107`, `ExpenseIT.java:120-129` | `EXP-1030` is first and `EXP-1001` is last when 30 rows share a date. |
| BR-EXPENSES-020 | `summary` and `total` cover the whole filter. `categories` covers every heading ever saved for the pharmacy, plus the 11 names, not the current filter. | calculation | `ExpenseService.java:36-47`, `ExpenseStore.java:143-150`, `ExpenseRules.java:134-143` | A 25-row page of 30 still reports count 30. A Canteen filter still returns 12 category names when only Canteen was custom (`ExpenseIT.java:120-135`). |
| BR-EXPENSES-021 | Export uses the same filter and order and returns every match. | constraint | `ExpenseService.java:50-57`, `ExpenseStore.java:119-122` | No paging error and no cap. |
| BR-EXPENSES-022 | Create responds with the draft it accepted and the number it assigned. It does not reload the row. | state transition | `ExpenseService.java:70-72` | 201. A later list is the way to see stored form. |
| BR-EXPENSES-023 | One pharmacy cannot store two rows with the same number or the same `seq`. Deleting the pharmacy deletes its expenses. | constraint | `V20__expenses.sql:2-13` | The service does not catch the constraint error. Cascade is the database, and this module has no delete method. |

## 6. Data

Reads: `expense` filtered by pharmacy, spend date, optional category, and optional pattern (`ExpenseStore.java:20-33`, `93-141`); distinct categories for that pharmacy (`ExpenseStore.java:143-156`); `pharmacy.id` for the lock (`ExpenseStore.java:55-57`). No file, cache, or external API.

Writes: one `INSERT` on create (`ExpenseStore.java:71-90`). No update and no delete method was found in this module. `ON DELETE CASCADE` from `pharmacy` removes rows when that pharmacy row is deleted (`V20__expenses.sql:2`).

`expense` (`V20__expenses.sql:1-20`):

| Column | Type | Constraints |
| --- | --- | --- |
| `pharmacy_id` | UUID | Not null. Foreign key to `pharmacy(id)` on delete cascade. Part of the primary key and of the unique seq key. |
| `seq` | integer | Not null, `> 0`. Unique with `pharmacy_id`. |
| `number` | text | Not null. Primary key with `pharmacy_id`. |
| `spent_on` | date | Not null. No check against today. |
| `party` | text | Not null. No length check. |
| `category` | text | Not null. No length check. |
| `payment_mode` | text | Not null. In `cash`, `upi`, `card`, `cod`. |
| `amount` | `NUMERIC(14, 2)` | Not null, `> 0`. |
| `gst` | smallint | Not null. In `0`, `5`, `12`, `18`, `28`. |
| `note` | text | Nullable. No length check. |

Primary key `(pharmacy_id, number)`. Unique `(pharmacy_id, seq)`. Index `expense_page` on `(pharmacy_id, spent_on DESC, seq DESC)`.

Transactions: only `create` is `@Transactional` (`ExpenseService.java:60`). It locks the pharmacy row, reads `max(seq)`, and inserts. `ApiProblem` extends `RuntimeException` (`ApiProblem.java:6-14`). This module does not set a custom rollback rule. List and export are not one transaction: `count`, the page, the amount rows, and the category list are four statements (`ExpenseService.java:36-44`, `ExpenseService.java:78`).

Events published or consumed: not found in code.

Sensitive data: `amount` and the GST rate are financial. `party` and `note` are free text and can name a person. They are stored in Postgres and returned to callers who pass BR-EXPENSES-001. Reports copy party, category, mode, amount, rate, number, and date, and drop `note` (`ReportStore.java:75-78`, `ReportStore.java:298-306`). This module does not encrypt columns and does not log those fields.

Lineage: JSON body → `ExpenseRules.parse` → `expense` row → list and export JSON. Separately, `ReportStore` reads the table into `ReportBooks.Expense` → P&L, audit, expense-category, expense-transaction, dashboard month total, dashboard category bars, and insight totals.

## 7. Logging, Monitoring and Error Handling

This module has no logger. A search of its `src/main` found no `log.` call and no `Logger` field.

The process log pattern is level plus `requestId` (`application.yml:25-27`). Profile `prod` switches the console to ECS JSON (`application-prod.yml:1-4`). Values of secrets in that file are not copied here.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| none | No expense event is written | module `src/main` | none | List, export, create, validation failure, and 403 |
| warn | `Rejected request` plus the request id | `ApiExceptionHandler.java:27` | request id only. The exception is not passed to the logger. | `IllegalArgumentException`. This module does not throw that type. |
| error | `Unhandled error` plus the request id, with the stack | `ApiExceptionHandler.java:40` | request id and the exception | Any other exception that is not an `ErrorResponse` |

Audit log of who created an expense: not found in code. The table has no actor column and no timestamp column.

Metrics and traces for this module: not found in code. Process actuator exposes health and info only (`application.yml:29-38`). Correlation is the request id on the problem body and on the log pattern. The module does not add a span.

Error mapping: field and permission failures throw `ApiProblem`. The advice turns that into `ProblemDetail` and does not log it (`ApiExceptionHandler.java:17-22`). There is no try/catch in the module, no swallowed error, no retry, and no fallback store. A database exception uses the generic 500 detail `Unexpected error`, so the client does not see SQL. The error log can contain the exception text. Whether the JDBC driver puts parameter values in that text was not verified.

Sensitive data in module logs: none, because the module does not log. Severity for the unhandled-exception path: Low, and only if a driver message echoes `party` or `note`. That echo was not found in this module's code.

## 8. Security

Authentication on the profiles where these routes exist is the bearer access token in `JwtFilter`, then Spring Security `authenticated()` (`IdentityConfiguration.java:106-115`, `JwtFilter.java:38-80`). The controller still calls `Current.require` (`ExpenseController.java:35`, `ExpenseController.java:45`, `ExpenseController.java:50`).

Authorization is `Access.pharmacy` with `expenses:read` or `expenses:create` (BR-EXPENSES-001, BR-EXPENSES-002). The pharmacy id is the one on the principal, compared to itself (`ExpenseService.java:131-136`). A staff permission is an exact set membership, not a pattern (`Access.java:45-48`).

Input: amounts and dates are parsed in `ExpenseRules`. SQL uses named parameters (`ExpenseStore.java:71-90`). The `LIKE` pattern escapes `\`, `%`, and `_` (`PageQuery.java:32-37`, `ExpenseStore.java:28`). Category equality is a bound parameter, not concatenated SQL.

Secrets: this module reads none. Local and prod datasource settings live in the app profile files. Those values are not repeated here.

Access-control gaps that are in the code:

- `GET /pharmacy/reports/expense-transaction` and `expense-category`, plus P&L and the audit report, include expense rows for a caller with `reports:read` or `reports:export`. They do not check `expenses:read` (`ReportService.java:27-35`, `ReportRules.java:98-99`, `ReportRules.java:211-215`, `ReportRules.java:325-337`). The transaction report includes party, category, mode, amount, number, and date (`ReportRules.java:588-595`). It does not include `note`, because the books query omits it.
- `GET /pharmacy/dashboard` allows any approved pharmacy member, owner or staff, with no permission key (`DashboardService.java:26-36`). The payload includes `month.expenses` and `window.expenses` category totals (`DashboardRules.java:113-116`, `DashboardRules.java:224-239`). `DashboardIT` reads the dashboard as staff whose permission list is empty (`DashboardIT.java:152-157`). That assertion checks sales, not the expense field. The service returns one snapshot, so the expense figures are on that response. Confidence High on the service, Medium that a particular empty-permission response was asserted to contain the expense number.
- Insight readers are a platform admin, or platform staff with a non-empty subtype set (`InsightService.java:76-79`, `BlockRules.java:38-45`). They see the month expense total, the P&L expense total, and up to five category bars (`InsightRules.java:178-186`). They do not see party or note through that mapping.

There is no update or delete route, so a stolen `expenses:create` token can add rows and cannot change old ones through this module. It also cannot remove them.

## 9. Testing and Quality

| Test | What it runs | What it shows |
| --- | --- | --- |
| `ExpenseRulesTest` | No Spring | Inclusive tax `118.00` at 18% is `18.00`, and 0% is `0.00`. Fixed categories stay first and a custom name is kept once. Numbers `EXP-1001` and `EXP-1002`. A future date fails and today succeeds. Both dates omitted means today minus 364 days through today. Reversed dates and a one-sided range return null. | `ExpenseRulesTest.java:17-60` |
| `ExpenseControllerTest` | Standalone MockMvc, store mocked, clock fixed at 2026-11-13T08:00:00Z | `expenses:read` lists and exports and cannot create. `expenses:create` saves `EXP-1001` at `118.00` and cannot list or export. Forbidden creates do not insert. A successful create does not call `count`. | `ExpenseControllerTest.java:39-83` |
| `ExpenseIT` | Full app, profile `identity-it`, Postgres | First number `EXP-1001`. Summary GST `18.00` on `118.00` at 18%. Future date does not add a row. Read cannot create. Create cannot list. A second pharmacy restarts at `EXP-1001`. Page size 25 of 30 keeps summary count 30. Order is newest seq first. Category `Canteen` returns one row and 12 names. `q=Canteen` matches that row. Export returns 30. `size=101` and a reversed range are 400 with the details above. | `ExpenseIT.java:61-154` |
| `DashboardIT` | Full app | A `10.00` expense at 0% GST becomes `month.expenses` `10.00` and a window bar `Rent Expense`. | `DashboardIT.java:103-146` |
| `ReportIT` | Full app | Creates a `10.00` expense, then asserts GSTR-1 and party outstanding. The method does not assert an expense report. | `ReportIT.java:103-141` |
| `ReportRulesTest` | No Spring, books include one `118.00` rent expense at 18% on 2026-11-10 | P&L row `Expenses` is `118.00` and net profit is `42.00`. Expense-category row is Rent Expense, count 1, taxable `100.00`, GST `18.00`, amount `118.00`. Expense-transaction row is `EXP-1001`, `10 Nov 2026`, Landlord, Rent Expense, Cash, `118.00`. Cash-bank rows in the same test are sales and repayments only. | `ReportRulesTest.java:45-73` |

`ExpenseRulesTest` and the production parser agree on the future date and the 365-day default. `ExpenseIT` and `ExpenseService` agree on permissions, numbering, paging, and the two 400 details. No test disagreement was found.

Untested paths in this module: amount zero, three fraction digits, and the maximum amount; `gst` sent as a string; payment mode case and spaces; party, category, and note length; blank note stored as null; `category=all`; a category value with spaces; the default window hiding an older row; one-sided `from` through HTTP (the rules test covers the null return, not the HTTP detail); missing pharmacy 404; no token; a bad token; an unapproved pharmacy; a malformed body; two concurrent creates.

Code smells: `ExpenseRules.parse` reports every failure as one string (GAP-EXPENSES-004). `ReportRules.gstPart` repeats the inclusive-tax formula instead of calling `ExpenseRules.tax` (`ReportRules.java:1392-1394`, `ExpenseRules.java:113-121`). The results match on the `118.00` / 18% fixture. No dead type was found in this module. No `TODO` or `FIXME` was found. The classes are small. The controller does not branch on business rules.

## 10. Gaps and Inconsistencies

Dead code in this module: none found.

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-EXPENSES-001 | security | A staff member with `reports:read` and without `expenses:read` can read expense lines, including party, through the expense reports, P&L, and the audit report. | `ReportService.java:27-35`, `ReportRules.java:576-595`, `ReportRules.java:325-337` | High | The expense read permission does not cover the register once reports are granted. `note` is not in that copy. | Decide one permission for expense lines and use it in both modules. |
| GAP-EXPENSES-002 | security | Any approved owner or staff can read expense totals on the dashboard with no expense permission. Insights repeat the month total and the top category bars for platform directory readers. | `DashboardService.java:26-36`, `DashboardRules.java:224-239`, `InsightRules.java:178-186` | High | Expense totals are visible to staff who were not given `expenses:read`. | Same decision as GAP-EXPENSES-001 for totals versus lines. |
| GAP-EXPENSES-003 | inconsistency | The list summary and the expense-category report split GST out of an inclusive amount. P&L subtracts the inclusive total from gross profit. GSTR-1, GSTR-2, and GSTR-3B do not read expense rows (`books.expenses()` appears only in P&L, audit, expense-category, and expense-transaction). Cash-bank and daybook do not subtract expenses. The partner dialog labels the split "input credit". | `ExpenseRules.java:113-121`, `ReportRules.java:211-225`, `ReportRules.java:437-483`, `ReportRules.java:486-498`, `ExpenseDialog.tsx:173-176` | High | Net profit, the cash book, and the GST return do not tell the same story as the expense screen. | State whether expense GST is recoverable input credit and whether cash expenses reduce the cash book. |
| GAP-EXPENSES-004 | validation | Every rejected create body is `Expense is not valid`. A non-JSON body is not turned into that problem by this module. | `ExpenseRules.java:71-84`, `ApiExceptionHandler.java:35-37` | Medium | The client cannot show a field error. The parse-failure body for broken JSON was not executed. | Return one detail per failed field, and map unreadable JSON in the module if callers should see the same shape. |
| GAP-EXPENSES-005 | missing | There is no edit, void, delete, or idempotency key. A retried POST inserts another expense. | `ExpenseController.java:26-51`, `ExpenseStore.java:71-90` | Medium | A double submit or a wrong amount stays in P&L until the pharmacy row is deleted. | Add a correction path, or an idempotency key, if the business needs to fix a row. |
| GAP-EXPENSES-006 | integrity | The table does not store who created the row or when it was inserted. The audit report places the expense at the start of `spentOn` in Asia/Kolkata. | `V20__expenses.sql:1-11`, `ReportRules.java:325-336` | Medium | A backdated expense looks like it happened at midnight, and the actor is unknown. | Store the actor and the insert time if the audit report should show them. |
| GAP-EXPENSES-007 | performance | List loads every matching amount to build the summary. Export has no limit. Every report and dashboard load selects every expense for the pharmacy, with no date predicate, and drops `note` only by omitting the column. | `ExpenseStore.java:132-141`, `ExpenseStore.java:119-122`, `ReportStore.java:75-82` | Medium | A long history makes list, export, and unrelated reports heavier. | Cap or stream the export, and filter the report query by date if the books do not need the full history. |
| GAP-EXPENSES-008 | contract | `/pharmacy/expenses/export` returns JSON, not a file. The browser CSV and PDF omit `note` and the GST rate. Bruno text says the caller "downloads every expense". | `ExpenseController.java:38-45`, `model.ts:195-208`, `bruno/pharmacy-server/expenses/export-expenses.bru:31` | Medium | A caller that expects a CSV, or a note in the file, does not get one from the server. | Either return the file the clients think they download, or describe the JSON export as the contract. |
| GAP-EXPENSES-009 | naming | On a row, `gst` is an integer percent. On `summary`, `gst` is a rupee string. P&L calls the inclusive sum "Expenses". | `ExpenseViews.java:9-19`, `ExpenseRules.java:123-131` | Medium | A client can add the rate to the total or treat the summary as a rate. | Rename the summary field to the tax amount. |
| GAP-EXPENSES-010 | logging | Validation and permission failures are not logged. The module has no audit event. | `ApiExceptionHandler.java:17-22`, module `src/main` has no logger | Low | A burst of rejected creates is invisible unless the client reports it. | Log the status, request id, and rule id. Do not log party, note, or the token. |
| GAP-EXPENSES-011 | validation | The category filter does not trim a real heading, and the word `all` (any surrounding space, this case only) means "no filter". A saved category whose name is `all` cannot be selected by that query. `paymentMode` is not trimmed, unlike party and category. | `ExpenseRules.java:106-111`, `ExpenseRules.java:176-180` | Low | A trailing space in `category` returns no rows. The sentinel name is special. | Trim the filter the same way create trims the stored value, and reserve the sentinel outside the stored name. |
| GAP-EXPENSES-012 | integrity | Length limits and "no future date" exist only in Java. List's count, page, summary, and category list are separate statements, so a commit between them can disagree. | `V20__expenses.sql:5-11`, `ExpenseService.java:36-44` | Low | A direct SQL writer can bypass the lengths. A concurrent create can make `total` and `summary.count` differ for one response. | Add the checks to the table if SQL writers exist. Read the list in one transaction if the totals must match. |
| GAP-EXPENSES-013 | inconsistency | The list orders by `seq`. The expense-transaction report orders by the number string. Those orders diverge once the number becomes `EXP-10000`, because `EXP-10000` sorts before `EXP-9999` as text. | `ExpenseStore.java:107`, `ReportRules.java:583-585` | Low | After 9,000 expenses for one pharmacy, the report and the register put the newest row in different places. | Sort the report by the same date and sequence the list uses. |
| GAP-EXPENSES-014 | resilience | Page offset is a 32-bit multiply with no upper bound on `page`. This module has no timeout, retry, or mapping for a unique-key failure. | `PageQuery.java:12-22`, `ExpenseService.java:60-72` | Low | A huge `page` can overflow the offset. A constraint clash becomes 500 `Unexpected error` rather than a conflict the client can retry safely. | Reject offsets that do not fit, and map a unique violation to a conflict response. |
| GAP-EXPENSES-015 | missing | The tests listed in section 9 do not cover the amount bounds, GST JSON type, mode spelling, note length, 404, anonymous call, or default window. | `ExpenseRulesTest.java:17-72`, `ExpenseControllerTest.java:45-83`, `ExpenseIT.java:61-154` | Low | A change to those branches can ship without a failing test. | Add one assertion for each of those branches. |
| GAP-EXPENSES-016 | hardcoded | Categories, modes, GST rates, the time zone, the number prefix, the 365-day window, and the maximum amount are constants in `ExpenseRules`. | `ExpenseRules.java:16-35`, `ExpenseRules.java:92-93` | Low | A rate or heading change requires a code change. The database check on mode and GST must be changed in the same release or inserts fail. | Keep the two copies in one change when a rate or mode changes. |
| GAP-EXPENSES-017 | inconsistency | The server skill says the server has no Spring Security and no Flyway. This module ships `V20__expenses.sql`, and its beans exist only on the profiles that register the authenticated filter chain. | `.cursor/skills/medmate-server/SKILL.md:21`, `V20__expenses.sql:1`, `ExpenseController.java:17`, `IdentityConfiguration.java:33-34` | Low | A reader of the skill will look for the wrong stack. | Update the skill when the security and migration docs are next edited. The code is the behavior. |

## 11. Open Questions

| ID | Question | Why the code cannot answer it |
| --- | --- | --- |
| OQ-EXPENSES-001 | Should P&L deduct the GST-inclusive expense, and should that GST be input credit on GSTR-2 or GSTR-3B? | The list extracts the tax. P&L subtracts the inclusive amount. The GST reports do not read `expense`. The dialog calls the split input credit. |
| OQ-EXPENSES-002 | Should the cash book and the daybook include cash, UPI, card, and COD expenses? | `cashBank` and `daybook` never read `books.expenses()`. |
| OQ-EXPENSES-003 | Should dashboard totals and report lines require `expenses:read`? | They require pharmacy membership, or `reports:read`, instead. |
| OQ-EXPENSES-004 | Is `cod` (cash on delivery) a real way to pay a pharmacy expense? | The server and the partner console both allow it. Nothing in the module says when it applies. |
| OQ-EXPENSES-005 | Who owns this module after the introducing commit? | The path has one git author and there is no `CODEOWNERS` file. |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Expense | One row in `expense` for one pharmacy. The number looks like `EXP-1001`. |
| Inclusive amount | `amount` already contains GST. The summary tax is backed out of it. |
| Party | Who was paid. Free text, not a distributor or patient id. |
| Category | A heading. Eleven names are always offered. Others are whatever was saved. |
| Window | The `from`/`to` dates. Default is 365 dates ending today in Asia/Kolkata. |
| Export | A JSON list of every row in the window. Not a CSV response. |

### Route check against the inventory appendix

| Method | Path | Found |
| --- | --- | --- |
| GET | `/pharmacy/expenses` | `ExpenseController.java:26` |
| POST | `/pharmacy/expenses` | `ExpenseController.java:48` |
| GET | `/pharmacy/expenses/export` | `ExpenseController.java:38` |

No extra mapping was found. No appendix row for this module was missing.

### Files reviewed

- `apps/pharmacy_server/pharmacy_server_expenses/pom.xml`
- `apps/pharmacy_server/pharmacy_server_expenses/src/main/java/in/medmate/pharmacy_server/expenses/ExpenseRules.java`
- `apps/pharmacy_server/pharmacy_server_expenses/src/main/java/in/medmate/pharmacy_server/expenses/store/ExpenseStore.java`
- `apps/pharmacy_server/pharmacy_server_expenses/src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseController.java`
- `apps/pharmacy_server/pharmacy_server_expenses/src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseService.java`
- `apps/pharmacy_server/pharmacy_server_expenses/src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseViews.java`
- `apps/pharmacy_server/pharmacy_server_expenses/src/main/resources/db/migration/V20__expenses.sql`
- `apps/pharmacy_server/pharmacy_server_expenses/src/test/java/in/medmate/pharmacy_server/expenses/ExpenseRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_expenses/src/test/java/in/medmate/pharmacy_server/expenses/web/ExpenseControllerTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/expenses/ExpenseIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/dashboard/DashboardIT.java` (expense create and dashboard assertions, lines 103-157)
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/reports/ReportIT.java` (expense create, lines 103-141)
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/PageQuery.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/PharmacyPermissions.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/AccountAuthentication.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/BlockRules.java` (directory reader, lines 38-46)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java` (profile, clock, filter chain)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml` (Flyway enabled flag only; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml` (Flyway enabled flag only; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (lines 1-12, logging and Flyway; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/store/ReportStore.java` (expense query and row mapper)
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/ReportBooks.java` (`Expense` record)
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/ReportRules.java` (catalog switch, P&L, audit expense loop, cash-bank, daybook, expense-category, expense-transaction, `gstPart`, `modeLabel`)
- `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/web/ReportService.java`
- `apps/pharmacy_server/pharmacy_server_reports/src/test/java/in/medmate/pharmacy_server/reports/ReportRulesTest.java` (lines 37-74 and the fixture expense)
- `apps/pharmacy_server/pharmacy_server_reports/pom.xml` (dependency list)
- `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/DashboardRules.java` (zone, month total, category bars, `expenseTotal`)
- `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/web/DashboardService.java`
- `apps/pharmacy_server/pharmacy_server_dashboard/pom.xml` (dependency list)
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/InsightRules.java` (lines 164-186)
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/InsightViews.java` (month, window, expense bar)
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightService.java` (reader check and the read path)
- `apps/pharmacy_server/pharmacy_server_oversight/pom.xml` (dependency list)
- `apps/pharmacy_server/pom.xml` (Java, Spring Boot, reactor module list)
- `apps/pharmacy_server/pharmacy_server_app/pom.xml` (dependency on this module, the matching line)
- `apps/partnerconsole/src/features/expenses/expenses.api.ts`
- `apps/partnerconsole/src/features/expenses/model.ts`
- `apps/partnerconsole/src/features/expenses/components/ExpenseDialog/ExpenseDialog.tsx`
- `bruno/pharmacy-server/expenses/list-expenses.bru`
- `bruno/pharmacy-server/expenses/create-expense.bru`
- `bruno/pharmacy-server/expenses/export-expenses.bru`
- `apps/admin/src/features/pharmacies/services/pharmacies.api.ts` (insight URLs)
- `docs/modules/_module-inventory.md` (expenses row and route appendix)
- `.cursor/skills/medmate-server/SKILL.md` (the stack sentence that disagrees with this tree)

### Files not reviewed in full

See the completion JSON `files_not_reviewed`. `target/` and generated files were ignored. Profile YAML secret values were not copied.

```json
{
  "module": "expenses",
  "doc_path": "docs/modules/expenses.md",
  "endpoints_count": 3,
  "rules_count": 23,
  "gaps": {"critical": 0, "high": 3, "medium": 6, "low": 8},
  "depends_on": ["shared", "identity"],
  "used_by": ["reports", "dashboard", "oversight", "partnerconsole", "admin", "pharmacy_server_app"],
  "unverified_sections": [],
  "files_not_reviewed": [
    "apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/ReportRules.java (methods other than P&L, audit expense loop, cash-bank, daybook, expense-category, expense-transaction, gstPart, modeLabel)",
    "apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/store/ReportStore.java (queries other than the expense select and mapper)",
    "apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/DashboardRules.java (methods other than the expense total and category bars)",
    "apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/InsightRules.java (methods other than the insight expense fields)",
    "apps/partnerconsole/src/features/expenses/pages/ExpensesPage/ExpensesPage.tsx",
    "apps/partnerconsole/src/features/expenses/pages/ExpensesPage/ExpensesPage.test.tsx",
    "apps/partnerconsole/src/features/expenses/model.test.ts",
    "apps/admin/src/features/pharmacies/components/PharmacyActivity/PharmacyActivity.tsx (read only the expense display lines)",
    "apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml (lines after the Flyway flag; secret values intentionally unread)"
  ]
}
```
