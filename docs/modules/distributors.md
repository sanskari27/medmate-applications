# Module: Distributors

Evidence date: 2026-12-08. Scope is `apps/pharmacy_server/pharmacy_server_distributors` plus the app-module tests and the callers found by search. Claims cite the current tree. `target/` is ignored.

## 1. Overview

A pharmacy keeps a directory of the firms it buys stock from. Staff record who the firm is, an opening amount owed, and later payments against that firm. Purchases and purchase returns change the same balance, but those writes are performed by the stock module, which inserts rows into this module's transaction table. The screen the partner console calls a statement is the payments list: it can contain purchases, payments, and returns, not only payments.

The module is a Maven artifact `in.medmate:pharmacy_server_distributors` on the pharmacy server reactor (Java 21, Spring Boot 3.5.6). HTTP handlers are thin. Rules live in `DistributorRules`, a plain type with no Spring. Persistence is `JdbcClient` against Postgres. Flyway script `V9__distributors.sql` ships inside this module. The controller, service, and store beans exist only on profiles `local`, `prod`, and `identity-it`. There is no JPA, cache, queue, or scheduler in this module.

No `CODEOWNERS` file is in the repo (`git ls-files` found none). Git history for this path is one commit, `03e8254` on 2026-11-25, author Sanskar, message "Add pharmacy_server so the pharmacy API can deploy with Garage uploads." That commit introduced the whole server, so it identifies the introducing author and not a named team. Confidence Medium.

Maturity: five production Java files and three test classes in the module, plus `DistributorIT` and `DistributorDatabase` under `pharmacy_server_app`. No `TODO`, `FIXME`, or `HACK` in the module sources. The payments path and the outstanding total are covered by unit tests and by `DistributorIT` / `PurchaseIT`. The statement date-window SQL is covered only by a string assertion, not by a database test.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound HTTP routes, all on `DistributorController`:

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/distributors` | `DistributorController.java:29-31` |
| POST | `/pharmacy/distributors` | `DistributorController.java:39-43` |
| GET | `/pharmacy/distributors/{code}` | `DistributorController.java:34-36` |
| PATCH | `/pharmacy/distributors/{code}` | `DistributorController.java:46-49` |
| GET | `/pharmacy/distributors/{code}/payments` | `DistributorController.java:52-61` |
| POST | `/pharmacy/distributors/{code}/payments` | `DistributorController.java:64-67` |

The route appendix in `docs/modules/_module-inventory.md` lists these six and no others. Re-read of the controller found the same six. No event listener and no scheduled job exists in this module.

Other code that calls this module or reads its tables:

| Caller | What it does | Evidence |
| --- | --- | --- |
| `pharmacy_server_app` | Component-scans the controller. `DistributorIT`, `PurchaseIT`, `DashboardIT`, and `ReportIT` call the HTTP routes | `MedmateServerApplication.java:6`; IT files under `pharmacy_server_app/src/test/...` |
| stock `StockService` | Locks the pharmacy, loads the distributor, refuses a purchase when the firm is inactive or `showInPurchases` is false, allocates `PUR` / `RET` / `TXN` codes with `DistributorRules.nextCode`, and inserts purchase and return rows into `distributor_transaction` | `StockService.java:181-212`, `StockService.java:221-260`, `StockService.java:366-376` |
| stock purchase list | `GET /pharmacy/purchases` stats call `DistributorStore.outstanding` for the pharmacy-wide total | `StockService.java:76`, `StockService.java:667-680` |
| reports `ReportStore` | Reads `distributor` joined to `purchase`, and reads `distributor_transaction` rows whose type is `payment` | `ReportStore.java:54-65`, `ReportStore.java:91-101` |
| oversight `InsightStore` / `InsightRules` | Sums `distributor.opening_balance`, then builds a string outstanding from that sum plus purchase ledgers, minus purchase returns, minus payment rows | `InsightStore.java:163-165`, `InsightRules.java:230`, `InsightRules.java:307-318` |
| partnerconsole | Calls list, create, patch, payment list, and record-payment. It does not call `GET /{code}` | `apps/partnerconsole/src/features/distributors/distributors.api.ts:16-51` |
| admin | Displays `distributorOutstanding` from the oversight payload. It does not call this module | `apps/admin/src/features/pharmacies/types.ts:173` |
| Bruno | `bruno/pharmacy-server/distributors/*.bru` exercises the same five console routes | those files |

`purchase` and `purchase_return` belong to stock (`V10__stock.sql`). This module's statement SQL reads them. The Maven pom depends on `shared` and `identity` only, so the stock-table read is a runtime dependency with no Maven edge. Confidence High.

Outbound:

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Out | shared | function | `ApiProblem`, `PageQuery`, `DayRange` | `DistributorService.java`, `DistributorController.java:52-61` |
| Out | identity | function | `Current.require`, `Access.pharmacy`, permission keys | `DistributorController.java:31`, `DistributorService.java:226-236`, `PharmacyPermissions.java:20-24` |
| Out | identity `pharmacy` | SQL `SELECT ... FOR UPDATE` | Confirm the pharmacy row and serialize code allocation | `DistributorStore.java:72-77` |
| Out | Postgres `distributor`, `distributor_transaction` | JDBC | Directory and ledger | `V9__distributors.sql`, `DistributorStore.java` |
| Out | stock tables `purchase`, `purchase_return` | JDBC read inside `ledgerRows()` | Statement lines that have no mirror transaction | `DistributorStore.java:156-192` |
| Out | cache, queue, third-party HTTP | none | Not found in this module | module sources |

```mermaid
flowchart LR
  console["partnerconsole"]
  app["pharmacy_server_app"]
  ctrl["DistributorController"]
  svc["DistributorService"]
  rules["DistributorRules"]
  store["DistributorStore"]
  ident["identity filters and Access"]
  db[("distributor and distributor_transaction")]
  purchase[("purchase and purchase_return")]
  stock["stock StockService"]
  reports["reports ReportStore"]
  oversight["oversight InsightRules"]
  console -->|HTTP| app --> ctrl --> svc
  svc --> rules
  svc --> store
  svc --> ident
  store --> db
  store --> purchase
  stock -->|lock, find, insertTransaction, outstanding, nextCode| store
  reports -->|SQL| db
  oversight -->|SQL opening_balance| db
```

## 3. What It Contains

```text
pharmacy_server_distributors/
  pom.xml
  src/main/java/.../distributors/DistributorRules.java
  src/main/java/.../distributors/store/DistributorStore.java
  src/main/java/.../distributors/web/DistributorController.java
  src/main/java/.../distributors/web/DistributorService.java
  src/main/java/.../distributors/web/DistributorViews.java
  src/main/resources/db/migration/V9__distributors.sql
  src/test/java/.../DistributorRulesTest.java
  src/test/java/.../store/DistributorLedgerTest.java
  src/test/java/.../web/DistributorControllerTest.java
```

App-module tests that boot this module: `pharmacy_server_app/src/test/java/.../distributors/DistributorIT.java` and `DistributorDatabase.java`.

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `DistributorController` | Six routes. Profile `local`, `prod`, `identity-it`. Passes `Current.require` into the service | `DistributorController.java:19-68` |
| `DistributorService` | Permission checks, code allocation, outstanding on the card and detail, payment insert. `@Transactional` on create, update, and pay | `DistributorService.java:22-134` |
| `DistributorRules` | Permission key constants, allow-lists, code format, outstanding math, create/update/payment parsing | `DistributorRules.java:8-249` |
| `DistributorViews` | JSON records. List cards omit transactions. Detail includes them. Payment list is a page plus three totals | `DistributorViews.java:10-59` |
| `DistributorStore` | JDBC. Same profile as the controller. No in-memory store | `DistributorStore.java:18-20` |

Configuration, environment variables, and feature flags read by this module: none. The beans turn on with the Spring profile. Datasource and Flyway are process settings: default profile disables both (`application.yml:8-14`); `local`, `prod`, and `identity-it` enable Flyway. Prod datasource values are environment variables (`application-prod.yml:7-12`); the values are not copied here. This module reads no `medmate.*` key.

Scheduled jobs, listeners, and message consumers: none. Not found in this module.

## 4. Interfaces: Requests and Responses

Beans and the identity security chain are both on `local`, `prod`, and `identity-it` (`DistributorController.java:20`, `IdentityConfiguration.java:34` and `:90-127`). `OpenSecurityConfig` permits every request only on the other profiles (`OpenSecurityConfig.java:12-19`), and on those profiles this controller is not registered. The six routes are therefore absent unless the JWT chain is the one that is active. Confidence High.

Authentication on that chain, before the controller:

| Condition | Status | Title | Detail | Evidence |
| --- | --- | --- | --- | --- |
| No `Authorization: Bearer` header | 401 | Unauthorized | Sign in is required | `JwtFilter.java:38-41` continues; `IdentityConfiguration.java:114-122` |
| Bearer token not accepted, or account missing, or account disabled | 401 | Unauthorized | Session was not accepted | `JwtFilter.java:44-72` |
| Staff of a restricted pharmacy | 401 | Unauthorized | This pharmacy is restricted. | `JwtFilter.java:75-78` |
| Authenticated principal is not an `AccountPrincipal` | 401 | Unauthorized | Sign in is required | `Current.java:12-16` |
| Pharmacy account whose verification is not `APPROVED`, and the path is not on the gate allow-list. These routes are not on that list | 403 | Forbidden | Pharmacy is not approved | `PharmacyGateFilter.java:27-34` |

Filter-written bodies are `application/problem+json` with `type`, `title`, `status`, `detail`, and `requestId` (`ProblemResponses.java:18-28`). `ApiProblem` bodies from the service set `title`, HTTP status, `detail`, and `requestId` (`ApiExceptionHandler.java:17-22`). `type` is the `ProblemDetail` default `about:blank`. The handler does not set `instance`. A missing or unreadable JSON body, and an unsupported media type, are `ErrorResponse` exceptions; the handler rethrows them (`ApiExceptionHandler.java:35-37`) and Spring MVC writes its own problem detail because `spring.mvc.problemdetails.enabled` is true (`application.yml:21-23`). The exact framework detail text is not defined in this module.

`Access.pharmacy` then decides the action. It returns false when the account is disabled, the type is not `PHARMACY`, verification is not `APPROVED`, or the account's pharmacy id differs from the target. An owner passes every key. A staff account passes only when the key is in their permission set (`Access.java:30-48`). Permission keys are `distributors:read`, `distributors:create`, `distributors:update`, `distributors:delete`, and `distributors:pay` (`DistributorRules.java:10-14`, `PharmacyPermissions.java:20-24`). `distributors:delete` is the permission to set `active` to false. There is no HTTP DELETE.

There is no idempotency key, no rate limit, and no API version prefix. Amounts are JSON integers. The module does not name a currency. Paging applies only to the payments list. Sorting is fixed in SQL. Unknown JSON fields are ignored because the body is a `JsonNode` and only named fields are read.

Text fields go through `asText()` and `trim()` (`DistributorRules.java:370-375`). A blank string becomes null for optional fields. A JSON null is treated as "field absent" (`DistributorRules.java:366-367`), so null does not clear a stored value. Sending `""` clears an optional string.

### 4.1 GET `/pharmacy/distributors`

Auth: Bearer, approved pharmacy, `distributors:read` (owner bypasses). No query parameters are bound. Extra query keys are ignored.

Request body: none.

Success `200` `DistributorViews.ListResponse`:

| Field | Type | Notes |
| --- | --- | --- |
| `distributors` | array | Every distributor for the caller's pharmacy. Empty array when there are none |
| `distributors[].id` | string | The code, `DST-001` style |
| `distributors[].name`, `phone`, `paymentTerms` | string | |
| `distributors[].contactPerson`, `email`, `gstin`, `drugLicenceNumber`, `address`, `city`, `state` | string or null | |
| `distributors[].openingBalance`, `outstanding` | int | `outstanding` uses `DistributorRules.outstanding` on `distributor_transaction` rows only |
| `distributors[].active`, `showInPurchases` | boolean | |
| `transactions` | absent | The card type has no such field. Slice test asserts that (`DistributorControllerTest.java:55-59`) |

Order is `ORDER BY CAST(SUBSTRING(code FROM 5) AS INTEGER)` (`DistributorStore.java:205-206`). For `DST-001` the suffix starts at character 5. There is no page, filter, or search parameter. The partner console filters the returned array in the browser (`model.ts` `filterDistributors`).

Errors from this method after the filter chain: `403` detail `Distributors cannot be read`. The list query is not called when that check fails (`DistributorControllerTest.java:120-124`). A database failure becomes `500` title `Unexpected error`, detail `Unexpected error` (`ApiExceptionHandler.java:34-44`).

Example:

```http
GET /pharmacy/distributors
Authorization: Bearer <access-token>
```

```json
{
  "distributors": [
    {
      "id": "DST-001",
      "name": "North Wind Wholesale",
      "contactPerson": null,
      "phone": "9000000000",
      "email": null,
      "gstin": null,
      "drugLicenceNumber": null,
      "address": null,
      "city": "Bengaluru",
      "state": "Karnataka",
      "paymentTerms": "30 days credit",
      "openingBalance": 10000,
      "outstanding": 10000,
      "active": true,
      "showInPurchases": true
    }
  ]
}
```

### 4.2 GET `/pharmacy/distributors/{code}`

Auth: same as list (`distributors:read`).

Path `code`: string, required, matched exactly to `distributor.code` for the caller's pharmacy. No format check. `dst-001` does not match `DST-001`.

Success `200` `OneResponse`: `{ "distributor": { ...card fields, "transactions": [ ... ] } }`. Each transaction:

| Field | Type | Source |
| --- | --- | --- |
| `id` | string | `distributor_transaction.code` |
| `type` | string | `purchase`, `payment`, or `return` |
| `amount` | int | |
| `reference`, `note`, `mode` | string or null | |
| `recordedAt` | string | ISO-8601 instant from `recorded_at` |

The array is every `distributor_transaction` row for that pharmacy, grouped in memory, ordered by `recorded_at`, `code` (`DistributorStore.java:219-226`). It does not use the purchase-table union that the payments list uses. `outstanding` is opening plus those rows (`DistributorService.java:170-202`).

Errors: `403` `Distributors cannot be read`. `404` title `Not found`, detail `Distributor was not found` when the code is missing in this pharmacy (`DistributorService.java:244-245`). `DistributorIT` asserts that a second pharmacy gets this 404 for `DST-001` (`DistributorIT.java:112-119`).

Example success fragment: `"outstanding": 10000` and `"transactions": []` immediately after create with opening balance 10000 and no ledger rows (`DistributorIT.java:62-69`).

### 4.3 POST `/pharmacy/distributors`

Auth: `distributors:create`. If the saved row has `active: false`, `distributors:delete` is also required (`DistributorService.java:69-77`).

Headers: `Content-Type: application/json`. Body is a JSON object.

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `name` | string | yes | trim to non-empty. A non-object body fails with the same detail | none |
| `phone` | string | yes | trim to non-empty. No length or digit check | none |
| `paymentTerms` | string | no | One of `Advance`, `On delivery`, `7 days credit`, `15 days credit`, `30 days credit`, `45 days credit`. Match is case-sensitive | `30 days credit` |
| `openingBalance` | integer | no | JSON integral number, `0` through `Integer.MAX_VALUE` | `0` |
| `active` | boolean | no | JSON boolean | `true` |
| `showInPurchases` | boolean | no | JSON boolean | `true` |
| `gstin` | string | no | Empty becomes null. Otherwise uppercased and matched to `^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$` | null |
| `drugLicenceNumber` | string | no | Trim, uppercased, empty becomes null. No pattern | null |
| `contactPerson`, `email`, `address`, `city`, `state` | string | no | Trim, empty becomes null. Email has no format check | null |

Check order: create permission, then body rules, then delete permission if inactive, then pharmacy row lock, then insert. A staff member with read and without create receives `403` before insert (`DistributorControllerTest.java:128-136`).

Success `201` `OneResponse`. `id` is allocated, not client-supplied. First code for a pharmacy is `DST-001`. The next code is one higher than the highest existing `DST-` number; gaps are left empty (`DistributorRules.java:25-43`, `DistributorRulesTest.java:15-19`). `DistributorIT` creates two firms and observes `DST-001` then `DST-002`.

Errors (`400` title `Bad request` unless noted):

| Detail | Trigger |
| --- | --- |
| Distributors cannot be created | `403`. Missing `distributors:create` |
| Distributors cannot be set inactive | `403`. `active: false` without `distributors:delete` |
| Name is required | Body not an object, or name missing or blank |
| Phone is required | Phone missing or blank |
| Payment terms are not recognised | Present and not in the allow-list, including `""` |
| Outstanding must be zero or more | `openingBalance` present and not an in-range integer. The word in the detail is Outstanding |
| Status is not recognised | `active` present and not a JSON boolean |
| Show in purchases is not recognised | `showInPurchases` present and not a JSON boolean |
| GSTIN is invalid | Non-empty value that fails the pattern |
| Pharmacy was not found | `404`. `pharmacy` row missing for the caller's id |

Example request and `201` body shape:

```json
{
  "name": "North Wind Wholesale",
  "phone": "9000000000",
  "gstin": "29AAAAA0000A1Z5",
  "openingBalance": 10000
}
```

Stored GSTIN is `29AAAAA0000A1Z5`. `paymentTerms` is `30 days credit`, `active` and `showInPurchases` are true, `outstanding` equals `openingBalance` when no transactions exist.

### 4.4 PATCH `/pharmacy/distributors/{code}`

Auth is checked inside the service after the pharmacy lock, the row lookup, and body parsing (`DistributorService.java:87-106`).

Path `code`: same exact match as GET.

Body: JSON object of any subset of the create fields. Absent fields, including JSON null, keep the stored value. Present `name` or `phone` must be non-blank. Present `paymentTerms`, `openingBalance`, `active`, `showInPurchases`, and `gstin` use the same checks as create. There is no "clear payment terms" value.

`openingBalance` may change only while that distributor has no `distributor_transaction` rows. A different integer when any row exists returns `400` `Opening balance is locked`. Sending the current integer is accepted (`DistributorRules.java:178-187`, `DistributorIT.java:102-110`). The lock looks at `distributor_transaction` only, via `lines()`, not at the purchase-table union.

Permission after a valid parse:

| Resulting change | Keys required | Failure detail |
| --- | --- | --- |
| Any change other than a transition from active to inactive, including a no-op `{}` and including setting `active` back to true | `distributors:update` | `403` Distributors cannot be updated |
| Transition `active` from true to false, and no other field is present | `distributors:delete` only | `403` Distributors cannot be set inactive |
| That transition plus any other field | both keys | update is checked first |

`prepareUpdate` sets `needsUpdate` false only for a pure deactivation (`DistributorRules.java:228-230`). `DistributorRulesTest.java:46-82` covers the flag. The slice test covers update-without-key and deactivate-without-delete (`DistributorControllerTest.java:139-157`).

A body that is not a JSON object is treated as "rewrite the current values" with `needsUpdate` true and no problem (`DistributorRules.java:154-156`). With `distributors:update`, the row is written again.

Success `200` `OneResponse`, same shape as GET one, reloaded after the update.

Errors also include `404` `Pharmacy was not found` and `404` `Distributor was not found`. Those two, and every body `400`, are produced before the update and delete permission checks. A staff member of this pharmacy who lacks `distributors:read` can therefore learn whether a code exists and whether a body is valid. Confidence High. See GAP-DISTRIBUTORS-001.

Example:

```http
PATCH /pharmacy/distributors/DST-001
Content-Type: application/json

{ "city": "Mysuru" }
```

`200` returns the full distributor. `city` is `Mysuru`. Other fields stay as stored.

### 4.5 GET `/pharmacy/distributors/{code}/payments`

Auth: `distributors:read`, checked in the service after query parsing.

Query:

| Param | Required | Rule | Default |
| --- | --- | --- | --- |
| `page` | no | Integer `>= 1`. Blank or non-integer fails | `1` |
| `size` | no | Integer `1` through `100` | `25` |
| `from` | no | ISO local date `YYYY-MM-DD` | open start |
| `to` | no | ISO local date. When both are set, `from` must not be after `to`. The same day is allowed | open end |

`PageQuery.parse` and `DayRange.parse` run in the controller before `payments()` (`DistributorController.java:60-61`). A bad page or date is `400` even when the caller lacks `distributors:read` and even when the code does not exist. Page detail is `Page is not valid` (`PageQuery.java:16-22`, slice test size `101`). Date detail is `The date range is not valid.` (`DayRange.java:13-34`).

Success `200` `PaymentList`:

| Field | Type | Meaning |
| --- | --- | --- |
| `payments` | array of transaction views | One page, `ORDER BY recorded_at, code` |
| `page`, `size` | int | Echo of the request |
| `total` | int | Count of statement rows in the date window, not just this page |
| `purchaseTotal`, `paymentTotal`, `returnTotal` | int | Sums of `amount` by type over the whole window, not just the page |

A page past the end is `200` with `payments: []` and the real `total`. The response has no `openingBalance` and no running balance.

The row set is `ledgerRows()` (`DistributorStore.java:156-192`):

1. `distributor_transaction` rows for this pharmacy and code, dated by `(recorded_at AT TIME ZONE 'Asia/Kolkata')::date`.
2. `purchase` rows for this distributor whose `invoice_date` is in the window, and for which no `distributor_transaction` exists with `type = 'purchase'` and `reference = purchase.code`. The statement id and reference are the purchase code. `note` and `mode` are null. `recordedAt` is the purchase's `recorded_at`.
3. `purchase_return` rows joined through `purchase` to this distributor, dated by the return's `recorded_at` in `Asia/Kolkata`, with the same style of `NOT EXISTS` on `type = 'return'` and `reference = return.code`.

`NOT EXISTS` ignores the date window. Once stock has posted a mirror transaction, the purchase row is dropped and only the transaction row can appear, and that row is filtered by `recorded_at`, not by `invoice_date`. Confidence High. See GAP-DISTRIBUTORS-002.

Stock posts that mirror inside the purchase transaction when `ledgerAmount >= 1`, with reference = purchase or return code, note = invoice number for a purchase and the purchase code for a return, and mode null (`StockService.java:211-212`, `StockService.java:259-260`, `StockService.java:366-376`). A payment posted here has type `payment`, a `TXN-` id, reference null, and the client's note and mode.

Errors: `403` `Distributors cannot be read`. `404` `Distributor was not found` after the read check (`DistributorService.java:41-43`).

Example:

```http
GET /pharmacy/distributors/DST-001/payments?page=1&size=25&from=2026-05-01&to=2026-05-31
```

```json
{
  "payments": [
    {
      "id": "TXN-001",
      "type": "purchase",
      "amount": 5000,
      "reference": "PUR-001",
      "note": "INV-1",
      "mode": null,
      "recordedAt": "2026-05-13T04:30:00Z"
    }
  ],
  "page": 1,
  "size": 25,
  "total": 1,
  "purchaseTotal": 5000,
  "paymentTotal": 0,
  "returnTotal": 0
}
```

The slice test uses a different amount and reference; the shape matches `DistributorControllerTest.java:77-107`.

### 4.6 POST `/pharmacy/distributors/{code}/payments`

Auth: `distributors:pay`, checked before the lock and the body rules (`DistributorService.java:109-120`).

Body:

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `amount` | integer | yes | JSON integral number, `1` through `Integer.MAX_VALUE`, and `amount <= outstanding` |
| `mode` | string | yes | After trim, exactly `cash`, `upi`, `card`, or `bank_transfer`. `UPI` fails |
| `note` | string | no | Trim, empty becomes null |

`outstanding` for this check is the same all-time transaction formula as the card, not the date-filtered statement totals (`DistributorService.java:116-118`).

Success `200` `OneResponse` (not `201`). The new row uses a pharmacy-wide `TXN-` code, type `payment`, reference null, the note and mode, and `recorded_at = Instant.now()` (`DistributorService.java:122-132`). The client cannot set the time or the id. The response `outstanding` is the previous outstanding minus `amount`.

Errors:

| Detail | Status | Trigger |
| --- | --- | --- |
| Distributors cannot be paid | 403 | Missing `distributors:pay`. Slice test uses `distributors:update` and asserts the insert is not called |
| Pharmacy was not found | 404 | Pharmacy row missing |
| Distributor was not found | 404 | Code missing in this pharmacy |
| Payment must be at least 1 | 400 | Body not an object, amount absent, not an in-range integer, or `< 1` |
| Payment is more than the outstanding | 400 | `amount > outstanding`, including when outstanding is `0` or negative |
| Payment mode is not recognised | 400 | Mode absent or not in the allow-list |

`DistributorIT` posts amount `2000` mode `upi` against outstanding `15000` and observes outstanding `13000`, and the payments list then contains the purchase and the payment (`DistributorIT.java:85-100`). `PurchaseIT` pays the exact outstanding after a real purchase and then a return takes outstanding to `-11` (`PurchaseIT.java:84-119`). A further payment would fail the cap because any amount of at least `1` is greater than a negative outstanding.

### 4.7 Public functions stock calls

These are not HTTP routes. Stock is the only production caller found outside this module.

| Function | Behavior | Evidence |
| --- | --- | --- |
| `DistributorStore.lockPharmacy` | `SELECT id FROM pharmacy WHERE id = :id FOR UPDATE`. False when the row is absent | `DistributorStore.java:72-77` |
| `DistributorStore.find` | One distributor row for `(pharmacy, code)` | `DistributorStore.java:211-216` |
| `DistributorRules.nextCode` | Next `prefix-###` code. Stock uses prefixes `PUR`, `RET`, and `TXN` | `StockService.java:193`, `:247`, `:374` |
| `DistributorStore.transactionCodes` | Every transaction code for the pharmacy, so `TXN` codes are shared by purchases, returns, and payments | `DistributorStore.java:87-91` |
| `DistributorStore.insertTransaction` | Inserts the mirror ledger row. Stock passes mode null | `StockService.java:375-376` |
| `DistributorStore.outstanding` | Pharmacy-wide SQL sum: each opening balance plus purchase amounts minus every other transaction amount | `DistributorStore.java:94-110`, consumed at `StockService.java:672` |

`DistributorRules.reject` validates a type of `purchase`, `payment`, or `return`, a minimum amount of `1`, and a payment cap. Production payment preparation calls it with type `payment` only (`DistributorRules.java:241`). No production caller passes `purchase` or `return`. Stock does not call `reject`.

## 5. Business Rules and Validations

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-DISTRIBUTORS-001 | List, detail, and the payments list require an approved pharmacy owner, or staff with `distributors:read`, acting on their own pharmacy | authorization | `DistributorService.java:33`, `:42`, `:62`; `Access.java:39-48` | `403` Distributors cannot be read |
| BR-DISTRIBUTORS-002 | Create requires `distributors:create` under the same principal rule | authorization | `DistributorService.java:70` | `403` Distributors cannot be created |
| BR-DISTRIBUTORS-003 | A field change that is not a pure deactivation requires `distributors:update`. Turning `active` back to true is an update | authorization | `DistributorRules.java:228-230`; `DistributorService.java:98-99` | `403` Distributors cannot be updated |
| BR-DISTRIBUTORS-004 | Moving `active` from true to false on create or update requires `distributors:delete`. Repeating `active: false` on an already inactive row is an update, not this rule | authorization | `DistributorService.java:75-76`, `:101-102`; `DistributorRules.java:228` | `403` Distributors cannot be set inactive |
| BR-DISTRIBUTORS-005 | Recording a payment requires `distributors:pay` | authorization | `DistributorService.java:110` | `403` Distributors cannot be paid |
| BR-DISTRIBUTORS-006 | A pharmacy that is not approved never reaches these handlers | authorization | `PharmacyGateFilter.java:27-34` | `403` Pharmacy is not approved |
| BR-DISTRIBUTORS-007 | The caller must be signed in with an accepted session | authorization | `IdentityConfiguration.java:114-122`; `JwtFilter.java:44-78`; `Current.java:12-16` | `401` as in section 4 |
| BR-DISTRIBUTORS-008 | Create, update, and pay require a `pharmacy` row, locked with `FOR UPDATE` inside the service transaction | constraint | `DistributorService.java:68`, `:78`, `:86`, `:108`, `:111`; `DistributorStore.java:72-77` | `404` Pharmacy was not found |
| BR-DISTRIBUTORS-009 | A distributor code is visible only inside the caller's pharmacy | constraint | `DistributorStore.java:211-213`; `DistributorIT.java:112-119` | `404` Distributor was not found |
| BR-DISTRIBUTORS-010 | Create requires a non-blank name and phone. Update requires them only when the field is present | validation | `DistributorRules.java:112-118`, `:157-169` | `400` Name is required or Phone is required |
| BR-DISTRIBUTORS-011 | Payment terms are the six exact strings. Create defaults a missing value to `30 days credit` | validation / default | `DistributorRules.java:16-17`, `:120-126`, `:297-305` | `400` Payment terms are not recognised |
| BR-DISTRIBUTORS-012 | Opening balance is an integer from `0` to `Integer.MAX_VALUE`. Create defaults to `0` | validation / default | `DistributorRules.java:127-129`, `:329-341`; DB check `V9__distributors.sql:18` | `400` Outstanding must be zero or more |
| BR-DISTRIBUTORS-013 | Once any `distributor_transaction` row exists, opening balance can be written only as the same integer | constraint | `DistributorRules.java:184-186`; `DistributorService.java:93-94` | `400` Opening balance is locked |
| BR-DISTRIBUTORS-014 | `active` and `showInPurchases` are JSON booleans. Create defaults both to true | validation / default | `DistributorRules.java:131-144`, `:189-204` | `400` Status is not recognised, or Show in purchases is not recognised |
| BR-DISTRIBUTORS-015 | A non-empty GSTIN must match the 15-character pattern after uppercasing. Empty is stored as null. No checksum digit check | validation | `DistributorRules.java:21`, `:308-321` | `400` GSTIN is invalid |
| BR-DISTRIBUTORS-016 | Optional text is trimmed; blank becomes null. GSTIN and drug-licence text are uppercased | default | `DistributorRules.java:316-327`, `:358-364` | Stored null or uppercased value |
| BR-DISTRIBUTORS-017 | The server assigns `DST-###` and `TXN-###`, three digits until `999`, then the full number. The next number is max + 1 | calculation | `DistributorRules.java:25-43`; `DistributorService.java:81`, `:122` | New code on the `201` or payment `200` |
| BR-DISTRIBUTORS-018 | Outstanding on the card, the detail, and the payment cap is opening plus purchase transactions, minus payment and return transactions. Other types are ignored. The total is clamped to the Java int range | calculation | `DistributorRules.java:72-92`; `DistributorService.java:117`, `:199` | Value on the response. A payment above it is rejected by BR-DISTRIBUTORS-019 |
| BR-DISTRIBUTORS-019 | A payment amount is an integer of at least `1` and at most the outstanding from BR-DISTRIBUTORS-018. Mode is one of four lowercase values. Note is optional. Time is server `Instant.now()` | validation | `DistributorRules.java:95-105`, `:233-248`; `DistributorService.java:122-132` | `400` Payment must be at least 1, Payment is more than the outstanding, or Payment mode is not recognised |
| BR-DISTRIBUTORS-020 | Outstanding may be negative. `reject` allows a return larger than the outstanding. The HTTP API never posts a return. Stock posts returns without calling `reject`. `PurchaseIT` observes outstanding `-11` | calculation | `DistributorRules.java:102-104`; `PurchaseIT.java:115-119` | Card shows the negative int. A later payment is rejected by BR-DISTRIBUTORS-019 |
| BR-DISTRIBUTORS-021 | The payments list is a statement: transactions plus purchase and return rows that have no mirror, paged, with window totals | calculation | `DistributorStore.java:115-192`; `DistributorService.java:41-58` | `200` page. See BR-DISTRIBUTORS-022 for dates |
| BR-DISTRIBUTORS-022 | Transaction and return dates use `Asia/Kolkata` civil dates of `recorded_at`. A purchase row that has no mirror uses `invoice_date`. A purchase that has a mirror is dated only by the transaction's `recorded_at` | constraint | `DistributorStore.java:161-184`; `DayRange.java:11` | Rows outside the window are omitted |
| BR-DISTRIBUTORS-023 | Page defaults are page `1` and size `25`, size at most `100`. Dates are ISO local dates and the start is not after the end | validation | `PageQuery.java:9-22`; `DayRange.java:13-18` | `400` Page is not valid, or The date range is not valid. |
| BR-DISTRIBUTORS-024 | The directory is ordered by the numeric code suffix. The statement is ordered by `recorded_at` then code. List cards omit the ledger | default | `DistributorStore.java:205`, `:120`; `DistributorViews.java:31-46` | Response order and shape |
| BR-DISTRIBUTORS-025 | Inactive firms stay on the list and can be paid. This module does not read `showInPurchases` when listing. Stock refuses a purchase when the firm is inactive or the flag is false | state | `DistributorService.java:109-133` has no `active` check; `StockService.java:186-187` | Payment `200` on an inactive firm. Purchase `400` Distributor cannot be used for purchases, from stock |
| BR-DISTRIBUTORS-026 | Create responds `201`. Payment, update, and reads respond `200`. A repeated create inserts another firm. A repeated payment inserts another payment when the cap still allows it | default | `DistributorController.java:42`, `:65-67` | Second row. No idempotency key is read |
| BR-DISTRIBUTORS-027 | Database checks match the Java allow-lists for terms, transaction type, positive transaction amount, and mode. Opening balance is `>= 0`. Transaction primary key is `(pharmacy_id, code)`, so `TXN` codes are unique per pharmacy across distributors | constraint | `V9__distributors.sql:17-44` | A violation that passes Java becomes `500` Unexpected error |
| BR-DISTRIBUTORS-028 | The pharmacy-wide outstanding used on the purchase list treats every non-purchase transaction as a subtraction | calculation | `DistributorStore.java:94-110` | Integer on `GET /pharmacy/purchases` stats, clamped by stock to the int range (`StockService.java:672-678`) |

The same allow-lists exist in Java and in the SQL checks for terms, type, and mode. They match. The opening-balance lock and the payment cap exist only in Java. The SQL outstanding used by stock matches BR-DISTRIBUTORS-018 for the three stored types, because the table check admits only those types, and it is a sum across distributors rather than one card.

## 6. Data Used and Produced

Reads:

| Source | Fields used | When |
| --- | --- | --- |
| `pharmacy` | `id` | Write paths, `FOR UPDATE` |
| `distributor` | All columns in the select at `DistributorStore.java:314-318` | List, find, code allocation |
| `distributor_transaction` | `code`, `distributor_code`, `type`, `amount`, `reference`, `note`, `mode`, `recorded_at` | Card outstanding, detail ledger, payment cap, statement |
| `purchase` | `code`, `distributor_code`, `ledger_amount`, `invoice_date`, `recorded_at` | Statement union only |
| `purchase_return` | `code`, `ledger_amount`, `recorded_at`, plus the parent purchase's distributor | Statement union only |

Writes:

| Write | Condition | Columns |
| --- | --- | --- |
| `INSERT distributor` | Create after the checks in section 4.3 | All business columns. No created-at and no actor |
| `UPDATE distributor` | Update after the checks in section 4.4, including a pure deactivation and a no-op rewrite | Same columns, keyed by `(pharmacy_id, code)` |
| `INSERT distributor_transaction` | Pay, and stock's purchase/return post | type, amount, reference, note, mode, `recorded_at`. No actor |
| Delete | No method in this module | Database `ON DELETE CASCADE` from `pharmacy` and from `distributor` (`V9__distributors.sql:2`, `:39`). Stock's `purchase` row also cascades from `distributor` (`V10__stock.sql:11`) |

Schema (`V9__distributors.sql:1-47`):

`distributor` primary key `(pharmacy_id, code)`. `pharmacy_id` references `pharmacy(id)` on delete cascade. `name`, `phone`, `payment_terms`, `opening_balance`, `active`, and `show_in_purchases` are not null. Contact, email, GSTIN, drug licence, address, city, and state are nullable text. Checks: `opening_balance >= 0`, and `payment_terms` in the six strings from BR-DISTRIBUTORS-011. No unique constraint on name, phone, GSTIN, or drug licence.

`distributor_transaction` primary key `(pharmacy_id, code)`. Foreign key `(pharmacy_id, distributor_code)` to `distributor` on delete cascade. `amount > 0`. `type` in `purchase`, `payment`, `return`. `mode` null or one of the four payment modes. Index `distributor_transaction_distributor` on `(pharmacy_id, distributor_code, recorded_at, code)`.

Transactions and consistency: `create`, `update`, and `pay` are `@Transactional` (`DistributorService.java:68`, `:86`, `:108`). The pharmacy row lock is the serialization point for `DST` and `TXN` allocation. Reads (`list`, `one`, `payments`) are not annotated `@Transactional`. The payments handler runs the page query, the count, and the sums as separate statements (`DistributorService.java:44-58`).

Events published or consumed: none.

Sensitive data: phone, email, GSTIN, drug-licence number, address, and amounts owed are stored in clear and returned to any caller who passes `distributors:read`. No encryption, masking, or field-level audit is in this module. Payment rows do not record which account wrote them.

Lineage:

1. Input is the JSON body plus the pharmacy id on the principal.
2. `DistributorRules` trims, defaults, and rejects.
3. `DistributorStore` writes `distributor` and, for a payment, `distributor_transaction`.
4. Stock separately writes `purchase` / `purchase_return` and a mirror `distributor_transaction` when the ledger amount is at least `1`.
5. Output for the card and detail is the distributor row plus `DistributorRules.outstanding` on transaction rows.
6. Output for the statement is `ledgerRows()` plus the three sums.

Outstanding formula, transaction rows only:

```java
if ("purchase".equals(line.type())) {
    total += line.amount();
} else if ("payment".equals(line.type()) || "return".equals(line.type())) {
    total -= line.amount();
}
```

`DistributorRules.java:79-83`. The running total is a `long` and is then clamped to `Integer.MAX_VALUE` or `Integer.MIN_VALUE` (`DistributorRules.java:86-92`).

## 7. Logging, Monitoring and Error Handling

This module does not create a logger and does not call a logging API. Searched the module Java sources for `Logger`, `log.`, `TODO`, and `FIXME`: no matches.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| none | Module writes no log line for create, update, pay, or read | module sources | none | Every request that completes as `ApiProblem` |
| WARN | `Rejected request` plus the request id | `ApiExceptionHandler.java:27` | request id only. The exception message is not logged | `IllegalArgumentException`. This module does not throw that type |
| ERROR | `Unhandled error` plus the request id, with the stack | `ApiExceptionHandler.java:40` | request id and the exception object | Database errors and any other exception that is not an `ErrorResponse` |

Audit logging of who changed a distributor or who recorded a payment: absent. The transaction row is the only financial record, and it has no account id.

Metrics and traces owned by this module: none. The process exposes `/actuator/health` and `/actuator/info` only (`application.yml:29-38`). Correlation is the process `RequestIdFilter`: it accepts `X-Request-Id` when the value matches `^[A-Za-z0-9._-]{1,64}$`, otherwise a random UUID, stores it on the request and MDC, and echoes it (`RequestIdFilter.java:24-27`, `RequestIds.java:8-19`). Problem bodies include `requestId`. Prod console logging switches to ECS JSON (`application-prod.yml:1-4`). The default pattern prints the MDC request id (`application.yml:25-27`).

Error handling: service methods throw `ApiProblem` and do not catch it. No retries, no fallback store, no swallowed exception. `insert` and `update` ignore the JDBC update count (`DistributorStore.java:232-263`). A unique-key failure is not mapped to `409`; it falls through to `500` Unexpected error, and the exception is logged.

Sensitive data in logs: the module does not log phone, GSTIN, or amounts. An unhandled SQL exception is logged with its stack (`ApiExceptionHandler.java:40`). Whether that text contains parameter values depends on the driver message. Severity Medium for that path. Confidence Medium, because this pass did not trigger a constraint failure.

## 8. Security Considerations

Authentication and the pharmacy-approval gate are the identity filters in section 4. Authorization is `Access.pharmacy` plus the five keys. Owners are not limited by key. The pharmacy id comes from the principal, not from the body or the path. Cross-pharmacy reads return an empty list or `404` (`DistributorIT.java:112-119`).

CSRF is disabled on the identity chain because the session policy is stateless (`IdentityConfiguration.java:93-96`). Browsers send `Authorization`, not a cookie, for these routes. CORS is process-wide and allows the Medmate production origins plus localhost (`ApiCorsConfiguration.java:16-30`). This module adds no CORS rule.

SQL uses bound parameters. `ledgerRows()` concatenates only its own static string (`DistributorStore.java:156-192`). The list `ORDER BY` is a fixed expression. Path `code` is a parameter, not interpolated.

Input: allow-lists for terms, mode, and GSTIN shape. Name, phone, email, address, and note have no length cap and phone and email have no format check. Text is taken from `asText()`, so a JSON number or boolean can become the stored name or phone when the conversion is non-empty (`DistributorRules.java:370-375`). Confidence Medium on which non-string nodes are non-empty; the code path is High.

Access-control gaps that are in the code:

- PATCH establishes existence and validates the body before it checks `distributors:update` or `distributors:delete` (GAP-DISTRIBUTORS-001).
- The controller profile and the JWT chain match, so these routes are not served by the permit-all chain. Confidence High.
- Any staff member with `distributors:read` receives phone, email, address, GSTIN, and drug-licence number. That is the directory response, not an extra leak.
- Payments can be recorded against an inactive distributor (GAP-DISTRIBUTORS-009).
- A second identical payment request is a second payment when the outstanding still covers it (GAP-DISTRIBUTORS-003). Nothing ties the row to the staff account.

Secrets: this module reads none. Local and prod datasource and JWT settings live in the app profile files and environment variables. Values are not copied into this document.

## 9. Testing and Quality

| Test | What it covers | Evidence |
| --- | --- | --- |
| `DistributorRulesTest` | Code sequence including the jump past `999`. Create defaults, GSTIN uppercasing, bad GSTIN, unknown terms. Inactive-on-create flag. Update deactivation versus a second inactive write. Outstanding math, return above outstanding, payment cap, opening-balance lock | `DistributorRulesTest.java:14-132` |
| `DistributorControllerTest` | Standalone `MockMvc`, not `@WebMvcTest`. List omits `transactions`. Payments page defaults and totals. Size `101` rejected. Read, create, update, delete, and pay permissions, and the store method is not called on `403` | `DistributorControllerTest.java:37-169` |
| `DistributorLedgerTest` | The statement SQL string contains `purchase`, the purchase mirror predicate, and `purchase_return`. It does not run SQL | `DistributorLedgerTest.java:9-16` |
| `DistributorIT` | Profile `identity-it`. Create codes and defaults, staff read cannot create, raw SQL purchase moves outstanding, payment, opening lock, second pharmacy isolation | `DistributorIT.java:55-119` |
| `PurchaseIT` | A real purchase of ledger `21` moves outstanding to `21`, a payment of `21` succeeds, a return then shows outstanding `-11` | `PurchaseIT.java:58-119` |
| `DashboardIT`, `ReportIT` | Create a distributor as setup for other modules. They do not assert distributor rules | those tests around the `/pharmacy/distributors` POST |
| `AccessTest` | The five keys are valid permission keys | `AccessTest.java:62-66` |

`DistributorDatabase` starts Testcontainers Postgres `postgres:16-alpine` when `docker info` succeeds, otherwise registers a localhost JDBC URL (`DistributorDatabase.java:12-30`). The fallback username and password are local test credentials in that file and are not copied here.

Untested critical paths:

- HTTP success for create, update, and pay in the controller slice (only the `403` paths).
- GSTIN, terms, mode, and over-payment through HTTP. Those rules are unit-tested in `DistributorRules` only.
- Create with `active: false` without `distributors:delete` through the service.
- The invoice-date versus `recorded_at` window (GAP-DISTRIBUTORS-002) against a database.
- A purchase row with no mirror transaction appearing on the statement.
- Page past the end, `from` after `to`, and a missing distributor on the payments route.
- PATCH `404` before `403` for a staff member without update permission.

Code smells: `lines()` loads every transaction for the pharmacy to answer one distributor (`DistributorService.java:205-215`). `update` authorizes after validation. `reject`'s purchase and return branches have no production caller. No `TODO` or `FIXME`. `DistributorRules.java` is 390 lines and still one type. The controller slice builds `MockMvc` by hand, so the identity filters are not in that test; `DistributorIT` is the test that sends a real bearer token.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-DISTRIBUTORS-001 | security | PATCH locks the pharmacy, loads the distributor, and parses the body before it checks `distributors:update` or `distributors:delete`. A missing code is `404`. A bad body is `400`. A valid body without the key is `403` | `DistributorService.java:87-106` | High | Staff without `distributors:read` can probe which codes exist in their own pharmacy and which bodies are valid | Check the permission keys before the lookup and the parser. Keep the pharmacy id on the principal |
| GAP-DISTRIBUTORS-002 | integrity | For a posted purchase, the statement shows the transaction row and drops the purchase row. The transaction is filtered by `recorded_at` in `Asia/Kolkata`. The `invoice_date` filter applies only when no mirror exists, and `NOT EXISTS` is not limited to the window | `DistributorStore.java:161-176` | High | A purchase invoiced in the requested month and recorded in another month is absent from that month's statement | Date the visible purchase row by one column, and apply the same window to the mirror check |
| GAP-DISTRIBUTORS-003 | resilience | Payment POST has no idempotency key. A retry inserts another `payment` row when the outstanding still covers the amount. The row stores no account id | `DistributorController.java:64-67`; `DistributorService.java:122-132`; `V9__distributors.sql:28-44` | High | A double submit pays the distributor twice. Later, nobody can see which staff member recorded it | Require a client key unique per pharmacy, and store the actor id on the transaction |
| GAP-DISTRIBUTORS-004 | integrity | Card outstanding, detail transactions, the opening-balance lock, and the payment cap use `distributor_transaction` only. The statement also unions `purchase` and `purchase_return` rows that have no mirror. Stock writes the mirror only when the ledger amount is at least `1`. Those tables allow `0` | `DistributorStore.java:219-226` and `:156-192`; `StockService.java:211-212`; `V10__stock.sql:12`, `:43` | Medium | A purchase or return that was not mirrored changes the statement and does not change what the pharmacy is allowed to pay | Drive the cap and the card from the same row set as the statement |
| GAP-DISTRIBUTORS-005 | contract | `PaymentList` has window totals and no opening balance or per-line balance. `GET /{code}` returns a full transaction list from a different row set, and the partner console does not call it. The console copies one payments page into `transactions` | `DistributorViews.java:50-57`; `distributors.api.ts:35-43`; `DistributorsPage.tsx:66-70` | Medium | A paged statement cannot show a correct running balance from the payload the console uses | Put opening balance and a running balance on the statement page, or have the console call a ledger that is complete for the window |
| GAP-DISTRIBUTORS-006 | integrity | Oversight's distributor outstanding is the sum of opening balances, plus every purchase ledger, minus every purchase return, minus payment rows, formatted as a decimal string. It is a different formula and a different type from `DistributorRules.outstanding` | `InsightRules.java:307-318`; `InsightStore.java:163-165` | Medium | The admin "Distributor outstanding" figure can diverge from the sum of the pharmacy's cards when mirror rows are missing | Read one outstanding definition. The card formula is the one the payment cap uses |
| GAP-DISTRIBUTORS-007 | validation | Phone and email are free text. No field has a maximum length. Name and phone are accepted from `asText()`, so a non-string JSON value can be stored when that conversion is non-empty | `DistributorRules.java:351-375` | Medium | Bad contact data is stored. A very large note or address is stored as `TEXT` | Require JSON strings, cap lengths, and decide a phone and email pattern |
| GAP-DISTRIBUTORS-008 | contract | A JSON body that is not an object is a successful update of the current values when the caller has `distributors:update`. Create rejects a non-object with `Name is required` | `DistributorRules.java:109-111` and `:154-156` | Medium | A client that posts an array or a scalar silently rewrites the row | Reject a non-object on update with `400` |
| GAP-DISTRIBUTORS-009 | missing | `pay` does not read `active`. An inactive distributor still accepts payments. Stock already blocks purchases for that firm | `DistributorService.java:109-133`; `StockService.java:186-187` | Medium | Payments continue after the firm was removed from the purchase list | Confirm the business rule. If inactive means closed, reject the payment |
| GAP-DISTRIBUTORS-010 | performance | Detail, update, pay, and the directory each load every `distributor_transaction` for the pharmacy and group it in memory. The directory needs only sums | `DistributorService.java:205-215`; `DistributorStore.java:219-226` | Medium | The directory and a single payment get slower as the pharmacy's ledger grows | Query one distributor, or aggregate in SQL |
| GAP-DISTRIBUTORS-011 | logging | Create, update, and pay emit no log. `ApiProblem` is not logged. The transaction table has no actor column | module sources; `ApiExceptionHandler.java:17-22`; `V9__distributors.sql:28-37` | Medium | A disputed payment has no application trace and no staff id | Log the code, type, and amount with the request id, and store the actor |
| GAP-DISTRIBUTORS-012 | naming | The opening-balance failure detail says `Outstanding must be zero or more` | `DistributorRules.java:129`, `:183` | Low | Clients show a message that names the wrong field | Use an opening-balance detail |
| GAP-DISTRIBUTORS-013 | naming | The permission key is `distributors:delete`. The only effect is `active: false`. There is no DELETE route and no store delete | `DistributorRules.java:13`; `DistributorService.java:75-76` | Low | Readers expect a delete API. The partner console already treats the key as inactivate (`model.ts:125`) | Keep the behavior and name the key for inactivate when the catalog can change |
| GAP-DISTRIBUTORS-014 | resilience | Directory order casts `SUBSTRING(code FROM 5)` to integer. A code this module did not generate fails the whole list | `DistributorStore.java:205-206` | Low | One bad row makes `GET /pharmacy/distributors` a `500` | Order by a numeric column, or skip non-numeric codes |
| GAP-DISTRIBUTORS-015 | dead code | `reject` handles `purchase`, `return`, and an unknown type. Production calls it only with `payment`. Stock posts purchases and returns without it | `DistributorRules.java:95-105`, `:241` | Low | The return-cap branch cannot protect stock, and the tests imply returns are allowed to exceed outstanding | Leave the cap on payments only, and delete or relocate the unused branches when stock is next edited |
| GAP-DISTRIBUTORS-016 | validation | GSTIN is a shape check. The checksum character is not verified | `DistributorRules.java:21`, `:308-314` | Low | A well-shaped, wrong GSTIN is stored | Add the checksum if the business treats GSTIN as verified |
| GAP-DISTRIBUTORS-017 | integrity | The payments page, the count, and the three sums are three statements with no transaction around them | `DistributorService.java:44-58` | Low | A payment committed between them can make `total` disagree with the page | Run the three reads in one transaction |
| GAP-DISTRIBUTORS-018 | errors | A primary-key collision on `DST` or `TXN` is not turned into `409`. It becomes `500` Unexpected error. Current writers hold the pharmacy row lock first, so the collision depends on a caller that allocates a code without that lock | `ApiExceptionHandler.java:34-44`; `DistributorService.java:78-82` | Low | A future caller sees a generic `500` and the SQL exception is logged | Keep the lock on every `nextCode` caller, and map unique violations to `409` |
| GAP-DISTRIBUTORS-019 | contract | `.cursor/skills/medmate-server/SKILL.md` and `medmate-server-java.mdc` say not to add Flyway. This module ships `V9__distributors.sql`, and `local` / `prod` run Flyway | `.cursor/skills/medmate-server/SKILL.md:21`; `.cursor/rules/medmate-server-java.mdc:13`; `V9__distributors.sql:1`; `application-local.yml:8-9`; `application-prod.yml:11-12` | Low | A reader who trusts the skill file will look for a different migration story | Update the skill so it matches the Flyway scripts in the feature modules |

No Critical gap. Cross-pharmacy isolation and the sign-in requirement are implemented on the profiles where the routes exist.

## 11. Open Questions for Business or Engineering

| ID | Question | Why the code cannot answer it |
| --- | --- | --- |
| OQ-DISTRIBUTORS-001 | Is the integer rupees, paise, or a rounded rupee? | This module never names a unit. The partner console prints the integer with a rupee sign (`model.ts` `inr`). `PurchaseIT` stores ledger `21` for two units at rate `10.50`. The scale decision sits in stock's ledger amount, not here |
| OQ-DISTRIBUTORS-002 | Should an inactive distributor still accept a payment? | The flag blocks new purchases in stock and does not block `pay`. Both behaviors are explicit |
| OQ-DISTRIBUTORS-003 | Must phone or GSTIN be unique inside a pharmacy? | The table has no such unique key, and create does not look for an existing firm |
| OQ-DISTRIBUTORS-004 | Should a statement filtered by date follow the purchase invoice date or the time the bill was recorded? | Posted purchases follow `recorded_at`. Unmirrored purchases follow `invoice_date` |
| OQ-DISTRIBUTORS-005 | Is a negative outstanding a credit the distributor owes the pharmacy, and should a payment against it stay forbidden? | The math allows a negative total. The payment rule rejects any amount of at least `1` when outstanding is `0` or below |
| OQ-DISTRIBUTORS-006 | Is inactivation the only way to remove a firm, given that a database delete would cascade purchases? | The API has no delete. The foreign keys cascade |
| OQ-DISTRIBUTORS-007 | Which staff actions must be attributable to an account id? | The tables store no actor, and the module writes no audit log |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Distributor | A supplier firm for one pharmacy. Identity is `(pharmacy_id, code)` |
| Code / `id` | `DST-###` on the distributor. The JSON field is `id`. The path parameter is `code` |
| `TXN-###` | A row in `distributor_transaction`. One sequence per pharmacy, shared with stock's purchase and return posts |
| Opening balance | Integer stored on the firm. Locked after the first transaction row |
| Outstanding | Opening plus purchases minus payments minus returns, on the card and the payment cap |
| Statement | `GET /{code}/payments`. Purchases, payments, and returns |
| `distributors:delete` | Permission to set `active` to false |
| `showInPurchases` | Stored and returned here. Enforced by stock when a purchase is created |
| Mirror | A `distributor_transaction` whose type is `purchase` or `return` and whose `reference` is the purchase or return code |

### Files reviewed

Module, all of `src/main` and `src/test`:

- `apps/pharmacy_server/pharmacy_server_distributors/pom.xml`
- `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/DistributorRules.java`
- `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/store/DistributorStore.java`
- `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorController.java`
- `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorService.java`
- `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorViews.java`
- `apps/pharmacy_server/pharmacy_server_distributors/src/main/resources/db/migration/V9__distributors.sql`
- `apps/pharmacy_server/pharmacy_server_distributors/src/test/java/in/medmate/pharmacy_server/distributors/DistributorRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_distributors/src/test/java/in/medmate/pharmacy_server/distributors/store/DistributorLedgerTest.java`
- `apps/pharmacy_server/pharmacy_server_distributors/src/test/java/in/medmate/pharmacy_server/distributors/web/DistributorControllerTest.java`

App tests and process config that change this module's behavior:

- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/distributors/DistributorIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/distributors/DistributorDatabase.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/stock/PurchaseIT.java` (the distributor assertions)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml` (lines 1-20; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (lines 1-15; values are environment variable names)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml` (lines 1-20; test JWT material not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/ApiCorsConfiguration.java`
- `apps/pharmacy_server/pom.xml` (parent version and module list)

Shared and identity types the handlers call:

- `pharmacy_server_shared` `ApiExceptionHandler.java`, `ApiProblem.java`, `ProblemResponses.java`, `PageQuery.java`, `DayRange.java`, `RequestIds.java`
- `pharmacy_server_identity` `Access.java`, `Current.java`, `PharmacyPermissions.java`, `JwtFilter.java`, `PharmacyGateFilter.java`, `IdentityConfiguration.java`
- `pharmacy_server_app` `ApiExceptionHandlerTest.java` (problem shape)

Callers outside the module, the portions cited above:

- `pharmacy_server_stock` `StockService.java` (cited methods), `V10__stock.sql` (purchase and purchase-return table headers)
- `pharmacy_server_reports` `ReportStore.java:40-101`
- `pharmacy_server_oversight` `InsightStore.java:163-165`, `InsightRules.java:210-318`
- `apps/partnerconsole/src/features/distributors/distributors.api.ts`, `model.ts`, `pages/DistributorsPage/DistributorsPage.tsx` (lines 1-120)
- `bruno/pharmacy-server/distributors/list-distributors.bru`, `create-distributor.bru`, `update-distributor.bru`, `list-payments.bru`, `record-payment.bru`
- `docs/modules/_module-inventory.md` (distributors rows only)
- `docs/modules/_analyst-brief.md` (section template)

`files_not_reviewed` is in the completion JSON. It includes `target/`, the rest of the prod profile file, `.secrets/pharmacy_server.env`, and the unread remainder of stock, reports, oversight, and the partner-console form components.
