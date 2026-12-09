# Module: Doctors

Evidence date: 2026-12-08. Scope is `apps/pharmacy_server/pharmacy_server_doctors` plus the app tests, Bruno folder, and call sites that name this module. Behavior below is what the code does. Confidence is High unless a sentence says otherwise.

## 1. Overview

A hospital keeps a directory of doctors: name, registration, phones, workplace, consultation windows, one photo, and supporting documents. A retail pharmacy cannot use this directory. Each doctor may point at one department in the same hospital. Staff with the doctors permissions can list and edit that hospital's doctors. The screen that calls these routes is the partner console.

The module is a Spring Boot 3.5.6 library (Java 21) on the single `pharmacy_server_app` process. `DoctorController` maps HTTP, `DoctorRules` validates JSON with no Spring, and `DoctorStore` uses `JdbcClient` against Postgres. Files go through identity's `DocumentStore` (memory when no bucket is set, S3 when a bucket is set). Beans are registered only on profiles `local`, `prod`, and `identity-it`. There is no JPA, no cache, no queue, and no scheduled job in this module.

Module owner: not found as an owning team. There is no `CODEOWNERS` file. `git log` for this path shows one commit, `03e8254` on 2026-11-25, author Sanskar, message "Add pharmacy_server so the pharmacy API can deploy with Garage uploads." That commit imports the server. It does not name a doctors owner. Confidence Low that the commit author is the ongoing owner.

Maturity: one unit test (`DoctorRulesTest`) and one full-process test (`DoctorsFlowIT`). No `TODO`, `FIXME`, or `HACK` under the module. No `@WebMvcTest` for the controller. The last change visible from `git log -1` on the module path is 2026-11-25.

## 2. Where It Is Used (Consumers and Dependencies)

No other Java module imports `in.medmate.pharmacy_server.doctors`. The runnable app depends on the Maven artifact and component-scans the controller. Callers are HTTP clients.

Inbound:

- Partner console list, create, and update: `apps/partnerconsole/src/features/doctors/doctors.api.ts:10-21`. The doctors page renders `doctor.photo.url` in an `<img>` (`DoctorsPage.tsx:145-149`). Create and update send JSON, or multipart when a photo, a removal, or a new file is present (`model.ts:420-441`).
- Bruno manual requests: `bruno/pharmacy-server/doctors/` (`list-doctors.bru`, `create-doctor.bru`, `update-doctor.bru`). No Bruno request for photo or document download.
- App host: `pharmacy_server_app/pom.xml` depends on `pharmacy_server_doctors`. Production controllers live in this module; the app does not define another doctor route.
- `DoctorsFlowIT` calls the routes under profile `identity-it`. That is a test, not a product caller.
- Departments does not call this module. `DepartmentService.requireListed` treats `doctors:create` and `doctors:update` as enough to list departments (`DepartmentService.java:140-146`, constants in `DepartmentRules.java:15-16`). A doctor editor can read the department list. That is a permission-string coupling, not a function call.

Outbound:

- `shared`: `ApiProblem` / `ApiExceptionHandler` (`ProblemDetail`), `RequestIds`.
- `identity`: `Current.require`, `Access`, `PharmacyPermissions`, `PharmacyStore`, `PharmacyRules.REGIONS`, `PhoneNumbers`, `DocumentStore`, `MedmateIdentityProperties.uploadPrefix`, `JwtFilter`, `PharmacyGateFilter`, and the `local`/`prod`/`identity-it` security chain.
- `departments`: `DepartmentStore.find` and `DepartmentStore.list`.
- Postgres tables `doctor`, `doctor_window`, `doctor_document`, plus `SELECT ... FOR UPDATE` on `pharmacy`.
- Object storage: `DocumentStore.put`, `get`, `delete`, `url`.

Not found in code: this module does not publish events, call HTTP APIs other than S3 via `DocumentStore`, or read the catalog database. Billing's `prescribedBy` field was not traced as a foreign key to `doctor`. A search for `FROM doctor` / `JOIN doctor` outside this module returned no matches.

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | partnerconsole `doctorsApi` | HTTP JSON and multipart | List, create, update doctors for the signed-in pharmacy | `doctors.api.ts:10-21` |
| Inbound | Bruno `pharmacy-server/doctors` | HTTP JSON | Manual list, create, update | `bruno/pharmacy-server/doctors/*.bru` |
| Inbound | `pharmacy_server_app` | Maven dependency and component scan | Hosts the controller on `local`, `prod`, `identity-it` | `pharmacy_server_app/pom.xml` artifact `pharmacy_server_doctors`; `DoctorController.java:31-33` |
| Outbound | `pharmacy_server_shared` | Java call | `ApiProblem` becomes `ProblemDetail` | `DoctorService.java:411-420`; `ApiExceptionHandler.java:17-22` |
| Outbound | `pharmacy_server_identity` | Java call and servlet filters | Auth, hospital check, phones, states, file bytes | `DoctorService.java:163-189`; `JwtFilter.java:32-81`; `IdentityConfiguration.java:90-127` |
| Outbound | `pharmacy_server_departments` | Java call | Resolve and check `departmentId` | `DoctorService.java:259-281` |
| Outbound | Postgres | JDBC | Doctor, windows, documents; lock `pharmacy` | `DoctorStore.java:107-113`; `V22__doctors.sql:1-66`; `V24__doctor_department.sql:1-2` |
| Outbound | `DocumentStore` | In-process | Photo and document bytes; presigned URL when the store is S3 | `DoctorService.java:209-248`, `375-380`; `S3StorageClients.java:19-23` |
| None | departments permission strings | Not a call | Doctor editors may list departments | `DepartmentService.java:140-146` |

```mermaid
flowchart LR
  console["partnerconsole doctorsApi"]
  bruno["Bruno doctors folder"]
  console --> controller["DoctorController"]
  bruno --> controller
  jwt["JwtFilter and PharmacyGateFilter"] --> controller
  controller --> service["DoctorService"]
  service --> rules["DoctorRules"]
  service --> access["Access and PharmacyStore"]
  service --> store["DoctorStore"]
  service --> dept["DepartmentStore"]
  service --> files["DocumentStore"]
  store --> pg["Postgres doctor, doctor_window, doctor_document"]
  files --> blob["Memory map or S3"]
```

## 3. What It Contains

```
apps/pharmacy_server/pharmacy_server_doctors/
  pom.xml
  src/main/java/in/medmate/pharmacy_server/doctors/
    DoctorRules.java
    web/DoctorController.java
    web/DoctorService.java
    web/DoctorViews.java
    store/DoctorStore.java
  src/main/resources/db/migration/
    V22__doctors.sql
    V24__doctor_department.sql
  src/test/java/in/medmate/pharmacy_server/doctors/DoctorRulesTest.java
apps/pharmacy_server/pharmacy_server_app/src/test/java/.../doctors/
  DoctorsFlowIT.java
  DoctorDatabase.java
bruno/pharmacy-server/doctors/
  folder.bru, list-doctors.bru, create-doctor.bru, update-doctor.bru
```

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `DoctorController` | Eight handlers. Profile `local`, `prod`, `identity-it`. Multipart is copied into a `JsonNode` and then sent through the same service methods as JSON. | `DoctorController.java:31-231` |
| `DoctorService` | Auth, hospital check, department check, file write, response mapping. `@Transactional` on create and update only. | `DoctorService.java:25-27`, `74-142` |
| `DoctorRules` | Field checks and file checks. No Spring. Permission key constants. | `DoctorRules.java:14-38`, `82-327` |
| `DoctorViews` | Response records. `DepartmentLink.active` is serialized as `isActive`. Fee strings use two decimal places. | `DoctorViews.java:19`, `60-62` |
| `DoctorStore` | JDBC. Same profile as the controller. | `DoctorStore.java:17-18` |

Configuration this module reads:

- Profile annotation, not a feature flag. The controller, service, and store exist only when the profile is `local`, `prod`, or `identity-it` (`DoctorController.java:32`, `DoctorService.java:26`, `DoctorStore.java:18`). On any other profile these routes are not registered. Confidence High.
- `MedmateIdentityProperties.uploadPrefix()` for object keys. Blank prefix becomes `app-uploads/medmate-server` (`MedmateIdentityProperties.java:24-28`). `local` and `identity-it` set prefix `app-uploads/medmate-server` and bucket to empty (`application-local.yml` uploads block; `application-identity-it.yml:22-24`). `prod` reads `APP_UPLOADS_PREFIX` (default `app-uploads/medmate-server`) and the bucket from `S3_BUCKET` or `APP_UPLOADS_BUCKET` (`application-prod.yml:27-29`). Secret values are not copied here.
- Servlet multipart limits live in the app YAML, not in this module: `max-file-size: 6MB`, `max-request-size: 40MB` (`application.yml:15-18`).
- Clock bean is `Clock.systemUTC()` from identity (`IdentityConfiguration.java:39-41`). Document `created_at` uses `clock.instant()` (`DoctorService.java:248`).
- No `@Value`, `@Scheduled`, `@EventListener`, cache annotation, or message listener in this module. N/A, because those constructs are not in the six main Java files.

`OpenSecurityConfig` permits every request, and only on profiles other than `local`, `prod`, and `identity-it` (`OpenSecurityConfig.java:12-20`). Those are the profiles where this controller is absent. Where the controller is present, the chain is `IdentityConfiguration.securityFilterChain` (`IdentityConfiguration.java:33-34`, `90-127`): CSRF off, stateless, `/pharmacy/doctors/**` is not in the `permitAll` list, so the chain requires an authenticated principal.

## 4. Interfaces: Requests and Responses

Eight handler methods. The inventory route appendix lists the same eight (`docs/modules/_module-inventory.md` doctors rows). No extra route was found. No event consumer and no public type intended for other modules. `DoctorRules` and `DoctorStore` are public Java types; only this module's service calls them. Confidence High.

### Common request and error shape

Headers:

| Header | Required | Behavior |
| --- | --- | --- |
| `Authorization` | Required on `local`, `prod`, `identity-it` | `Bearer <access token>`. No header: the JWT filter does not reject by itself (`JwtFilter.java:38-41`); the security chain then returns 401. |
| `Content-Type` | Required on POST and PATCH | `application/json` or `multipart/form-data`. Each pair is two methods selected by `consumes`. |
| `Accept` | Optional | JSON handlers return Jackson JSON. File handlers set the stored media type. |
| `X-Request-Id` | Optional | `RequestIds` keeps a 1-64 character token of letters, digits, `.`, `_`, `-`. Anything else is replaced with a random UUID (`RequestIds.java:8-19`). The filter echoes it (`RequestIdFilter.java:24-26`). |

Auth, in order, for every handler. Pharmacy id is taken from the principal (`AccountPrincipal.pharmacyId()`). The URL has no pharmacy id. Confidence High.

1. Valid bearer required. Missing or non-bearer never authenticates, and the chain returns 401 title `Unauthorized`, detail `Sign in is required` (`IdentityConfiguration.java:114-122`). A bearer that does not parse, a missing account, or a disabled account returns 401 detail `Session was not accepted` (`JwtFilter.java:44-57`, `65-72`). Staff of a restricted pharmacy returns 401 detail `This pharmacy is restricted.` (`JwtFilter.java:75-78`).
2. A pharmacy account that is not approved gets 403 detail `Pharmacy is not approved`, unless the path is on the gate allow-list. `/pharmacy/doctors` is not on that list (`PharmacyGateFilter.java:27-34`, `36-64`).
3. `Current.require` returns 401 detail `Sign in is required` if the principal is not an `AccountPrincipal` (`Current.java:12-16`). On these profiles the chain already demands authentication, so this is a second check. Confidence High that the chain runs first.
4. `Access.pharmacyMember` must be true: account type `PHARMACY`, not disabled, verification `APPROVED`, role owner or staff, pharmacy id equal to itself. Failure is 403 with the action detail (`DoctorService.java:163-171`; `Access.java:51-64`).
5. The pharmacy row must exist. Missing row is 404 detail `Pharmacy was not found` (`DoctorService.java:173-175`).
6. `pharmacy_type` must be the string `hospital`. Anything else, including `pharmacy`, is 403 detail `Doctors are only available for a hospital` (`DoctorService.java:29`, `176-178`). `DoctorsFlowIT` asserts this for a retail pharmacy.
7. `Access.pharmacy` must allow the action key. Owner is allowed without the key. Staff must have the key in their permission set. Failure is 403 with the same action detail as step 4 (`DoctorService.java:179-188`; `Access.java:30-48`). Keys: `doctors:read`, `doctors:create`, `doctors:update` (`DoctorRules.java:16-18`, also `PharmacyPermissions.java:51-53`). There is no `doctors:delete`.

Problem JSON from `ApiProblem` is a `ProblemDetail`: `title`, HTTP status, `detail` (the exception message), and `requestId` (`ApiExceptionHandler.java:17-22`). Filter responses written by `ProblemResponses.write` use `type` `about:blank`, `title`, `status`, `detail`, and `requestId` (`ProblemResponses.java:18-28`). `ApiExceptionHandler` rethrows any `ErrorResponse` (`ApiExceptionHandler.java:35-37`). Malformed JSON, a non-UUID path id, an unsupported media type, and a multipart body over the servlet limit are framework `ErrorResponse`s. This module's tests do not assert those statuses. Confidence Medium on the numeric status Spring chooses for them.

Any other exception becomes 500 title `Unexpected error`, detail `Unexpected error`, and the handler logs the request id (`ApiExceptionHandler.java:34-44`).

Pagination, sorting, filtering, idempotency, rate limiting, versioning: the list has a fixed sort and no page, filter, or idempotency key. No rate limit and no API version prefix were found on these routes. N/A for rate limiting and versioning, because the handlers do not implement them.

### Doctor JSON object

Success bodies use `{"doctors":[ ... ]}` or `{"doctor": { ... }}`. Field types are Jackson defaults for the records in `DoctorViews.java:21-56`.

| Field | Type | Null | Notes |
| --- | --- | --- | --- |
| `id` | UUID string | No | Server-generated on create |
| `code`, `firstName`, `lastName`, `displayName`, `gender`, `status`, `registrationNumber`, `qualification`, `specialization`, `workplaceName`, `city`, `state`, `pinCode`, `primaryMobile` | string | No on rows this module writes | `primaryMobile` is stored normalized |
| `registrationCouncil`, `registrationState`, `subSpecialization`, `alternateMobile`, `email`, `whatsapp`, `relationshipStatus`, `notes`, `workplaceType`, `address`, `workplacePhone` | string | Yes | Blank input is stored as null |
| `yearsExperience` | number | Yes | Integer 0 through 99 when set |
| `photo` | object or null | Yes | `fileName`, `contentType`, `url`. Omitted key means no photo row |
| `windows` | array | Empty only if the database has no rows | Each item: `type`, `days` (string array), `start`, `end`, `fee` (string, two decimals) |
| `documents` | array | May be empty | `id`, `documentType`, `fileName`, `contentType`, `verificationStatus`, `url` |
| `department` | object or null | Yes | `id`, `name`, `code`, `isActive`. Null when `department_id` is null or the department row is not found (`DoctorService.java:270-274`, `285-290`) |

Not in the JSON: `code_key`, `pharmacy_id`, object-store keys, window ids, document `created_at`.

`photo.url` and `document.url`: if the store is an `S3DocumentStore`, the value is a presigned GET URL with a 15-minute TTL (`DoctorService.java:375-379`; `S3DocumentStore.java:15`, `52-58`). Otherwise the value is `/pharmacy/doctors/{id}/photo` or `/pharmacy/doctors/{id}/documents/{documentId}` (`DoctorService.java:303`, `322`). `local` and `identity-it` set an empty bucket, so `S3StorageClients.open` returns `MemoryDocumentStore` (`S3StorageClients.java:19-23`). Those profiles therefore return the API path. Confidence High.

### Shared write fields

JSON names below. Multipart uses the same names as form text fields, except where the multipart sections say otherwise. Text is trimmed (`DoctorRules.java:731-735`). Enums are case-sensitive except consultation days, which are lowercased. There is no Bean Validation annotation. Limits below are the ones `DoctorRules` enforces. Free-text fields other than code, email, and document type have no maximum length in code. The database columns are `TEXT`.

| Field | JSON type | Create | Patch | Constraints | Default |
| --- | --- | --- | --- | --- | --- |
| `code` | string | Required | Optional | Trimmed length 1-32. Uniqueness is case-insensitive per pharmacy | None. Patch keeps the stored code when omitted |
| `firstName`, `lastName`, `displayName` | string | Required | Optional | Non-blank after trim. No max length | Patch keeps stored |
| `gender` | string | Required | Optional | `male`, `female`, `other` | None. Missing on create fails |
| `status` | string | Optional | Optional | `active`, `inactive` | Create uses `active` when omitted (`DoctorRules.java:106-108`) |
| `registrationNumber`, `qualification`, `specialization` | string | Required | Optional | Non-blank. No max length | Patch keeps stored |
| `registrationCouncil`, `subSpecialization`, `notes`, `address` | string | Optional | Optional | Trimmed. Blank becomes null | null |
| `registrationState` | string | Optional | Optional | Empty or a name in `PharmacyRules.REGIONS` (`PharmacyRules.java:43-79`, 36 names). Blank clears | null |
| `yearsExperience` | number or numeric string | Optional | Optional | Integer 0-99. Null, blank, or omitted stores null. Multipart: a trimmed integer becomes a JSON number; a non-integer is left as text and then rejected (`DoctorController.java:283-293`) | null |
| `primaryMobile` | string | Required | Optional | Normalized by `PhoneNumbers`: 10 digits starting 6-9, or `+91` plus those 10 digits. Spaces removed. Stored as `+91` plus the national number (`PhoneNumbers.java:6-23`) | None |
| `alternateMobile`, `whatsapp`, `workplacePhone` | string | Optional | Optional | Same phone rules. Blank clears. Invalid is rejected | null |
| `email` | string | Optional | Optional | Blank clears. Otherwise length at most 160 and must match `^[^@\s]+@[^@\s]+\.[^@\s]+$` (`DoctorRules.java:24-25`, `447-453`) | null |
| `relationshipStatus` | string | Optional | Optional | Blank or `in-house`, `visiting`, `on-call` | null |
| `workplaceName`, `city` | string | Required | Optional | Non-blank. No max length | Patch keeps stored |
| `workplaceType` | string | Optional | Optional | Blank or `clinic`, `hospital`, `nursing-home` | null |
| `state` | string | Required | Optional | Must be in `PharmacyRules.REGIONS` | None |
| `pinCode` | string | Required | Optional | `^[1-9][0-9]{5}$` (six digits, not starting with 0) | None |
| `windows` | array of objects | Required, at least one | Optional | See window rules. Patch omits means keep stored windows, then the service still deletes and reinserts them | None |
| `windows[].type` | string | Required inside a window | Same | `online`, `offline`, `both` | None |
| `windows[].days` | string array | Required, at least one recognised day | Same | `monday` through `sunday`, case-insensitive. Duplicates of a valid day are dropped. An unknown day fails the window (`DoctorRules.java:654-669`) | None |
| `windows[].start`, `windows[].end` | string | Required | Same | `HH:mm`, 24-hour. `start` must be strictly before `end`. No overnight window (`DoctorRules.java:644-645`) | None |
| `windows[].fee` | string or number | Required | Same | Digits with at most two decimal places (`DoctorRules.java:28`, `672-682`). No upper bound in Java. Column is `NUMERIC(12,2)` | None |
| `departmentId` | string or null | Optional | Optional | UUID of a department in this pharmacy. Null, blank, or omitted on create stores null. On patch, omitted keeps the current id; null or blank clears it (`DoctorRules.java:386-416`) | null |
| `documents` | array | Optional on JSON | Optional on JSON | Status updates, not file uploads. Each object with a non-null `id` needs `verificationStatus` of `pending`, `verified`, or `rejected`. An entry without `id` is skipped. A bad UUID fails the whole request (`DoctorRules.java:685-710`). Create validates this array and then ignores it (`DoctorService.create` never reads `documentChanges`, lines 74-99) | Empty list of changes |
| `removePhoto` | boolean | Ignored on create (the multipart create method does not pass it) | Optional | `true` deletes the photo when no new photo file is in the request (`DoctorService.java:386-393`) | false |

Window problem messages, first failure wins: `A consultation window is required`, `Consultation type is not recognised`, `Consultation day is not recognised`, `Consultation time is invalid`, `Consultation fee is invalid`.

Other 400 details from `DoctorRules` and the controller: `Doctor code is required`, `Doctor code is too long`, `First name is required`, `Last name is required`, `Display name is required`, `Gender is not recognised`, `Status is not recognised`, `Registration number is required`, `Qualification is required`, `Specialization is required`, `Workplace name is required`, `City is required`, `State is not recognised`, `PIN code is invalid`, `Years of experience is invalid`, `Primary mobile is required`, `Mobile number is invalid`, `Email is invalid`, `Workplace type is not recognised`, `Relationship status is not recognised`, `Verification status is not recognised`, `Department was not found`, `Department is inactive`, `Document type is required`, `File type is not allowed`, `File is too large`, `Each document needs a type`.

A duplicate code is 409 title `Conflict`, detail `Doctor code is already in use` (`DoctorService.java:419-420`).

### GET `/pharmacy/doctors`

Auth key `doctors:read` (`DoctorController.java:43-46`, `DoctorService.java:53-54`). No query parameters. No request body.

Success: 200 `DoctorViews.ListResponse`. Order is `lower(display_name)`, then `lower(code)` (`DoctorStore.java:127-131`). Windows and documents for the whole pharmacy are loaded and grouped (`DoctorService.java:55-65`, `358-372`). An empty directory is 200 with `"doctors": []`. It is not a 404.

Errors: the common set with detail `Doctors cannot be read` for membership or permission failure. No doctor-id 404.

Example (sanitized; not a stored record):

```http
GET /pharmacy/doctors
Authorization: Bearer <access token>
```

```json
{ "doctors": [ { "id": "00000000-0000-4000-8000-000000000001", "code": "DR-ANU", "displayName": "Dr Anu Rao", "status": "active", "department": null, "windows": [], "documents": [] } ] }
```

### GET `/pharmacy/doctors/{id}`

Auth key `doctors:read` (`DoctorController.java:48-51`). Path `id` is a UUID.

Success: 200 `{"doctor": <Doctor JSON>}`. Same pharmacy scope as list.

Errors: common set (`Doctors cannot be read`). 404 title `Not found`, detail `Doctor was not found` when the id is not in this pharmacy (`DoctorService.java:407-408`). A non-UUID `id` does not reach the service (framework `ErrorResponse`; status not asserted here).

Example: `GET /pharmacy/doctors/00000000-0000-4000-8000-000000000001` returns the one object under `doctor`.

### POST `/pharmacy/doctors` (JSON)

Auth key `doctors:create` (`DoctorController.java:53-57`). Body is a JSON object. Null or non-object fails with `Doctor code is required` (`DoctorRules.java:82-85`). Photo and new document files cannot be sent on this method: the controller passes a null photo and an empty upload list (`DoctorController.java:55`).

Success: 201 `{"doctor": ...}` with a new UUID. Status defaults to `active` when omitted. `department` is null when `departmentId` was omitted. `DoctorsFlowIT` covers this create.

Errors: common set with `Doctors cannot be created`. 400 for the write-field rules. 404 `Pharmacy was not found` if the row disappears before the lock. 409 when `code_key` is already used in this pharmacy. `documents` entries are checked and then not written.

Example request:

```json
{
  "code": "DR-ANU",
  "firstName": "Anu",
  "lastName": "Rao",
  "displayName": "Dr Anu Rao",
  "gender": "female",
  "primaryMobile": "9800000000",
  "registrationNumber": "KMC-1",
  "qualification": "MBBS",
  "specialization": "General medicine",
  "workplaceName": "City Hospital",
  "city": "Bengaluru",
  "state": "Karnataka",
  "pinCode": "560001",
  "windows": [
    { "type": "offline", "days": ["monday"], "start": "09:00", "end": "13:00", "fee": "0" }
  ]
}
```

Example success: 201, `doctor.code` is `DR-ANU`, `doctor.status` is `active`, `doctor.primaryMobile` is `+919800000000`, `doctor.department` is null, `doctor.windows[0].fee` is `0.00` after the database round-trip (`DoctorViews.fee`, and the multipart IT asserts `500.00` for a two-decimal input). The phone in this example is illustrative. `DoctorRulesTest` uses a different fixture number and expects the `+91` form (`DoctorRulesTest.java:37-55`).

### POST `/pharmacy/doctors` (multipart)

Auth key `doctors:create` (`DoctorController.java:59-134`). `consumes` is `multipart/form-data`. The same text fields as JSON, each `@RequestParam(required = false)`. Plus:

| Part | Type | Required | Constraints |
| --- | --- | --- | --- |
| `photo` | file | Optional | Empty file is ignored. Allowed media types `image/jpeg` and `image/png`. `image/jpg` is stored as `image/jpeg` (`DoctorRules.java:371-379`). Max 2 MiB (`PHOTO_MAX`, line 19). Content type is the part header, not the bytes. |
| `documents` | file, repeatable | Optional | Non-empty files only. Each needs a `documentTypes` value in the same order. Allowed `image/jpeg`, `image/png`, `application/pdf`. Max 5 MiB each (`DOCUMENT_MAX`, line 20). |
| `documentTypes` | string, repeatable | Required for each non-empty document | Trimmed, length 1-80. Blank or longer is `Document type is required` (`DoctorRules.java:340-346`). |
| `documentStatuses` | string, repeatable | Optional | If the list is present, its size must equal the non-empty file count, or 400 detail `Verification status is not recognised` (`DoctorController.java:359-360`). Blank status is stored as `pending` (`DoctorRules.java:363-368`). |
| `windows` | string | Required for a valid create | Must be a JSON array. Invalid JSON or a non-array is 400 detail `A consultation window is required` (`DoctorController.java:308-309`, `320-329`). |
| `departmentId` | string | Optional | Omitted means no JSON field. Present, including `""`, is copied through (`DoctorController.java:125-127`). |
| `yearsExperience` | string | Optional | Parsed as above. |

Count mismatch between non-empty files and `documentTypes` is 400 detail `Each document needs a type` (`DoctorController.java:356-357`). `getBytes()` throwing `IOException` is declared on the handler and is not caught in this module. Confidence Medium that it becomes the generic 500, because `IOException` is not an `ErrorResponse`.

Success: 201, same body as JSON. Photo URL and document URLs are filled when files were stored. `DoctorsFlowIT` posts this form and expects file name `anu.png`, one document at `pending`, and fee `500.00`.

Errors: same as JSON create, plus the file and part-count details. A `text/plain` document is 400 `File type is not allowed` (asserted in `DoctorsFlowIT`).

### PATCH `/pharmacy/doctors/{id}` (JSON)

Auth key `doctors:update` (`DoctorController.java:136-140`). Path `id` UUID. Body is a JSON object. A null or non-object body is defined as "keep the stored doctor" (`DoctorRules.java:208-211`). Spring's `@RequestBody` normally rejects a missing body before that line. Confidence Medium that a missing body is a framework 400 rather than a silent no-op, because the IT always sends a JSON object.

Omitted fields stay as stored. Present blank strings fail required fields and clear optional ones. `windows`, when present, replaces the whole set. `documents` updates verification status for listed ids. New files are not accepted on this method (null photo, empty upload list).

Success: 200 `{"doctor": ...}`. The method returns the view directly, not a `ResponseEntity`, so the status is Spring's default 200. Confidence High.

Errors: common set with `Doctors cannot be updated`. 404 `Doctor was not found`. 400 for invalid fields. 409 for a code that belongs to a different doctor in the same pharmacy (the current id is excluded, `DoctorStore.java:115-118`). 404 `Document was not found` if a `documents[].id` is a real UUID but not a document of this doctor (`DoctorService.java:135-138`). That 404 rolls back the transaction because `ApiProblem` is a `RuntimeException` and the method is `@Transactional`.

`DoctorsFlowIT` patches `code` and sets a document to `verified`, and patches `departmentId`.

Example: `PATCH /pharmacy/doctors/{id}` with `{"specialization":"Cardiology","relationshipStatus":"visiting"}` leaves every other stored field in place (`prepareUpdate` only overrides present fields). Bruno's update sample is that body (`update-doctor.bru`).

### PATCH `/pharmacy/doctors/{id}` (multipart)

Auth key `doctors:update` (`DoctorController.java:142-220`). Same text parts as multipart create, all optional, plus:

| Part | Type | Required | Constraints |
| --- | --- | --- | --- |
| `removePhoto` | string | Optional | Copied as JSON boolean via `Boolean.parseBoolean`. Only the string `true` is true. Ignored when `photo` is a non-empty file (`DoctorController.java:311-312`; `DoctorService.java:386-393`). |
| `documentUpdates` | string | Optional | JSON array, placed on the JSON field `documents`. Invalid JSON or a non-array is 400 `Verification status is not recognised` (`DoctorController.java:314-315`). |
| `photo`, `documents`, `documentTypes`, `documentStatuses` | as on create | Optional | New files are appended. Existing document rows are not replaced or deleted. |

Success: 200, same doctor object. A new photo overwrites the object key `.../photo`. New documents get new ids.

Errors: same as JSON patch, plus multipart file errors. This pair is not called by `DoctorsFlowIT`. The partner console builds these part names (`model.ts:429-440`). Confidence High that the part names match the controller.

### GET `/pharmacy/doctors/{id}/photo`

Auth key `doctors:read` (`DoctorController.java:222-225`).

Success: 200 body is the raw bytes. `Content-Type` is `MediaType.parseMediaType` of the stored type. `Cache-Control: no-store` (`DoctorController.java:233-237`). No `Content-Disposition`.

Errors: common set with `Doctors cannot be read`. 404 `Doctor was not found`. 404 `Document was not found` when `photo_key` is null (`DoctorService.java:147-148`) or when `DocumentStore.get` returns empty (`DoctorService.java:252-255`). `MemoryDocumentStore.get` returns empty for a missing key (`MemoryDocumentStore.java:16-17`). `S3DocumentStore.get` does not catch a missing object (`S3DocumentStore.java:39-44`); that exception is not an `ApiProblem`. Confidence High that a missing S3 object becomes 500 `Unexpected error`.

Not covered by `DoctorsFlowIT`.

### GET `/pharmacy/doctors/{id}/documents/{documentId}`

Auth key `doctors:read` (`DoctorController.java:227-231`). Both path variables are UUIDs.

Success: 200 raw bytes, stored content type, `Cache-Control: no-store`.

Errors: common set with `Doctors cannot be read`. 404 `Doctor was not found` when the doctor is not in this pharmacy, checked before the document lookup (`DoctorService.java:155-156`). 404 `Document was not found` when the document id is not on that doctor, or the store returns empty (`DoctorService.java:158-160`, `252-255`). Same S3 miss behavior as the photo route.

Not covered by `DoctorsFlowIT`.

## 5. Business Rules and Validations

The same field rules run for JSON and multipart, because multipart is converted to JSON first. File rules run only when a file part is present. Database checks exist for gender, status, the code unique key, and document verification status. Window shape, PIN, phone, email, and years are application-only.

Department check (create passes `currentId` null; update passes the stored department id):

```259:268:apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorService.java
private void requireDepartment(UUID pharmacyId, UUID departmentId, UUID currentId) {
    if (departmentId == null) {
        return;
    }
    DepartmentStore.DepartmentRow row =
            departments.find(pharmacyId, departmentId).orElseThrow(() -> bad("Department was not found"));
    if (!row.active() && !departmentId.equals(currentId)) {
        throw bad("Department is inactive");
    }
}
```

`DepartmentStore.find` filters `pharmacy_id` and `id` (`DepartmentStore.java:52-57`). A department from another pharmacy is "not found". An inactive department can stay linked if the client sends the id the doctor already has. `DoctorsFlowIT` asserts both the rejection and the keep. A missing `departmentId` skips the check, so a clear is allowed even when the old department was inactive.

| ID | Rule | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-DOCTORS-001 | Controller, service, and store beans exist only on `local`, `prod`, and `identity-it`. | constraint | `DoctorController.java:32`, `DoctorService.java:26`, `DoctorStore.java:18` | Routes are absent on other profiles. |
| BR-DOCTORS-002 | A bearer session is required. Bad, unknown, or disabled tokens are rejected in the filter. Staff of a restricted pharmacy are rejected in the filter. | authorization | `IdentityConfiguration.java:114-122`; `JwtFilter.java:38-78` | 401 `Sign in is required`, `Session was not accepted`, or `This pharmacy is restricted.` |
| BR-DOCTORS-003 | A pharmacy account that is not approved cannot call these routes. | authorization | `PharmacyGateFilter.java:27-34` | 403 `Pharmacy is not approved`. |
| BR-DOCTORS-004 | Caller must be an approved, enabled pharmacy owner or staff, and the principal's pharmacy id must match itself. | authorization | `DoctorService.java:163-171`; `Access.java:51-64` | 403 `Doctors cannot be read`, `created`, or `updated`. |
| BR-DOCTORS-005 | The pharmacy's `pharmacy_type` must be `hospital`. | authorization | `DoctorService.java:176-178` | 403 `Doctors are only available for a hospital`. |
| BR-DOCTORS-006 | Staff need `doctors:read`, `doctors:create`, or `doctors:update` for that action. An owner skips the key check. | authorization | `DoctorService.java:179-188`; `Access.java:45-48`; `DoctorRules.java:16-18` | 403 with the action detail. There is no delete key. |
| BR-DOCTORS-007 | The pharmacy row must exist. | constraint | `DoctorService.java:173-175`, and again `lockPharmacy` on write (`86-88`, `120-122`) | 404 `Pharmacy was not found`. |
| BR-DOCTORS-008 | Every query uses `actor.pharmacyId()`. Clients cannot pass another pharmacy id. | authorization | `DoctorService.java:53-66`, `134-160`; `DoctorStore.java:127-139` | Other pharmacies' doctors are invisible. A miss is 404 `Doctor was not found`. |
| BR-DOCTORS-009 | Code is required on create, trimmed, length 1-32. | validation | `DoctorRules.java:22`, `423-444` | 400 `Doctor code is required` or `Doctor code is too long`. |
| BR-DOCTORS-010 | Uniqueness is `lower(trim(code))` per pharmacy. The pharmacy row is locked with `FOR UPDATE` before the check and the insert. The current doctor is excluded on update. | constraint | `DoctorRules.java:382-384`; `DoctorStore.java:107-124`; `V22__doctors.sql:34` | 409 `Doctor code is already in use`. The unique index is a second enforcement. A unique-violation exception is not mapped to 409 in this module. |
| BR-DOCTORS-011 | Create requires non-blank first name, last name, display name, registration number, qualification, specialization, workplace name, and city. Patch rejects a present blank. No max length. | validation | `DoctorRules.java:90-128`, `216-247`, `476-481` | 400 with the matching "is required" detail. |
| BR-DOCTORS-012 | Gender is `male`, `female`, or `other`. Missing on create uses the same failure as an unknown value. | validation | `DoctorRules.java:29`, `102-105`, `492-500`; DB check `V22__doctors.sql:35` | 400 `Gender is not recognised`. |
| BR-DOCTORS-013 | Status is `active` or `inactive`. Create defaults to `active`. | default | `DoctorRules.java:30`, `106-108`, `503-508`; DB check `V22__doctors.sql:36` | 400 `Status is not recognised`. |
| BR-DOCTORS-014 | Workplace `state` is required and must be one of `PharmacyRules.REGIONS`. `registrationState` is optional and uses the same set. Blank registration state clears it. | validation | `DoctorRules.java:130-133`, `467-471`, `511-530`; `PharmacyRules.java:43-79` | 400 `State is not recognised`. |
| BR-DOCTORS-015 | PIN is six digits and must not start with 0. | validation | `DoctorRules.java:26`, `533-538` | 400 `PIN code is invalid`. |
| BR-DOCTORS-016 | Phones must be Indian mobiles as in `PhoneNumbers.normalize`. Primary is required. The other three are optional and blank clears them. | validation | `DoctorRules.java:541-566`; `PhoneNumbers.java:6-23` | 400 `Primary mobile is required` or `Mobile number is invalid`. Stored form is `+91` plus 10 digits. |
| BR-DOCTORS-017 | Email is optional, max 160, one `@` and a dot in the domain. | validation | `DoctorRules.java:24-25`, `447-453` | 400 `Email is invalid`. |
| BR-DOCTORS-018 | Workplace type and relationship are optional enums: `clinic`/`hospital`/`nursing-home` and `in-house`/`visiting`/`on-call`. | validation | `DoctorRules.java:34-35`, `455-465` | 400 `Workplace type is not recognised` or `Relationship status is not recognised`. |
| BR-DOCTORS-019 | Years of experience, when set, is an integer from 0 through 99. | validation | `DoctorRules.java:577-597` | 400 `Years of experience is invalid`. |
| BR-DOCTORS-020 | Create needs at least one window. A window needs a known type, at least one known day, `start` before `end` on the same clock day, and a non-negative fee with at most two decimal places. Patch may omit `windows`. An empty array is rejected. | validation | `DoctorRules.java:31-33`, `138-141`, `619-682` | 400 with the window detail. Overlap between windows is not checked. |
| BR-DOCTORS-021 | Repeated valid days in one window are dropped, not rejected. | default | `DoctorRules.java:654-669`; asserted in `DoctorRulesTest.java:46-58` | The stored day list keeps the first copy. |
| BR-DOCTORS-022 | Photo, when sent, must declare `image/jpeg` or `image/png` (`image/jpg` becomes `image/jpeg`) and be at most 2 MiB. The servlet cap is 6 MiB, so a 3 MiB photo reaches this rule and a file over 6 MiB does not. | validation | `DoctorRules.java:19`, `37`, `329-334`, `713-720`; `application.yml:15-18` | 400 `File type is not allowed` or `File is too large`. Over 6 MiB is a framework upload error. |
| BR-DOCTORS-023 | Each new document needs a type of 1-80 characters, media type jpeg, png, or pdf, and size at most 5 MiB. Blank or unknown verification status on the upload is stored as `pending` when the status text is blank; a non-blank unknown status is rejected. | validation | `DoctorRules.java:20`, `23`, `36`, `38`, `339-368` | 400 `Document type is required`, `File type is not allowed`, `File is too large`, or `Verification status is not recognised`. DB check on the status column: `V22__doctors.sql:63`. |
| BR-DOCTORS-024 | Multipart document files and `documentTypes` must be the same length after empty files are removed. If `documentStatuses` is sent, it must be the same length too. | validation | `DoctorController.java:345-367` | 400 `Each document needs a type`, or `Verification status is not recognised` for a status-count mismatch. |
| BR-DOCTORS-025 | A non-empty `departmentId` must be a UUID of a department in this pharmacy. Inactive departments are rejected unless that id is already on the doctor. Null or blank clears the link. | validation | `DoctorRules.java:386-416`; `DoctorService.java:259-267`; `V24__doctor_department.sql:1-2` | 400 `Department was not found` or `Department is inactive`. A bad UUID string uses `Department was not found` (`DoctorRules.java:396-400`). |
| BR-DOCTORS-026 | `removePhoto` true deletes the stored photo only when the request does not include a new photo. | state transition | `DoctorService.java:128-129`, `209-224`, `386-393` | Photo columns become null and `DocumentStore.delete` is called. |
| BR-DOCTORS-027 | A document status change must match `doctor_document.id` for that doctor. | constraint | `DoctorService.java:135-138`; `DoctorStore.java:273-283` | 404 `Document was not found`. The update transaction rolls back. |
| BR-DOCTORS-028 | On create, a JSON `documents` array is validated and not applied. | validation | `DoctorRules.java:166-169`; `DoctorService.java:74-99` | Unknown status still 400. A well-formed array does not write rows. |
| BR-DOCTORS-029 | List order is display name, then code, case-insensitive. No page and no filter. | default | `DoctorStore.java:127-131` | 200 with the full list, or an empty array. |
| BR-DOCTORS-030 | File downloads send the stored content type and `Cache-Control: no-store`. | default | `DoctorController.java:233-237` | 200 bytes, or 404 when the key is missing in the memory store. |
| BR-DOCTORS-031 | File links are presigned S3 URLs when the store is S3, otherwise same-origin API paths. | default | `DoctorService.java:375-384`; `S3DocumentStore.java:52-58` | Presigned URL lifetime is 15 minutes. |
| BR-DOCTORS-032 | Every successful update deletes and reinserts all windows, even when the client omitted `windows`. New window ids are generated. Those ids are not in the JSON. | state transition | `DoctorService.java:134`; `DoctorStore.java:221-243`; `DoctorRules.java:323` | Window rows are replaced inside the same transaction. |

`DoctorsFlowIT` also shows that a staff user with only `doctors:update` can list departments and cannot create one (`DoctorsFlowIT.java:173-178`). That assertion is the departments rule, not a doctor-route assertion.

## 6. Data Used and Produced

Reads:

- `pharmacy` id, for the existence lock and, through `PharmacyStore.findById`, `pharmacy_type` and verification data already on the principal.
- `doctor` columns listed in `DoctorStore.select` (`DoctorStore.java:345-353`), including `department_id` added by V24.
- `doctor_window` and `doctor_document` for the pharmacy, joined back to `doctor` so another pharmacy's rows are excluded (`DoctorStore.java:142-168`).
- `department` via `DepartmentStore.find` / `list` (id, name, code, active flag, and the other department columns the row record carries).
- Object bytes by key from `DocumentStore`.
- `medmate` upload prefix. Bucket, region, and S3 credentials are read by identity's `S3StorageClients`, not by doctor classes. Env names on `prod`: `S3_BUCKET`, `APP_UPLOADS_BUCKET`, `APP_UPLOADS_PREFIX`, `S3_REGION`, `AWS_REGION`, `S3_ENDPOINT`, `S3_PUBLIC_ENDPOINT`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`, `S3_FORCE_PATH_STYLE` (`application-prod.yml:27-35`). Values are not copied here.

Writes:

- Create inserts one `doctor`, replaces windows, and inserts one `doctor_document` per uploaded file (`DoctorStore.java:171-192`, `221-270`).
- Update overwrites the doctor row, replaces all windows, updates verification status for listed document ids, and inserts further documents. It does not delete document rows.
- Photo put uses a stable key. A different previous key is deleted. The key this module generates is always `.../photo`, so a replacement overwrites the same key (`DoctorService.java:209-218`, `382-384`). `removePhoto` deletes that key and nulls the three photo columns.
- No doctor delete and no document delete method exists. Deleting a pharmacy row cascades to `doctor`, `doctor_window`, and `doctor_document` (`V22__doctors.sql:3`, `43`, `56`). That cascade does not call `DocumentStore.delete`. Deleting a department that is still referenced is restricted (`V24__doctor_department.sql:2`).

Tables:

| Table | Columns and constraints | Indexes |
| --- | --- | --- |
| `doctor` | UUID `id` PK. `pharmacy_id` FK to `pharmacy` on delete cascade. Required text: code, code_key, names, gender, status, registration number, qualification, specialization, workplace name, city, state, pin, primary mobile. Nullable: council, registration state, sub-specialization, years, alternate mobile, email, whatsapp, relationship, notes, workplace type, address, workplace phone, photo key, photo content type, photo file name, `department_id`. Checks: gender in `male`/`female`/`other`, status in `active`/`inactive`. Unique `(pharmacy_id, code_key)`. | `doctor_pharmacy_name` on `(pharmacy_id, lower(display_name), lower(code))` |
| `doctor_window` | UUID `id` PK. `doctor_id` FK on delete cascade. `position`, `consultation_type`, `days` (comma-separated text), `start_time`, `end_time`, `fee NUMERIC(12,2)` not null. No check on type, days, or time. | `doctor_window_doctor` on `(doctor_id, position)` |
| `doctor_document` | UUID `id` PK. `doctor_id` FK on delete cascade. type, file name, content type, object key, verification status, `created_at`. Status check: `pending`, `verified`, `rejected`. | `doctor_document_doctor` on `(doctor_id, created_at, id)` |

`department_id` references `department(id)` `ON DELETE RESTRICT`. There is no index on `doctor.department_id` in V24. Confidence High that Postgres will not add one by itself; the migration does not create it.

Transactions: `create` and `update` are `@Transactional` with Spring's default settings (`DoctorService.java:74`, `102`). `IdentityConfiguration` enables transaction management (`IdentityConfiguration.java:36`). `ApiProblem` extends `RuntimeException` (`ApiProblem.java:5`), so a thrown 400/404/409 rolls the JDBC work back. `lockPharmacy` is `SELECT id FROM pharmacy WHERE id = :id FOR UPDATE` inside that transaction (`DoctorStore.java:107-112`). Isolation is not set in this module. Confidence Medium that the database default applies (Postgres `READ COMMITTED` is the engine default, not a setting in this module). List, get, and file download are not transactional. Object-store `put` and `delete` are not enlisted in the JDBC transaction.

Events: none. N/A, because this module does not publish or consume messages.

Sensitive data: names, mobiles, email, address, registration number, photo, and documents are personal data. They are stored as plain text in Postgres and as bytes in the memory map or S3. This module does not encrypt them, hash phones, or redact the JSON. Any hospital staff member with `doctors:read`, and the owner, receives the full object. File bytes from the API still require that permission. A presigned URL does not.

Lineage: JSON or multipart fields, plus the principal's pharmacy id, go through `DoctorRules` (trim, enums, phone and PIN normalization, fee `BigDecimal`). `DoctorStore` writes the row and comma-joined days. `DoctorViews` reads the row back, splits days, formats the fee with two decimal places, and attaches department and file links.

## 7. Logging, Monitoring and Error Handling

This module has no logger and no log call. A search of the six main Java files found no SLF4J or `System.out`. Audit logging is absent: `doctor` has no `created_at`, `updated_at`, or actor column. `doctor_document.created_at` is the only timestamp, and it is not written to the log.

Process logging still applies. `RequestIdFilter` puts `requestId` on the MDC (`RequestIdFilter.java:24-31`). The default pattern prints it (`application.yml:25-27`). `prod` switches the console to ECS JSON (`application-prod.yml:1-4`). Metrics and traces are not emitted by this module. Actuator exposure is health and info at the process, not doctor-specific (`application.yml:29-33`).

| Level | Message / event | Location | Context fields | Trigger |
| --- | --- | --- | --- | --- |
| warn | `Rejected request` plus the request id | `ApiExceptionHandler.java:27` | request id only. The exception message is not in that string | An `IllegalArgumentException` that is not an `ErrorResponse`. This module does not throw that type on the HTTP path. `UUID.fromString` failures are caught inside `DoctorRules`. |
| error | `Unhandled error` plus the request id, with the stack | `ApiExceptionHandler.java:40` | request id. The exception may include an S3 key | Any other non-`ErrorResponse` exception, including a failed S3 `get` or `put`, a database error, or `IOException` from reading a multipart file |
| none | `ApiProblem` responses (400, 401 from `Current`, 403, 404, 409) | `ApiExceptionHandler.java:17-22` | not logged | Validation, auth, not found, and conflict results from this module |

`ApiProblem` is not logged. Doctor fields are not written to logs by this module. Confidence High for the module sources. An S3 exception's message can contain the object key, which includes the pharmacy id and doctor id (`DoctorService.java:382-384`). That is an identifier, not a phone or a file body. Severity Low.

Error mapping: domain failures are `ApiProblem` with a fixed title (`Bad request`, `Unauthorized`, `Forbidden`, `Not found`, `Conflict`). There is no retry and no fallback store. A missing memory object becomes 404. A missing S3 object is not turned into an empty `Optional`.

## 8. Security Considerations

Authentication is the JWT filter plus the identity security chain on the profiles where this API exists. Authorization is pharmacy membership, approved status, hospital type, and the doctors permission key. Owners bypass the key check and still must be an approved hospital. Admin, customer, and rider tokens fail `Access.pharmacyMember` because the account type is not `PHARMACY` (`Access.java:58`). They receive 403 with the doctors detail if they get past the filter. Confidence High.

The pharmacy id is not taken from the URL or the body. Photo and document reads repeat the pharmacy predicate (`DoctorStore.java:286-297`). That blocks reading another hospital's file by guessing a UUID. Confidence High.

CSRF is disabled and the session is stateless (`IdentityConfiguration.java:93-96`). Clients authenticate with the bearer header. That matches the other pharmacy routes. It is not a doctor-only choice.

Input: JDBC uses named parameters (`DoctorStore.java:302-342`). Window days are written only after the allow-list check, then joined with commas. File names are trimmed and stored as metadata; the object key is generated and does not use the client file name (`DoctorService.java:400-404`, `382-384`). A name is not a path. Content type is the client-supplied part header. The allow-list does not inspect bytes (`DoctorRules.java:713-715`). A file whose header says `image/png` is stored and later served with that type.

Secrets: this module does not read JWT, SMS, or database passwords. S3 credentials stay in identity. This document does not copy values from `application-local.yml` or `application-identity-it.yml`.

Access-control gaps that are in the code:

- Presigned URLs, when a bucket is set, can be fetched without `Authorization` until they expire (15 minutes). Anyone who receives the doctor JSON receives those URLs.
- When no bucket is set, the JSON URL is an API path that still requires `doctors:read`. An `<img src>` does not attach the bearer token the console uses for `doctorsApi`. `local` and `identity-it` always take this path because the bucket is empty.
- There is no separate permission for downloading a registration document versus listing the directory. `doctors:read` does both.
- Documents cannot be deleted through this API. A removed photo is deleted from the store. A document byte lives until some other process deletes the key. Pharmacy cascade removes the row and leaves the byte.
- Unapproved pharmacies are blocked twice, with different details: the gate says `Pharmacy is not approved`; `Access` would say `Doctors cannot be read` if the gate did not run. The gate runs first on these paths. Confidence High.

No rate limit was found on these routes.

## 9. Testing and Quality

| Test | What it covers | Evidence |
| --- | --- | --- |
| `DoctorRulesTest.createRequiresTheHospitalDoctorFields` | Empty code, blank code, code longer than 32, then first name required | `DoctorRulesTest.java:14-24` |
| `aValidDoctorNormalizesPhonesAndFees` | Trimmed code, default status `active`, `+91` mobile, years kept, duplicate Monday collapsed, fee `500` accepted | `DoctorRulesTest.java:27-60` |
| `windowsPhonesPinAndFilesAreRejected` | Short PIN, bad mobile, unknown window type, end before start, three-decimal fee, years 100, `text/plain` photo, photo over 2 MiB, blank document type | `DoctorRulesTest.java:63-116` |
| `anOmittedUpdateKeepsTheStoredDoctor` | Patch of `code` keeps first name and windows | `DoctorRulesTest.java:119-127` |
| `codeKeyIgnoresCase` | `codeKey` trims and lowercases | `DoctorRulesTest.java:155-157` |
| `DoctorsFlowIT.hospitalDoctorsAreCreatedUpdatedAndHiddenFromRetail` | Multipart 201, photo name, pending document, fee `500.00`, JSON patch verifies the document, case-insensitive duplicate code 409, text file 400, staff with `doctors:read` can list and cannot create, retail pharmacy 403 hospital message | `DoctorsFlowIT.java:60-123` |
| `DoctorsFlowIT.aDoctorMayKeepOneActiveDepartment` | Create with null department, link an active department, reject an inactive one, keep the same department after it is deactivated, and the departments permission side effect | `DoctorsFlowIT.java:125-178` |

`DoctorDatabase` starts Postgres 16 in Testcontainers when `docker info` succeeds, otherwise points at `jdbc:postgresql://127.0.0.1:5432/medmate_server_it` (`DoctorDatabase.java:12-30`). Credentials in that fallback are local test settings and are not copied here.

Not covered, and not asserted anywhere else under `src/test` for this package:

- GET photo and GET document, including a missing file.
- Multipart patch, `removePhoto`, and `documentUpdates`.
- Email, gender, relationship, workplace type, registration state, and a department UUID that does not exist.
- Create while naming an inactive department.
- The JSON `documents` array on create.
- `DoctorStore` SQL, the pharmacy lock, and a unique-index collision.
- No `@WebMvcTest`.

These tests were read and not executed in this pass.

Smells: multipart create and multipart update repeat the same long parameter list (`DoctorController.java:60-93` and `143-179`). `region` has both branches returning `current` (`DoctorRules.java:511-513`). `prepareCreate` builds `documentChanges` and `create` ignores them. List and get load every window and every document for the pharmacy to return one doctor (`DoctorService.java:201-206`). No `TODO` or `FIXME`.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-DOCTORS-001 | data integrity | Photo and document `put`/`delete` run inside the `@Transactional` method but the object store is not rolled back with the database. The photo key is stable, so a failed update that already wrote the new bytes leaves those bytes under the key the rolled-back row still references. | `DoctorService.java:74-99`, `128-141`, `209-224`; `S3DocumentStore.java:28-36` | High | A failed save can serve the new photo with the old database metadata, or leave an orphan object. | Write bytes after the database commit, or write to a new key and delete the old key only after commit. |
| GAP-DOCTORS-002 | error handling | `S3DocumentStore.get` always returns `Optional.of` on success and does not map a missing object to empty. The service only turns empty into 404. | `S3DocumentStore.java:39-44`; `DoctorService.java:252-255`; `ApiExceptionHandler.java:34-44` | Med | With a bucket configured, a missing photo or document is 500 `Unexpected error` and an error log. The memory store returns 404. | Catch the missing-object case in the store and return empty. |
| GAP-DOCTORS-003 | security | The file allow-list checks the declared content type string, not the bytes. | `DoctorRules.java:713-715`; `DoctorController.java:338-342` | Med | A disallowed file can be stored and later served if the part header says `image/jpeg`, `image/png`, or `application/pdf`. | Detect the type from the bytes, or store and download with `Content-Disposition: attachment`. |
| GAP-DOCTORS-004 | security | When the store is S3, `photo.url` and `document.url` are presigned GET URLs. They do not pass `JwtFilter`. | `DoctorService.java:375-379`; `S3DocumentStore.java:15`, `52-58` | Med | Anyone who can see the JSON, or a forwarded URL, can download the file for 15 minutes without `doctors:read`. | Keep using the authenticated GET routes in the client, or accept the 15-minute capability and treat the JSON as sensitive. |
| GAP-DOCTORS-005 | contract mismatch | Without a bucket, file URLs are API paths that require a bearer token. The partner console assigns `doctor.photo.url` to `<img src>`. `local` and `identity-it` set the bucket to empty, so they always emit that path. | `DoctorService.java:375-380`; `S3StorageClients.java:19-23`; `application-identity-it.yml:22-24`; `DoctorsPage.tsx:145-149` | Med | The photo does not load in the browser on those profiles, because the image request is unauthenticated. | Have the console fetch the file with the bearer token, or return a URL the browser can load. |
| GAP-DOCTORS-006 | error handling | Several different failures share one detail. A `documentStatuses` length mismatch and a non-UUID document id both say `Verification status is not recognised`. A document type longer than 80 characters says `Document type is required`. Missing gender says `Gender is not recognised`. A non-array `windows` string says `A consultation window is required`. | `DoctorController.java:308-329`, `359-360`; `DoctorRules.java:102-105`, `345-346`, `685-702` | Med | Clients cannot tell a bad id from a bad status, or a missing gender from an unknown one. | Return a detail that names the actual check. |
| GAP-DOCTORS-007 | performance | List, get, and update load every window and every document for the pharmacy, then pick the rows they need. List also loads every department. There is no page size. | `DoctorService.java:53-66`, `192-206`, `277-282`, `358-372`; `DoctorStore.java:127-131` | Med | Response time and payload grow with the whole hospital, including when opening one doctor. | Query by doctor id, and page the list. |
| GAP-DOCTORS-008 | resilience | List, get, and file open are not transactional and use more than one query. A commit between those queries can pair a new doctor row with the previous windows or documents. | `DoctorService.java:53-66` has no `@Transactional`; create and update do (`74`, `102`) | Med | A reader can see a torn directory for one request. | Read the doctor and its children in one transaction or one SQL statement. |
| GAP-DOCTORS-009 | validation | Fee format has no maximum. The column is `NUMERIC(12,2)`. A value that passes the regex and overflows that precision is not turned into `ApiProblem`. | `DoctorRules.java:672-682`; `V22__doctors.sql:49`; `ApiExceptionHandler.java:34-44` | Med | An oversized fee is 500 `Unexpected error` instead of 400. | Reject a fee that does not fit `NUMERIC(12,2)` in `DoctorRules`. |
| GAP-DOCTORS-010 | missing functionality | There is no delete for a doctor or a document. New documents only insert. Pharmacy `ON DELETE CASCADE` removes rows and does not delete object-store keys. | `DoctorController.java` has no `@DeleteMapping`; `DoctorService.java:227-249`; `V22__doctors.sql:3`, `56` | Med | Registration files cannot be removed through the API, and a deleted pharmacy leaves bytes behind. | Add a delete path that removes the row and the object key, and clean keys when the pharmacy row goes away. |
| GAP-DOCTORS-011 | dead code | Create validates `documents` and never applies `documentChanges`. | `DoctorRules.java:166-169`; `DoctorService.java:74-99` | Low | A client that sends status rows on create gets 201 and no document rows. | Ignore the field in `prepareCreate`, or reject it on create. |
| GAP-DOCTORS-012 | naming | A department id that is not a UUID returns `Department was not found`, the same detail as a missing row. The skill file says Bruno lives at `bruno/pharmacy_server/<module>/`. The folder on disk is `bruno/pharmacy-server/doctors/`. | `DoctorRules.java:396-400`; `DoctorService.java:264`; `.cursor/skills/medmate-server/SKILL.md` line 30; `bruno/pharmacy-server/doctors/` | Low | Callers cannot distinguish a bad id from a missing department. The skill path does not match the repo. | Use a distinct detail for a bad UUID. Point the skill at `bruno/pharmacy-server`. |
| GAP-DOCTORS-013 | logging | The module never logs. `ApiProblem` responses are not logged by the shared handler. | No logger in the module; `ApiExceptionHandler.java:17-22` | Low | Denied access, conflicts, and validation failures leave no server trail. | Log the status, detail, and request id without the body. |
| GAP-DOCTORS-014 | data integrity | `doctor` has no created or updated time and no actor. Window type, days, times, PIN, and years are not database checks. | `V22__doctors.sql:1-37`, `41-50` | Low | A writer that bypasses `DoctorRules` can store a window the API would reject. There is no audit of who changed a doctor. | Add the checks that match the rules, if another writer appears. |
| GAP-DOCTORS-015 | resilience | The unique index can still throw if the pharmacy lock is not held. That exception is not mapped to 409. | `V22__doctors.sql:34`; `DoctorStore.java:171-192`; `ApiExceptionHandler.java:34-44` | Low | A lock bypass becomes 500 instead of `Doctor code is already in use`. The `FOR UPDATE` path makes this unlikely for two requests in this service. | Map the unique violation to the existing conflict problem. |
| GAP-DOCTORS-016 | performance | `department_id` has a foreign key and no index in V24. | `V24__doctor_department.sql:1-2` | Low | Department deletes and lookups by department scan `doctor` as the table grows. | Index `doctor(department_id)`. |
| GAP-DOCTORS-017 | error handling | A `documents` entry without `id` is skipped. The update still returns 200. | `DoctorRules.java:694-697` | Low | A status change with a missing id is dropped with no error. | Reject an entry that has no id. |
| GAP-DOCTORS-018 | rule inconsistency | The server skill says not to add Flyway or S3. This module ships V22 and V24 and writes `DocumentStore`, which is S3 when a bucket is set. | `.cursor/skills/medmate-server/SKILL.md` line 21; `V22__doctors.sql`; `DoctorService.java:214` | Low | Readers of the skill will look for the wrong persistence story. The inventory already records the same disagreement. | Update the skill to match the profiles that run Flyway and S3. |

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-DOCTORS-001 | Should two consultation windows be allowed to overlap on the same day? The code accepts any list that passes the per-window checks and does not compare them. |
| OQ-DOCTORS-002 | Should a hospital be able to delete a doctor or a single document, and should object-store bytes be removed when the pharmacy row is deleted? The API has no delete. |
| OQ-DOCTORS-003 | Is a 15-minute presigned URL the intended photo source in production, given that the no-bucket URL is an authenticated API path the console's `<img>` does not send a bearer token to? |
| OQ-DOCTORS-004 | Should name, notes, address, registration number, and fee have a maximum that matches the product, and should fee be capped at `NUMERIC(12,2)`? The code caps code, email, and document type only. |
| OQ-DOCTORS-005 | Who owns this module after the 2026-11-25 import commit? `CODEOWNERS` is absent, and that commit is not doctors-specific. |

## 12. Appendix

Glossary:

| Term | Meaning in this module |
| --- | --- |
| Hospital | A `pharmacy` row whose `pharmacy_type` is `hospital`. Retail `pharmacy` is rejected. |
| Doctor code | The display code. Uniqueness uses `code_key`, the trimmed lowercase form. |
| Consultation window | One row in `doctor_window`: type `online`, `offline`, or `both`, weekdays, same-day start and end, and a fee. |
| Department link | Optional `doctor.department_id`. Inactive targets are refused unless the doctor is already on that department. |
| Verification status | `pending`, `verified`, or `rejected` on a document. New files default to `pending`. |
| Photo key | `{uploadPrefix}/doctor-documents/{pharmacyId}/{doctorId}/photo`. Document keys use the document UUID instead of `photo`. |

Files reviewed:

- `apps/pharmacy_server/pharmacy_server_doctors/pom.xml`
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/DoctorRules.java`
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorController.java`
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorService.java`
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorViews.java`
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/store/DoctorStore.java`
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/resources/db/migration/V22__doctors.sql`
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/resources/db/migration/V24__doctor_department.sql`
- `apps/pharmacy_server/pharmacy_server_doctors/src/test/java/in/medmate/pharmacy_server/doctors/DoctorRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/doctors/DoctorsFlowIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/doctors/DoctorDatabase.java`
- `bruno/pharmacy-server/doctors/folder.bru`, `list-doctors.bru`, `create-doctor.bru`, `update-doctor.bru`
- `apps/partnerconsole/src/features/doctors/doctors.api.ts`
- `apps/partnerconsole/src/features/doctors/model.ts` lines 1-140 and 330-461
- `apps/partnerconsole/src/features/doctors/pages/DoctorsPage/DoctorsPage.tsx` lines 130-159
- Identity: `Access.java` (`pharmacy`, `pharmacyMember`), `PharmacyPermissions.java`, `Current.java`, `JwtFilter.java`, `PharmacyGateFilter.java`, `IdentityConfiguration.java`, `PhoneNumbers.java`, `PharmacyRules.java` lines 40-80, `DocumentStore.java`, `S3DocumentStore.java`, `MemoryDocumentStore.java`, `S3StorageClients.java` lines 1-40, `MedmateIdentityProperties.java` lines 1-30
- Departments: `DepartmentStore.java` lines 1-58, `DepartmentService.java` lines 140-169, `DepartmentRules.java` lines 1-30
- Shared: `ApiExceptionHandler.java`, `ApiProblem.java`, `ProblemResponses.java`, `RequestIds.java`
- App: `OpenSecurityConfig.java`, `RequestIdFilter.java`, `application.yml` lines 1-70, `application-prod.yml` lines 1-40, `application-local.yml` lines 1-25 (uploads bucket and prefix), `application-identity-it.yml` lines 1-29 (Flyway on, bucket empty, prefix). Secret values in those YAML files were not copied.
- `apps/pharmacy_server/pom.xml` lines 1-20 (Spring Boot 3.5.6, Java 21)
- `docs/modules/_module-inventory.md` doctors route rows
- `git log -1` and `git log -5` for `apps/pharmacy_server/pharmacy_server_doctors`

Tests in this list were read and not run.
