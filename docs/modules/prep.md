# Module: Prep

## 1. Overview

Sales staff and platform admins keep private product worksheets. A worksheet has a name and up to 2000 rows. Rows may be saved before the batch, expiry, quantity, price, or GST is filled in. Export checks that every row is complete and that each product id exists in the medicine catalog, then downloads a CSV file.

Export reads `prep_list` and `prep_line`, calls the catalog lookup, and returns that file. `PrepService.export` does not insert, update, or delete worksheet rows, catalog rows, or stock. No other class in this module writes a stock, purchase, or batch-inventory table. After a successful export the worksheet is still there: the integration test saves the same lines again. (Confidence: High. `PrepService.java:111-134` builds the CSV response and does not call a write method.)

The module is a Maven library inside the single `pharmacy_server_app` process. Stack: Java 21, Spring Boot 3.5.6 (`apps/pharmacy_server/pom.xml:9-10`, `51-54`), JDBC through `JdbcClient` (not JPA), Flyway script `V27__prepare_inventory.sql` on the primary pharmacy database, and Jackson `JsonNode` bodies validated by the plain `PrepRules` class. Controllers, the service, and the store are beans only on profiles `local`, `prod`, and `identity-it`.

Module owner: no `CODEOWNERS` file was found. Git history for `apps/pharmacy_server/pharmacy_server_prep` is one commit, `03e8254` on 2026-11-25 by Sanskar, message "Add pharmacy_server so the pharmacy API can deploy with Garage uploads." That commit added the whole server, so it does not name a prep owner. (Confidence: High that this is the only commit; Low that it identifies an ongoing owner.)

Maturity: rules unit tests, a MockMvc slice, and one full-process export test are present. TODO, FIXME, and HACK counts in this module are zero. The path has no later commit than 2026-11-25.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound callers of the HTTP API:

- `apps/admin` calls all seven routes from `apps/admin/src/features/prep/prep.api.ts:16-64`. The sheet page downloads the CSV text in the browser (`PrepSheetPage.tsx:221-222`). The portal shows the screen to an admin account or a staff account whose subtypes include `sales` (`portalAccount.ts:42-45`).
- `bruno/pharmacy-server/prep/` exercises create, list, save lines, export, rename, and delete. It has no request for `GET /api/v1/inventory-prep/{id}`.
- `pharmacy_server_app` hosts the controller by component scan (`MedmateServerApplication.java:5-7`) and depends on the Maven module (`pharmacy_server_app/pom.xml:108-111`). It does not call `PrepService` from another Java module.
- `JwtFilter` and `PharmacyGateFilter` do not call this module. They do run on these paths. See section 8.

No Java module outside prep reads `prep_list` or `prep_line`. No scheduler, message listener, or domain event in this module was found.

Outbound:

- Primary Postgres, via the app `JdbcClient`, tables `prep_list` and `prep_line`.
- `CatalogStore.findMany` on the catalog datasource (`drugs` and `otc_fmcg`), and only from export.
- `Access.platform` in identity, for the sales/admin check.
- `ApiProblem` / `ApiExceptionHandler` in shared, for error JSON.
- `Clock` bean from `IdentityConfiguration` (`Clock.systemUTC()`, `IdentityConfiguration.java:39-41`).

No cache, queue, or third-party HTTP call exists in this module. Prep does not read environment variables. Catalog availability depends on `medmate.catalog.url`, which is configured outside this module (`CatalogConfiguration.java:16-18`).

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | `apps/admin` prep feature | HTTP JSON and CSV | Worksheets and file download | `prep.api.ts:16-64` |
| Inbound | Bruno `pharmacy-server/prep` | HTTP | Manual requests for six of the seven routes | `bruno/pharmacy-server/prep/` |
| Inbound | `pharmacy_server_app` | Component scan | Registers the controller on `local`, `prod`, `identity-it` | `MedmateServerApplication.java:5-7`, `PrepController.java:18-19` |
| Outbound | `pharmacy_server_shared` | Function | `ApiProblem` to `ProblemDetail` | `PrepService.java:235-245`, `ApiExceptionHandler.java:17-22` |
| Outbound | `pharmacy_server_identity` | Function | Admin or staff-sales check; account id as owner | `PrepAccess.java:10-15`, `Access.java:10-27` |
| Outbound | Primary Postgres | JDBC | Worksheet rows | `PrepStore.java:43-178`, `V27__prepare_inventory.sql:1-30` |
| Outbound | `pharmacy_server_catalog` | Function, separate database | Product-id existence on export | `PrepService.java:136-148`, `JdbcCatalogStore.java:280-305` |
| Outbound | Identity `account` | FK | Owner row; account delete cascades lists | `V27__prepare_inventory.sql:3`, `V1__identity.sql:1-8` |

```mermaid
flowchart LR
  admin["apps/admin prep UI"] --> api["PrepController"]
  bruno["Bruno prep folder"] --> api
  jwt["JwtFilter and PharmacyGateFilter"] --> api
  api --> svc["PrepService"]
  svc --> access["PrepAccess / Access.platform"]
  svc --> rules["PrepRules"]
  svc --> store["PrepStore"]
  store --> db["Primary Postgres prep_list and prep_line"]
  svc --> catalog["CatalogStore.findMany"]
  catalog --> medicine["Catalog Postgres drugs and otc_fmcg"]
```

## 3. What It Contains

`apps/pharmacy_server/pharmacy_server_prep/`

| File | Purpose |
| --- | --- |
| `pom.xml` | Depends on shared, identity, catalog, Spring Web, and Spring JDBC |
| `src/main/java/.../prep/PrepRules.java` | Name, line, export, CSV, and filename rules. No Spring |
| `src/main/java/.../prep/PrepAccess.java` | Allows an enabled admin, or enabled staff with subtype sales |
| `src/main/java/.../prep/store/PrepStore.java` | JDBC reads and writes for the two tables |
| `src/main/java/.../prep/web/PrepController.java` | Seven HTTP handlers |
| `src/main/java/.../prep/web/PrepService.java` | Transactions, ownership, catalog check, CSV response |
| `src/main/java/.../prep/web/PrepViews.java` | Response records |
| `src/main/resources/db/migration/V27__prepare_inventory.sql` | Tables, unique keys, checks, index |
| `src/test/java/.../prep/PrepRulesTest.java` | Rule tests |
| `src/test/java/.../prep/web/PrepControllerTest.java` | Slice tests for auth, ownership, and duplicate name |

App tests outside the module, read because they drive this API:

| File | Purpose |
| --- | --- |
| `pharmacy_server_app/src/test/java/.../prep/PrepExportIT.java` | Boot test of draft save, catalog miss, CSV download, and a second save |
| `pharmacy_server_app/src/test/java/.../prep/PrepDatabase.java` | Testcontainers or local Postgres for that IT |

| Class | Responsibility | Evidence |
| --- | --- | --- |
| `PrepController` | Maps the seven routes, unwraps `AccountPrincipal`, returns the service result | `PrepController.java:28-68` |
| `PrepService` | Auth, rules, store, catalog, HTTP errors, CSV entity | `PrepService.java:42-169` |
| `PrepStore` | SQL for insert, list, find, rename, replace, delete | `PrepStore.java:43-179` |
| `PrepRules` | Parsing and CSV formatting | `PrepRules.java:59-150` |
| `PrepAccess` | One boolean for every route | `PrepAccess.java:10-15` |
| `PrepViews` | JSON response shapes | `PrepViews.java:12-32` |

Configuration this module reads: none. No `@Value`, no feature flag, no `@Scheduled`, no `@EventListener`, no message consumer. Profile gate on the three Spring types: `@Profile({"local", "prod", "identity-it"})` at `PrepController.java:19`, `PrepService.java:29`, `PrepStore.java:18`.

`created_at` is written and never returned. The public clock is the identity `Clock` bean. Tests pass `Clock.fixed` (`PrepControllerTest.java:49`).

## 4. Interfaces: Requests and Responses

The route appendix in `docs/modules/_module-inventory.md` lists these seven handlers and no others. Re-reading `PrepController` found the same seven and no extra route.

Beans exist only on `local`, `prod`, and `identity-it`. On any other profile the controller is not registered. `OpenSecurityConfig` (`@Profile("!local & !prod & !identity-it")`, `OpenSecurityConfig.java:12-20`) does not serve this API.

Shared request rules:

- Header `Authorization: Bearer <jwt>` is how `JwtFilter` loads a principal (`JwtFilter.java:38-80`). The security matcher permits these paths without a token (`IdentityConfiguration.java:109-113`). A missing token still reaches the controller and is rejected there.
- Header `X-Request-Id` is optional. `RequestIdFilter` keeps values matching `^[A-Za-z0-9._-]{1,64}$` and otherwise generates a UUID (`RequestIds.java:8-19`, `RequestIdFilter.java:24-26`). The response echoes the header. Problem JSON includes `requestId`.
- Path `{id}` is a UUID. A non-UUID is not handled by `PrepService`.
- No query parameters exist on any route.
- JSON bodies are `JsonNode`. Unknown fields are ignored. There is no Bean Validation annotation.
- Paging, sorting parameters, filtering parameters, idempotency keys, and rate limits: not found in this module. Versioning is the `/api/v1` prefix only.
- List order is fixed: `updated_at DESC, id DESC` (`PrepStore.java:91`). Line order is `position` ascending (`PrepStore.java:138`).

Shared success JSON uses the record names in `PrepViews.java:12-32`. `updatedAt` is an `Instant`. This app does not set a Jackson date format (`application.yml` has no `spring.jackson` block). Spring Boot's default writes an ISO-8601 string. (Confidence: High for the Java type; Medium for the wire token, because no prep test asserts the timestamp text.) `rate` and `mrp` are `BigDecimal` values already scaled to 2 places. Null line fields are present in JSON: the export IT reads `batchNo` as JSON null (`PrepExportIT.java:83-84`).

Shared error JSON for `ApiProblem`: `ApiExceptionHandler` sets `title`, HTTP status, `detail`, and `requestId` (`ApiExceptionHandler.java:17-22`). `spring.mvc.problemdetails.enabled` is true (`application.yml:21-23`). The handler does not set `instance`. Spring's default problem `type` is `about:blank`; the shared handler test does not assert `type` (`ApiExceptionHandlerTest.java:27-32`). (Confidence: High for title, status, detail, requestId; Medium for `type`.) Content type for those bodies is the problem-details media type.

`ApiExceptionHandler.unexpected` rethrows any `ErrorResponse` (`ApiExceptionHandler.java:35-37`). Malformed JSON, a missing body, an unsupported media type, and a bad UUID therefore use Spring MVC's default problem response, not `PrepService.problem`. Exact default detail text: not asserted in this module. (Confidence: High that prep does not map them; Medium on the default sentence.)

Titles thrown by this module (`PrepService.java:235-245`):

| Status | Title | Detail source |
| --- | --- | --- |
| 400 | Bad request | The rule message |
| 403 | Forbidden | `This action is not allowed.` |
| 404 | Not found | `List was not found` |
| 409 | Conflict | `List name already exists` |
| 503 | Service unavailable | `Medicine catalog is unavailable` |
| 500 | Unexpected error | Any other exception that is not an `ErrorResponse`. Detail is `Unexpected error` (`ApiExceptionHandler.java:36-42`) |

Filter responses that happen before the controller, from `ProblemResponses.write` (`ProblemResponses.java:18-28`), content type `application/problem+json`, fields `type`, `title`, `status`, `detail`, `requestId`:

| Status | When | Detail |
| --- | --- | --- |
| 401 | Bearer token does not parse, the account is missing, or the account is disabled | `Session was not accepted` (`JwtFilter.java:51-53`, `65-72`) |
| 401 | Staff of a restricted pharmacy | `This pharmacy is restricted.` (`JwtFilter.java:75-78`) |

### 4.1 Create list

- `POST /api/v1/inventory-prep`
- Auth: BR-PREP-001. Enabled admin, or enabled staff with subtype `sales`.
- Body: JSON object. Field `name`, string, required, trimmed, length 1 to 80. No default. Other fields ignored.
- Success: `201`. Body `PrepViews.Created`: `list.id` UUID, `list.name` string, `list.lineCount` number `0`, `list.updatedAt` timestamp. `created_at` is stored and not returned.
- Paging: none.
- Idempotency: none. A second create with the same name, ignoring case, is `409`. A different name creates another row and another UUID.
- Errors:
  - `400` `Name is required` when the body is not an object, `name` is missing, null, non-text, or blank after trim.
  - `400` `Name is too long` when the trimmed name is longer than 80.
  - `401` from `JwtFilter`, as in the shared filter table.
  - `403` `This action is not allowed.`
  - `409` `List name already exists` when this owner already has that `name_key`, including the unique-index race (`PrepService.java:49-56`).
  - Spring `ErrorResponse` for a missing body, malformed JSON, or a non-JSON content type.
  - `500` for any other failure.
- Example request: `{"name":"City opening"}`.
- Example `201` body:

```json
{
  "list": {
    "id": "00000000-0000-4000-8000-0000000000c1",
    "name": "City opening",
    "lineCount": 0,
    "updatedAt": "2026-11-15T08:00:00Z"
  }
}
```

- Example `409` body: `{"title":"Conflict","status":409,"detail":"List name already exists","requestId":"req-example-001"}`.

### 4.2 List worksheets

- `GET /api/v1/inventory-prep`
- Auth: BR-PREP-001.
- No body and no query parameters. The caller sees only rows whose `owner_account_id` equals their account id.
- Success: `200`. Body `{"lists":[Summary,...]}`. Each summary is `id`, `name`, `lineCount`, `updatedAt`. An owner with no rows gets `{"lists":[]}`.
- Paging: none. Every list for that owner is returned, newest `updated_at` first, then `id` descending.
- Errors: `401` filter cases; `403` as above; `500` if the query fails. This route does not return 404 or 409.
- Example `200`:

```json
{
  "lists": [
    {
      "id": "00000000-0000-4000-8000-0000000000c1",
      "name": "City opening",
      "lineCount": 1,
      "updatedAt": "2026-11-15T08:00:00Z"
    }
  ]
}
```

### 4.3 Read one worksheet

- `GET /api/v1/inventory-prep/{id}`
- Auth: BR-PREP-001, then ownership.
- Path `id`: UUID, required. No body. No query.
- Success: `200`. Body `{"list": Detail}`. Detail is `id`, `name`, `updatedAt`, `lines`. There is no `lineCount` on this shape. Each line is `position` (int, from 1), `productId`, `productName`, `batchNo` (null when stored blank), `expiry`, `qty`, `free`, `rate`, `mrp`, `gst`. Nulls stay null.
- Paging: none. All lines are returned in `position` order.
- Errors:
  - `400` Spring type mismatch when `{id}` is not a UUID.
  - `401` filter cases.
  - `403` as above.
  - `404` `List was not found` when the id is absent or the owner is another account (`PrepService.java:171-174`, `227-228`). The two cases share one detail.
  - `500` otherwise.
- Example `200`:

```json
{
  "list": {
    "id": "00000000-0000-4000-8000-0000000000c1",
    "name": "City opening",
    "updatedAt": "2026-11-15T08:00:00Z",
    "lines": [
      {
        "position": 1,
        "productId": "DR100",
        "productName": "Crocin, 500 mg",
        "batchNo": null,
        "expiry": null,
        "qty": null,
        "free": null,
        "rate": null,
        "mrp": null,
        "gst": null
      }
    ]
  }
}
```

### 4.4 Rename

- `PATCH /api/v1/inventory-prep/{id}`
- Auth and ownership as on read.
- Path `id`: UUID. Body: JSON object with `name`, same constraints as create. Line fields in the body are ignored. This route does not change rows.
- Success: `200`, not 201. Body is the same `Created` summary as create, and `lineCount` is the current row count (`PrepService.java:84-86`).
- Paging: none.
- Repeating the same name for the same list succeeds, because the current id is excluded (`PrepStore.java:72-79`).
- Errors: create's name errors, plus `404` when the id is missing or owned by someone else, plus `409` when another of this owner's lists already has that name, plus a bad UUID. `500` if the row disappears between the ownership read and the update: `rename` ends in `orElseThrow()` with no `ApiProblem` (`PrepStore.java:129`).
- Example request: `{"name":"City opening stock"}`.
- Example `200`: the create summary shape with the new name and the stored line count.

### 4.5 Replace lines

- `PUT /api/v1/inventory-prep/{id}/lines`
- Auth and ownership as on read.
- Path `id`: UUID. Body: JSON object. Field `lines`, array, required. Maximum 2000 elements. An empty array is valid and deletes every stored row.
- Each element is an object. Fields:

| Field | Type accepted | Required on save | Constraints | Stored |
| --- | --- | --- | --- | --- |
| `productId` | Text | Yes | Trimmed, 1 to 80 characters | `product_id` |
| `productName` | Text | Yes | Trimmed, 1 to 300 characters | `product_name` |
| `batchNo` | Text, or omitted, null, or blank | No | Trimmed, at most 40 characters. Non-text is rejected | `batch_no`, blank becomes `""` |
| `expiry` | Text, or omitted, null, or blank | No | `YYYY-MM`, and that month must exist | `expiry`, or null |
| `qty` | Number or text, or omitted, null, or blank | No | Whole number, 0 through 2147483647 | `qty`, or null |
| `free` | Same as `qty` | No | Same as `qty` | `free_qty`, or null |
| `rate` | Number or text, or omitted, null, or blank | No | `>= 0`, at most 2 decimal places, then scale 2 half-up | `rate`, or null |
| `mrp` | Same as `rate` | No | Same as `rate` | `mrp`, or null |
| `gst` | Number or text, or omitted, null, or blank | No | 0, 5, 12, or 18 | `gst`, or null |

- `position` in the body is ignored. The server assigns 1..n in array order.
- The same `productId` and batch, after trim, cannot appear twice. Comparison is case-sensitive. The message is not prefixed with a row number.
- Success: `200` and the read-one detail, after the replace.
- Paging: none.
- Sending the same body again replaces the rows again and moves `updated_at`. There is no idempotency key.
- Errors, first failure only:
  - `400` `Lines are not valid`
  - `400` `A list can hold 2000 rows` when `lines.length` is greater than 2000
  - `400` `Row <n>: Product is required` (also used when `productId` is too long)
  - `400` `Row <n>: Product name is required` (also used when `productName` is too long)
  - `400` `Row <n>: Batch number is not valid`
  - `400` `Row <n>: Expiry is not valid`
  - `400` `Row <n>: Quantity must be a whole number`
  - `400` `Row <n>: Rate is not valid`
  - `400` `Row <n>: MRP is not valid`
  - `400` `Row <n>: GST percent is not recognised`
  - `400` `This product and batch is already on the list`
  - `401`, `403`, `404` as on read
  - Spring body and UUID errors as shared
  - `500` when a value passes `PrepRules` and still fails the database, including a `NUMERIC(12,2)` overflow. That exception is not caught.
- Catalog is not consulted on this route. An unknown product id is saved. (Confidence: High.)
- Example draft body: `{"lines":[{"productId":"DR100","productName":"Crocin, 500 mg"}]}`.
- Example `200` is the read-one example above.

### 4.6 Delete

- `DELETE /api/v1/inventory-prep/{id}`
- Auth and ownership as on read.
- Path `id`: UUID. No body.
- Success: `204` and an empty body (`PrepController.java:53-56`). Line rows are removed by the foreign key (`V27__prepare_inventory.sql:14`).
- Paging: none.
- A second delete of the same id is `404`, not `204`.
- Errors: `400` bad UUID, `401` filter cases, `403`, `404` `List was not found`, `500` if the delete fails.
- Example: `DELETE /api/v1/inventory-prep/00000000-0000-4000-8000-0000000000c1` with a sales or admin bearer token, response `204`.

### 4.7 Export

- `POST /api/v1/inventory-prep/{id}/export`
- Auth and ownership as on read.
- Path `id`: UUID. No body. Bruno sends `Accept: text/csv, application/problem+json` (`export-list.bru:14`). The controller does not branch on `Accept`; it sets the success content type itself.
- Success: `200`. Content type `text/csv;charset=UTF-8` (`PrepService.java:124-126`). `Content-Disposition` is an attachment whose filename comes from `PrepRules.fileName`. For the name `City opening` the filename is `city-opening.csv` (`PrepRulesTest.java:75`). Body is CSV text, UTF-8, header row plus one row per line:

```text
product_id,product_name,batch_no,expiry,qty,free,rate,mrp,gst
DR100,"Crocin, 500 mg",B1,2027-01,10,0,12.50,25.00,12
```

That body is the export IT's expected file (`PrepExportIT.java:120-125`). `rate` and `mrp` are plain decimal strings at scale 2, half-up (`PrepRules.java:131-133`). Cells that contain a comma, quote, CR, or LF are quoted, and quotes are doubled (`PrepRules.java:338-345`). The method returns that string. It does not call `PrepStore` write methods, catalog create or update, or any stock repository. (Confidence: High.)

- Paging: none.
- Repeating export is safe in the sense that it writes nothing. It is not an idempotency-key API. A concurrent line replace can change what the file contains; the response does not say so.
- The admin UI names the download with its own `fileName` (`model.ts:72-79`, `PrepSheetPage.tsx:221-222`). It does not read `Content-Disposition`. For an ASCII name the slug rules match: lower case, non-alphanumeric runs become hyphens, trim hyphens, cut at 60. (Confidence: High for the two functions; they were compared, not executed against each other.)
- Errors, and nothing is written on these paths:
  - `400` `Add at least one row` when the worksheet has no lines (`PrepRules.java:103-105`).
  - `400` `Row <n>: Batch number is required` when the stored batch is null or empty.
  - `400` `Row <n>: Expiry is not valid` when expiry is null.
  - `400` `Row <n>: Quantity must be a whole number` when `qty` or `free` is null.
  - `400` `Row <n>: Add at least one unit` when both are zero.
  - `400` `Row <n>: Rate is not valid`, `Row <n>: MRP is not valid`, or `Row <n>: GST percent is not recognised` when that stored value is null.
  - `400` `Row <n>: Product was not found` when the id is in neither `drugs` nor `otc_fmcg`.
  - `400` `Row <n>: Product id is ambiguous` when the id is in both tables.
  - `503` `Medicine catalog is unavailable` when the catalog bean is missing (`medmate.catalog.url` unset, so `CatalogConfiguration` does not load) or `findMany` throws `DataAccessException` (`PrepService.java:136-147`).
  - `401`, `403`, `404`, bad UUID, and `500` as on read.
- Example: `POST /api/v1/inventory-prep/{id}/export` with an empty body. Incomplete first row returns `400` and `{"title":"Bad request","status":400,"detail":"Row 1: Batch number is required","requestId":"req-example-001"}`.

## 5. Business Rules and Validations

Draft save and export enforce different completeness rules on purpose. `PrepRulesTest` and `PrepExportIT` both save a row with no batch, then require the batch at export. The database allows the nulls that export rejects (`V27__prepare_inventory.sql:19-24`). That split matches across the rule class, the store, and the IT.

The duplicate-name check and the unique index match: both use the lower-cased `name_key`. The GST set `0, 5, 12, 18` matches the SQL check. Non-negative `qty` and `free` match the SQL checks. Product-id plus batch uniqueness matches the SQL unique constraint. Text length limits are enforced only in `PrepRules`, not in SQL.

Disabled accounts are denied in two places that do not return the same status. `JwtFilter` returns `401` before the controller (`JwtFilter.java:65-72`). `PrepAccess` would return `403` if a disabled principal were already on the request. The slice test expects `403` because it sets the principal directly and does not run the filter (`PrepControllerTest.java:61-62`).

| ID | Rule | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-PREP-001 | Every route allows an enabled admin, or enabled staff whose subtypes include `sales`. Pharmacy, customer, rider, and other staff subtypes are denied. | authorization | `PrepAccess.java:10-15`, `Access.java:10-27`, `PrepService.java:221-224` | `403` `This action is not allowed.` |
| BR-PREP-002 | A request with no `AccountPrincipal` is denied. The security matcher still permits the path with no token. | authorization | `IdentityConfiguration.java:109-113`, `JwtFilter.java:38-41`, `PrepController.java:64-68` | `403` with the same detail. No database call (`PrepControllerTest.java:63`). |
| BR-PREP-003 | A bearer token that is invalid, unknown, or belongs to a disabled account is rejected before the controller. | authorization | `JwtFilter.java:43-72` | `401` `Session was not accepted` |
| BR-PREP-004 | Read, rename, replace, delete, and export load the row and keep it only when `owner_account_id` equals the caller. Missing and other-owner share one response. | authorization | `PrepService.java:171-174` | `404` `List was not found` |
| BR-PREP-005 | Create and rename take a JSON object with a textual `name`. The value is trimmed. Empty is rejected. Length above 80 is rejected. | validation | `PrepRules.java:59-74` | `400` `Name is required` or `Name is too long` |
| BR-PREP-006 | One owner cannot have two names that match under `Locale.ROOT` lower case. Rename excludes the current id. The unique index is the race backstop. | constraint | `PrepRules.java:77-78`, `PrepStore.java:59-80`, `V27__prepare_inventory.sql:8`, `PrepService.java:49-56` and `81-88` | `409` `List name already exists` |
| BR-PREP-007 | Replace requires a JSON object whose `lines` value is an array. | validation | `PrepRules.java:81-86` | `400` `Lines are not valid` |
| BR-PREP-008 | A worksheet holds at most 2000 rows. 2000 is accepted. | validation | `PrepRules.java:17`, `89-90` | `400` `A list can hold 2000 rows` |
| BR-PREP-009 | Each saved row needs a trimmed textual product id of 1 to 80 characters and a trimmed textual product name of 1 to 300 characters. Too long uses the missing-value message. | validation | `PrepRules.java:161-167`, `238-246` | `400` `Row <n>: Product is required` or `Row <n>: Product name is required` |
| BR-PREP-010 | On save, batch may be blank. Blank is stored as an empty string. Non-text or longer than 40 characters is rejected. Reads map the empty string back to JSON null. | validation | `PrepRules.java:249-260`, `PrepStore.java:161`, `PrepService.java:207` | `400` `Row <n>: Batch number is not valid` |
| BR-PREP-011 | On save, expiry may be blank. If present it must match `YYYY-MM` and parse as that month's first day. Past and future months are both accepted. | validation | `PrepRules.java:29`, `263-279` | `400` `Row <n>: Expiry is not valid` |
| BR-PREP-012 | On save, `qty` and `free` may be blank. If present, each must be a whole number from 0 through `Integer.MAX_VALUE`. The database repeats `>= 0`. | validation | `PrepRules.java:282-299`, `V27__prepare_inventory.sql:27-28` | `400` `Row <n>: Quantity must be a whole number` |
| BR-PREP-013 | On save, `rate` and `mrp` may be blank. If present, each must be `>= 0` with at most 2 decimal places, then stored at scale 2, half-up. Zero is allowed. There is no Java upper bound. Columns are `NUMERIC(12,2)`. | validation | `PrepRules.java:302-317`, `V27__prepare_inventory.sql:22-23` | `400` with the rate or MRP message. A value the column cannot store becomes `500`. |
| BR-PREP-014 | On save, GST may be blank. If present it must be 0, 5, 12, or 18. The database check is the same set. | validation / constraint | `PrepRules.java:30`, `320-328`, `V27__prepare_inventory.sql:29` | `400` `Row <n>: GST percent is not recognised` |
| BR-PREP-015 | One worksheet cannot contain the same product id and batch twice. The check is case-sensitive after trim. The database unique key matches. The message has no row number. | constraint | `PrepRules.java:197-198`, `V27__prepare_inventory.sql:26` | `400` `This product and batch is already on the list` |
| BR-PREP-016 | PUT deletes every existing line, inserts the new array in order with positions starting at 1, and sets `updated_at`. An empty array clears the sheet. | state transition | `PrepStore.java:145-174`, `PrepService.java:92-101` | `200` with the new detail. A failure inside the transaction rolls back. |
| BR-PREP-017 | Export requires at least one row. | validation | `PrepRules.java:103-105` | `400` `Add at least one row` |
| BR-PREP-018 | Export requires a non-empty batch, an expiry, both quantities, and at least one of `qty` or `free` greater than zero, plus rate, MRP, and GST. | validation | `PrepRules.java:213-235`, `PrepService.java:115-117` | `400` `Row <n>:` plus the field message. No write. |
| BR-PREP-019 | Export requires each product id to be in exactly one of `drugs` and `otc_fmcg`. Match is the stored id, case-sensitive. Catalog name, MRP, and GST are not copied onto the row. The first bad row stops the scan. | validation | `PrepService.java:136-168`, `JdbcCatalogStore.java:280-305`, `391-404`, `464-475` | `400` `Row <n>: Product was not found` or `Row <n>: Product id is ambiguous` |
| BR-PREP-020 | Export fails closed when the catalog bean is absent or the catalog query throws `DataAccessException`. | constraint | `PrepService.java:136-147`, `CatalogConfiguration.java:16-18` | `503` `Medicine catalog is unavailable`. The cause is discarded. |
| BR-PREP-021 | A successful export formats CSV in memory and returns it. It does not write the worksheet, the catalog, or stock. | calculation | `PrepService.java:111-134`, `PrepRules.java:116-138` | `200` `text/csv` attachment |
| BR-PREP-022 | The filename is a lower-case slug of the list name. Characters outside `a-z` and `0-9` become hyphens. Leading and trailing hyphens are removed. The slug is cut at 60. An empty slug becomes `inventory.csv`. | default | `PrepRules.java:141-150` | `Content-Disposition` attachment filename |
| BR-PREP-023 | Delete removes the list. Lines cascade. Deleting the owning account cascades its lists. | state transition | `PrepStore.java:177-178`, `V27__prepare_inventory.sql:3`, `V27__prepare_inventory.sql:14` | `204` |
| BR-PREP-024 | List returns every worksheet for the caller. Order is `updated_at DESC, id DESC`. There is no page or filter argument. | default | `PrepStore.java:83-95` | `200` with the full array |
| BR-PREP-025 | Insert sets `created_at` and `updated_at` to the same instant. Rename and replace lines move `updated_at` only. The API returns `updatedAt` only. | default | `PrepStore.java:43-56`, `117-128`, `171-174` | Response field `updatedAt` |
| BR-PREP-026 | The pharmacy gate lets an unapproved pharmacy account through this path. `PrepAccess` still denies every pharmacy account. | authorization | `PharmacyGateFilter.java:27-33`, `51-52`, `Access.java:14-18` | `403` `This action is not allowed.` The gate text `Pharmacy is not approved` is not used. |
| BR-PREP-027 | Create, replace, rename, and export return the first problem only. | validation | `PrepRules.java:94-98`, `107-111`, `PrepService.java:157-166` | One `detail` string |

## 6. Data Used and Produced

Reads:

| Source | Fields used | When |
| --- | --- | --- |
| `prep_list` | `id`, `owner_account_id`, `name`, `name_key`, `updated_at`, and `COUNT` of lines | List, find, rename, name check |
| `prep_line` | `position`, `product_id`, `product_name`, `batch_no`, `expiry`, `qty`, `free_qty`, `rate`, `mrp`, `gst` | Read, export, line count |
| `drugs` | `product_id` for membership. `findDrugs` also loads the drug graph | Export only |
| `otc_fmcg` | `product_id` for membership. `findFmcg` also loads the FMCG graph | Export only |
| `account` | Not selected. The FK uses `account.id` | Insert, via the owner id on the principal |
| Clock | `Instant` | Insert, rename, replace |

`created_at` is written on insert and never read back (`PrepStore.java:47-48`, header mapper `198-203`).

Writes:

| Action | Tables | Condition |
| --- | --- | --- |
| Create | Insert `prep_list` | Name accepted and not taken |
| Rename | Update `name`, `name_key`, `updated_at` | Caller owns the row and the new name is free |
| Replace | Delete all `prep_line` for the list, insert the new rows, update `prep_list.updated_at` | Caller owns the row and the array parses |
| Delete | Delete `prep_list` | Caller owns the row. Lines cascade |
| Export | No write | File response only |
| Account delete | Cascades `prep_list`, which cascades `prep_line` | Database FK, not a prep endpoint |

Models (`V27__prepare_inventory.sql:1-30`):

- `prep_list`: `id` UUID primary key; `owner_account_id` UUID not null references `account(id)` on delete cascade; `name` text not null; `name_key` text not null; `created_at` and `updated_at` `timestamptz` not null. Unique `(owner_account_id, name_key)`. Index `prep_list_owner_updated` on `(owner_account_id, updated_at DESC, id DESC)`, which matches the list query.
- `prep_line`: `list_id` UUID not null references `prep_list(id)` on delete cascade; `position` integer not null; product id and name text not null; `batch_no` text not null; `expiry` text null; `qty` and `free_qty` integer null; `rate` and `mrp` `numeric(12,2)` null; `gst` smallint null. Primary key `(list_id, position)`. Unique `(list_id, product_id, batch_no)`. Checks: quantities null or `>= 0`; GST null or in `(0, 5, 12, 18)`.
- There is no foreign key from `product_id` to the catalog. The catalog lives in another database (`CatalogConfiguration.java:22-48`, comment on `V1__medicine_catalog.sql:1`). The same `product_id` can exist in both `drugs` and `otc_fmcg` because each table has its own primary key (`V1__medicine_catalog.sql:5-6` and `102-103`). That is why the ambiguous-id branch can run.

JSON `free` is column `free_qty`. JSON `batchNo` null is column `""`.

Transactions: `create`, `rename`, `replace`, and `delete` are `@Transactional` (`PrepService.java:42`, `73`, `92`, `104`). No isolation, timeout, or rollback rule is set, so a runtime exception rolls back. `DuplicateKeyException` on create and rename is caught and rethrown as `ApiProblem`, which still leaves the method as a runtime failure, so the transaction rolls back. `list`, `read`, and `export` have no transaction annotation. Replace holds one primary-database transaction around the delete, the per-row inserts, and the timestamp update. There is no `SELECT FOR UPDATE` and no version column.

Export's catalog read uses the catalog datasource, not the primary transaction manager. A product can be removed from the catalog after it was saved; the next export then returns `Product was not found` and leaves the worksheet in place.

Events published or consumed: none.

Sensitive data: rows hold commercial product names, batch numbers, expiry months, quantities, rate, MRP, and GST, plus the owner account UUID. This module does not read or store phone numbers, patient data, passwords, or tokens. The owner UUID is not in the JSON response.

Lineage: JSON name and lines, plus the caller account id and the clock, go through `PrepRules` into `prep_list` and `prep_line`. Reads map those rows back to `PrepViews`. Export maps stored lines to CSV after a catalog id check. Catalog display fields are not part of the output. Stock tables are not part of the lineage.

## 7. Logging, Monitoring and Error Handling

This module has no logger, no `log` call, and no audit record of create, change, delete, or export. (Confidence: High. Searched the module for a logger and found none.)

The app logger pattern includes `requestId` from MDC (`application.yml:25-27`, `RequestIdFilter.java:19-28`). Prep never writes a log line, so that field is unused by this module. Prod consoles use ECS (`application-prod.yml:1-4`). That format is process-wide, not a prep event.

| Level | Message / event | Location | Context logged | Trigger |
| --- | --- | --- | --- | --- |
| None | Prep create, rename, replace, delete, export, and denial | This module | Nothing | These paths do not log |
| Warn | `Rejected request` plus the request id | `ApiExceptionHandler.java:26-27` | Request id only. The exception message is not in this log line | An `IllegalArgumentException`. Prep does not throw that type |
| Error | `Unhandled error` plus the request id, with the exception | `ApiExceptionHandler.java:39-40` | Request id and the stack, which can include a SQL exception message | A non-`ErrorResponse` exception, including numeric overflow and `orElseThrow` on rename |
| None | Catalog `DataAccessException` | `PrepService.java:146-147` | Cause dropped. Not passed into `ApiProblem` | Catalog query failure during export. Response is `503` |

`ApiProblem` responses are not logged by the handler (`ApiExceptionHandler.java:17-22`). A normal `400`, `403`, `404`, `409`, or `503` from prep leaves no log line in this code.

Metrics, traces, and prep-specific meters: not found in this module. The process exposes actuator `health` and `info` (`application.yml:29-33`). That is not a prep metric.

Error handling:

- Expected rule failures throw `ApiProblem`. One handler maps them to `ProblemDetail`.
- `DuplicateKeyException` on create and rename becomes `409`. Other data-access exceptions on those writes are not caught.
- Catalog `DataAccessException` becomes `503` and is swallowed.
- `rename` uses `orElseThrow()` with no message if the row vanished (`PrepStore.java:129`). That is a `500`.
- There is no retry and no fallback file. Export either returns the CSV or an error.
- Filter `401` bodies are written by `ProblemResponses` and do not include the token.

Sensitive data in logs: prep does not log bodies. An unexpected database exception logged by the shared handler can include the SQL text Spring puts on the exception. Severity: Low. The HTTP `500` body stays `Unexpected error` and does not include that text (`ApiExceptionHandler.java:41`, covered for a different exception by `ApiExceptionHandlerTest.java:36-41`).

## 8. Security Considerations

Authentication on `local`, `prod`, and `identity-it` is the identity filter chain, not `OpenSecurityConfig`.

- CSRF is disabled and the session policy is stateless (`IdentityConfiguration.java:93-96`).
- `/api/v1/inventory-prep` and `/api/v1/inventory-prep/**` are `permitAll` (`IdentityConfiguration.java:109-113`).
- A missing `Authorization` header is passed through (`JwtFilter.java:38-41`) and then rejected with `403` by `PrepAccess`. It is not the chain's `401` `Sign in is required`, because that entry point runs for routes that require authentication.
- A bad, unknown, or disabled bearer token is `401` and the controller is not called.
- An enabled admin passes `Access.platform` for every module key (`Access.java:14-15`). An enabled staff account passes only when `subtypes` contains `SALES` (`Access.java:23`). Disabled is false for both (`Access.java:11-12`).
- The admin UI's `canPrepareInventory` checks account type `admin` or subtype `sales` and does not check a disabled flag (`portalAccount.ts:42-45`). The server rejects a disabled token in `JwtFilter` before that matters for a live session.

Authorization after the principal is loaded:

- Every handler calls `require` before store access.
- Ownership is the account id. An admin does not see another account's worksheets. A sales user does not see another sales user's worksheets. The response is `404`, so the handler does not reveal that the other row exists.
- Pharmacy accounts are denied even when the pharmacy gate skips its approval check for this path (`PharmacyGateFilter.java:51-52`, `PrepAccess.java:14`).

Input and injection:

- SQL uses bound parameters (`PrepStore` passes `:id`, `:name`, `:nameKey`, and the line fields). Table names are fixed in the source.
- Names and product text are stored and returned as data. They are not evaluated as SQL or as a script.
- CSV quoting covers comma, quote, and line breaks only (`PrepRules.java:342-344`). A cell that starts with `=`, `+`, `-`, or `@` is written as-is when it has none of those four characters. The person who typed the cell is the same class of user who downloads the file.
- The download filename is the slug, not the raw name, so the raw name is not placed in `Content-Disposition` (`PrepRules.java:141-150`).
- This module reads no secret. Local and prod datasource passwords live in app config outside this module and are not copied here.

Access-control gaps that the code actually has are GAP-PREP-007, GAP-PREP-008, and GAP-PREP-010. No prep response includes a stack trace or a token.

## 9. Testing and Quality

| Test | What it covers | Evidence |
| --- | --- | --- |
| `PrepRulesTest` | Name trim, blank, and length 81. Blank batch is saved. A repeated product and batch is rejected. A non-object lines body is rejected. 2000 rows pass and 2001 fail. Export rejects a blank batch and a zero-quantity row. CSV quotes a comma in the product name and writes `12.50` and `25.00`. Filename `City opening` becomes `city-opening.csv`. | `PrepRulesTest.java:16-76` |
| `PrepControllerTest` | No principal, support staff, and disabled sales are `403` and do not call `list`. A sales user with no rows gets an empty list. Another owner's id is `404`. A taken name is `409` and does not insert. | `PrepControllerTest.java:53-85` |
| `PrepExportIT` | Admin session creates a list, saves a draft, export returns `400` for a missing batch, a complete row whose product is absent returns `400` `Row 1: Product was not found`, creating that drug then export returns `200` `text/csv` with the fixture body, then the same lines can be saved again. | `PrepExportIT.java:66-132` |

The IT's "admin" session is an `AccountType.ADMIN` login (`PrepExportIT.java:174`). `Access.platform` allows every enabled admin (`Access.java:14-15`), so that session matches BR-PREP-001. The IT does not query a stock table. The conclusion that export does not change stock comes from `PrepService.export` and `PrepStore`, not from an assertion in the test. The second `PUT` shows the worksheet still exists after export.

Untested in the automated tests that were read:

- HTTP rename, delete, and replace in the MockMvc slice.
- Export status `503`, an id that exists in both catalog tables, GST rejection, money scale, the 2000-row cap through HTTP, and the `inventory.csv` filename fallback.
- A pharmacy principal, a customer, and a rider.
- The unique-index race, numeric overflow, and delete cascading from `account`.
- A direct assertion that stock tables are unchanged.

Code smells: replace issues one insert per row, up to 2000 (`PrepStore.java:147-169`). Export loads full catalog documents to test id membership (`JdbcCatalogStore.java:391-423`). Product length errors reuse the "required" sentence. The duplicate-row sentence has no row number. `PrepStore.rename` can throw an empty `NoSuchElementException`. No TODO, FIXME, or HACK comments were found. No unused prep type was found.

## 10. Gaps and Inconsistencies

Dead code: none found in this module. `CatalogStore.Found.missing` is filled by the catalog store and not read by prep; prep recomputes membership from the drug and FMCG lists (`PrepService.java:149-166`). That ignored list is in the catalog module.

Contract mismatch with the current admin client: the fields compared in `apps/admin/src/features/prep/model.ts:1-30` match `PrepViews`. Create, rename, replace, delete, and export URLs in `prep.api.ts` match the controller. No mismatch is recorded. The sheet page was not reviewed line by line (`files_not_reviewed`).

The draft-versus-export completeness split is tested and is not listed as a defect.

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-PREP-001 | missing functionality | Export returns a CSV file. It does not write stock, purchases, batches, or the worksheet. No other server module reads `prep_list` to apply the file later. The migration and the URL say inventory preparation. | `PrepService.java:111-134`; `PrepStore.java` writes only `prep_list` and `prep_line`; repo search for `prep_list` | Medium | A caller who treats export as receiving goods will see no stock change. The worksheet stays editable, which the IT demonstrates by saving lines after export. | Confirm with the business. If receipt should be automatic, it is not in this module. |
| GAP-PREP-002 | data integrity | Saved rows are not checked against the catalog. Export checks that the product id exists in exactly one catalog table. It does not compare the stored name, rate, MRP, or GST with the catalog row. There is no foreign key, and the catalog is another database. | `PrepService.java:92-101` versus `136-168`; `V27__prepare_inventory.sql:16` | Medium | A file can name a real product id with a different name or price. A product removed from the catalog stays on the sheet until export fails. | Decide whether export should copy catalog fields or reject a mismatch. |
| GAP-PREP-003 | logging | The module does not log denials, writes, or exports. A catalog `DataAccessException` is caught, the cause is dropped, and the `503` is not logged by `ApiExceptionHandler`. | `PrepService.java:146-147`; `ApiExceptionHandler.java:17-22` | Medium | A catalog outage during export is visible as an HTTP status and not as a server log from this code. | Log the cause at error before throwing `503`, and log export and delete with the account id and list id. |
| GAP-PREP-004 | error handling | Money has no upper bound in `PrepRules`. `NUMERIC(12,2)` overflow is an uncaught data-access exception and becomes `500`. `rename` uses `orElseThrow()` if the row is gone. Constraint failures other than `DuplicateKeyException` on create and rename are also uncaught. | `PrepRules.java:302-317`; `PrepStore.java:129`; `PrepService.java:55-56` and `87-88`; `V27__prepare_inventory.sql:22-23` | Medium | The client sees `Unexpected error` instead of a field error. The shared handler logs the exception. | Reject values above `9999999999.99` in `PrepRules`, and map a missing row on rename to `404`. |
| GAP-PREP-005 | performance | Line replace inserts one statement per row. Export's `findMany` loads full drug and FMCG graphs, and prep uses only `productId`. List returns every worksheet for the owner and counts every line, with no page limit. | `PrepStore.java:83-95`, `145-174`; `JdbcCatalogStore.java:391-423` | Medium | A 2000-row sheet, or an account with many sheets, does more database work than the response needs. | Insert lines in one batch, and look up catalog ids without the child graphs. Page the list if accounts accumulate sheets. |
| GAP-PREP-006 | validation | A too-long product id or product name uses the same sentence as a missing value. The duplicate product-and-batch sentence is the only line error without `Row <n>:`. | `PrepRules.java:238-246`, `197-198`, `153-155` | Low | The client cannot tell "missing" from "too long", and cannot point at the duplicate row from the message alone. | Use a distinct length message and prefix the duplicate with the row. |
| GAP-PREP-007 | security | With no `Authorization` header the route is permitted by the security matcher and then rejected with `403`, not `401`. | `IdentityConfiguration.java:109-113`; `JwtFilter.java:38-41`; `PrepService.java:221-224` | Low | Clients cannot treat `401` as the only signed-out signal. No worksheet data is returned. | Require authentication on this matcher if anonymous calls should be `401`. The Bruno examples currently expect `403`. |
| GAP-PREP-008 | rule inconsistency | `PharmacyGateFilter` allows this path for a pharmacy that is not approved. `PrepAccess` then denies every pharmacy account, so the gate's approval message never applies. | `PharmacyGateFilter.java:51-52`; `Access.java:14-27` | Low | An unapproved pharmacy gets `This action is not allowed.` and still cannot read worksheets. | Drop the gate exception, or document that pharmacy accounts are out of scope. |
| GAP-PREP-009 | resilience | There is no version column and no row lock. Two sessions of the same owner overwrite lines and names. Export does not lock the sheet while it reads the catalog. | `PrepService.java:92-101`, `111-134` | Low | The last commit wins. A save during export can change the file with no conflict response. | Add a version if two sessions of one owner must be detected. |
| GAP-PREP-010 | security | CSV cells are quoted for comma, quote, and newlines only. A leading `=` is not prefixed. | `PrepRules.java:338-345` | Low | Spreadsheet software can treat a staff-entered product name as a formula when the file is opened. The author and the downloader are the same staff role. | Prefix formula-leading cells if these files are opened in spreadsheet software. |
| GAP-PREP-011 | hardcoded | Name length 80, product id 80, product name 300, and batch 40 are literals in `PrepRules`. SQL does not repeat them. GST and non-negative quantities are repeated in SQL and match. | `PrepRules.java:71-72`, `161-165`, `257-258`; `V27__prepare_inventory.sql:4-5`, `16-18` | Low | A writer that bypassed `PrepRules` could store a longer string. Today the only writer is `PrepStore` after `PrepRules`. | Add column checks if another writer is introduced. |
| GAP-PREP-012 | rule inconsistency | A disabled account with a bearer token is `401` from `JwtFilter`. The same disabled principal, if it reached `PrepAccess`, would be `403`. The slice test covers only the `403` path. | `JwtFilter.java:65-72`; `Access.java:11-12`; `PrepControllerTest.java:61-62` | Low | Both paths deny access. The status a real disabled session gets is `401`, which the slice does not show. | Keep the filter as the deployed behavior and test it there. |

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-PREP-001 | Should export stay a CSV download, or should it also create stock or purchase rows? The code only returns the file. |
| OQ-PREP-002 | Should the file's product name, rate, MRP, and GST be required to match the catalog? The code checks the product id only. |
| OQ-PREP-003 | Are worksheets private to one account on purpose, including an admin being unable to open another person's list? The code filters by `owner_account_id` and has no override. |
| OQ-PREP-004 | Is GST limited to 0, 5, 12, and 18 on purpose, and is a past `YYYY-MM` expiry acceptable? Both are what the validator allows. Zero rate and zero MRP are also allowed. |

## 12. Appendix

Glossary:

| Term | Meaning in this module |
| --- | --- |
| Worksheet / list | One `prep_list` row: a name owned by one account |
| Line / row | One `prep_line` row. JSON field `free` is column `free_qty` |
| Draft | A saved line that is missing batch, expiry, quantities, money, or GST. Save allows it. Export rejects it |
| Export | `POST .../export`. A UTF-8 CSV attachment. Not a stock posting |
| Owner | `prep_list.owner_account_id`, compared to the caller's account id |
| `name_key` | `name.toLowerCase(Locale.ROOT)`, used for the per-owner unique name |
| Catalog | `drugs` and `otc_fmcg` on the catalog database. Used only to test product ids at export |

Files reviewed:

- `apps/pharmacy_server/pharmacy_server_prep/pom.xml`
- `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/PrepRules.java`
- `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/PrepAccess.java`
- `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/store/PrepStore.java`
- `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/web/PrepController.java`
- `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/web/PrepService.java`
- `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/web/PrepViews.java`
- `apps/pharmacy_server/pharmacy_server_prep/src/main/resources/db/migration/V27__prepare_inventory.sql`
- `apps/pharmacy_server/pharmacy_server_prep/src/test/java/in/medmate/pharmacy_server/prep/PrepRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_prep/src/test/java/in/medmate/pharmacy_server/prep/web/PrepControllerTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/prep/PrepExportIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/prep/PrepDatabase.java`
- `apps/pharmacy_server/pom.xml` (parent version and Java level)
- `apps/pharmacy_server/pharmacy_server_app/pom.xml` (module dependency)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/LocalDataSourceConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml` (flyway enabled; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (flyway and datasource env names; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml` (flyway enabled; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java` (security chain and clock)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/AccountType.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/StaffSubtype.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/resources/db/migration/V1__identity.sql` (account table header)
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandlerTest.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogStore.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/config/CatalogConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/store/JdbcCatalogStore.java` (`findMany`, `findDrugs`, `findFmcg` queries)
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/resources/db/catalog/V1__medicine_catalog.sql` (table headers for `drugs` and `otc_fmcg`)
- `apps/admin/src/features/prep/prep.api.ts`
- `apps/admin/src/features/prep/model.ts` (response types and `fileName`)
- `apps/admin/src/features/authentication/utils/portalAccount.ts` (`canPrepareInventory`)
- `apps/admin/src/features/prep/pages/PrepSheetPage/PrepSheetPage.tsx` (export download call only)
- `bruno/pharmacy-server/prep/folder.bru`, `create-list.bru`, `list-lists.bru`, `save-lines.bru`, `export-list.bru`, `rename-list.bru`, `delete-list.bru`
- `docs/modules/_module-inventory.md` (prep row and route appendix)
- `docs/modules/_analyst-brief.md`

Skipped: `target/` and generated build output. The rest of `JdbcCatalogStore`, the rest of the admin sheet and list pages, and tests were not executed.
