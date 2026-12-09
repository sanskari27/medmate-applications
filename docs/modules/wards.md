# Module: Wards

Evidence date: 2026-12-08. Source of truth is `apps/pharmacy_server/pharmacy_server_wards` plus the callers and shared types cited below. Behavior is what that code does.

## 1. Overview

A hospital pharmacy keeps a list of wards and the patients currently admitted to a bed in one of those wards. Staff can add and edit a ward, admit a patient onto a numbered bed, move that patient to another bed, and discharge them. Discharge stores a ward charge on the admission. This module does not create a bill, a payment, a CRM patient, or a medicine dispense.

The module is the Maven artifact `in.medmate:pharmacy_server_wards`, Java 21, Spring Boot 3.5.6 (`apps/pharmacy_server/pom.xml:9-10`, `apps/pharmacy_server/pom.xml:52`). `WardController` delegates to `WardService`. Rules that do not need Spring live in `WardRules`. Persistence is `JdbcClient` against Postgres. Beans exist only on profiles `local`, `prod`, and `identity-it` (`WardController.java:17-18`, `WardService.java:23-24`, `WardStore.java:15-16`). There is no JPA, no cache, no queue, and no scheduler in this module.

Module owner or team: Not found in code. No `CODEOWNERS` file exists in the repo. Git history for `apps/pharmacy_server/pharmacy_server_wards` is one commit, `03e8254` on 2026-11-25, author Sanskar, subject "Add pharmacy_server so the pharmacy API can deploy with Garage uploads." That commit adds the server tree and does not name an owner for this module. Confidence: High.

Maturity: one unit test class (`WardRulesTest`, 3 tests) and one full-process test (`WardsFlowIT`, 1 test). No `TODO`, `FIXME`, or `HACK` under the module path. No `@WebMvcTest` and no store test. Last commit touching the module path is the 2026-11-25 commit above.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound. No other `pharmacy_server_*` Java source imports `in.medmate.pharmacy_server.wards`. The process that publishes the routes is `pharmacy_server_app`: component scan of `in.medmate.pharmacy_server` picks up `WardController` when the profile matches. HTTP callers in this repo:

- Partner console page `/wards` calls seven of the nine routes through `wardsApi` (`apps/partnerconsole/src/features/wards/wards.api.ts:10-60`, route `apps/partnerconsole/src/app/routes/routeConfig.tsx:105-110`). It does not call `GET /pharmacy/wards/{id}` or `GET /pharmacy/admissions/{id}`.
- Bruno collection `bruno/pharmacy-server/wards/` calls list, create, update, admit, transfer, and discharge. It does not call the two get-by-id routes.
- `WardsFlowIT` calls the same write and list routes under profile `identity-it`.

The route appendix in `docs/modules/_module-inventory.md` lists the same nine mappings as `WardController`. None of those rows is missing from the controller, and the controller has no extra mapping. The inventory summary row says "6 admission handlers" (`_module-inventory.md:53`). The controller has five admission mappings.

Outbound. `WardService` calls identity `Current.require`, `Access.pharmacyMember`, `Access.pharmacy`, and `PharmacyStore.findById`. `WardStore` runs SQL through `JdbcClient` on the app datasource. Failures are `ApiProblem`, rendered by shared `ApiExceptionHandler`. The module does not call billing, CRM, doctors, departments, catalog, stock, or any HTTP client. It does not publish an event.

Maven dependencies are `pharmacy_server_shared` and `pharmacy_server_identity` (`pharmacy_server_wards/pom.xml:16-24`), plus Spring Web, JDBC, and test.

| Direction | Counterpart | Mechanism (HTTP/function/event/DB) | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | partnerconsole `wardsApi` | HTTP JSON | List and edit wards; list open admissions; admit, transfer, discharge | `wards.api.ts:10-60` |
| Inbound | Bruno `pharmacy-server/wards` | HTTP JSON | Manual requests for six of the nine routes | `bruno/pharmacy-server/wards/` |
| Inbound | `pharmacy_server_app` scan | Spring component scan | Hosts the controller on `local`, `prod`, `identity-it` | `WardController.java:17-18` |
| Outbound | identity `Current`, `Access` | function | Require a principal and a pharmacy permission | `WardService.java:306-332`, `Current.java:12-17`, `Access.java:30-65` |
| Outbound | identity `PharmacyStore` | function / DB | Load the pharmacy row and require type `hospital` | `WardService.java:316-321`, `PharmacyStore.java:215-218` |
| Outbound | identity `JwtFilter`, `PharmacyGateFilter` | servlet filter | Bearer session and approval gate before the controller | `IdentityConfiguration.java:90-126` |
| Outbound | shared `ApiProblem`, `ApiExceptionHandler` | function | `ProblemDetail` errors | `ApiExceptionHandler.java:17-22` |
| Outbound | Postgres `ward`, `admission`, `pharmacy` | JDBC | Store wards and admissions; lock the pharmacy row on writes | `WardStore.java:62-67`, `V26__ward_capacity.sql:7-59` |

```mermaid
flowchart LR
  ui["partnerconsole /wards"] -->|HTTP JSON| controller[WardController]
  bruno["Bruno wards collection"] -->|HTTP JSON| controller
  controller --> service[WardService]
  service --> rules[WardRules]
  service --> access["identity Access and Current"]
  service --> pharmacies["identity PharmacyStore"]
  service --> store[WardStore]
  store --> db[(Postgres ward and admission)]
  store --> lock[(Postgres pharmacy FOR UPDATE)]
  service --> errors["shared ApiProblem"]
```

## 3. What It Contains

```text
apps/pharmacy_server/pharmacy_server_wards/
  pom.xml
  src/main/java/in/medmate/pharmacy_server/wards/WardRules.java
  src/main/java/in/medmate/pharmacy_server/wards/store/WardStore.java
  src/main/java/in/medmate/pharmacy_server/wards/web/WardController.java
  src/main/java/in/medmate/pharmacy_server/wards/web/WardService.java
  src/main/java/in/medmate/pharmacy_server/wards/web/WardViews.java
  src/main/resources/db/migration/V25__wards.sql
  src/main/resources/db/migration/V26__ward_capacity.sql
  src/test/java/in/medmate/pharmacy_server/wards/WardRulesTest.java
```

Related files outside the module, reviewed because they change behavior: `WardsFlowIT.java`, `WardDatabase.java`, identity security and access types cited in section 8, shared error types, app datasource and request-id filter, partner console `wards.api.ts` and `model.ts`, and the Bruno folder.

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `WardController` | Nine HTTP mappings. Passes `Current.require(authentication)` and the JSON body through. Sets 201 on create ward and admit. | `WardController.java:27-72` |
| `WardService` | Auth, hospital check, transactions, bed assignment, charge, response mapping | `WardService.java:44-226` |
| `WardRules` | Field checks, bed math, day count, charge, permission key constants | `WardRules.java:16-41`, `WardRules.java:75-259` |
| `WardStore` | JDBC reads and writes. No other store implementation | `WardStore.java:15-17` |
| `WardViews` | Response records | `WardViews.java:10-50` |

Configuration, environment variables, and feature flags read by this module: none. The controller, service, and store declare profile `local`, `prod`, `identity-it` and do not read `medmate.*`. The datasource they use is created by `LocalDataSourceConfig` on those same profiles from `spring.datasource.url`, `spring.datasource.username`, and `spring.datasource.password` (`LocalDataSourceConfig.java:12-24`). Flyway is enabled for those profiles by the app YAML, not by this module (`application.yml:13-14`, `application-local.yml:8-9`, `application-prod.yml:11-12`, `application-identity-it.yml:2-3`). Prod datasource values are environment variables `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`. Secret values are not copied here.

Scheduled jobs, listeners, and consumers: N/A, because this module has no `@Scheduled`, no messaging listener, and no event type.

Live schema is `V26__ward_capacity.sql`. `V25__wards.sql` creates `ward`, `bed`, `inpatient`, `admission`, and `admission_segment`, then `V26` drops those five tables and creates a different `ward` and `admission`. The Java SQL matches `V26` only. Confidence: High.

## 4. Interfaces: Requests and Responses

Nine routes. No query parameters on any of them. No paging, sorting parameters, idempotency key, rate limit, or path version. List order is fixed in SQL. Writes that can be retried generate a new UUID; a repeated ward code or an already-admitted UHID returns 409 rather than the original row.

### 4.0 Auth, headers, and error shape

These beans are absent outside `local`, `prod`, and `identity-it`, so the routes are not registered on the default profile. Confidence: High.

On those three profiles the identity filter chain requires an authenticated request for these paths. They are not in the `permitAll` list (`IdentityConfiguration.java:97-115`).

| Check | Failure | Evidence |
| --- | --- | --- |
| No `Authorization: Bearer` token, or the principal is not an `AccountPrincipal` | 401 title `Unauthorized`, detail `Sign in is required` | `IdentityConfiguration.java:116-122`, `Current.java:12-17` |
| Bearer token does not parse, account row missing, or the account is disabled | 401 detail `Session was not accepted` | `JwtFilter.java:43-73` |
| Pharmacy staff whose owner account is disabled | 401 detail `This pharmacy is restricted.` | `JwtFilter.java:75-78`, `BlockRules.java:60-61` |
| Pharmacy account whose verification status is not approved | 403 title `Forbidden`, detail `Pharmacy is not approved` | `PharmacyGateFilter.java:27-33` |
| Caller is not an approved, enabled pharmacy owner or staff of this pharmacy | 403 with the action detail in the endpoint section | `WardService.java:306-315`, `Access.java:51-65` |
| Pharmacy row missing | 404 title `Not found`, detail `Pharmacy was not found` | `WardService.java:316-318` and `WardService.java:236-239` |
| `pharmacy_type` is not the string `hospital` | 403 detail `Wards are only available for a hospital` | `WardService.java:319-321`, `PharmacyRules.java:41` |
| Staff member lacks the action key. An owner skips the key check | 403 with the action detail | `Access.java:45-48`, `WardService.java:322-332` |

`JwtFilter` loads the account through `AccountDirectory.load` on each request. For a pharmacy account that load sets role `OWNER` when `PharmacyStore.findByOwner` returns a row, otherwise role `STAFF` from membership (`AccountDirectory.java:29-30`, `AccountDirectory.java:68-89`). `WardService` then reads `pharmacy_type` again with `PharmacyStore.findById`. It does not use `AccountPrincipal.pharmacyType()`. Confidence: High.

Permission keys, also listed in `PharmacyPermissions.KEYS` (`PharmacyPermissions.java:57-62`):

| Action | Key | 403 detail when the key is missing |
| --- | --- | --- |
| List wards, get ward, list admissions, get admission | `wards:read` | `Wards cannot be read` |
| Create ward | `wards:create` | `Wards cannot be created` |
| Update ward | `wards:update` | `Wards cannot be updated` |
| Admit | `wards:admit` | `A patient cannot be admitted` |
| Transfer | `wards:transfer` | `A patient cannot be transferred` |
| Discharge | `wards:discharge` | `A patient cannot be discharged` |

Admin, platform staff, customer, and rider accounts fail `Access.pharmacyMember` and receive the action's 403 detail. Confidence: High.

Headers. `Authorization: Bearer <access token>` as above. Optional `X-Request-Id`. The app filter keeps the header when it matches `^[A-Za-z0-9._-]{1,64}$` and otherwise generates a UUID. It stores that value and echoes `X-Request-Id` on the response (`RequestIdFilter.java:24-27`, `RequestIds.java:7-19`). No pharmacy id header. The pharmacy is the principal's pharmacy.

Error body from `ApiProblem`: `ApiExceptionHandler` builds a `ProblemDetail` with the status, the exception message as `detail`, the title passed by `WardService`, and a `requestId` property (`ApiExceptionHandler.java:17-22`). `ProblemDetail.forStatusAndDetail` supplies type `about:blank`. The filter path writes the same fields explicitly and sets `Content-Type: application/problem+json` (`ProblemResponses.java:22-28`).

```json
{ "type": "about:blank", "title": "Bad request", "status": 400, "detail": "Bed is required", "requestId": "example-request" }
```

Titles used by this module: `Unauthorized`, `Forbidden`, `Not found`, `Bad request`, `Conflict`.

A path `{id}` that is not a UUID, a missing JSON body, or a body Spring cannot read as JSON is not mapped in this module. `spring.mvc.problemdetails.enabled` is true (`application.yml:21-23`). The exact status and detail for those framework failures are not set in wards code.

Every write below returns 400 `Bad request` for the validation details listed on that route. Shared write failures, in addition to section 4.0:

| Status | Detail | When |
| --- | --- | --- |
| 404 | `Pharmacy was not found` | `lockPharmacy` finds no pharmacy row (`WardStore.java:62-67`, `WardService.java:236-239`) |
| 409 | `Ward code is already in use` | Code key already used, or any `DataIntegrityViolationException` on ward insert/update (`WardService.java:62-70`, `WardService.java:369-371`) |
| 409 | `This patient is already admitted` | UHID already admitted, or any `DataIntegrityViolationException` on admit (`WardService.java:143-157`, `WardService.java:373-375`) |

The integrity handler does not attach the database exception as the cause.

### 4.1 `GET /pharmacy/wards`

Auth: section 4.0 with `wards:read`.

Request: no body, no query. Response 200 `WardViews.WardList`: `{ "wards": [ WardView, ... ] }`. Order is `lower(name), lower(code), id` (`WardStore.java:95-99`). Empty pharmacy returns `{ "wards": [] }`.

`WardView` fields (`WardViews.java:10-21`): `id` UUID, `name` string, `code` string, `floor` string or null, `category` string, `beds` int, `sister` string or null, `dailyRate` string (scale 2), `bedsHeld` int, `underMaintenance` boolean, `maintenanceNote` string or null. The ward payload does not include how many beds are occupied.

Errors: section 4.0 only. No 404 for an empty list.

Example:

```http
GET /pharmacy/wards
Authorization: Bearer <access token>
```

```json
{ "wards": [ { "id": "11111111-1111-4111-8111-111111111111", "name": "Orthopaedic Ward", "code": "ORT", "floor": "3rd floor", "category": "Surgical", "beds": 10, "sister": "Ward Nurse", "dailyRate": "1000.00", "bedsHeld": 2, "underMaintenance": false, "maintenanceNote": null } ] }
```

### 4.2 `GET /pharmacy/wards/{id}`

Auth: `wards:read`. Path `id` is a UUID.

Response 200 `WardViews.WardOne`: `{ "ward": WardView }` with the same fields as section 4.1. The lookup is `pharmacy_id` plus `id` (`WardStore.java:102-107`).

Errors: section 4.0, plus 404 detail `Ward was not found` when that pharmacy has no such ward (`WardService.java:228-229`, `WardService.java:353-355`).

Example: `GET /pharmacy/wards/11111111-1111-4111-8111-111111111111` returns `{ "ward": { ...same object as 4.1... } }`.

### 4.3 `POST /pharmacy/wards`

Auth: `wards:create`. Response 201 `WardOne` (`WardController.java:37-39`).

Body: JSON object. Unknown properties are ignored because the parser reads named fields off a `JsonNode`. Text fields are trimmed (`WardRules.java:549-553`).

| Field | Type | Required | Constraints and default |
| --- | --- | --- | --- |
| `name` | string | required | Trimmed, length 1–100. Empty or missing: `Ward name is required`. Longer: `Ward name is too long`. |
| `code` | string | required | Trimmed, stored upper case, length 1–12, charset `A-Z`, `0-9`, and `-`. Empty: `Ward code is required`. Longer: `Ward code is too long`. Other characters: `Ward code is invalid`. Uniqueness is case-insensitive per pharmacy. |
| `floor` | string or null | optional | Max 80. Blank or null is stored as null. Longer: `Floor is too long`. |
| `category` | string | optional | One of `General`, `ICU`, `Pediatric`, `Maternity`, `Surgical`, `Private`. Omitted defaults to `General`. Any other present value, including `""`: `Ward category is not recognised`. |
| `beds` | JSON integral number | required | Integer 1–200. Missing, fractional, or outside that range: `Bed count is invalid`. |
| `sister` | string or null | optional | Max 100. Blank stored as null. Longer: `Nurse name is too long`. |
| `dailyRate` | number or string | optional | Default `0.00`. Must be `>= 0`, at most 2 decimal places, and `<= 999999999999.99`. Otherwise `Daily rate is invalid`. Stored at scale 2, half up. |
| `bedsHeld` | JSON integral number | optional | Default 0. Must be `>= 0` and `<= beds`. Otherwise `Beds held is invalid`. |
| `underMaintenance` | boolean | optional | Default false. Null or a non-boolean: `Maintenance flag is not recognised`. |
| `maintenanceNote` | string or null | optional | Max 500. Blank stored as null. Longer: `Maintenance note is too long`. |

A body that is null or not a JSON object fails with `Ward name is required` (`WardRules.java:75-79`).

Errors: section 4.0 and the 409 in section 4.0. Create does not look at occupied beds, because the ward is new.

Example request:

```json
{ "name": "Orthopaedic Ward", "code": "ort", "floor": "3rd floor", "category": "Surgical", "beds": 10, "sister": "Ward Nurse", "dailyRate": "1000.00", "bedsHeld": 2, "underMaintenance": false }
```

Example response 201: `{ "ward": { "code": "ORT", "category": "Surgical", "dailyRate": "1000.00", "bedsHeld": 2, ... } }`. The integration test asserts code `ORT`, rate `1000.00`, and `bedsHeld` 2 (`WardsFlowIT.java:63-68`).

### 4.4 `PATCH /pharmacy/wards/{id}`

Auth: `wards:update`. Response 200 `WardOne`.

Body: JSON object. A field that is absent keeps the stored value. A present null clears `floor`, `sister`, and `maintenanceNote`. A present null for `name` or `code` is treated as empty and fails the required check. `bedsHeld` null fails `Beds held is invalid`. `dailyRate` null fails `Daily rate is invalid`. Category, beds, code, and name follow the same limits as create when the field is present.

An empty object `{}` rewrites the current values and returns 200. `prepareUpdate` of a null or non-object body also keeps the current values (`WardRules.java:82-86`). The controller requires a body, so a missing body is a framework failure (section 4.0), not this branch.

After validation the service rejects the update when an admitted bed number is above the new `beds` (`Bed count is below the occupied beds`) or falls in the new held range (`Held beds cover an occupied bed`) (`WardService.java:88-92`, `WardRules.java:213-222`). If `code` changes, admitted rows on that ward get `bed = <new code>-<bed_number>`. Discharged rows keep the old label (`WardStore.java:143-153`, `WardService.java:98-100`).

Errors: section 4.0, 404 `Ward was not found`, 409 code conflict, and the two capacity details above.

Example: `PATCH /pharmacy/wards/11111111-1111-4111-8111-111111111111` with `{ "dailyRate": "1200.00", "underMaintenance": true, "maintenanceNote": "Deep clean" }` returns 200 with those three fields changed and the other ward fields unchanged.

### 4.5 `GET /pharmacy/admissions`

Auth: `wards:read`. No body, no query.

Response 200 `WardViews.AdmissionList`: `{ "admissions": [ AdmissionView, ... ] }`. SQL keeps `status = 'admitted'` and orders by `admitted_at DESC, id` (`WardStore.java:189-194`). A pharmacy with only discharged rows returns `{ "admissions": [] }`. The integration test asserts that after discharge (`WardsFlowIT.java:106`).

`AdmissionView` (`WardViews.java:23-42`): `id` UUID, `name` string, `uhid` string, `phone` string or null, `age` int or null, `gender` string or null, `wardId` UUID, `wardName` string, `bed` string, `doctor` string or null, `diagnosis` string or null, `payerType` string, `insurer` string or null, `policyNo` string or null, `admittedAt` string (`Instant.toString()`, UTC), `status` string, `days` int, `dailyRate` string, `outstanding` string. For an open admission, `dailyRate` is the ward's current rate and `outstanding` is that rate times `days`. `payMode`, `dischargedAt`, and `rateUsed` are stored and are not fields on this view.

Errors: section 4.0 only.

### 4.6 `GET /pharmacy/admissions/{id}`

Auth: `wards:read`. Path `id` UUID.

Response 200 `{ "admission": AdmissionView }`. The SQL does not filter on status (`WardStore.java:197-202`), so a discharged admission is returned here and is omitted from section 4.5. For `status = discharged`, `days` uses `dischargedAt`, `dailyRate` is `rate_used`, and `outstanding` is `settled_amount` (`WardService.java:265-289`).

Errors: section 4.0, plus 404 detail `Admission was not found`.

Example after the discharge in section 4.9: `status` is `discharged`, `days` is `1`, `dailyRate` is `1000.00`, `outstanding` is `1000.00`.

### 4.7 `POST /pharmacy/admissions`

Auth: `wards:admit`. Response 201 `AdmissionOne` (`WardController.java:58-60`).

| Field | Type | Required | Constraints and default |
| --- | --- | --- | --- |
| `name` | string | required | Trimmed, 1–100. `Patient name is required` or `Patient name is too long`. |
| `uhid` | string | required | Trimmed, 1–40. `UHID is required` or `UHID is too long`. Compared case-insensitively against other admitted rows in the same pharmacy. |
| `phone` | string or null | optional | Max 20. No format check. Blank stored as null. `Phone is too long`. |
| `age` | JSON integral or null | optional | 0–150. Otherwise `Age is invalid`. |
| `gender` | string or null | optional | `Male`, `Female`, or `Other`. Blank or omitted stored as null. Other text: `Gender is not recognised`. |
| `wardId` | string UUID | required | Must parse and must be a ward of this pharmacy. Missing, malformed, or unknown: 400 detail `Ward was not found`. This is 400, including when the ward row is absent (`WardService.java:127-129`). |
| `bed` | string | required | See bed rules below. Empty: `Bed is required`. |
| `doctor` | string or null | optional | Max 100. `Doctor name is too long`. Not looked up in the doctors module. |
| `diagnosis` | string or null | optional | Max 500. `Diagnosis is too long`. |
| `payerType` | string | optional | Default `self`. Allowed: `self`, `insurance`. Otherwise `Payer is not recognised`. |
| `insurer` | string | required when payer is `insurance` | 1–100. `Insurer is required` or `Insurer is too long`. When payer is `self`, a too-long value still fails, and a valid value is stored as null. |
| `policyNo` | string or null | optional | Max 60. `Policy number is too long`. Stored only when payer is `insurance`; otherwise stored as null. |

A null or non-object body fails with `Patient name is required` (`WardRules.java:89-92`).

Bed label. `bedNumber` requires the ward code, a hyphen, and a decimal integer without a leading zero (`WardRules.java:176-192`). Matching the code is case-insensitive. `ORT-1` matches code `ORT`. `ORT-01` and `GEN-1` on an `ORT` ward do not parse. A label that does not parse, a number outside `1..beds`, or a number already used by another admitted patient on that ward fails with `Bed is not free`. The highest `bedsHeld` numbers are held: number `> beds - bedsHeld` fails with `Bed is held for maintenance` (`WardRules.java:195-206`). With 10 beds and 2 held, beds 9 and 10 are held. The integration test rejects `ORT-9` with that detail and admits `ORT-1` (`WardsFlowIT.java:71-81`). If the ward's `underMaintenance` is true, and the bed was not already rejected as taken or held, the result is `Ward is under maintenance`.

The row is inserted with `status = 'admitted'` and `admitted_at` from `Clock.systemUTC()` (`WardService.java:33-36`, `WardStore.java:214`). The new admission's `days` is 1 and `outstanding` is one day at the ward rate. The test asserts `1000.00` and `days` 1 (`WardsFlowIT.java:80-82`).

A second admitted row with the same UHID, ignoring case, is 409 `This patient is already admitted` (`WardsFlowIT.java:84-87`). A discharged UHID can be admitted again, because the unique index applies only where `status = 'admitted'` (`V26__ward_capacity.sql:57`).

Errors: section 4.0, the field details above, the bed details above, and 409.

Example request, synthetic:

```json
{ "name": "Sample Patient", "uhid": "UHID-1001", "phone": null, "age": 42, "gender": "Female", "wardId": "11111111-1111-4111-8111-111111111111", "bed": "ORT-1", "doctor": null, "diagnosis": null, "payerType": "self" }
```

Example response 201: `admission.status` `admitted`, `bed` `ORT-1`, `days` 1, `dailyRate` `1000.00`, `outstanding` `1000.00`, `admittedAt` an ISO-8601 UTC instant.

### 4.8 `POST /pharmacy/admissions/{id}/transfer`

Auth: `wards:transfer`. Response 200 `AdmissionOne`.

Body fields:

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `wardId` | string UUID | required | Same pharmacy. Missing, not a UUID, or unknown ward: 400 `Ward was not found`. A null or non-object body uses that same detail (`WardService.java:165-176`). |
| `bed` | string | required | Empty: `Bed is required`. Otherwise the same label and assignment rules as admit. |

Status must be `admitted`. Any other status, which the check constraint only allows to be `discharged`, returns 400 `This patient is already discharged` (`WardService.java:170-172`).

If the requested ward id and bed number are the ones already stored, the method does not update the row and does not run the held or maintenance checks (`WardService.java:186-198`). A move to another bed in the same ward ignores `underMaintenance` and still enforces held and occupied checks. A move into a different ward that is under maintenance returns `Ward is under maintenance`. The occupied check excludes this admission id, so the patient does not block their own current bed (`WardStore.java:168-186`).

The update writes `ward_id`, `bed`, and `bed_number` only (`WardStore.java:236-248`). `admitted_at` and `status` stay. The next charge uses the destination ward's current daily rate for the whole stay since the original `admitted_at`.

Errors: section 4.0, 404 `Admission was not found`, 400 `This patient is already discharged`, 400 `Ward was not found`, 400 `Bed is required`, and the bed assignment details.

Example: `POST /pharmacy/admissions/<id>/transfer` with `{ "wardId": "<same ward>", "bed": "ORT-2" }` returns 200 and `admission.bed` `ORT-2` (`WardsFlowIT.java:89-95`).

### 4.9 `POST /pharmacy/admissions/{id}/discharge`

Auth: `wards:discharge`. Response 200 `AdmissionOne`.

Body: JSON object, or a body on which `payMode` is absent or null.

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `payMode` | string | required when the computed charge is `> 0` | `cash`, `upi`, `card`, `insurance`. Comparison is case-sensitive. Absent or null is allowed through the first check, then required when the amount is positive: `Pay mode is required`. Present and empty: `Pay mode is required`. Any other value: `Pay mode is not recognised`, and this runs before the amount is calculated (`WardRules.java:239-247`, `WardService.java:205-223`). |

Status must be `admitted`, or the response is 400 `This patient is already discharged`.

`days` is the day count below. `settled_amount` is `daily_rate` of the current ward times `days`. `rate_used` stores that same ward rate. `status` becomes `discharged` and `discharged_at` is the service clock (`WardStore.java:251-271`). If the amount is zero, `pay_mode` is stored as null even when the client sent a recognised mode (`WardService.java:221-223`). `payMode` is not compared to `payerType`.

The response uses the frozen rate and `settled_amount` as `dailyRate` and `outstanding`. The test discharges with `payMode` `cash` and asserts status `discharged` and outstanding `1000.00` (`WardsFlowIT.java:97-105`).

Errors: section 4.0, 404 `Admission was not found`, 400 pay-mode details, 400 already discharged. A `settled_amount` that does not fit `NUMERIC(14, 2)` is not caught in this method. See GAP-WARDS-010.

Example request: `{ "payMode": "cash" }`. Example response 200: `status` `discharged`, `days` 1, `outstanding` `1000.00` for a one-day stay at `1000.00`.

## 5. Business Rules and Validations

Admission states stored in the database are `admitted` and `discharged` (`V26__ward_capacity.sql:52`). There is no `transferred` status. Transfer leaves `admitted` in place and replaces the bed.

```mermaid
stateDiagram-v2
  [*] --> admitted: POST /pharmacy/admissions
  admitted --> admitted: POST transfer
  admitted --> discharged: POST discharge
  discharged --> discharged: transfer or discharge returns 400
```

A discharged UHID can be admitted again as a new row. Nothing in this module moves a row from `discharged` back to `admitted`.

```225:229:apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/WardRules.java
public static int days(Instant admitted, Instant now) {
    long elapsed = Math.max(0, Duration.between(admitted, now).toMillis());
    long whole = (elapsed + DAY_MILLIS - 1) / DAY_MILLIS;
    return (int) Math.max(1, whole);
}
```

`DAY_MILLIS` is `86_400_000`. The unit test shows a zero-length stay and a stay of exactly 24 hours are both 1 day, and 24 hours plus 1 millisecond is 2 days (`WardRulesTest.java:17-21`). Confidence: High.

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-WARDS-001 | A request must carry an `AccountPrincipal`. | authorization | `JwtFilter` plus `Current.require` `Current.java:12-17` | 401 `Sign in is required` or `Session was not accepted` |
| BR-WARDS-002 | Disabled accounts and staff of a disabled owner are rejected before the controller. | authorization | `JwtFilter.java:65-78` | 401 |
| BR-WARDS-003 | A pharmacy that is not approved cannot call these routes. | authorization | `PharmacyGateFilter.java:27-33` | 403 `Pharmacy is not approved` |
| BR-WARDS-004 | The caller must be an enabled, approved owner or staff member of the principal's pharmacy. | authorization | `WardService.java:306-315`, `Access.java:51-65` | 403 with the action detail |
| BR-WARDS-005 | The pharmacy row's `pharmacy_type` must be `hospital`. | authorization | `WardService.java:316-321` | 403 `Wards are only available for a hospital`, or 404 if the row is gone |
| BR-WARDS-006 | Staff need the action key. Owners pass without that key. | authorization | `WardService.java:322-332`, `Access.java:45-48` | 403 with the action detail |
| BR-WARDS-007 | Every ward and admission query is limited to `actor.pharmacyId()`. | constraint | `WardStore` `pharmacy_id` predicates, for example `WardStore.java:102-107` | Other pharmacies' ids return 404 |
| BR-WARDS-008 | Ward name is trimmed and must be 1–100 characters. | validation | `WardRules.java:261-269` | 400 |
| BR-WARDS-009 | Ward code is trimmed, stored upper case, length 1–12, charset `A-Z0-9-`. | validation | `WardRules.java:328-342` | 400 |
| BR-WARDS-010 | Ward code is unique per pharmacy, case-insensitive, in Java and in `ward_code_unique`. | constraint | `WardService.java:62-70`, `V26__ward_capacity.sql:21` | 409 `Ward code is already in use` |
| BR-WARDS-011 | Floor, sister, and maintenance note are optional, length-capped, and blank becomes null. | validation | `WardRules.java:275-305`, `WardRules.java:508-519` | 400 on length |
| BR-WARDS-012 | Category is one of the six names, or `General` when omitted on create. | validation / default | `WardRules.java:23-24`, `WardRules.java:352-367` | 400 `Ward category is not recognised` |
| BR-WARDS-013 | Bed count is an integer from 1 to 200. | validation | `WardRules.java:370-378`, `V26__ward_capacity.sql:22` | 400 `Bed count is invalid` |
| BR-WARDS-014 | Daily rate defaults to `0.00`, cannot be negative, has at most 2 decimal places, and cannot exceed `999999999999.99`. | validation / default | `WardRules.java:40`, `WardRules.java:406-439` | 400 `Daily rate is invalid` |
| BR-WARDS-015 | Beds held default to 0, must be ≥ 0, and cannot exceed `beds`. | validation / default | `WardRules.java:388-403`, `WardRules.java:307-311` | 400 `Beds held is invalid` |
| BR-WARDS-016 | `underMaintenance` must be a boolean when present. Default false on create. | validation / default | `WardRules.java:442-459` | 400 `Maintenance flag is not recognised` |
| BR-WARDS-017 | On update, omitted fields stay, and null clears floor, sister, and note. | default | `WardRules.java:82-86`, `WardRules.java:508-515` | 400 when a present value is invalid |
| BR-WARDS-018 | An update cannot shrink `beds` below an occupied number or hold a bed that is occupied. | constraint | `WardService.java:88-92`, `WardRules.java:213-222` | 400 capacity details |
| BR-WARDS-019 | Changing the ward code rewrites `bed` on admitted rows only. | state transition | `WardService.java:98-100`, `WardStore.java:143-148` | Discharged labels stay as they were |
| BR-WARDS-020 | Patient name and UHID are required and length-capped. Phone, age, and gender are optional with the limits in section 4.7. | validation | `WardRules.java:93-114` | 400 |
| BR-WARDS-021 | Payer defaults to `self`. Insurance requires an insurer. Policy and insurer are stored only for insurance. | validation / default | `WardRules.java:130-160` | 400 |
| BR-WARDS-022 | Bed text must be `<ward code>-<positive integer without a leading zero>`. | validation | `WardRules.java:176-192`, `WardService.java:130-133` | 400 `Bed is not free` |
| BR-WARDS-023 | The bed number must be inside `1..beds`, not already admitted, and not in the held tail. | constraint | `WardRules.java:195-210` | 400 `Bed is not free` or `Bed is held for maintenance` |
| BR-WARDS-024 | A ward flagged under maintenance rejects a new admit, and rejects a transfer onto a different ward. A transfer inside the same ward does not apply that flag. | constraint | `WardService.java:134-141`, `WardService.java:186-196` | 400 `Ward is under maintenance` |
| BR-WARDS-025 | One admitted row per pharmacy per UHID, case-insensitive. Discharged rows do not count. | constraint | `WardService.java:143-146`, `WardStore.java:82-87`, `V26__ward_capacity.sql:57` | 409 `This patient is already admitted` |
| BR-WARDS-026 | Transfer and discharge require `status = admitted`. | state transition | `WardService.java:170-172`, `WardService.java:211-213` | 400 `This patient is already discharged` |
| BR-WARDS-027 | Transfer to the same ward and bed number writes nothing. Any other transfer replaces ward and bed and leaves status and `admitted_at` unchanged. | state transition | `WardService.java:186-198`, `WardStore.java:236-248` | 200 with the same admission id |
| BR-WARDS-028 | Discharge sets `discharged`, `discharged_at`, `settled_amount`, `pay_mode`, and `rate_used`. No method reverses it. | state transition | `WardStore.java:260-263` | 200, then later calls hit BR-WARDS-026 |
| BR-WARDS-029 | A stay is at least 1 day. Each millisecond past a further 24 hours adds a day. Charge is rate times days, scale 2, half up. | calculation | `WardRules.java:225-233`, `WardRulesTest.java:17-23` | Used as `outstanding` or `settled_amount` |
| BR-WARDS-030 | While admitted, the rate in the response and in the discharge amount is the current ward `daily_rate`, including days spent before a transfer. After discharge the response uses `rate_used` and `settled_amount`. | calculation | `WardService.java:265-269`, `WardService.java:214-224` | A later ward edit changes the open charge |
| BR-WARDS-031 | A positive charge requires `payMode` of `cash`, `upi`, `card`, or `insurance`. A zero charge stores a null mode. | validation | `WardRules.java:25`, `WardService.java:205-223` | 400 |
| BR-WARDS-032 | The admissions list returns admitted rows only. Get-by-id returns either status. | constraint | `WardStore.java:189-202` | Discharged patients disappear from the list |
| BR-WARDS-033 | Create, update, admit, transfer, and discharge lock the pharmacy row with `SELECT … FOR UPDATE` before the uniqueness and bed checks. | constraint | `WardService.java:236-239`, `WardStore.java:62-67` | 404 if the pharmacy row is missing |
| BR-WARDS-034 | New ids are random UUIDs. Admit always inserts status `admitted` at the service clock, which is `Clock.systemUTC()` and not the `Clock` bean. | default | `WardService.java:33-36`, `WardService.java:66`, `WardService.java:147` | Clock bean changes do not move these timestamps |

The same limits exist in two places for ward code, bed count, beds held, rate, payer, and admission status: `WardRules` returns 400, and `V26` check constraints back them up. The messages match the Java rules. A constraint failure that still reaches JDBC on ward insert, ward update, or admit is reported as the single 409 for that method (BR-WARDS-010 or BR-WARDS-025), whatever the constraint was. Discharge does not catch `DataIntegrityViolationException`.

Held-bed and day-count rules are also duplicated in partner console `model.ts` (`heldLabels`, `daysIn`). The server remains the authority on write. Confidence: High that both implement the same 24-hour ceiling and the same held tail.

## 6. Data Used and Produced

Reads.

| Source | Fields used | When |
| --- | --- | --- |
| `pharmacy` | `id` for the lock; `pharmacy_type` via `PharmacyStore.findById` | Every service call's `require`; writes also lock |
| `ward` | All columns selected in `wardSelect` (`WardStore.java:291-296`) | List, get, admit, transfer, update |
| `admission` joined to `ward` | Admission columns plus `w.name` and `w.daily_rate` (`WardStore.java:299-306`) | List, get, and the response after each write |
| `admission.bed_number` | Occupied numbers and bed-taken probe | Update capacity, admit, transfer |

Writes.

| Write | Condition | Columns |
| --- | --- | --- |
| `INSERT ward` | Create | New UUID, pharmacy, name, code, lower-case `code_key`, floor, category, beds, sister, rate, beds held, maintenance flag and note |
| `UPDATE ward` | Patch, including a no-value-change rewrite | Same mutable columns. `WHERE pharmacy_id AND id` |
| `UPDATE admission.bed` | Patch changes `code` | Admitted rows only: `bed = code \|\| '-' \|\| bed_number` |
| `INSERT admission` | Admit | Identity and clinical fields, bed label, bed number, `admitted_at`, status `admitted`. `rate_used`, `pay_mode`, `settled_amount`, and `discharged_at` stay null |
| `UPDATE admission` ward and bed | Transfer to a different bed | `ward_id`, `bed`, `bed_number` where status is `admitted` |
| `UPDATE admission` discharge | Discharge of an admitted row | `status = discharged`, `discharged_at`, `settled_amount`, `pay_mode`, `rate_used` |

No delete method. No update of patient demographics after admit.

Live tables (`V26__ward_capacity.sql:7-59`):

- `ward`: PK `id`. FK `pharmacy_id` → `pharmacy(id)` ON DELETE CASCADE. Unique `(pharmacy_id, code_key)`. Checks: beds 1–200, `beds_held >= 0 AND beds_held <= beds`, `daily_rate >= 0`. Index `(pharmacy_id, lower(name), lower(code))`. Name is not unique.
- `admission`: PK `id`. FK `pharmacy_id` ON DELETE CASCADE. FK `ward_id` → `ward(id)` ON DELETE RESTRICT. Checks: status in `admitted`/`discharged`, payer in `self`/`insurance`, `bed_number >= 1`. Partial unique index `(pharmacy_id, uhid_key) WHERE status = 'admitted'`. Index `(pharmacy_id, status, admitted_at DESC)`. No unique index on `(ward_id, bed_number)` for admitted rows.

`V25` also created `bed`, `inpatient`, and `admission_segment`, with a required `department_id` and `doctor_id`. `V26` drops those tables before creating the live ones (`V26__ward_capacity.sql:1-5`). There is no `INSERT … SELECT` that copies rows. Confidence: High.

Transactions. `createWard`, `updateWard`, `admit`, `transfer`, and `discharge` are `@Transactional` with no explicit isolation or propagation (`WardService.java:54`, `75`, `119`, `162`, `203`). `ApiProblem` is a `RuntimeException`, so a thrown 4xx rolls the transaction back. List and get are not transactional. The pharmacy `FOR UPDATE` lock is taken inside the write transaction, after validation and before the bed or code check. Confidence: High.

Events: N/A, because this module publishes and consumes none.

Sensitive data. An admission stores patient name, phone, age, gender, UHID, diagnosis, insurer, and policy number in plaintext columns. Responses return those fields to any caller who passes `wards:read`. This module does not encrypt them, mask them, or write them to a log line of its own. The integration test and the Bruno admit request contain synthetic patient names and phone numbers; those values are not repeated here.

Lineage. JSON body → `WardRules` trim, case, and defaults → `WardStore` insert or update → `WardViews` string money and day count → JSON. Open money is recomputed on read from the current ward rate. Discharge money is stored and then read back.

The pharmacy delete graph is: deleting `pharmacy` cascades to `ward` and to `admission`, while `admission.ward_id` restricts a ward delete. This module has no delete API and no test that deletes a pharmacy which still has an admission. The outcome of that delete is not established here. Confidence: High on the constraint text, Low on the runtime result.

## 7. Logging, Monitoring and Error Handling

This module does not create a logger. No `log` call exists under `pharmacy_server_wards`. Admit, transfer, discharge, and ward edits are not written to an audit log, and the tables have no actor column.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| warn | `Rejected request <requestId>` | `ApiExceptionHandler.java:27` | Request id only. The exception message is not in that template | An `IllegalArgumentException`. Wards code catches the UUID and number failures it throws and does not emit this |
| error | `Unhandled error <requestId>` plus the exception | `ApiExceptionHandler.java:40` | Request id and the exception | Any other exception that is not `ApiProblem` and not an `ErrorResponse` |

Process log format is `level [requestId=…]` (`application.yml:25-27`). Profile `prod` switches the console to ECS JSON (`application-prod.yml:1-4`). `RequestIdFilter` puts `requestId` on the MDC (`RequestIdFilter.java:19-31`).

Metrics and traces: N/A for this module, because it defines none. Health is the process actuator, not a ward check.

Error handling. Domain failures are `ApiProblem` and become the body in section 4.0. `DataIntegrityViolationException` on ward writes and on admit is caught and replaced by a 409; the original exception is not chained (`WardService.java:69-70`, `156-157`). Discharge, transfer, and the bed-label rewrite do not catch it and do not check the JDBC update count. A second guard is the SQL `AND status = 'admitted'` on move and discharge (`WardStore.java:241`, `WardStore.java:263`). Under the pharmacy lock, a concurrent writer on the same pharmacy waits. Confidence: High.

A discharged row whose `discharged_at` or `rate_used` is null reaches `WardRules.days` or `money` with a null and is not caught in `admissionView` (`WardService.java:265-269`). The discharge method itself always sets both. A direct SQL row that does not is not handled here.

Sensitive data in logs. The module's own code does not log patient fields. The unhandled-error path logs the exception object. A database exception on that path can include statement text. Severity: Medium, and only on the uncaught path. Normal 4xx responses do not log the detail.

## 8. Security Considerations

Authentication is the Bearer access token processed by `JwtFilter` on `local`, `prod`, and `identity-it`. CSRF is disabled and the session policy is stateless (`IdentityConfiguration.java:93-96`). `OpenSecurityConfig` permits every request and is active only when the profile is not one of those three (`OpenSecurityConfig.java:12-19`). On the profiles where wards actually load, that permit-all chain is not the one registered. Confidence: High.

Authorization is the pharmacy-member check, the hospital-type check, and one permission key per action. Owners are not filtered by key. There is no method-security annotation on the controller. The pharmacy id cannot be chosen in the body; it is the principal's id, and SQL includes it. A UUID from another pharmacy returns 404. Confidence: High. That is the IDOR control for these routes.

Input. JSON is read field by field. SQL uses bound parameters. The only SQL text that changes is the static presence of `AND id <> :except` (`WardStore.java:70-73`, `WardStore.java:168-178`). User strings are not concatenated into SQL. Bed labels are rebuilt from the stored code and an integer.

Secrets. This module reads no secret. Datasource passwords and the JWT secret live in app profile configuration and are not recorded here.

Access-control gaps. Platform admins do not pass `Access.pharmacyMember`. A staff user with only `wards:read` can read diagnosis, phone, insurer, and policy number. The integration test shows that reader cannot admit (`WardsFlowIT.java:108-113`). No rate limit is implemented on these routes.

`.cursor/skills/medmate-server/SKILL.md` says the server has no Spring Security and no Flyway. This module's routes are protected by the identity security chain, and its schema is Flyway `V25` and `V26`. The skill sentence and the code disagree. Confidence: High.

## 9. Testing and Quality

| Test | What it covers | What it does not cover |
| --- | --- | --- |
| `WardRulesTest.chargeUsesTheWholeStayAndAtLeastOneDay` | 0 ms, exactly 24 h, 24 h plus 1 ms, charge `1000.00 * 3`, zero rate | Discharge HTTP, timezone |
| `WardRulesTest.lastLabelsAreHeldAndCannotCoverAnOccupiedBed` | Held tail for 10 beds and 2 held, three `assignProblem` messages, three `capacityProblem` cases, bed label | Transfer inside a maintenance ward |
| `WardRulesTest.createDefaultsAndDischargeMode` | Create trims the name, upper-cases `ort`, defaults category, rate, held, and maintenance; `payMode` null, `cash`, and `khata` | Insurance payer, age, gender, code charset |
| `WardsFlowIT.hospitalWardAdmitsTransfersAndDischarges` | 201 create, held bed 400, admit 201 with one-day charge, UHID case conflict 409, transfer 200, discharge 200, list empty after discharge, reader 403 on admit, retail pharmacy 403 | Get-by-id, maintenance flag, code rewrite, insurance, zero-rate discharge, bad UUID, cross-pharmacy id, overflow |

`WardsFlowIT` is `@SpringBootTest` with profile `identity-it` and a Postgres container when `docker info` succeeds, otherwise a local URL (`WardDatabase.java:12-30`). It signs in through OTP and creates a staff user. Fixture phone numbers, the staff PIN, and the patient name are synthetic and are not copied here.

Untested critical paths: maintenance blocking admit and cross-ward transfer; the intra-ward maintenance exception; code change rewriting bed labels; discharge at a zero rate; `payMode` required when the amount is positive; get of a discharged admission; rate change while a patient is admitted; pharmacy lock under two concurrent admits.

Code smells. `WardService.require` repeats the same pharmacy load and hospital check on every call. That is one method, not six copies. `DataIntegrityViolationException` handlers drop the cause. `WardService` builds responses and also owns transactions and locking; there is no separate repository interface. No dead Java method was found: the public store and rules methods are used by `WardService` or by `WardRulesTest`. No `TODO` or `FIXME`.

## 10. Gaps and Inconsistencies

Categories checked with no row: dead code, security hole in the pharmacy filter. Security notes that are not defects are in section 8.

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-WARDS-001 | data integrity | `V26` drops `ward`, `bed`, `inpatient`, `admission`, and `admission_segment` and creates new tables. It does not copy rows. | `V26__ward_capacity.sql:1-29` | High | A database that already applied `V25` and holds rows loses those rows on the next migrate. A brand-new database only drops empty tables created earlier in the same run. | Confirm whether `V25` has been applied anywhere with data before running `V26`. |
| GAP-WARDS-002 | data integrity | Two admitted patients can occupy the same bed number if a writer skips the pharmacy lock. The HTTP methods do take that lock before `bedTaken`. | `V26__ward_capacity.sql:29-59` has no bed unique index; `WardService.java:126-141` | Medium | The current routes are serialized per pharmacy. A later caller of `WardStore.insertAdmission` can double-book. | Add a partial unique index on admitted `(ward_id, bed_number)` if the lock is ever bypassed. |
| GAP-WARDS-003 | error handling | A bed label that does not match the ward code fails with `Bed is not free`, the same detail as an occupied bed. | `WardService.java:130-133`, `WardService.java:182-185` | Medium | A client cannot tell a typo from a taken bed. | Return a distinct detail when `bedNumber` is null. |
| GAP-WARDS-004 | error handling | An unknown ward id in a JSON body is 400 `Ward was not found`. An unknown ward id in the path is 404 with the same detail. A transfer body that is not an object uses the 400 detail as well. | `WardService.java:127-129`, `WardService.java:165-176`, `WardService.java:353-355` | Medium | Clients that branch on status treat a bad id and a missing path id differently for the same words. | Use 404 only when a parsed id is absent, and a validation detail when the body is unusable. |
| GAP-WARDS-005 | naming | On a discharged admission the JSON field `outstanding` is `settled_amount`. | `WardService.java:269` | Medium | A get-by-id after discharge reads as money still owed. The list hides these rows, so the list screen does not show it. | Expose the stored settlement under a field that means the amount collected. |
| GAP-WARDS-006 | missing functionality | `pay_mode` and `discharged_at` are written and are not on `AdmissionView`. | `WardViews.java:23-42`, `WardStore.java:260-263` | Medium | After discharge the API shows status, days, rate, and the settled figure, and does not show when or how it was paid. | Add the stored fields to the view if the discharge record is meant to be read back. |
| GAP-WARDS-007 | missing functionality | `GET /pharmacy/admissions` never returns `discharged` rows. There is no other history route. | `WardStore.java:189-194` | Medium | Discharge history is reachable only by id, and the partner console client does not call get-by-id. | Add a filter or a history route if discharged stays must be listed. |
| GAP-WARDS-008 | data integrity | Transfer overwrites ward and bed. The stay is then priced at the destination ward's current rate from the original `admitted_at`. `V25` had `admission_segment` with start, end, and `closed_by_transfer`; `V26` drops it. No actor id is stored. | `WardStore.java:236-248`, `WardService.java:214-216`, `V25__wards.sql:70-78`, `V26__ward_capacity.sql:1` | Medium | Days spent in a cheaper ward are included in the later ward's rate. There is no record of the previous bed. | Confirm whole-stay repricing. Persisting a segment is a new table, not a small patch. |
| GAP-WARDS-009 | logging | State changes are not logged and not attributed to an account. | No logger in the module; admission columns in `V26__ward_capacity.sql:29-51` | Medium | A dispute about who admitted or discharged a patient cannot be answered from this module's data or logs. | Record the actor id, or an audit line that does not include clinical free text. |
| GAP-WARDS-010 | error handling | `settled_amount` is `NUMERIC(14, 2)`. The maximum accepted daily rate times 2 days does not fit that column. Discharge does not catch the database error. | `WardRules.java:40`, `WardRules.java:231-233`, `V26__ward_capacity.sql:49`, `WardService.java:203-225` | Low | Only rates near the cap fail, and they fail as 500. The transaction rolls back, so the patient stays admitted. | Cap the charge, or catch the integrity error and return 400. |
| GAP-WARDS-011 | naming | The JSON field is `sister`. The length error says `Nurse name is too long`. | `WardRules.java:287`, `WardViews.java:17` | Low | API users look for a field named nurse. | Use one name in the field and the detail. |
| GAP-WARDS-012 | error handling | Any integrity violation on create, update, or admit becomes one 409, and the cause is discarded. | `WardService.java:69-70`, `156-157`, `369-375` | Low | A check-constraint failure is reported as a duplicate code or a duplicate admission. | Map known constraints, and keep the cause on the thrown problem. |
| GAP-WARDS-013 | performance | Both lists return every matching row. There is no page size. | `WardStore.java:95-99`, `WardStore.java:189-194` | Low | Admission count is bounded by occupied beds. Ward count is not. | Add paging if a hospital can create a large ward master. |
| GAP-WARDS-014 | data integrity | Two wards in one pharmacy may share a name. `V25` had a unique `name_key`. `V26` does not. | `V25__wards.sql:9`, `V26__ward_capacity.sql:7-25` | Low | Staff can create two wards with the same display name and different codes. | Add a unique name key if names are identifiers. |
| GAP-WARDS-015 | hardcoded | The Spring `Clock` bean is `Clock.systemUTC()`, and `WardService` also constructs `Clock.systemUTC()` itself, so the bean is not the one the service uses. | `WardService.java:33-36`, `IdentityConfiguration.java:39-41` | Low | A test or a later offset clock will not move ward timestamps. | Inject the existing `Clock` bean. |
| GAP-WARDS-016 | resilience | Create and admit have no idempotency key. A retry after a lost 201 uses a new UUID and then hits 409 if the code or UHID was saved. | `WardService.java:66-70`, `WardService.java:147-157` | Low | The client cannot tell "duplicate" from "the first call succeeded and the response was lost" without searching the list. | Return the existing row when the same natural key is posted again, if retries are required. |
| GAP-WARDS-017 | contract mismatch | The partner console mutation type requires `gender` and offers a fixed insurer list. The server treats gender as optional and stores any insurer string up to 100 characters. The page subtitle says "beds & dispensing". This module has no dispensing route. | `wards.api.ts:34-40`, `model.ts:12-23`, `routeConfig.tsx:108`, `WardRules.java:110-113` | Low | The UI requires gender; the server allows it to be omitted. The server accepts any insurer string up to 100 characters. The subtitle describes dispensing, and this module has no dispensing route. | Align the client type with the server, or enforce the insurer list on the server if it is a rule. |
| GAP-WARDS-018 | validation | `payMode` is not checked against `payerType`. A `self` admission can be discharged with `insurance`, and the reverse. | `WardService.java:205-224`, `WardRules.java:130-135` | Low | The stored payer and the stored payment mode can disagree. | Add the cross-check if the business treats them as one decision. |
| GAP-WARDS-019 | data integrity | Pharmacy delete cascades to both `ward` and `admission`, while `admission.ward_id` is ON DELETE RESTRICT. No test covers a pharmacy that still has an admission. | `V26__ward_capacity.sql:9`, `V26__ward_capacity.sql:31-32` | Low | Deleting a hospital pharmacy may fail or may depend on FK order. This module never issues that delete. | Decide the delete order and add a migration test if pharmacies with admissions can be removed. |
| GAP-WARDS-020 | resilience | `admissionView` assumes a discharged row has `dischargedAt` and a non-null rate. The API discharge path sets them. The table does not require them. | `WardService.java:265-269`, `V26__ward_capacity.sql:48-51` | Low | A hand-edited row makes get-by-id throw, which becomes 500. | Require the columns when status is `discharged`, or null-guard the view. |

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-WARDS-001 | `V25` required a department and a doctor id. The live API stores a doctor name and no department. Should a ward belong to a department, and should the doctor be an id from the doctors module? |
| OQ-WARDS-002 | Should the daily rate freeze when the patient is admitted? Today an edit to the ward rate, and a transfer onto a ward with a different rate, reprices the whole stay. |
| OQ-WARDS-003 | Is a billed day a 24-hour UTC span, which is what `WardRules.days` implements, or a calendar day in the hospital's timezone? |
| OQ-WARDS-004 | Should discharge create a bill, a payment, or a CRM patient? The code only updates the admission row. The partner console subtitle also says dispensing, and there is no dispense route. |
| OQ-WARDS-005 | Should a transfer between beds of a ward that is under maintenance be refused? The code allows it and refuses maintenance only for a new admit or a move onto another ward. |
| OQ-WARDS-006 | Should staff list discharged admissions, or is get-by-id enough? |
| OQ-WARDS-007 | Is UHID the patient identity? The same phone can be admitted twice under two UHIDs, and a discharged UHID can be admitted again. |
| OQ-WARDS-008 | Should a platform admin operate wards? Those accounts receive the action 403. |
| OQ-WARDS-009 | Has any deployed database applied `V25` and stored rows that `V26` would drop? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Ward | A named, coded unit with a bed count, a daily rate, and a maintenance flag. Not a row in `department`. |
| Bed | The string `<code>-<number>` plus `bed_number`. There is no `bed` table after `V26`. |
| Beds held | The highest `bedsHeld` bed numbers. They cannot be assigned. The maintenance flag is a separate switch. |
| UHID | The admission identity. Uniqueness is per pharmacy among rows with status `admitted`, case-insensitive. |
| Sister | The JSON name for the nurse label. |
| Admitted | Open stay. The only status the list returns, and the only status transfer and discharge accept. |
| Discharged | Closed stay. Charge stored in `settled_amount`. The JSON field that carries it is `outstanding`. |
| Outstanding | Computed open charge, or the stored settlement after discharge. |
| Payer | `self` or `insurance` on the admission. Independent of discharge `payMode`. |
| Pay mode | `cash`, `upi`, `card`, or `insurance` stored at discharge when the charge is positive. |
| Hospital | The only `pharmacy_type` allowed to call these routes. |

### Files reviewed

- `apps/pharmacy_server/pharmacy_server_wards/pom.xml`
- `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/WardRules.java`
- `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/store/WardStore.java`
- `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardController.java`
- `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardService.java`
- `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardViews.java`
- `apps/pharmacy_server/pharmacy_server_wards/src/main/resources/db/migration/V25__wards.sql`
- `apps/pharmacy_server/pharmacy_server_wards/src/main/resources/db/migration/V26__ward_capacity.sql`
- `apps/pharmacy_server/pharmacy_server_wards/src/test/java/in/medmate/pharmacy_server/wards/WardRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/wards/WardsFlowIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/wards/WardDatabase.java`
- `apps/pharmacy_server/pom.xml` (versions and module list)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/LocalDataSourceConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/AccountPrincipal.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/AccountAuthentication.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/AccountType.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/PharmacyRole.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/PharmacyPermissions.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/BlockRules.java` (lines 56-62)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/session/AccountDirectory.java` (lines 19-110)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/store/PharmacyStore.java` (`PharmacyRow` and `findById`)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/pharmacy/PharmacyRules.java` (line 41, `PHARMACY_TYPES`)
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `bruno/pharmacy-server/wards/` (all seven files)
- `apps/partnerconsole/src/features/wards/wards.api.ts`
- `apps/partnerconsole/src/features/wards/model.ts`
- `apps/partnerconsole/src/app/routes/routeConfig.tsx` (wards route)
- `apps/partnerconsole/src/app/routes/AppRouter.tsx` (wards gate, from search)
- `docs/modules/_module-inventory.md` (wards rows)

Flyway version numbers `V20` through `V29` were listed to confirm `V25` and `V26` are not reused by another module. Those other SQL files were not read.
