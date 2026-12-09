# Module: Employees

Evidence date: 2026-12-08. Scope is the Maven module `pharmacy_server_employees` plus the callers and identity types it actually uses. Behavior below is what the code does. Intent is marked only where the code does not say.

Confidence is **High** unless a sentence says Medium or Low. Line ranges are `path:start-end` inside the repo.

## 1. Overview

A pharmacy keeps a personnel register that is not the same thing as a staff login. Each person belongs to one pharmacy, receives a code such as `EMP-001`, and stores a fixed job title, employment type, integer salary, status (`active` or `inactive`), contact and identity fields, one photo, and any number of labelled documents. The same responses include a workplace block (pharmacy name, address, and logo link) that the partner console uses for an ID card. Setting status to `inactive` leaves the row, the photo, and the documents in place; this module has no delete route.

Technically this is `in.medmate:pharmacy_server_employees` (`apps/pharmacy_server/pharmacy_server_employees`), Java 21, Spring Boot 3.5.6 (`apps/pharmacy_server/pom.xml:9-10`, `apps/pharmacy_server/pom.xml:52`). HTTP is a `@RestController`, rules are a plain `EmployeeRules` type, and persistence is `JdbcClient` SQL, not JPA. Beans exist only on profiles `local`, `prod`, and `identity-it` (`EmployeeController.java:29-30`). Maven depends on `pharmacy_server_shared` and `pharmacy_server_identity` (`pom.xml:16-26`). There is no Spring Modulith metadata and no `package-info.java`.

**Owner.** No `CODEOWNERS` file exists in the repo (find for `CODEOWNERS` returned nothing). Git history for this module path is one commit: `03e8254`, 2026-11-25, author name Sanskar, subject "Add pharmacy_server so the pharmacy API can deploy with Garage uploads." That is the commit author. The code does not name a product owner.

**Maturity.** The routes are on the runnable server for `local` and `prod`, and the partner console calls them. Rules have a unit test. One full-process IT covers codes, permission denials, a bad upload, and pharmacy isolation. There is no controller slice, no store test, no audit table, no metrics, and no scheduled job. Schema changes after `V7__employees.sql` were not found.

**Confidence:** High for behavior and for the single git author. Low for treating that author as an ongoing owner.

## 2. Where It Is Used

### Inbound

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Partner console | HTTP `GET/POST/PATCH /pharmacy/employees` | List, create, and update the signed-in pharmacy's people. The page route is `/employees` and opens only for an owner or `employees:read`. | `apps/partnerconsole/src/features/employees/employees.api.ts:10-24`, `model.ts:140-145`, `pages/EmployeesPage/EmployeesPage.tsx:76-86` |
| Inbound | Bruno collection `employees` | HTTP JSON, bearer attached by the collection script | Manual list, create, and update | `bruno/pharmacy-server/employees/` |
| Inbound | `JwtFilter`, `PharmacyGateFilter` | Servlet filters on the identity security chain | Reject a missing or bad session, a disabled account, a restricted pharmacy, and a pharmacy that is not approved | `JwtFilter.java:32-80`, `PharmacyGateFilter.java:27-34`, `IdentityConfiguration.java:90-127` |
| Inbound | `pharmacy_server_app` | Component scan of `in.medmate.pharmacy_server` | Mounts this controller. Production app code does not call `EmployeeService`. The app module holds `EmployeeFlowIT`. | `EmployeeController.java:29-30`, `EmployeeFlowIT.java:32-34` |

### Outbound

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Outbound | `shared` | `ApiProblem` thrown, mapped by `ApiExceptionHandler` | `ProblemDetail` errors | `EmployeeService.java:344-354`, `ApiExceptionHandler.java:17-22` |
| Outbound | `identity` `Access` | In-process static call | Owner bypass or staff permission key | `EmployeeService.java:301-316`, `Access.java:30-48` |
| Outbound | `identity` `Current` | In-process | Requires an `AccountPrincipal` | `EmployeeController.java:41`, `Current.java:12-17` |
| Outbound | `identity` `PharmacyStore` | JDBC through `application(pharmacyId)` | Workplace name, tagline, address, city, state, phone, logo | `EmployeeService.java:207-218`, `PharmacyStore.java:237-250` |
| Outbound | `identity` `DocumentStore` | `put` / `get` / `delete` / `url` | Photo and document bytes. Memory store when the upload bucket is blank; S3 otherwise | `EmployeeService.java:157-174`, `S3StorageClients.java:19-23` |
| Outbound | `identity` `MedmateIdentityProperties` | `uploadPrefix()` | Object-key prefix, default `app-uploads/medmate-server` | `EmployeeService.java:297-298`, `MedmateIdentityProperties.java:24-28` |
| Outbound | `identity` `Clock` | `clock.instant()` | `employee_document.created_at` | `EmployeeService.java:196`, `IdentityConfiguration.java:39-41` |
| Outbound | Postgres `pharmacy` | `SELECT id … FOR UPDATE` on create | Serializes code allocation and checks the pharmacy row exists | `EmployeeStore.java:83-88` |
| Outbound | Postgres `employee`, `employee_document` | Insert, update, select | The register | `EmployeeStore.java:98-190`, `V7__employees.sql:1-45` |

### Reads this module does not expose

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Used by | `oversight` `InsightStore` | Direct SQL `FROM employee`. The oversight POM does not depend on `pharmacy_server_employees` | Counts by status and employment for pharmacy insights | `InsightStore.java:287-314`, `pharmacy_server_oversight/pom.xml:16-33` |
| Used by | Admin pharmacy activity | Renders `people.employees` from the insight payload, not from `/pharmacy/employees` | Active, inactive, full-time, part-time, contract counts | `InsightViews.java:122`, `apps/admin/src/features/pharmacies/components/PharmacyActivity/PharmacyActivity.tsx:149-153` |

No other `apps/pharmacy_server` Java file reads or writes `employee` (search for `FROM employee` and `EmployeeStore`). Reports, billing, dashboard, and stock do not reference this table. There is no Kafka, application event, or `@Scheduled` job in this module (no logger, meter, or scheduler imports under `pharmacy_server_employees/src`).

```mermaid
flowchart LR
  console["partnerconsole /employees"] -->|JSON or multipart| controller["EmployeeController"]
  bruno["Bruno employees"] -->|JSON| controller
  filters["JwtFilter and PharmacyGateFilter"] --> controller
  controller --> rules["EmployeeRules"]
  controller --> service["EmployeeService"]
  service --> access["Access.pharmacy"]
  service --> pharmacy["PharmacyStore.application"]
  service --> blobs["DocumentStore memory or S3"]
  service --> jdbc["EmployeeStore"]
  jdbc --> tables["employee and employee_document"]
  oversight["InsightStore"] -->|SELECT counts| tables
  admin["Admin pharmacy activity"] -->|insight JSON| oversight
```

**Confidence:** High for the edges that were read. Medium for "no other server module writes the table": that is a repo search of `*.java` and `*.sql`, not a running database.

## 3. What It Contains

| File | Role |
| --- | --- |
| `pom.xml` | Artifact `pharmacy_server_employees`. Depends on shared, identity, `spring-boot-starter-web`, `spring-boot-starter-jdbc`, and test starter. |
| `src/main/java/.../employees/EmployeeRules.java` | Permission key constants, closed catalogs, code format, create/update validation, file checks. No Spring. |
| `src/main/java/.../employees/web/EmployeeController.java` | Eight mappings under `/pharmacy/employees`. Multipart fields are copied into a JSON object before the service sees them. |
| `src/main/java/.../employees/web/EmployeeService.java` | Permission checks, code allocation, photo and document writes, workplace and link shaping. |
| `src/main/java/.../employees/web/EmployeeViews.java` | Response records. The person code is the JSON field `id`. |
| `src/main/java/.../employees/store/EmployeeStore.java` | JDBC reads and writes. Profiles `local`, `prod`, `identity-it`. |
| `src/main/resources/db/migration/V7__employees.sql` | Creates `employee` and `employee_document`. No later employee migration was found. |
| `src/test/java/.../employees/EmployeeRulesTest.java` | Unit tests for codes, IFSC, inactive-transition flags, and file checks. |
| `pharmacy_server_app/src/test/.../employees/EmployeeFlowIT.java` | Full-process IT on profile `identity-it`. |
| `pharmacy_server_app/src/test/.../employees/EmployeeDatabase.java` | Testcontainers Postgres 16, or a fallback local URL if `docker info` fails. |

### Key types

- `EmployeeRules.Values` holds the columns the API can change (`EmployeeRules.java:79-101`).
- `EmployeeRules.Prepared` is `values`, `problem`, `needsUpdate`, `setsInactive` (`EmployeeRules.java:103-108`).
- `EmployeeRules.Upload` is filename, content type, and bytes. `DocumentUpload` adds a label (`EmployeeRules.java:75-77`).
- `EmployeeStore.EmployeeRow` maps one `employee` row. `DocumentRow` maps one document. `Photo` is the three photo columns (`EmployeeStore.java:25-81`, `EmployeeStore.java:207`).
- `EmployeeViews.ListResponse` is `workplace` plus `employees`. `OneResponse` is `workplace` plus `employee`. `StoredFile` is the raw download (`EmployeeViews.java:10-48`).

### Catalogs (exact strings)

Positions (`EmployeeRules.java:21-29`): `Owner`, `Manager`, `Pharmacist`, `Cashier`, `Delivery Executive`, `Store Helper`, `Accountant`, `Housekeeping`.

Employment (`EmployeeRules.java:31`): `Full-time`, `Part-time`, `Contract`.

Status: `active`, `inactive` (`EmployeeRules.java:133`, `V7__employees.sql:30`).

Blood groups (`EmployeeRules.java:33-34`): `A+`, `A−`, `B+`, `B−`, `AB+`, `AB−`, `O+`, `O−`. The minus sign is Unicode U+2212 (`A\u2212` in source), not ASCII `-`.

Document labels (`EmployeeRules.java:36-46`): `Aadhaar card`, `PAN card`, `Pharmacist licence`, `Appointment letter`, `Educational certificate`, `Experience letter`, `Bank passbook`, `Address proof`, `Photograph`, `Other`.

Permission keys (`EmployeeRules.java:13-16`, also `PharmacyPermissions.java:14-17`): `employees:read`, `employees:create`, `employees:update`, `employees:delete`.

### Config, jobs, events

This module has no `application.yml` and no `@Configuration`. It uses process settings:

- Profiles `local`, `prod`, `identity-it` register the controller, service, and store. `IdentityConfiguration` is the same profiles and builds the security chain and the `Clock` (`IdentityConfiguration.java:33-41`).
- `OpenSecurityConfig` is `!local & !prod & !identity-it` and permits every request, but these beans are not created on that profile (`OpenSecurityConfig.java:11-19`).
- Multipart limits: 6MB per file, 40MB per request (`application.yml:16-18`). Module rules are tighter: photo 2MB, document 5MB (`EmployeeRules.java:18-19`).
- Problem details are enabled (`application.yml:21-23`).
- Upload bucket empty selects `MemoryDocumentStore` (`S3StorageClients.java:19-23`). `application-local.yml:23-26` and `application-identity-it.yml:22-25` set an empty bucket and prefix `app-uploads/medmate-server`. Prod reads bucket, prefix, region, and keys from the environment (`application-prod.yml:27-35`). Secret values are not copied here.
- CORS for `/**` is process-wide (`ApiCorsConfiguration.java:14-31`).
- Jobs: none. Domain events: none. Caches: none in this module.

**Confidence:** High.

## 4. Interfaces

Eight handler methods. Six URL paths. Create and update each have a JSON method and a multipart method. There is no `PUT`, no `DELETE`, no list query parameters, and no `Location` header on 201.

Base URL is the server root (port 8080, no context path in `application.yml:1-2`).

### 4.0 Shared behavior

**Auth chain, in order, for every handler.** Confidence High for these bodies because the filters and `Current` set them.

1. `RequestIdFilter` stores `X-Request-Id` when it matches `^[A-Za-z0-9._-]{1,64}$`, otherwise a random UUID, and echoes it on the response (`RequestIdFilter.java:24-26`, `RequestIds.java:12-19`).
2. No `Authorization: Bearer` header: `JwtFilter` does not authenticate (`JwtFilter.java:38-41`). The chain then requires authentication (`IdentityConfiguration.java:114-115`) and the entry point writes 401.

```json
{"type":"about:blank","title":"Unauthorized","status":401,"detail":"Sign in is required","requestId":"<id>"}
```

That key order is what `ProblemResponses.write` emits (`ProblemResponses.java:21-29`).

3. Bearer present but not parsed, account missing, or account disabled: 401, title `Unauthorized`, detail `Session was not accepted` (`JwtFilter.java:44-72`).
4. Staff whose pharmacy owner is restricted: 401, detail `This pharmacy is restricted.` including the period (`JwtFilter.java:75-77`).
5. Authenticated pharmacy account whose verification status is not `APPROVED`: 403, title `Forbidden`, detail `Pharmacy is not approved` (`PharmacyGateFilter.java:27-33`). `/pharmacy/employees` is not in that filter's allow list (`PharmacyGateFilter.java:36-64`).
6. If a principal reaches the method and is not an `AccountPrincipal`: 401, detail `Sign in is required` (`Current.java:12-17`). On `local` / `prod` / `identity-it` the chain already demands authentication, so this is the fallback.

`ApiProblem` from this module becomes `ProblemDetail` with that status, the title passed in, the detail as the message, and `requestId`. The handler does not set `instance` and does not log the `ApiProblem` (`ApiExceptionHandler.java:17-22`).

**Who may pass `Access.pharmacy`.** The account must be type pharmacy, not disabled, verification `APPROVED`, and the account's pharmacy id must be the target id. An owner is allowed every key. Staff must have that key in their permission set (`Access.java:39-48`). Admin, platform staff, and customer accounts fail this check. The service then returns 403 with the detail in the handler section, not 401.

**Pharmacy scope.** Every query uses `actor.pharmacyId()`. Another pharmacy's code is 404 `Employee was not found`, which `EmployeeFlowIT` asserts (`EmployeeFlowIT.java:105-112`).

**Not present on any handler.** No pagination, sort parameter, filter parameter, idempotency key, rate limit, API version, or `ETag`. Search for `RateLimiter`, Bucket4j, and Resilience4j in Java and YAML returned no matches. Sort is fixed in SQL (section 6). A retried `POST` inserts another person.

**Framework errors this module does not build.** Confidence Medium: the JSON was not executed in this pass. `spring.mvc.problemdetails.enabled` is true.

| Trigger | Handlers | What the module does |
| --- | --- | --- |
| Body content type is neither `application/json` nor `multipart/form-data` on create or update | Four write methods | No `consumes` match. Spring reports an unsupported media type. The module does not catch it. |
| JSON body missing or not parseable | JSON create and JSON update | `@RequestBody` is required. The module does not catch `HttpMessageNotReadableException`. |
| `{documentId}` is not a UUID | Document download | `@PathVariable UUID`. The module does not catch a type mismatch. |
| One part bigger than 6MB, or the request bigger than 40MB | Multipart create and update | Servlet limit before `EmployeeRules`. The module's own "File is too large" applies only after the bytes are read, at 2MB for a photo and 5MB for a document. |

An exception that is not an `ErrorResponse` becomes 500, title `Unexpected error`, detail `Unexpected error`, and is logged with the stack (`ApiExceptionHandler.java:34-43`).

### 4.1 `GET /pharmacy/employees`

`EmployeeController.java:39-42`. Auth: shared chain, then `employees:read`. Owner counts as allowed.

**Request.** No query, no body.

**Success 200.** `EmployeeViews.ListResponse`: `workplace` and `employees`. Every row for that pharmacy, including `inactive`. Order is the numeric suffix of `code` (`EmployeeStore.java:98-99`). Each person is an `EmployeeView` (fields in 4.2). `photo` is null when `photo_key` is null. `documents` is a list, possibly empty, ordered by `created_at`, `id` within the pharmacy-wide document query (`EmployeeStore.java:113-120`).

**Errors.**

| Trigger | HTTP | Title | Detail |
| --- | --- | --- | --- |
| Shared 401 and unapproved 403 | 401 or 403 | as in 4.0 | as in 4.0 |
| Not an allowed pharmacy actor, or staff without `employees:read` | 403 | Forbidden | `Employees cannot be read` |
| SQL sort cast fails because a code is not `EMP-` plus an integer | 500 | Unexpected error | `Unexpected error` |

`EmployeeFlowIT` asserts a reader with only `employees:read` gets 200 and two people ordered `EMP-001` then `EMP-002` (`EmployeeFlowIT.java:75-78`).

**Example** (fictional; shape matches `EmployeeViews` and the IT's `EMP-001` / `Full-time` / `active` / salary 0):

```json
{
  "workplace": {
    "name": "Example Pharmacy",
    "tagline": "",
    "address": "12 Market Road",
    "city": "Kochi",
    "state": "Kerala",
    "phone": "9000000000",
    "logoUrl": null
  },
  "employees": [
    {
      "id": "EMP-001",
      "name": "Anjali Menon",
      "position": "Pharmacist",
      "department": null,
      "phone": "9886012345",
      "email": null,
      "address": null,
      "dob": null,
      "joinedOn": null,
      "employment": "Full-time",
      "salary": 0,
      "status": "active",
      "pan": null,
      "aadhaar": null,
      "bankName": null,
      "accountName": null,
      "accountNumber": null,
      "ifsc": null,
      "upi": null,
      "emergencyName": null,
      "emergencyPhone": null,
      "note": null,
      "bloodGroup": null,
      "photo": null,
      "documents": []
    }
  ]
}
```

`workplace.phone` is the owner account's `account.phone`, because `PharmacyStore.application` selects `a.phone` (`PharmacyStore.java:240-248`, `PharmacyStore.java:709`). Null workplace strings are stored as `""` (`EmployeeService.java:340-342`). If the pharmacy application row is missing, every workplace string is `""` and `logoUrl` is null (`EmployeeService.java:218`).

`logoUrl` and file `url` values: when the store is an `S3DocumentStore`, a presigned GET URL with a 15-minute TTL (`S3DocumentStore.java:15`, `S3DocumentStore.java:52-58`). Otherwise a path on this API: logo `/pharmacies/{pharmacyId}/documents/logo`, photo `/pharmacy/employees/{code}/photo`, document `/pharmacy/employees/{code}/documents/{id}` (`EmployeeService.java:221-233`, `EmployeeService.java:290-294`).

### 4.2 `GET /pharmacy/employees/{code}`

`EmployeeController.java:44-47`. Auth: shared chain, then `employees:read`.

**Path.** `code` is a string. It is not checked against the `EMP-` pattern. Match is exact, including case.

**Success 200.** `OneResponse`: the same `workplace` and one `employee`. The code is JSON `id` (`EmployeeViews.java:17-18`). Document list is every document for the pharmacy, filtered in memory to this code (`EmployeeService.java:150-155`).

**Errors.** Shared 401 / unapproved 403. Missing `employees:read`: 403 `Employees cannot be read`. Unknown code in this pharmacy: 404 title `Not found`, detail `Employee was not found` (`EmployeeService.java:344-346`). IT asserts that detail for another pharmacy (`EmployeeFlowIT.java:109-112`).

### 4.3 `POST /pharmacy/employees` JSON

`EmployeeController.java:49-53`. `consumes` `application/json`. Auth: shared chain, then `employees:create`. If the resulting status is `inactive`, also `employees:delete`.

**Success 201.** `OneResponse` for the new person. No `Location` header. The server assigns `id`.

**Body fields.** A JSON object. Unknown fields are ignored. Strings are trimmed (`EmployeeRules.java:466-471`). A missing field and a JSON `null` are both "absent" (`EmployeeRules.java:462-464`). A present `""` is empty, not absent.

| Field | JSON type | Required | Constraints | Default when absent |
| --- | --- | --- | --- | --- |
| `name` | string | yes | trim, non-empty | 400 `Name is required` |
| `phone` | string | yes | trim, non-empty. No length, digits, or uniqueness check | 400 `Phone is required` |
| `position` | string | yes | One of the nine titles. Missing or unknown both use the same detail | 400 `Position is not recognised` |
| `employment` | string | no | `Full-time`, `Part-time`, `Contract`. Present `""` is rejected | `Full-time` |
| `status` | string | no | `active` or `inactive`. Present `""` is rejected | `active` |
| `salary` | integral JSON number | no | `0` through `Integer.MAX_VALUE`. Floats and numeric strings fail | `0` |
| `department`, `email`, `address`, `pan`, `aadhaar`, `bankName`, `accountName`, `accountNumber`, `upi`, `emergencyName`, `emergencyPhone`, `note` | string | no | trim; blank becomes null. No format check | null |
| `dob`, `joinedOn` | string | no | `yyyy-MM-dd` that `LocalDate` parses, or blank for null. No age or order check | null |
| `bloodGroup` | string | no | One of the eight labels, or blank for null | null |
| `ifsc` | string | no | Trimmed, uppercased, must match `^[A-Z]{4}0[A-Z0-9]{6}$`, or blank for null | null |
| `removePhoto` and file parts | — | — | Not read on the JSON create method. Files require multipart | ignored |

**Errors** after the shared chain. Checks run in this order (`EmployeeService.java:68-87`): create permission, then field problem, then file problem (no files on this method), then inactive permission, then pharmacy row.

| Trigger | HTTP | Detail |
| --- | --- | --- |
| No `employees:create` | 403 | `Employees cannot be created` |
| Body null or not a JSON object, or blank name | 400 | `Name is required` |
| Blank phone | 400 | `Phone is required` |
| Position missing, blank, or not in the list | 400 | `Position is not recognised` |
| Employment present but not in the list | 400 | `Employment type is not recognised` |
| Status present but not `active` or `inactive` | 400 | `Status is not recognised` |
| Salary present but not an integral number in range | 400 | `Salary must be zero or more` |
| Blood group present, non-blank, and not in the list | 400 | `Blood group is not recognised` |
| `dob` or `joinedOn` present, non-blank, and not a real ISO date | 400 | `Date is invalid` |
| IFSC present, non-blank, and not the pattern | 400 | `Invalid IFSC` |
| Status resolves to `inactive` and the actor lacks `employees:delete` | 403 | `Employees cannot be set inactive` |
| `pharmacy` row for the actor's id is missing | 404 | `Pharmacy was not found` |

Title is `Bad request`, `Forbidden`, or `Not found` matching the status (`EmployeeService.java:348-354`). IT asserts 201 for a minimal pharmacist body, 403 `Employees cannot be created` for a read-only staff member, and that a rejected multipart create does not add a row (`EmployeeFlowIT.java:80-86`, `EmployeeFlowIT.java:99-103`).

**Example request.**

```json
{"name":"Anjali Menon","phone":"9886012345","position":"Pharmacist"}
```

**Example success.** 201, body as in 4.2: `employee.id` `EMP-001`, `employment` `Full-time`, `status` `active`, `salary` `0`, plus `workplace`. Those four values are what the IT asserts (`EmployeeFlowIT.java:65-70`).

### 4.4 `POST /pharmacy/employees` multipart

`EmployeeController.java:55-113`. `consumes` `multipart/form-data`. Same service method as 4.3.

**Parts.** Every text field in the 4.3 table is a form field with `required = false`. Omitted fields are omitted from the JSON object the service sees, so the same defaults apply. Extra behavior:

| Part | Type | Required | Constraints |
| --- | --- | --- | --- |
| `salary` | text | no | `Integer.parseInt` after trim. A non-integer is put back as a string and then fails with `Salary must be zero or more` (`EmployeeController.java:237-242`) |
| `photo` | file | no | Empty file is ignored. JPEG or PNG (content type, `image/jpg` normalized to `image/jpeg`), at most 2,097,152 bytes |
| `documents` | repeated file | no | Empty files are dropped. JPEG, PNG, or PDF, at most 5,242,880 bytes |
| `documentTypes` | repeated text | with files | Same count as non-empty files, same order. Each label must be in the document catalog |

Content type is the part's type with parameters stripped and lowercased (`EmployeeRules.java:314-322`). The filename is stored trimmed, or `photo` / `document` when blank (`EmployeeService.java:333-337`). The object key does not use the filename.

**Errors** in addition to 4.3:

| Trigger | HTTP | Detail |
| --- | --- | --- |
| Non-empty file count differs from `documentTypes` count | 400 | `Each document needs a type` |
| Label missing or not in the catalog | 400 | `Document type is not recognised` |
| Photo or document content type not allowed, or a document upload has no bytes | 400 | `File type is not allowed` |
| Photo over 2MB or document over 5MB | 400 | `File is too large` |

IT posts `documentTypes` `Aadhaar card` with a `text/plain` file and asserts 400 detail `File type is not allowed`, and the list stays at two people (`EmployeeFlowIT.java:99-103`, `EmployeeFlowIT.java:143-158`).

A new photo is stored at `{prefix}/employee-documents/{pharmacyId}/{code}/photo`. Each document uses a new UUID in place of `photo` (`EmployeeService.java:184-196`, `EmployeeService.java:297-298`).

### 4.5 `PATCH /pharmacy/employees/{code}` JSON

`EmployeeController.java:115-119`. Auth: shared chain. The actor must hold at least one of `employees:read`, `employees:create`, `employees:update`, `employees:delete`, or the response is 403 `Employees cannot be updated` before the lookup (`EmployeeService.java:97-105`).

**Success 200.** `OneResponse` of the row after the write. The write is the full column set, not a patched subset of SQL (`EmployeeStore.java:146-164`).

**Body.** Same fields as create, all optional. Absent and JSON `null` keep the stored value. A present field replaces it. Present `""` on an optional text field stores null. `name` and `phone` cannot be cleared. `removePhoto` is read by the service, not by `EmployeeRules`: JSON boolean via `JsonNode.asBoolean()`, and only when no new photo bytes are present (`EmployeeService.java:319-326`). The JSON method always passes a null photo, so a boolean `removePhoto: true` clears the photo.

Permission after a valid body (`EmployeeService.java:113-119`, `EmployeeRules.java:284-286`):

- Changing any field other than a pure transition to `inactive`, or changing files, requires `employees:update`. Otherwise 403 `Employees cannot be updated`.
- A transition from not-`inactive` to `inactive` sets `setsInactive`. That requires `employees:delete`. Otherwise 403 `Employees cannot be set inactive`.
- Status-only transition to `inactive` has `needsUpdate == false`, so `employees:update` is not required.
- Sending `status: inactive` when the row is already inactive does not set `setsInactive`. It still counts as an update, so `employees:update` is required.
- A body that is not a JSON object is treated as "no field changes" but `needsUpdate` is true, so `employees:update` is required and the stored values are written back (`EmployeeRules.java:187-188`).

`salary` on update, when present, uses the same integral-number rule. There is no "leave salary unchanged" once the field is present.

**Errors.**

| Trigger | HTTP | Detail |
| --- | --- | --- |
| None of the four keys | 403 | `Employees cannot be updated` |
| Code not in this pharmacy | 404 | `Employee was not found` |
| Same field failures as create, only for fields that are present | 400 | the same details |
| Field or file change without `employees:update` | 403 | `Employees cannot be updated` |
| Transition to `inactive` without `employees:delete` | 403 | `Employees cannot be set inactive` |

Field checks run before the update and delete permission checks (`EmployeeService.java:105-119`). A staff member who has `employees:create` but not `employees:update` can receive 400 for a bad body of an existing code, or 404 for a missing code, and 403 only when the body would have been applied.

IT: staff with only `employees:update` who send `{"status":"inactive"}` get 403 `Employees cannot be set inactive`, and the row stays `active` (`EmployeeFlowIT.java:88-97`).

### 4.6 `PATCH /pharmacy/employees/{code}` multipart

`EmployeeController.java:121-181`. Same service method as 4.5.

Text fields match 4.4, plus `removePhoto`. The controller sets a JSON boolean only when the form field is non-null, using `Boolean.parseBoolean` (`EmployeeController.java:256-258`), which is true only for `true` in any case. A new non-empty `photo` wins over `removePhoto` (`EmployeeService.java:319-321`).

File rules match 4.4. Adding documents appends rows. Nothing in this method deletes a document row. Replacing a photo writes the same object key (`…/photo`). `removePhoto` true with no new photo deletes that object and nulls the three photo columns (`EmployeeService.java:157-173`).

Success and errors match 4.5 plus the file errors in 4.4. Removing a photo or adding a document counts as a file change and needs `employees:update`.

### 4.7 `GET /pharmacy/employees/{code}/photo`

`EmployeeController.java:183-187`. Auth: shared chain, then `employees:read`.

**Success 200.** Raw bytes. `Content-Type` is the stored type (`image/jpeg` or `image/png` after normalization). `Cache-Control: no-store` (`EmployeeController.java:196-200`). No `Content-Disposition`. The filename is not on this response; it is on the JSON `photo.fileName`.

**Errors.** 403 `Employees cannot be read`. 404 `Employee was not found` when the code is missing. 404 `Document was not found` when `photo_key` is null (`EmployeeService.java:130-136`) or when `DocumentStore.get` returns empty. S3 `get` does not return empty on a missing object; it calls `getObjectAsBytes` with no catch (`S3DocumentStore.java:39-44`), so a missing S3 object becomes 500 `Unexpected error`. The memory store returns empty and this route returns 404.

### 4.8 `GET /pharmacy/employees/{code}/documents/{documentId}`

`EmployeeController.java:189-194`. Auth: shared chain, then `employees:read`.

**Path.** `documentId` must be a UUID. The document row must match pharmacy, code, and id (`EmployeeStore.java:193-198`).

**Success 200.** Same byte response as 4.7. Stored type is `image/jpeg`, `image/png`, or `application/pdf`.

**Errors.** 403 `Employees cannot be read`. 404 `Employee was not found` when the code is missing, checked before the document (`EmployeeService.java:141-143`). 404 `Document was not found` when the id is not on that person, or when the memory store has no bytes. Missing S3 object: 500, same as 4.7. Non-UUID `documentId`: framework type mismatch, not an `ApiProblem` (Medium).

### Sanitized call that the IT actually makes

`POST /pharmacy/employees` with bearer token, `Content-Type: application/json`, body `{"name":"Anjali Menon","phone":"9886012345","position":"Pharmacist"}`. Response 201. `employee.id` is `EMP-001`. A second call with another name and phone returns `EMP-002`.

## 5. Business Rules

| ID | Rule | Type | Evidence | Failure |
| --- | --- | --- | --- | --- |
| BR-EMPLOYEES-001 | The actor is an approved, enabled pharmacy account for this pharmacy. Owner is allowed every key. Staff need the key. Other account types are denied. | authz | `Access.java:39-48` | 403 with the handler detail in section 4 |
| BR-EMPLOYEES-002 | List, get, photo, and document download require `employees:read`. | authz | `EmployeeService.java:47-58`, `EmployeeService.java:130-140` | 403 `Employees cannot be read` |
| BR-EMPLOYEES-003 | Create requires `employees:create`. | authz | `EmployeeService.java:68` | 403 `Employees cannot be created` |
| BR-EMPLOYEES-004 | A field change or a file change requires `employees:update`. A transition into `inactive` requires `employees:delete`. Status-only inactivation does not require update. Doing both requires both keys. | authz | `EmployeeService.java:113-119`, `EmployeeRules.java:284-286` | 403 `Employees cannot be updated` or `Employees cannot be set inactive` |
| BR-EMPLOYEES-005 | Creating a person already `inactive` requires `employees:delete` as well as create. | authz | `EmployeeService.java:77-79`, `EmployeeRules.java:183` | 403 `Employees cannot be set inactive` |
| BR-EMPLOYEES-006 | Update is refused up front unless the actor has at least one of the four employee keys. | authz | `EmployeeService.java:97-101` | 403 `Employees cannot be updated` |
| BR-EMPLOYEES-007 | A pharmacy that is not approved never reaches the controller. | authz | `PharmacyGateFilter.java:27-33` | 403 `Pharmacy is not approved` |
| BR-EMPLOYEES-008 | Name is required, trimmed, and cannot be cleared on update. | validation | `EmployeeRules.java:114-117`, `EmployeeRules.java:190-195` | 400 `Name is required` |
| BR-EMPLOYEES-009 | Phone is required, trimmed, and cannot be cleared. It is not checked for digits, length, or uniqueness. | validation | `EmployeeRules.java:118-121`, `V7__employees.sql:6` | 400 `Phone is required`. Duplicate phones are stored. |
| BR-EMPLOYEES-010 | Position must be one of the nine titles. The string `Owner` does not grant `PharmacyRole.OWNER`. | validation | `EmployeeRules.java:21-29`, `EmployeeRules.java:122-125` | 400 `Position is not recognised` |
| BR-EMPLOYEES-011 | Employment must be one of three labels. Omitted on create becomes `Full-time`. Present blank is rejected. | validation | `EmployeeRules.java:126-132` | 400 `Employment type is not recognised` |
| BR-EMPLOYEES-012 | Status is `active` or `inactive`. Omitted on create becomes `active`. The database repeats that check. | validation | `EmployeeRules.java:133-139`, `V7__employees.sql:30` | 400 `Status is not recognised`. A direct SQL insert of another status fails the check constraint. |
| BR-EMPLOYEES-013 | Salary is an integer from 0 to `Integer.MAX_VALUE`. Omitted on create becomes 0. The API does not name the currency or the period. | validation | `EmployeeRules.java:140-143`, `EmployeeRules.java:380-392` | 400 `Salary must be zero or more` |
| BR-EMPLOYEES-014 | Blood group is blank (stored null) or one of eight labels that use U+2212. ASCII `A-` is rejected. | validation | `EmployeeRules.java:33-34`, `EmployeeRules.java:395-408` | 400 `Blood group is not recognised` |
| BR-EMPLOYEES-015 | `dob` and `joinedOn` are blank or a real `yyyy-MM-dd`. No "before today" and no dob-versus-joined check. | validation | `EmployeeRules.java:411-427`, `EmployeeRules.java:51` | 400 `Date is invalid` |
| BR-EMPLOYEES-016 | IFSC is blank or uppercased to `^[A-Z]{4}0[A-Z0-9]{6}$`. The unit test accepts `hdfc0001234` as `HDFC0001234` and rejects `HDFC1001234`. | validation | `EmployeeRules.java:438-451`, `EmployeeRulesTest.java:24-38` | 400 `Invalid IFSC` |
| BR-EMPLOYEES-017 | Optional text fields trim. Blank becomes null and, on update, clears the stored value. | validation | `EmployeeRules.java:454-460`, `EmployeeRules.java:261-283` | Stored null. No error. |
| BR-EMPLOYEES-018 | The next code is one higher than the largest positive `EMP-` number in that pharmacy. Gaps are not reused. 1–999 are zero-padded to three digits. 1000 and above are `EMP-` plus the decimal number. | invariant | `EmployeeRules.java:55-73`, `EmployeeRulesTest.java:15-18` | Collision on the primary key would fail the insert. Create holds `pharmacy` `FOR UPDATE` first (`EmployeeStore.java:83-88`). |
| BR-EMPLOYEES-019 | Photo bytes must be JPEG or PNG and at most 2MB. Document bytes must be JPEG, PNG, or PDF and at most 5MB. The label must be one of the ten catalog strings. Type comes from the declared content type, not the filename or the bytes. | validation | `EmployeeRules.java:18-19`, `EmployeeRules.java:48-49`, `EmployeeRules.java:289-312` | 400 `File type is not allowed`, `File is too large`, or `Document type is not recognised` |
| BR-EMPLOYEES-020 | Multipart non-empty files and `documentTypes` must be the same length. | validation | `EmployeeController.java:286-288` | 400 `Each document needs a type` |
| BR-EMPLOYEES-021 | Rows are visible only inside the actor's pharmacy. Another pharmacy's code is not found. | invariant | `EmployeeStore.java:105-110`, `EmployeeFlowIT.java:105-112` | 404 `Employee was not found` |
| BR-EMPLOYEES-022 | `inactive` does not delete the row, the photo, or documents, and list returns inactive people. | invariant | `EmployeeStore.java:98-99` has no status predicate. No delete method on the store. | None. The person stays on the list. |
| BR-EMPLOYEES-023 | Documents are insert-only. A second upload of the same label adds another row. | invariant | `EmployeeService.java:176-197` | No error. Rows accumulate. |
| BR-EMPLOYEES-024 | One photo key per person: `{prefix}/employee-documents/{pharmacyId}/{code}/photo`. A new photo overwrites that key. `removePhoto` deletes it only when no new photo is sent. | invariant | `EmployeeService.java:157-173`, `EmployeeService.java:319-326` | Photo columns become null, or the new bytes replace the object. |
| BR-EMPLOYEES-025 | List order is `CAST(SUBSTRING(code FROM 5) AS INTEGER)` ascending. Callers cannot change sort, page, or filter. | invariant | `EmployeeStore.java:98-99`, `EmployeeController.java:39-41` | A code that is not `EMP-` plus an integer makes this cast fail and the list returns 500. |
| BR-EMPLOYEES-026 | Workplace on every list and one response is the pharmacy application: name, tagline, address, city, state, owner account phone, and the `logo` document link. | invariant | `EmployeeService.java:207-233`, `PharmacyStore.java:240-248` | Missing application yields empty strings and a null logo. The employee payload is still returned. |
| BR-EMPLOYEES-027 | With a configured S3 bucket, photo, document, and logo links in JSON are presigned GET URLs valid for 15 minutes. With an empty bucket they are paths that still go through these handlers or the pharmacy document handler. | security | `EmployeeService.java:221-233`, `S3DocumentStore.java:15`, `S3DocumentStore.java:52-58` | The presigned URL does not send this API's bearer token. |

**Confidence:** High. Rule 025's 500 path is what an uncaught `DataAccessException` becomes; the SQL cast itself is High.

## 6. Data

### Reads

| Query | When | Evidence |
| --- | --- | --- |
| `SELECT id FROM pharmacy WHERE id = :id FOR UPDATE` | Create only | `EmployeeStore.java:83-88` |
| `SELECT code FROM employee WHERE pharmacy_id = :id` | Create, after the lock | `EmployeeStore.java:91-96` |
| Employee columns `WHERE pharmacy_id = :id ORDER BY` numeric code | List | `EmployeeStore.java:98-102`, `EmployeeStore.java:245-251` |
| Same select `AND code = :code` | Get, update, downloads | `EmployeeStore.java:105-110` |
| All `employee_document` rows for the pharmacy `ORDER BY created_at, id` | List, and again for a single get | `EmployeeStore.java:113-123`, `EmployeeService.java:150-155` |
| One document by pharmacy, code, and id | Document download | `EmployeeStore.java:193-204` |
| `PharmacyStore.application` | Every list and one response | `EmployeeService.java:207-218` |
| `DocumentStore.get` | Photo and document download | `EmployeeService.java:200-204` |

### Writes

| Statement | When | Evidence |
| --- | --- | --- |
| `INSERT INTO employee` | Create | `EmployeeStore.java:126-143` |
| `UPDATE employee` set every mutable column `WHERE pharmacy_id AND code` | Every successful update, including status-only | `EmployeeStore.java:146-164` |
| `INSERT INTO employee_document` | Each non-empty document on create or update | `EmployeeStore.java:167-190` |
| `DocumentStore.put` then, for a photo key change, `delete` | Photo add or replace | `EmployeeService.java:160-167` |
| `DocumentStore.delete` | `removePhoto` when a previous key exists | `EmployeeService.java:169-171` |

The update statement's row count is not checked (`EmployeeStore.java:164`).

### Model

`employee` (`V7__employees.sql:1-31`):

| Column | SQL | API |
| --- | --- | --- |
| `pharmacy_id` | `UUID NOT NULL` references `pharmacy(id)` `ON DELETE CASCADE` | Taken from the principal, not the body |
| `code` | `TEXT NOT NULL`, primary key with `pharmacy_id` | JSON `id` and path `{code}` |
| `name`, `position`, `phone`, `employment`, `salary`, `status` | `NOT NULL`. `salary INTEGER`. Status check `active` or `inactive` | Required by rules except salary and status, which default |
| `department`, `email`, `address`, `pan`, `aadhaar`, `bank_name`, `account_name`, `account_number`, `ifsc`, `upi`, `emergency_name`, `emergency_phone`, `note`, `blood_group` | nullable `TEXT` | Optional strings |
| `dob`, `joined_on` | nullable `DATE` | `yyyy-MM-dd` or null. Read back with `toLocalDate()` (`EmployeeStore.java:294-296`) |
| `photo_key`, `photo_content_type`, `photo_file_name` | nullable `TEXT` | `photo` object or null |

No `created_at`, `updated_at`, or actor column on `employee`. No unique constraint on phone, PAN, or Aadhaar. No check constraint on position, employment, salary sign, or IFSC. The only check is status.

`employee_document` (`V7__employees.sql:33-45`): `id UUID` primary key, `pharmacy_id`, `code`, `label`, `file_name`, `content_type`, `object_key`, `created_at TIMESTAMPTZ NOT NULL`. Foreign key `(pharmacy_id, code)` references `employee` `ON DELETE CASCADE`. Index `employee_document_employee` on `(pharmacy_id, code, created_at, id)`.

Deleting a pharmacy row would delete these rows through the foreign key. No application method that deletes a `pharmacy` row was found (search for `DELETE FROM pharmacy`). Cascade does not delete S3 objects. There is no application delete of an employee, so that cascade is unused by this module.

Later Flyway files were searched. No other script names `employee` or `employee_document`.

### Transactions

`create` and `update` are `@Transactional` with Spring's default rollback on runtime exceptions (`EmployeeService.java:62`, `EmployeeService.java:90`). `IdentityConfiguration` enables transaction management (`IdentityConfiguration.java:36`). Create takes the pharmacy row lock inside that transaction, then reads codes, so two creates for one pharmacy serialize. Update does not lock the employee row.

`DocumentStore.put` and `delete` run inside the transaction method and are not rolled back with the database. Order on photo replace is put, then delete of a different previous key, then the SQL update. Order on remove is delete, then SQL nulls. A failure after the object delete leaves the committed or rolled-back row pointing at a missing object.

List, get, and downloads are not `@Transactional`. List runs a document query and an employee query separately (`EmployeeService.java:49-54`).

Isolation is not set on these methods. Postgres default for the local and prod datasource is not overridden in the YAML that was read.

### Events

None. No `ApplicationEvent`, no messaging listener, no outbox.

### Sensitive data

Stored and returned in clear text on list, get, create, and update: phone, email, address, date of birth, salary, PAN, Aadhaar, bank name, account name, account number, IFSC, UPI, emergency contact, note, photo, and identity documents. Nothing is masked. `employees:read` receives all of it for every person, including `inactive`.

A successful create or update returns that full view even when the actor does not have `employees:read`. The permission split allows a staff member with only `employees:delete` to send `{"status":"inactive"}` and receive the body (`EmployeeService.java:118-127` returns `response`, which builds `EmployeeView` including PAN, Aadhaar, and file links at `EmployeeService.java:253-279`).

Object keys contain the pharmacy UUID and the employee code. They do not contain PAN or account numbers. Presigned URLs contain that key.

### Lineage

`pharmacy.id` → `employee.pharmacy_id` → `employee_document`. No foreign key to `account` or to pharmacy staff. A search of server Java and SQL found no join from `employee` to a login. Position `Owner` is a label, not a role. Oversight reads counts only: index 0 active, 1 not active, 2 `Full-time`, 3 `Part-time`, 4 `Contract`, and the employment counts include both statuses (`InsightStore.java:297-310`).

**Confidence:** High.

## 7. Logging

No class under `pharmacy_server_employees` calls a logger, a meter, or an audit writer (search for `Logger`, `log.`, `MeterRegistry`, `@Scheduled`, `@EventListener` in that tree returned no matches).

| Level | Message | Location | Context | Trigger |
| --- | --- | --- | --- | --- |
| — | No employee log line | this module | — | Success, 400, 403, and 404 from `ApiProblem` are not logged (`ApiExceptionHandler.java:17-22` has no log call). |
| WARN | `Rejected request {requestId}` | `ApiExceptionHandler.java:27` | Request id only. The exception message is not in the log string. | An `IllegalArgumentException`. This module does not throw one on the paths above. |
| ERROR | `Unhandled error {requestId}` plus the stack | `ApiExceptionHandler.java:40` | MDC `requestId` from `RequestIdFilter.java:27`. The pattern is `%5p [requestId=%X{requestId:-}]` (`application.yml:25-26`). Prod console format is ECS JSON (`application-prod.yml:1-4`). | Any other exception that is not an `ErrorResponse`, including an S3 failure. |

**Audit.** No audit table, no actor id on `employee`, no history of salary or status changes.

**Metrics.** No employee counters. Process actuator exposes health and info only (`application.yml:29-38`). This module does not add meters.

**Error strategy.** Expected failures throw `ApiProblem`. The advice writes `ProblemDetail` and does not include a stack. Unexpected failures return a fixed `Unexpected error` detail and log the stack. Filter failures write problem JSON directly and skip the controller.

**PII in logs.** This module does not log names, phones, PAN, Aadhaar, or file bytes. The 500 stack can include an S3 key, which contains pharmacy id and employee code, when the SDK exception message includes the key. Request and response bodies are not logged here. PAN and Aadhaar leave the process in the HTTP JSON body to any caller who is allowed to see the response.

**Confidence:** High that this module does not log. Medium that an S3 exception message contains the key: the SDK message was not captured in a test.

## 8. Security

**Authentication.** Stateless bearer JWT. CSRF is disabled on the identity chain (`IdentityConfiguration.java:93-96`). These routes are not `permitAll` (`IdentityConfiguration.java:97-115`). Missing and bad sessions return the 401 bodies in section 4.0.

**Authorization.** Section 5, BR-EMPLOYEES-001 through 007. The pharmacy id is the principal's id, never a body or path pharmacy id. Staff permissions are the four keys in `PharmacyPermissions`. The partner console copies that split: `employees:delete` is labelled inactivate (`model.ts:127-137`).

**Gaps that are in the code today.**

- Presigned S3 URLs in the JSON are bearer-equivalent for 15 minutes and do not pass `JwtFilter` (BR-EMPLOYEES-027). List returns one URL per photo and per document to anyone with `employees:read`.
- File type is the client-supplied content type (`EmployeeRules.java:474-476`). A non-image payload labelled `image/png` is stored.
- Update authorizes the mutation after validation and after the existence check (section 4.5). `employees:create` alone can tell whether a code exists in this pharmacy.
- Mutation responses return the full identity record without `employees:read` (section 6).
- Identity numbers and bank details are plaintext `TEXT` with no column encryption and no masking.

**Downloads.** The byte routes set `Cache-Control: no-store`. The presigned URL response is S3's, not this header.

**Tenancy.** Primary key `(pharmacy_id, code)` and every statement includes `pharmacy_id` from the principal. IT covers cross-pharmacy get.

**Secrets.** Prod upload credentials are environment placeholders (`application-prod.yml:27-35`). This document does not copy them. Local and IT JWT material exists in profile YAML and is not copied here.

**Confidence:** High.

## 9. Testing and quality

| Check | What exists | What it covers |
| --- | --- | --- |
| `EmployeeRulesTest` | Surefire unit test, no Spring (`EmployeeRulesTest.java:10-83`) | Next code including the gap and `EMP-1000`. IFSC uppercasing and a bad IFSC. Default employment and salary. Bad position. Inactive flags: status-only `needsUpdate` is false; status plus name `needsUpdate` is true. PDF accepted. `text/plain` rejected. Unknown label rejected. Photo over 2MB rejected. |
| `AccessTest` | Identity unit test | The four employee keys are valid. Staff with `employees:read` may read and may not delete (`AccessTest.java:49-59`). |
| `EmployeeFlowIT` | `@SpringBootTest` profile `identity-it`, Failsafe name `*IT` (`EmployeeFlowIT.java:32-34`) | Owner create returns `EMP-001` then `EMP-002`, defaults, and workplace name. Read-only staff can list and cannot create. Update-only staff cannot inactivate, and status stays `active`. Bad document type does not insert. Another pharmacy sees an empty list and 404 on `EMP-001`. |
| Not present | No `@WebMvcTest`, no `EmployeeStore` test, no concurrency test, no photo download test, no multipart success test, no `removePhoto` test | Multipart salary parsing, document count mismatch, blood group, dates, PAN, and S3 failures are untested. |

`apps/pharmacy_server/medmate.json:7-14` quality gates are format, lint, typecheck, unit, build, docker. Integration is not in that list. `make test` runs unit tests. `make verify` runs unit and integration (`Makefile:22-26`). `EmployeeFlowIT` therefore runs on `make verify`, not on the gate list in `medmate.json`.

Format is Palantir via Spotless (`apps/pharmacy_server/pom.xml:51-54`). No JaCoCo block was found in the parent `pom.xml` properties or the employees `pom.xml`.

The IT's database helper starts Testcontainers `postgres:16-alpine` when `docker info` succeeds, otherwise points at `jdbc:postgresql://127.0.0.1:5432/medmate_server_it` (`EmployeeDatabase.java:12-30`). The fallback username and password are local test values and are not repeated here.

Partner console tests exist for the page and for barcode drawing (`EmployeesPage.test.tsx`, `barcode.test.ts`). They were not executed for this document.

**Confidence:** High for which tests exist and what they assert. The suite was not run in this pass.

## 10. Gaps

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-EMPLOYEES-001 | security | When a bucket is set, list and detail put a 15-minute presigned URL on every photo and identity document. Fetching that URL does not go through `employees:read`. | `EmployeeService.java:290-294`, `S3DocumentStore.java:52-58` | high | An `employees:read` response is enough to forward Aadhaar or PAN scans until the URL expires. | Return the authenticated `/pharmacy/employees/...` path from this API, or a much shorter URL that is not embedded in the list payload. |
| GAP-EMPLOYEES-002 | integrity | Object put and delete run inside the `@Transactional` method and are not undone if the SQL rolls back. Remove-photo deletes the object before the update commits. | `EmployeeService.java:157-173`, `EmployeeService.java:121-127` | high | A failed update can leave `photo_key` set and the bytes gone, or leave an orphan object with no row. The next photo GET is 404 on the memory store and 500 on S3. | Write the database first, or delete and put only after commit. Reconcile keys that no longer have a row. |
| GAP-EMPLOYEES-003 | security | Create and update return the full person, including PAN, Aadhaar, bank account, and file links, without `employees:read`. `employees:delete` alone can inactivate and receive that body. | `EmployeeService.java:118-127`, `EmployeeService.java:253-279` | high | Inactivate permission is enough to export one person's identity data. | Require `employees:read` on the response, or return an empty body when the actor cannot read. |
| GAP-EMPLOYEES-004 | validation | Phone, email, PAN, and Aadhaar are trimmed text. Any string is stored and later shown as if it were an identifier. | `EmployeeRules.java:118-121`, `EmployeeRules.java:172-173`, `V7__employees.sql:6-16` | medium | Bad identifiers are kept and exported by the console CSV (`model.ts:387-431`). | Reject impossible PAN, Aadhaar, phone, and email shapes at `EmployeeRules`, and add matching check constraints if the database must enforce them. |
| GAP-EMPLOYEES-005 | integrity | The table constrains status only. Position, employment, and negative salary can be written by SQL that bypasses `EmployeeRules`. | `V7__employees.sql:10-14`, `V7__employees.sql:30` | medium | Oversight counts employment with string equality (`InsightStore.java:304-309`). A value outside the catalog is a person who shows in active/inactive and in none of the three employment totals. | Add checks that match the Java catalogs, or accept that SQL is untrusted. |
| GAP-EMPLOYEES-006 | integrity | Update does not lock the row and has no version column. Both requests read, merge, and write the full row. | `EmployeeService.java:103-125`, `EmployeeStore.java:146-164` | medium | Two staff members editing one person: the last commit replaces the other's fields. | Compare a version or `updated_at`, and update only the fields that were sent. |
| GAP-EMPLOYEES-007 | resilience | `S3DocumentStore.get` does not turn a missing object into an empty `Optional`. | `S3DocumentStore.java:39-44`, `EmployeeService.java:200-203` | medium | A deleted or never-written object becomes 500 for a client who is allowed to read. The memory store returns 404 for the same case. | Catch the not-found SDK error and return the same 404 as the memory store. |
| GAP-EMPLOYEES-008 | security | Update checks the body before it checks `employees:update` and `employees:delete`. Any one of the four keys gets past the first gate, and the lookup distinguishes missing from present. | `EmployeeService.java:97-119` | medium | Staff with only `employees:create` can probe codes in their pharmacy and see validation details for someone else's row. | Authorize the intended mutation before validation details and before a 404 that confirms the code. |
| GAP-EMPLOYEES-009 | naming / missing feature | `employees:delete` never deletes a row or a file. Documents have no remove or replace. Inactive people stay on the list with identity data. | `EmployeeRules.java:16`, no `@DeleteMapping` in `EmployeeController.java`, `EmployeeService.java:176-197` | medium | Operators cannot correct a wrong Aadhaar scan. The permission name says delete. | Either delete or detach documents under an explicit permission, or rename the key to match inactivation. Keep the retention rule in the API. |
| GAP-EMPLOYEES-010 | contract | Blood groups require Unicode minus U+2212. The partner console catalog uses the same character (`model.ts:14`). A client that sends ASCII `-` is rejected. | `EmployeeRules.java:33-34`, `EmployeeRules.java:395-401` | medium | API clients that hyphenate blood groups get `Blood group is not recognised`. | Accept ASCII hyphen and store one canonical form, if both spellings are in use. |
| GAP-EMPLOYEES-011 | testing | The only HTTP test skips multipart success, downloads, `removePhoto`, dates, and concurrency. It is outside the `medmate.json` gate list. | `EmployeeFlowIT.java:60-113`, `medmate.json:7-14` | medium | A broken download or a multipart salary parse can ship on the deploy gates. | Add a slice or IT for multipart create, photo GET, and inactive-with-delete. Run that IT on the deploy gate if this module is in scope. |
| GAP-EMPLOYEES-012 | performance | List and detail load every document for the pharmacy. Files are `getBytes()` in the controller. There is no page size. | `EmployeeService.java:49-54`, `EmployeeService.java:150-155`, `EmployeeController.java:272` | medium | A large roster returns every PAN and every presigned URL in one response, and a 5MB file sits on the heap twice (servlet plus the byte array). | Page the list, load documents for the codes on the page, and stream uploads with a size cap before buffering. |
| GAP-EMPLOYEES-013 | logging | Denials and validation failures from this module are not logged. Salary and status changes record no actor. | `ApiExceptionHandler.java:17-22`, `V7__employees.sql:1-31` | medium | A disputed salary change cannot be tied to a person or a request from this schema. The 500 log is the only trail. | Log permission denials with pharmacy id, code, and request id, and store who changed status and salary. Do not log PAN or document bytes. |
| GAP-EMPLOYEES-014 | security | Allowed types are the declared content type. Bytes are not inspected. | `EmployeeRules.java:474-480` | medium | A file that is not a JPEG, PNG, or PDF is stored and later downloaded with that type. | Check a signature for the three allowed types before `put`. |
| GAP-EMPLOYEES-015 | errors | Missing position is `Position is not recognised`, not a required-field detail. A missing photo is `Document was not found`. | `EmployeeRules.java:122-125`, `EmployeeService.java:133-135` | low | Clients cannot tell "you forgot position" from "that title is unknown", or a missing photo from a missing document. | Use a required-field detail when the field is absent, and a photo-specific 404 when `photo_key` is null. |
| GAP-EMPLOYEES-016 | naming | The path parameter is `{code}` and the JSON field is `id`. Bruno stores `employee.id` as `employeeCode`. | `EmployeeController.java:44`, `EmployeeViews.java:18`, `bruno/pharmacy-server/employees/create-employee.bru:36-37` | low | Callers mix `id` and `code` for the same `EMP-00N` value. | Document `id` as the code, or return both names, if a second client appears. |
| GAP-EMPLOYEES-017 | contract | Oversight selects `employee` with no Maven dependency on this module. | `InsightStore.java:287-294`, `pharmacy_server_oversight/pom.xml:16-33` | low | A renamed column compiles in oversight and fails at runtime. | Read counts through a type this module owns, or add the dependency and a test that the SQL still matches `V7`. |
| GAP-EMPLOYEES-018 | contract | The server orders by numeric code. The console sorts `id` with `localeCompare`. | `EmployeeStore.java:99`, `model.ts:314` | low | After `EMP-1000`, the page order and the API order differ (`EMP-1000` sorts before `EMP-999` as text). | Sort numerically in the page, or return an explicit order field. |
| GAP-EMPLOYEES-019 | missing feature | `POST` has no idempotency key. A retry inserts another person and, on multipart, another document row. | `EmployeeController.java:49-53`, `EmployeeService.java:83-86` | low | A double submit creates `EMP-002` for the same hire, or a second Aadhaar file. | Accept a client key and return the first row when it is repeated. |

**Severity counts:** critical 0, high 3, medium 11, low 5.

**Confidence:** High for the evidence. Severity is a reading of impact, not a number from the code.

## 11. Open Questions

| ID | Question | Why it is open |
| --- | --- | --- |
| OQ-EMPLOYEES-001 | Is `salary` monthly rupees, and are paise out of scope? | The column is `INTEGER` with no currency (`V7__employees.sql:12`). The console sums it as monthly payroll and labels the CSV "Monthly salary" (`model.ts:344-347`, `model.ts:400`). The server does not say. |
| OQ-EMPLOYEES-002 | Should a person on this register be linked to a `/pharmacy/staff` login? | There is no foreign key and no join. Position `Owner` does not make an account an owner (BR-EMPLOYEES-010). |
| OQ-EMPLOYEES-003 | How long may inactive PAN, Aadhaar, and scans stay readable to `employees:read`? | The code keeps them with no purge and no audit (BR-EMPLOYEES-022, section 7). |
| OQ-EMPLOYEES-004 | Is U+2212 in blood groups the spelling clients must send? | The Java catalog and the console catalog match each other and reject ASCII hyphen (GAP-EMPLOYEES-010). No comment in the code says why. |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Employee | A row in `employee`. Not an `account` and not pharmacy staff. |
| Code / JSON `id` | `EMP-001` style identifier, unique per pharmacy, not globally. |
| Owner | `PharmacyRole.OWNER` on the session, which bypasses permission keys. Also a position label that does not do that. |
| `employees:delete` | Permission to set status to `inactive`. It does not delete. |
| Workplace | Pharmacy name, tagline, address, city, state, owner phone, and logo link, copied onto employee responses for the ID card. |
| Document label | One of the ten catalog strings, not a unique slot. |

### Files reviewed

Server module, all of `src/main` and `src/test`:

- `apps/pharmacy_server/pharmacy_server_employees/pom.xml`
- `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/EmployeeRules.java`
- `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeController.java`
- `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeService.java`
- `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeViews.java`
- `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/store/EmployeeStore.java`
- `apps/pharmacy_server/pharmacy_server_employees/src/main/resources/db/migration/V7__employees.sql`
- `apps/pharmacy_server/pharmacy_server_employees/src/test/java/in/medmate/pharmacy_server/employees/EmployeeRulesTest.java`

App, identity, oversight, and clients that this behavior calls or that call it:

- `apps/pharmacy_server/pom.xml`, `apps/pharmacy_server/Makefile`, `apps/pharmacy_server/medmate.json`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml` (upload and datasource shape; secrets not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (placeholders only)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/ApiCorsConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/employees/EmployeeFlowIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/employees/EmployeeDatabase.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/PharmacyPermissions.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/MedmateIdentityProperties.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/documents/DocumentStore.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/documents/MemoryDocumentStore.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/documents/S3DocumentStore.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/documents/S3StorageClients.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/store/PharmacyStore.java` (application query and row mapping)
- `apps/pharmacy_server/pharmacy_server_identity/src/test/java/in/medmate/pharmacy_server/identity/access/AccessTest.java` (employee key assertions)
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/store/InsightStore.java` (employee count query and `Activity` fields)
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/InsightViews.java` (`Employees` record)
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/InsightRules.java` (mapping into the insight view)
- `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightController.java`
- `apps/pharmacy_server/pharmacy_server_oversight/pom.xml`
- `apps/partnerconsole/src/features/employees/employees.api.ts`
- `apps/partnerconsole/src/features/employees/model.ts`
- `apps/partnerconsole/src/features/employees/pages/EmployeesPage/EmployeesPage.tsx` (save path and CSV download call)
- `bruno/pharmacy-server/employees/folder.bru`, `list-employees.bru`, `create-employee.bru`, `update-employee.bru`
- `docs/modules/_module-inventory.md` (module list and route appendix only)

Searches: `employee` in `*.sql` and `*.java`, `employees:` in Java, rate-limit libraries, loggers in this module, `CODEOWNERS`, git log for this path.

```json
{"module":"employees","doc_path":"docs/modules/employees.md","endpoints_count":8,"rules_count":27,"gaps":{"critical":0,"high":3,"medium":11,"low":5},"depends_on":["shared","identity"],"used_by":["partnerconsole","oversight","admin"],"unverified_sections":["4.framework-error-bodies"],"files_not_reviewed":["apps/partnerconsole/src/features/employees/components/EmployeeForm/EmployeeForm.tsx","apps/partnerconsole/src/features/employees/components/EmployeeIdCard/EmployeeIdCard.tsx","apps/partnerconsole/src/features/employees/barcode.ts","apps/partnerconsole/src/features/employees/barcode.test.ts","apps/partnerconsole/src/features/employees/pages/EmployeesPage/EmployeesPage.test.tsx","apps/admin/src/features/pharmacies/components/PharmacyActivity/PharmacyActivity.tsx"]}
```
