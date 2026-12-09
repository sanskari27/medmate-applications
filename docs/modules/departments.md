# Module: Departments

Evidence date: 2026-12-08. Behavior below is what the code does. Confidence is High unless a sentence says otherwise.

## 1. Overview

A hospital keeps a directory of departments: a name, a short code, an optional description, an optional parent department, an active flag, and a display order. Staff use it to organise the hospital and to attach a doctor to one department. A retail pharmacy (`pharmacy_type` other than `hospital`) cannot use the directory. Deactivating a department leaves the row in place. There is no delete action.

The module is `in.medmate:pharmacy_server_departments` at `apps/pharmacy_server/pharmacy_server_departments`. It is a Spring MVC controller plus a service, plain rule methods, and a `JdbcClient` repository. It is not JPA. The runnable process is `pharmacy_server_app` (Java 21, Spring Boot 3.5.6). Beans are registered only on profiles `local`, `prod`, and `identity-it`. Production sets `SPRING_PROFILES_ACTIVE=prod`. Errors thrown as `ApiProblem` become `ProblemDetail`.

Module owner: Not found in code. There is no `CODEOWNERS` file. `git log` for this module path has one commit, `03e8254` on 2026-11-25, author Sanskar, message "Add pharmacy_server so the pharmacy API can deploy with Garage uploads." That commit adds the whole server, so it does not name a departments owner.

Maturity: rules have unit tests, and one full-process test covers the tree, code uniqueness, a self-parent rejection, staff read, and the retail block. No `TODO`, `FIXME`, or `HACK` in this module. Bruno covers three of the four routes. The only git change found for the path is the 2026-11-25 import.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound HTTP is only `DepartmentController`. In-process, `DoctorService` calls `DepartmentStore` and does not go through `DepartmentService`, so it does not apply the department permission keys.

- `GET` and `PATCH /pharmacy/doctors` and the multipart create and update pass `departmentId`. `DoctorService` loads the row with `DepartmentStore.find`. A missing id is `400` detail `Department was not found`. A non-UUID `departmentId` fails in `DoctorRules` with the same detail. A new link to an inactive department is `400` detail `Department is inactive`. Saving the doctor's current department id is allowed after that department is deactivated. List and get of doctors copy `id`, `name`, `code`, and `isActive` onto the doctor. They do not copy description.
- Partner console calls `GET` and `POST /pharmacy/departments` and `PATCH /pharmacy/departments/{id}`. The doctors screen also calls the list. The departments screen opens for an owner or for `departments:read` when `pharmacyType` is `hospital`. It does not call `GET /pharmacy/departments/{id}`.
- `pharmacy_server_app` depends on this artifact and component-scans the controller. It also hosts `DepartmentsFlowIT`.
- `V25__wards.sql` created `ward.department_id` referencing `department`. `V26__ward_capacity.sql` drops `ward` and creates it again with no department column. Current ward Java does not reference departments. `employee.department` is a text column on the employee table, not a foreign key to `department`.

Outbound: identity `Current`, `Access`, and `PharmacyStore.findById`; shared `ApiProblem`. Persistence is the main Postgres database (Flyway on `local` and `prod`), table `department`. No cache, queue, HTTP client, or third-party call in this module.

| Direction | Counterpart | Mechanism (HTTP/function/event/DB) | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Partner console departments and doctors screens | HTTP | List, create, update departments | `apps/partnerconsole/src/features/departments/departments.api.ts:10-21`, `apps/partnerconsole/src/features/doctors/pages/DoctorsPage/DoctorsPage.tsx:9` |
| Inbound | Doctors module | Function call `DepartmentStore.find` and `DepartmentStore.list` | Validate `departmentId` and embed a department link on a doctor | `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorService.java:57-64`, `259-282` |
| Inbound | `pharmacy_server_app` | Maven dependency and component scan | Register the controller in the only process | `apps/pharmacy_server/pharmacy_server_app/pom.xml:89` |
| Outbound | `pharmacy_server_shared` | In-process `ApiProblem` | Map failures to `ProblemDetail` | `apps/pharmacy_server/pharmacy_server_departments/pom.xml:17-21` |
| Outbound | `pharmacy_server_identity` | `Current.require`, `Access.pharmacy`, `Access.pharmacyMember`, `PharmacyStore.findById` | Session, permission, hospital check | `DepartmentService.java:140-185` under `pharmacy_server_departments/.../web/` |
| Outbound | Postgres `department` | JDBC | Store the directory | `V23__departments.sql:1-16` |
| Outbound | Postgres `doctor.department_id` | DB foreign key, written by the doctors module | Block deleting a department row that a doctor still references | `V24__doctor_department.sql:1-2` |
| Not a caller | Wards, after `V26` | DB | Ward table no longer references `department` | `V26__ward_capacity.sql:1-25` |
| Not a caller | Employees | DB text column | `employee.department` is free text | `pharmacy_server_employees/.../V7__employees.sql:6` |

```mermaid
flowchart LR
  partner[partnerconsole]
  doctors[DoctorService]
  controller[DepartmentController]
  service[DepartmentService]
  rules[DepartmentRules]
  store[DepartmentStore]
  identity[identity Access and PharmacyStore]
  db[(Postgres department)]
  doctorRow[doctor.department_id]
  partner --> controller
  controller --> service
  service --> rules
  service --> identity
  service --> store
  doctors --> store
  store --> db
  doctorRow --> db
```

Inventory route appendix rows for departments match the four controller methods. No extra mapping was found.

## 3. What It Contains

| File | Purpose |
| --- | --- |
| `pom.xml` | Maven module. Depends on `pharmacy_server_shared` and `pharmacy_server_identity`, plus Spring Web, JDBC, and test. |
| `web/DepartmentController.java` | Four routes. Profile `local`, `prod`, `identity-it`. |
| `web/DepartmentService.java` | Authz, hospital check, uniqueness, parent cycle, transactional writes. Same profile. |
| `DepartmentRules.java` | Permission key constants and JSON preparation. No Spring. |
| `store/DepartmentStore.java` | JDBC reads and writes. Same profile. |
| `web/DepartmentViews.java` | JSON records for one department, a parent summary, and the list wrapper. |
| `db/migration/V23__departments.sql` | Creates `department`. |
| `src/test/.../DepartmentRulesTest.java` | Unit tests for rules and cycle detection. |

Full-process coverage lives outside the module: `pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/departments/DepartmentsFlowIT.java` and `DepartmentDatabase.java`.

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `DepartmentController` | Takes `Authentication`, calls one service method, returns `201` on create | `DepartmentController.java:17-48` |
| `DepartmentService` | Enforces hospital and permissions, prepares the body, locks the pharmacy, writes | `DepartmentService.java:34-96` |
| `DepartmentRules` | Trims and checks fields, builds `code_key`, walks parent chains for cycles | `DepartmentRules.java:29-125` |
| `DepartmentStore` | `SELECT … FOR UPDATE` on `pharmacy`, CRUD on `department` | `DepartmentStore.java:25-91` |

Configuration, environment variables, and feature flags read by this module: none. The profile annotation is the only switch. `local` and `prod` turn on the shared datasource and Flyway in the app module. This module does not read those files.

Scheduled jobs, listeners, and consumers: N/A, because this module has no `@Scheduled`, messaging listener, or application event.

## 4. Interfaces: Requests and Responses

Auth that applies to every route. The controller exists only when the identity security chain exists (`local`, `prod`, `identity-it`). That chain is stateless, CSRF is disabled, and `/pharmacy/departments` is not `permitAll`.

1. No `Authorization: Bearer` token, or a principal that is not an `AccountPrincipal`: detail `Sign in is required`, title `Unauthorized`, status `401`. The entry point and `Current.require` both use that detail. No departments test shows which layer writes the response. Confidence Medium on the layer, High on the detail text.
2. Bearer token that does not parse, a missing account, or a disabled account: `JwtFilter` returns `401` detail `Session was not accepted` and does not call the controller.
3. Staff of a restricted pharmacy: `401` detail `This pharmacy is restricted.`
4. Pharmacy account whose verification is not `approved`: `PharmacyGateFilter` returns `403` detail `Pharmacy is not approved`. Department paths are not on that filter's allow list.
5. Caller is not an approved pharmacy owner or staff member of the session pharmacy: `403` with the action detail (`Departments cannot be read`, `cannot be created`, or `cannot be updated`). An admin or customer token fails here, not with the hospital sentence.
6. Session pharmacy row missing: `404` title `Not found`, detail `Pharmacy was not found`.
7. `pharmacy.pharmacy_type` is not the exact string `hospital`: `403` detail `Departments are only available for a hospital`.
8. Staff without the permission named on that route: `403` with the action detail. `Access.pharmacy` returns true for every key when the role is `OWNER`, so an owner is not checked against the key list.

Permission check runs before field validation. A retail pharmacy with a bad body still gets the hospital `403`.

`ApiProblem` body, written by `ApiExceptionHandler`: ProblemDetail `title`, `status`, `detail` (the exception message), and property `requestId`. `ProblemDetail.forStatusAndDetail` sets `type` to `about:blank`. Filter responses from `ProblemResponses` are `application/problem+json` with `type`, `title`, `status`, `detail`, and `requestId`. `X-Request-Id` is echoed by `RequestIdFilter` when it matches `^[A-Za-z0-9._-]{1,64}$`; otherwise a new UUID is used.

Malformed JSON, a missing body, an unsupported media type, and a path `id` that is not a UUID are `ErrorResponse`. This module does not catch them. `ApiExceptionHandler` rethrows `ErrorResponse`. Problem details are enabled. No departments test asserts those bodies. Confidence Medium on the framework status (`400` for a bad body or bad UUID, `415` for an unsupported `Content-Type`).

There is no paging, query filter, client sort, idempotency key, rate limit, or `/api/v1` prefix. Extra JSON fields are ignored. The list order is fixed in SQL.

Successful department object:

| Field | JSON type | Notes |
| --- | --- | --- |
| `id` | string UUID | Server-generated |
| `name` | string | Trimmed |
| `code` | string | Trimmed, original case kept |
| `description` | string or null | |
| `isActive` | boolean | Java record field `active` |
| `displayOrder` | number | |
| `parent` | object or null | `id`, `name`, `code` only. No active flag |

List wrapper: `{ "departments": [ ... ] }`. One wrapper: `{ "department": { ... } }`.

### GET `/pharmacy/departments`

List this hospital's departments. Auth: common steps above, then `departments:read` or `doctors:create` or `doctors:update`. Owner passes without those keys.

Request: no path, query, or body. Header `Authorization: Bearer`. `X-Request-Id` optional.

Success: `200` and the list wrapper. Empty directory is `200` with `departments: []`. Confidence High from `list` returning `views` of the query result; the IT only covers a two-row list.

Errors: the common list, with action detail `Departments cannot be read`. No `404` for an empty list. No department-level `404`.

Paging: N/A, because the SQL returns every row for the pharmacy. Sort is `display_order`, then `lower(name)`, then `lower(code)`, then `id`. The IT sees `ECHO` (order 1) before `CARD` (order 2).

Example:

```http
GET /pharmacy/departments
Authorization: Bearer <access-token>
```

```json
{
  "departments": [
    {
      "id": "11111111-1111-1111-1111-111111111111",
      "name": "Echo",
      "code": "ECHO",
      "description": null,
      "isActive": true,
      "displayOrder": 1,
      "parent": {
        "id": "22222222-2222-2222-2222-222222222222",
        "name": "Cardiology",
        "code": "CARD"
      }
    }
  ]
}
```

### GET `/pharmacy/departments/{id}`

One department in this hospital. Auth: common steps, then `departments:read` only. `doctors:create` and `doctors:update` do not pass. Owner passes.

Request: path `id` must be a UUID. No query or body.

Success: `200` and the one wrapper. `parent` is loaded with a second `find` in the same pharmacy. If that parent row is absent, `parent` is null. The foreign key makes that absence unreachable for rows this API inserted. Confidence High on the null branch in code.

Errors: common errors with detail `Departments cannot be read`. Unknown id in this pharmacy: `404` detail `Department was not found`. Another hospital's id is the same `404`, because the query includes `pharmacy_id`.

Paging: N/A, because this returns one row.

Example: `GET /pharmacy/departments/22222222-2222-2222-2222-222222222222` returns `{ "department": { ... } }` with the same fields as a list element.

### POST `/pharmacy/departments`

Create a department. Auth: common steps, then `departments:create`. A staff member with only `departments:read`, or only `doctors:update`, receives `403` detail `Departments cannot be created`. The IT and `DoctorsFlowIT` both assert that detail.

Request: JSON object. No `consumes` attribute; the IT and Bruno send `Content-Type: application/json`.

| Field | Required | Constraints and default |
| --- | --- | --- |
| `name` | yes | Trimmed, length 1 to 100. Blank is `Department name is required`. Longer is `Department name is too long`. |
| `code` | yes | Trimmed, length 1 to 30. Blank is `Department code is required`. Longer is `Department code is too long`. |
| `description` | no | Missing, blank, or whitespace becomes null. Null stays null. Longer than 4000 after trim is `Description is too long`. |
| `isActive` | no | Boolean. Default `true`. Any other JSON type, including a string, is `Active flag is not recognised`. |
| `displayOrder` | no | Integer `>= 0` that fits in a Java `int`. Default `0`. Null, fraction, or negative is `Display order is invalid`. |
| `parentDepartmentId` | no | Missing means no parent. Null or blank clears. A UUID must already exist in this pharmacy. Unknown, other-pharmacy, or non-UUID is `Parent department was not found`. |

A null or non-object body (for example a JSON array) fails with `Department name is required` when it reaches the rules. A missing HTTP body is the framework error above.

Success: `201` and the one wrapper. `id` is `UUID.randomUUID()`. Repeating the same body is not idempotent: the second call conflicts on `code` or inserts another row if the code differs.

Errors besides the common set:

| Status | Detail | When |
| --- | --- | --- |
| 400 | field messages above | First failing check in order: name, code, description, active, order, parent format |
| 400 | `Parent department was not found` | Parent UUID is not in this pharmacy |
| 400 | `Department cycle is not allowed` | Parent chain reaches the new id, or the walk repeats an id. A client cannot know the new id in advance, so a self-parent on create is the "not found" branch |
| 404 | `Pharmacy was not found` | Pharmacy row disappeared between the hospital check and `SELECT … FOR UPDATE` |
| 409 | `Department code is already in use` | Same pharmacy already has this code, compared case-insensitively. This is checked before the parent exists |

Example request and `201` body:

```json
{
  "name": " Cardiology ",
  "code": " CARD ",
  "description": "  ",
  "displayOrder": 2,
  "isActive": false
}
```

Stored name is `Cardiology`, code is `CARD`, description is null, `isActive` is false, `displayOrder` is 2, `parent` is null. `code_key` stored is `card`.

### PATCH `/pharmacy/departments/{id}`

Replace the editable fields. Auth: common steps, then `departments:update`. Detail on denial: `Departments cannot be updated`.

Request: path UUID plus a JSON object. Omitted fields stay as stored. An empty object is a successful no-op and returns the current row.

| Field | When present |
| --- | --- |
| `name`, `code` | Same limits as create. Blank fails. JSON null is treated as omitted and kept, because `present` ignores null. |
| `description` | Null clears. Blank clears. Omit keeps. Over 4000 fails. |
| `parentDepartmentId` | Null or blank clears. Non-UUID or unknown id is `Parent department was not found`. |
| `isActive` | Must be boolean. JSON null fails with `Active flag is not recognised`. Omit keeps. |
| `displayOrder` | Same integer rule. JSON null fails with `Display order is invalid`. Omit keeps. |

Success: `200` and the one wrapper, re-read after the update.

Errors: common set with the update detail; `404` `Department was not found` when the id is not in this pharmacy (checked before field validation); the same `400` field messages; `409` when another row in the pharmacy has this code key (the current id is excluded, so keeping or only changing the case of the same code is allowed); `400` `Department cycle is not allowed` for a self-parent or a parent that is a descendant. The IT sets a child's parent to itself, gets that detail, and the following GET still shows the previous parent and code.

A JSON array, JSON string, or JSON null body does not fail validation. `prepareUpdate` returns the current values and the handler responds `200`. See GAP-DEPARTMENTS-001.

Paging: N/A, because this returns the single updated row.

Example: `PATCH /pharmacy/departments/{id}` with `{ "code": "ECHO-2" }` returns `200` and `department.code` `ECHO-2`. Other fields stay.

## 5. Business Rules and Validations

The same length limits are not repeated in the database. Uniqueness and non-negative display order are in both layers and agree for writes this API makes. The self-parent check is in both layers. Longer cycles are only in Java.

Class names in the table are the files in section 12. Department types live under `apps/pharmacy_server/pharmacy_server_departments/src/main/java/in/medmate/pharmacy_server/departments/`.

List permission is wider than get-one. Quote from `DepartmentService.requireListed`:

```java
private void requireListed(AccountPrincipal actor) {
    requireHospital(actor, "Departments cannot be read");
    if (allows(actor, DepartmentRules.READ)
            || allows(actor, DepartmentRules.DOCTORS_CREATE)
            || allows(actor, DepartmentRules.DOCTORS_UPDATE)) {
        return;
    }
    throw forbidden("Departments cannot be read");
}
```

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-DEPARTMENTS-001 | A usable session is an `AccountPrincipal`. Bad, unknown, or disabled tokens stop in `JwtFilter`. | authorization | `Current.java:12-16`; `JwtFilter.java:38-79` | `401` `Sign in is required` or `Session was not accepted` |
| BR-DEPARTMENTS-002 | Staff whose pharmacy owner is restricted cannot call the API. | authorization | `JwtFilter.java:75-78` | `401` `This pharmacy is restricted.` |
| BR-DEPARTMENTS-003 | A pharmacy that is not `approved` cannot call department routes. | authorization | `PharmacyGateFilter.java:27-34` | `403` `Pharmacy is not approved` |
| BR-DEPARTMENTS-004 | The caller must be an approved pharmacy owner or staff member, and the account pharmacy must be the target pharmacy. | authorization | `DepartmentService.java:157-166`; `Access.java:51-64` | `403` with the action detail |
| BR-DEPARTMENTS-005 | The pharmacy type must be exactly `hospital`. Known types elsewhere are `pharmacy` and `hospital`. | authorization | `DepartmentService.java:170-172`; `PharmacyRules.java:41` | `403` `Departments are only available for a hospital` |
| BR-DEPARTMENTS-006 | An owner is allowed every department key. Staff need the key on that route. | authorization | `Access.java:45-48` | Owner proceeds. Staff miss falls through to the route rule |
| BR-DEPARTMENTS-007 | List allows `departments:read`, `doctors:create`, or `doctors:update`. | authorization | `DepartmentService.java:140-147`; keys at `DepartmentRules.java:12-16` | `403` `Departments cannot be read` |
| BR-DEPARTMENTS-008 | Get one allows `departments:read` only. | authorization | `DepartmentService.java:39-41` | `403` `Departments cannot be read` |
| BR-DEPARTMENTS-009 | Create allows `departments:create`. | authorization | `DepartmentService.java:45-46` | `403` `Departments cannot be created` |
| BR-DEPARTMENTS-010 | Update allows `departments:update`. | authorization | `DepartmentService.java:65-66` | `403` `Departments cannot be updated` |
| BR-DEPARTMENTS-011 | Permission and hospital checks run before field checks. | authorization | `DepartmentService.java:45-49` and `65-71` | A forbidden caller does not receive a validation detail |
| BR-DEPARTMENTS-012 | Name is required, trimmed, at most 100 characters. | validation | `DepartmentRules.java:18`, `131-143` | `400` name required or too long |
| BR-DEPARTMENTS-013 | Code is required, trimmed, at most 30 characters. Stored case is preserved. | validation | `DepartmentRules.java:19`, `152-174` | `400` code required or too long |
| BR-DEPARTMENTS-014 | Description is optional, trimmed, at most 4000 characters. Blank becomes null. On update, null clears and omit keeps. | validation | `DepartmentRules.java:20`, `176-196` | `400` `Description is too long` |
| BR-DEPARTMENTS-015 | `isActive` must be a JSON boolean when sent. Create defaults to true. Update keeps the stored value when omitted. | validation / default | `DepartmentRules.java:198-213` | `400` `Active flag is not recognised` |
| BR-DEPARTMENTS-016 | `displayOrder` must be an int `>= 0`. Create defaults to 0. The table check matches. | validation / constraint | `DepartmentRules.java:215-234`; `V23__departments.sql:12` | `400` `Display order is invalid`. A bypass of the Java check would fail the SQL check |
| BR-DEPARTMENTS-017 | Parent is optional. It must be a department id in the same pharmacy. Null or blank means no parent. | validation | `DepartmentRules.java:236-253`; `DepartmentService.java:85-92` | `400` `Parent department was not found` |
| BR-DEPARTMENTS-018 | A department cannot be its own parent or sit under its own descendant. The table only rejects `parent = self`. | constraint | `DepartmentRules.java:112-125`; `DepartmentService.java:93-95`; `V23__departments.sql:13` | `400` `Department cycle is not allowed` |
| BR-DEPARTMENTS-019 | Code is unique per pharmacy, case-insensitively, via `code_key` (`trim` + lower case, root locale). The current row is excluded on update. | constraint | `DepartmentRules.java:108-110`; `DepartmentService.java:54-57`, `76-79`; `V23__departments.sql:11` | `409` `Department code is already in use` |
| BR-DEPARTMENTS-020 | On create and update, code uniqueness is checked before the parent exists. | validation | `DepartmentService.java:54-59`, `76-80` | A bad parent is not reported if the code is already taken |
| BR-DEPARTMENTS-021 | The server assigns the id. The body cannot set it. | default | `DepartmentService.java:58-60` | N/A, because there is no client id field |
| BR-DEPARTMENTS-022 | Every read and write is limited to `actor.pharmacyId()`. | authorization | `DepartmentStore.java:45-58`, `77-86` | Other pharmacies' rows are invisible (`404` on get and update) |
| BR-DEPARTMENTS-023 | The list is the full set, ordered by display order, name, code, then id. | constraint | `DepartmentStore.java:45-49` | No failure. Empty is an empty array |
| BR-DEPARTMENTS-024 | Create and update run in one transaction and lock the pharmacy row before the uniqueness and parent checks. | constraint | `DepartmentService.java:44`, `64`; `DepartmentStore.java:25-30`; `IdentityConfiguration.java:36` | Lock miss is `404` `Pharmacy was not found`. `ApiProblem` rolls the transaction back |
| BR-DEPARTMENTS-025 | An empty JSON object on update stores nothing new. | default | `DepartmentRules.java:68-71` | `200` with the current department |
| BR-DEPARTMENTS-026 | Turning `isActive` off does not delete the row and does not change parent links. Doctors may keep a link to that id. | state transition | `DepartmentStore.java:77-86`; `DoctorService.java:259-267` | `200`. A later new doctor link to that id fails in the doctors module |

`PharmacyPermissions` lists `departments:read`, `departments:create`, and `departments:update` (`PharmacyPermissions.java:54-56`). `Access.validKey` tests accept them. This module does not define a delete key.

## 6. Data Used and Produced

Reads:

| Source | Fields used | When |
| --- | --- | --- |
| Session `AccountPrincipal` | account type, disabled, pharmacy role, pharmacy id, verification, permissions | Every route |
| `pharmacy` | `id`, `pharmacy_type` via `PharmacyStore.findById` | Hospital check. `lockPharmacy` reads `id` with `FOR UPDATE` on write |
| `department` | `id`, `name`, `code`, `description`, `parent_department_id`, `is_active`, `display_order` | List, get, parent summary, cycle map |

Writes: `INSERT` on create and `UPDATE` of name, code, `code_key`, description, parent, `is_active`, and `display_order` on patch. No update of `pharmacy_id`. No `DELETE` in this module. A pharmacy delete removes its departments (`ON DELETE CASCADE`). Deleting a department row that is still a parent, or that `doctor.department_id` still references, is rejected by `ON DELETE RESTRICT`.

Table `department` (`V23__departments.sql:1-16`):

| Column | Type | Constraints |
| --- | --- | --- |
| `id` | UUID | Primary key. App-generated |
| `pharmacy_id` | UUID | Not null, references `pharmacy(id)` on delete cascade |
| `name`, `code`, `code_key` | TEXT | Not null. Unique `(pharmacy_id, code_key)`. No length check in SQL |
| `description` | TEXT | Nullable. No length check in SQL |
| `parent_department_id` | UUID | Nullable, references `department(id)` on delete restrict. Check: null or not equal to `id`. No same-pharmacy check |
| `is_active` | BOOLEAN | Not null |
| `display_order` | INTEGER | Not null, check `>= 0` |

Index `department_pharmacy_order` on `(pharmacy_id, display_order, lower(name), lower(code))`. The list also sorts by `id`, which is not in the index.

Transactions: `create` and `update` are `@Transactional`. List and get are not. The pharmacy row lock is held until the write commits, so two writers for one pharmacy cannot pass `codeTaken` together. The update method reads the current row before that lock. See GAP-DEPARTMENTS-002.

Events and messages: N/A, because this module publishes and consumes none.

Sensitive data: names, codes, and descriptions are hospital structure, not account secrets. The code does not treat them as PII and does not redact them. No credentials are stored here. Doctor and patient data are not in this table. `doctor.department_id` is only a foreign key in the doctors migration.

Lineage: JSON body → `DepartmentRules` trim, defaults, and `code_key` → `department` row → `DepartmentViews` with a parent summary of id, name, and code.

## 7. Logging, Monitoring and Error Handling

This module has no logger and no log call. The process pattern is `%5p [requestId=%X{requestId:-}]`. Profile `prod` switches the console to ECS JSON. `RequestIdFilter` puts `requestId` on the MDC and on the response header.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| none | No department event | This module | N/A | Create, update, deny, and `ApiProblem` responses are not logged |
| warn | `Rejected request` plus request id | `ApiExceptionHandler.java:26-27` | request id only | An `IllegalArgumentException`. This module catches bad UUIDs inside `DepartmentRules` and does not throw that type |
| error | `Unhandled error` plus request id, with the stack | `ApiExceptionHandler.java:39-40` | request id and exception | Any other exception that is not an `ErrorResponse`, including a database constraint failure |

Audit logging: absent. The table has no actor, timestamp, or change row.

Metrics and tracing: N/A, because this module adds none. Actuator exposure for the process is `health` and `info` only, and it is not a department route. Correlation is the request id described above.

Error handling: business failures are `ApiProblem` (a `RuntimeException`), so the write transaction rolls back. There is no `catch`, no retry, and no fallback store. `ApiExceptionHandler` does not log `ApiProblem`. Database constraint exceptions are not turned into `409` or `400`; they become `500` detail `Unexpected error`.

Sensitive data in logs: department bodies are not logged on the success or `ApiProblem` path. A `500` logs the exception, which can include SQL state from the driver. Severity Low. No tokens are written by this module.

## 8. Security Considerations

Authentication is the bearer JWT filter plus `Current.require`. Authorization is the pharmacy gate, then `Access` for membership, hospital type, and one permission key. The pharmacy id always comes from the principal, not from the body or the path. A foreign department id returns `404`.

The store does not check permissions. `DoctorService` is the other caller. It checks doctor permissions, then reads department rows itself. A `doctors:read` user therefore sees department id, name, code, and active flag on each doctor, but `GET /pharmacy/departments` still requires `departments:read` or a doctor write key. A doctor editor who may list departments receives the full record, including description and parent.

Queries use bound parameters, including the parent id cast from a string that was parsed as a UUID. This module does not concatenate request text into SQL. CSRF is disabled on the identity chain because the session is stateless and sent as a bearer token, not a cookie. This module reads no secrets. Local and prod datasource settings live in the app profile files and are not copied here.

Access-control notes that are gaps are in section 10. There is no rate limit on create.

## 9. Testing and Quality

| Test | What it covers |
| --- | --- |
| `DepartmentRulesTest.createRequiresANameAndCodeWithinTheColumnLimits` | Blank and over-long name and code, description over 4000, negative and fractional order, non-boolean active flag |
| `DepartmentRulesTest.aValidDepartmentTrimsTextAndDefaultsTheFlags` | Trim, blank description to null, default active true, order 0, no parent, `code_key` `card` |
| `DepartmentRulesTest.updateKeepsOmittedFieldsAndClearsANullParent` | Empty object keeps the row. Null description and null parent clear. Bad parent string fails |
| `DepartmentRulesTest.aParentThatIsSelfOrADescendantIsACycle` | Null parent, a legal ancestor, self, and a descendant |
| `DepartmentsFlowIT.hospitalDepartmentsKeepATreeAndStayHiddenFromRetail` | `201`, inactive parent, child parent code, list order, rename, case-insensitive `409`, self-parent `400` with no write, unknown parent `400`, `departments:read` can list and cannot create, retail `403` |
| `DoctorsFlowIT.aDoctorMayKeepOneActiveDepartment` | Create department, reject a new link to an inactive one, deactivate, keep the existing doctor link, `doctors:update` can list and cannot create |

`DepartmentDatabase` starts Postgres 16 in Testcontainers when Docker is available, otherwise it points the IT at a local database. Credentials from that helper are not copied here.

Untested paths: `GET /{id}` including `404` and the read permission; `PATCH` permission denial; `doctors:create` on list (only `doctors:update` is tested); descendant cycle over HTTP (unit-tested in memory only); missing or malformed JSON; non-object `PATCH`; pharmacy `404`; unauthenticated call; admin token; description cleared over HTTP.

No `@WebMvcTest` for `DepartmentController`. No `TODO`, `FIXME`, or `HACK`. `code()` calls `codeProblem` again while preparing a value. The parent error string is reused for a parse failure and a missing row.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-DEPARTMENTS-001 | validation | `PATCH` with JSON that is not an object (array, string, or null) skips validation and returns `200` with the stored row. `POST` of a non-object fails with `Department name is required`. | `DepartmentRules.java:68-71` versus `29-32` | Med | A client can believe a replace succeeded when nothing was checked. | Reject a non-object update body with `400`. |
| GAP-DEPARTMENTS-002 | data integrity | Update loads the current row, then locks the pharmacy. Two partial patches can each merge onto that snapshot. The later commit overwrites the earlier field changes. The lock does serialize the code and parent checks, which run after it. | `DepartmentService.java:67-81` | Med | Concurrent staff edits can drop a name, code, parent, or flag change. | Lock first, or re-read the row after `lockPharmacy`, before `prepareUpdate`. |
| GAP-DEPARTMENTS-003 | error handling | A parent value that is not a UUID and a parent id that is not in this pharmacy both return `Parent department was not found`. | `DepartmentRules.java:250-252`; `DepartmentService.java:90-91` | Low | Clients cannot tell a bad id from a real miss. | Use a distinct detail for a value that is not a UUID. |
| GAP-DEPARTMENTS-004 | rule inconsistency | Null clears description and parent. Null name and code are ignored. Null `isActive` and null `displayOrder` are `400`. | `DepartmentRules.java:176-196`, `198-205`, `215-223`, `255-257` | Low | The same JSON null means clear, keep, or error depending on the field. | Document the intended null behavior per field or make it one rule. |
| GAP-DEPARTMENTS-005 | data integrity | SQL does not enforce name, code, or description length, a same-pharmacy parent, or a cycle longer than self. The API does. | `V23__departments.sql:3-13`; `DepartmentRules.java:18-20`, `112-125`; `DepartmentService.java:85-94` | Low | A writer that bypasses `DepartmentService` can store a cross-pharmacy parent or a long cycle. Get-one would then show `parent: null` because the parent lookup is pharmacy-scoped. | Add a same-pharmacy parent check and length checks if another writer appears. |
| GAP-DEPARTMENTS-006 | contract mismatch | The collection says one Bruno request per operation. There is no request for `GET /pharmacy/departments/{id}`. Partner console does not call it either. | `DepartmentController.java:32-34`; `bruno/pharmacy-server/departments/` has list, create, and update only; `bruno/pharmacy-server/collection.bru:267` | Low | The get-one contract is easy to miss, and nothing in Bruno exercises `404`. | Add the GET request or drop the route if list is the only client. |
| GAP-DEPARTMENTS-007 | resilience | A unique or check violation that escapes the Java checks is not mapped to `409` or `400`. The general handler returns `500` `Unexpected error`. | `DepartmentService.java:199-200`; `ApiExceptionHandler.java:34-43` | Low | A race or a direct constraint failure looks like an outage. The pharmacy lock makes the code race unlikely. | Map `DataIntegrityViolationException` for this table to the same `409` or `400` details. |
| GAP-DEPARTMENTS-008 | validation | Name, code, and description are read with `asText()`. A JSON number or boolean becomes text instead of a type error. An object description becomes empty and is stored as null. | `DepartmentRules.java:176-185`, `259-263` | Low | A non-string payload is stored as a coerced string or a cleared description. | Require a string node for those fields. |
| GAP-DEPARTMENTS-009 | missing functionality | There is no delete route. A row is removed only when its pharmacy is deleted. `doctor.department_id` is `ON DELETE RESTRICT`, so a referenced row cannot be deleted in SQL until the doctor is unlinked. | `DepartmentController.java:27-47`; `V23__departments.sql:2`; `V24__doctor_department.sql:1-2` | Low | Staff cannot remove a department that was created in error if a doctor still points at it. `isActive` false is the only off switch, and doctors may keep that link. | Confirm whether delete is required. If it is, define the doctor unlink first. |
| GAP-DEPARTMENTS-010 | performance | List loads and returns every department for the pharmacy, and the cycle check builds an in-memory parent map of that full list. | `DepartmentStore.java:45-49`; `DepartmentService.java:85-89` | Low | A very large directory makes list and every write heavier. No hospital size is defined in code. | Add a cap only if a hospital can exceed what one response should hold. |
| GAP-DEPARTMENTS-011 | naming | `employee.department` is free text. It is not `department.id`. | `pharmacy_server_employees/src/main/resources/db/migration/V7__employees.sql:6` | Low | A report can join the wrong department concept. | Keep the names distinct in later schema work. |
| GAP-DEPARTMENTS-012 | contract mismatch | The server skill says not to add Spring Security or Flyway. This module ships `V23__departments.sql`, and its controller depends on `Authentication` on the profiles that register the identity security chain. | `.cursor/skills/medmate-server/SKILL.md:21`; `V23__departments.sql:1`; `DepartmentController.java:18-28`; `IdentityConfiguration.java:33-34` | Low | Readers of the skill will look for the wrong stack. The inventory already records this for the server. | Update the skill when the security and Flyway decision is accepted. |

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-DEPARTMENTS-001 | May an inactive department be a parent? The API allows it. Doctors refuse a new link to an inactive department and keep an existing one. |
| OQ-DEPARTMENTS-002 | Should `GET /pharmacy/departments/{id}` accept `doctors:create` and `doctors:update`, the way list does? Today those keys can list every department and cannot fetch one by id. |
| OQ-DEPARTMENTS-003 | Should a doctor editor's list be the full record, including description? The doctor payload only copies id, name, code, and `isActive`. |
| OQ-DEPARTMENTS-004 | Is delete required, or is `isActive` the permanent off switch? See GAP-DEPARTMENTS-009. |
| OQ-DEPARTMENTS-005 | Is an audit trail required for who created or changed a department? The table and logs do not record it. |
| OQ-DEPARTMENTS-006 | Should a platform admin manage hospital departments? A non-pharmacy principal is forbidden with the action detail. |
| OQ-DEPARTMENTS-007 | Who owns this module? Not found in code. |

## 12. Appendix

Glossary:

| Term | Meaning in this module |
| --- | --- |
| Department | One row in `department` for a hospital: name, code, optional description, optional parent, active flag, display order. |
| Code key | Trimmed code in root lower case. Uniqueness uses this, not the displayed case. |
| Hospital | `pharmacy.pharmacy_type` equal to `hospital`. `pharmacy` is the retail type and is rejected. |
| Parent | Another department in the same pharmacy. The API response nests id, name, and code. |
| Cycle | The parent chain reaches the department being saved, or repeats an id. |
| Owner | Pharmacy role that passes every permission key. |
| Staff | Pharmacy role that needs the named key in `permissions`. |

Files reviewed:

- `apps/pharmacy_server/pharmacy_server_departments/pom.xml`
- `apps/pharmacy_server/pharmacy_server_departments/src/main/java/in/medmate/pharmacy_server/departments/DepartmentRules.java`
- `apps/pharmacy_server/pharmacy_server_departments/src/main/java/in/medmate/pharmacy_server/departments/store/DepartmentStore.java`
- `apps/pharmacy_server/pharmacy_server_departments/src/main/java/in/medmate/pharmacy_server/departments/web/DepartmentController.java`
- `apps/pharmacy_server/pharmacy_server_departments/src/main/java/in/medmate/pharmacy_server/departments/web/DepartmentService.java`
- `apps/pharmacy_server/pharmacy_server_departments/src/main/java/in/medmate/pharmacy_server/departments/web/DepartmentViews.java`
- `apps/pharmacy_server/pharmacy_server_departments/src/main/resources/db/migration/V23__departments.sql`
- `apps/pharmacy_server/pharmacy_server_departments/src/test/java/in/medmate/pharmacy_server/departments/DepartmentRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/departments/DepartmentsFlowIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/departments/DepartmentDatabase.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/doctors/DoctorsFlowIT.java` (department portion, lines 125-189)
- `apps/pharmacy_server/pharmacy_server_doctors/pom.xml`
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/DoctorRules.java` (department id methods, lines 386-417)
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorController.java` (department id parameters)
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorService.java` (department lookup and link)
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorViews.java` (`DepartmentLink`)
- `apps/pharmacy_server/pharmacy_server_doctors/src/main/resources/db/migration/V24__doctor_department.sql`
- `apps/pharmacy_server/pharmacy_server_wards/src/main/resources/db/migration/V25__wards.sql`
- `apps/pharmacy_server/pharmacy_server_wards/src/main/resources/db/migration/V26__ward_capacity.sql`
- `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/store/WardStore.java` (insert column list, lines 110-125)
- `apps/pharmacy_server/pharmacy_server_employees/src/main/resources/db/migration/V7__employees.sql` (lines 1-15)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/PharmacyPermissions.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/store/PharmacyStore.java` (`findById`)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/pharmacy/PharmacyRules.java` (`PHARMACY_TYPES`)
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml` (problem details and log pattern)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml` and `application-prod.yml` (profile datasource and Flyway switches only; secret values not copied)
- `apps/pharmacy_server/pom.xml` (Java 21, Spring Boot 3.5.6)
- `apps/pharmacy_server/Dockerfile` (`SPRING_PROFILES_ACTIVE=prod`)
- `apps/pharmacy_server/Makefile` (`local` profile for `make run`)
- `bruno/pharmacy-server/departments/folder.bru`, `list-departments.bru`, `create-department.bru`, `update-department.bru`
- `bruno/pharmacy-server/collection.bru` (department id capture and the one-request-per-operation note)
- `apps/partnerconsole/src/features/departments/departments.api.ts`
- `apps/partnerconsole/src/features/departments/model.ts`
- `docs/modules/_module-inventory.md` (departments rows only)
- `docs/modules/_analyst-brief.md`
- `.cursor/skills/medmate-server/SKILL.md`

Skipped: `target/` and generated files. The rest of the doctors, wards, identity, and partner-console trees were not read line by line. `apps/admin` was searched for `departments` and had no matches.
