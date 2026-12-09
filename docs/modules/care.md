# Module: Care

## 1. Overview

Care is the customer medicine schedule. A signed-in customer keeps a family list, records medicines and dose times, marks each dose taken, skipped, or pending, and can turn a saved prescription line into a scheduled medicine. The screen that shows the week, today's progress, and a low-stock hint is the dosage board.

The module is `in.medmate:pharmacy_server_care` (Java 21, Spring Boot 3.5.6). `CareController` delegates to `CareService`. Rules that do not need Spring live in `CareRules`. Persistence is `JdbcClient` against the primary Postgres database, not JPA. Catalog lookups use `CatalogStore.findMany` on the separate medicine database. There is no Spring Modulith descriptor and no `package-info.java`. Beans are registered only when the process profile is `local`, `prod`, or `identity-it` and `medmate.catalog.url` is set. Confidence: High.

These saved prescriptions are not the prescriptions-module upload queue. Care reads and updates `customer_prescription` and `customer_prescription_line`. The upload queue is `PrescriptionController` on `/api/v1/customer/prescription-uploads` and `/api/v1/prescription-uploads`, stored in `prescription_upload` and `prescription_upload_line`. No care class references those tables or that controller. The only production Java that inserts `customer_prescription` is not in this repo: the insert used by tests is raw SQL in `CareIT`. Confidence: High.

No `CODEOWNERS` file exists. Git history for `apps/pharmacy_server/pharmacy_server_care` shows author Sanskar on 2026-11-28 and 2026-11-30. The latest commit on that path is `ba2f35b` (2026-11-30, "Refactor CareService for improved code clarity"). `V51__medicine_completed.sql` is in `793d3ca` the same day. That is commit history, not a named team owner. Confidence: High that the author string is Sanskar; Medium that this names an owner.

Maturity: two Surefire test classes in this module (rules, and a three-method MockMvc slice) and one Failsafe `CareIT` in `pharmacy_server_app`. A search of this module for `TODO`, `FIXME`, and `HACK` found none. The Bruno collection under `bruno/pharmacy-server/care/` covers 14 of the 15 routes and has no request for complete-medicine.

The server skill text says not to add Flyway. This module ships `V37__customer_care.sql` and `V51__medicine_completed.sql`. The code is what runs. Confidence: High.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound callers are HTTP clients. No other Java module imports `in.medmate.pharmacy_server.care`. `pharmacy_server_app` loads the controller by component scan and calls the routes from `CareIT`. There is no listener, scheduled job, or published event in this module.

Outbound calls stay in-process: identity for the current account and phone normalization, customer for the account-type check, catalog for product existence and the prescription-required flag, and JDBC for the primary database. Catalog reads go to the second database configured as `medmate.catalog.*`. Care does not call HTTP APIs, caches, or queues.

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Customer HTTP clients | HTTP `/api/v1/customer/family`, `/dosage`, `/medicines`, `/prescriptions` | Family, schedule, medicines, saved prescriptions | `CareController.java:30-111` |
| Inbound | `pharmacy_server_app` `CareIT` | HTTP against the full process on profile `identity-it` | End-to-end schedule, stock, complete, and schedule-from-prescription | `CareIT.java:75-279` |
| Inbound | Bruno collection `bruno/pharmacy-server/care/` | Manual HTTP | 14 requests; no complete-medicine file | file list under that folder |
| Outbound | `pharmacy_server_identity` | Function `Current.require`, `PhoneNumbers.normalize`; servlet filters | Session and Indian mobile normalization | `CareController.java:32`; `CareRules.java:217`; `JwtFilter.java:32-81` |
| Outbound | `pharmacy_server_customer` | Function `CustomerAccess.allowed` | Allow only an enabled customer account | `CareService.java:576-579`; `CustomerAccess.java:10-12` |
| Outbound | `pharmacy_server_catalog` | Function `CatalogStore.findMany` | Reject unknown product ids; set the `rx` flag from drug `prescriptionRequired` | `CareService.java:420-424`, `558-565` |
| Outbound | `pharmacy_server_shared` | `ApiProblem` thrown; `ApiExceptionHandler` writes `ProblemDetail` | Error body | `CareService.java:582-587`; `ApiExceptionHandler.java:17-22` |
| Outbound | Primary Postgres | JDBC `JdbcClient` | Family, medicines, doses, saved prescriptions | `CareStore.java:27-28`; `V37__customer_care.sql` |
| Outbound | Catalog Postgres | JDBC inside `JdbcCatalogStore.findMany` | Drug and FMCG lookup by product id | `JdbcCatalogStore.java:280-305`; `application-local.yml:27-29` |

```mermaid
flowchart LR
  client[Customer HTTP client]
  it[CareIT]
  jwt[JwtFilter and PharmacyGateFilter]
  controller[CareController]
  service[CareService]
  rules[CareRules]
  access[CustomerAccess]
  store[CareStore]
  catalog[CatalogStore.findMany]
  pg[(Primary Postgres)]
  med[(Catalog database)]
  client --> jwt
  it --> jwt
  jwt --> controller
  controller --> service
  service --> rules
  service --> access
  service --> store
  service --> catalog
  store --> pg
  catalog --> med
```

## 3. What It Contains

```text
apps/pharmacy_server/pharmacy_server_care/
  pom.xml
  src/main/java/in/medmate/pharmacy_server/care/CareRules.java
  src/main/java/in/medmate/pharmacy_server/care/store/CareStore.java
  src/main/java/in/medmate/pharmacy_server/care/web/CareController.java
  src/main/java/in/medmate/pharmacy_server/care/web/CareService.java
  src/main/java/in/medmate/pharmacy_server/care/web/CareViews.java
  src/main/resources/db/migration/V37__customer_care.sql
  src/main/resources/db/migration/V51__medicine_completed.sql
  src/test/java/in/medmate/pharmacy_server/care/CareRulesTest.java
  src/test/java/in/medmate/pharmacy_server/care/web/CareControllerTest.java
```

The full-process test is outside the module: `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/care/CareIT.java`.

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `CareController` | 15 HTTP handlers. Passes `Current.require(authentication)` and the JSON body or query into `CareService`. | `CareController.java:19-111` |
| `CareService` | Transactions, account check, catalog check, dose materialization, response assembly. | `CareService.java:29-588` |
| `CareRules` | Parsing, dose transitions, supply, board layout, weekday and slot rules. No Spring. | `CareRules.java:19-967` |
| `CareViews` | Response records. | `CareViews.java:10-99` |
| `CareStore` | JDBC for the six care tables. Profile `local`, `prod`, `identity-it` only. | `CareStore.java:21-23` |

Configuration this module reads: none. There is no `@Value`, `@ConfigurationProperties`, or `@Scheduled` in the care tree. The controller and service are conditional:

- `@Profile({"local", "prod", "identity-it"})`
- `@ConditionalOnProperty(prefix = "medmate.catalog", name = "url")`

`CareStore` has the profile annotation and not the catalog-url condition (`CareStore.java:21-22`, `CareController.java:20-21`). The `Clock` bean is created by identity on the same three profiles (`IdentityConfiguration.java:39-41`). Care then zones it to `Asia/Kolkata` (`CareService.java:34`, `568-573`).

Flyway on `local`, `prod`, and `identity-it` is enabled in the app YAML and loads `classpath:db/migration`, which includes this module's scripts. The default profile sets `spring.flyway.enabled: false` and excludes datasource auto-config, and the care controller is not registered on that profile. Secret values in those YAML files are not copied here. Env names the process uses for prod catalog and primary datasource: `MEDICINE_DATASOURCE_URL`, `MEDICINE_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` (`application-prod.yml:7-12`, `38-40`).

Scheduled jobs, listeners, and message consumers owned here: none. Not found in code.

## 4. Interfaces: Requests and Responses

Fifteen handlers, all on `CareController`. No other public type is called from outside the module.

### 4.0 Shared protocol

Auth, when the beans are registered (`local`, `prod`, `identity-it` and `medmate.catalog.url` set). Confidence: High.

| Situation | Status | Title | Detail | Where |
| --- | --- | --- | --- | --- |
| No `Authorization` bearer, or principal is not an `AccountPrincipal` if the controller is reached | 401 | Unauthorized | Sign in is required | `IdentityConfiguration.java:114-122`; `Current.java:12-16` |
| Bearer present but rejected, or the account is disabled | 401 | Unauthorized | Session was not accepted | `JwtFilter.java:44-52`, `65-72` |
| Pharmacy staff whose owner account is disabled | 401 | Unauthorized | This pharmacy is restricted. | `JwtFilter.java:75-77`; `BlockRules.java:60-61` |
| Pharmacy account whose verification is not `APPROVED` | 403 | Forbidden | Pharmacy is not approved | `PharmacyGateFilter.java:27-33` |
| Any authenticated non-customer (`ADMIN`, `PHARMACY`, `RIDER`, `STAFF`), including an approved pharmacy | 403 | Forbidden | This action is not allowed. | `CustomerAccess.java:10-12`; `CareService.java:576-579` |

A disabled customer fails in `JwtFilter` with 401 before `CustomerAccess` runs. `CustomerAccess` also rejects `disabled()`, so that check is a second gate. Confidence: High.

Care routes are not in the `permitAll` list (`IdentityConfiguration.java:97-113`) and are not in the pharmacy-gate allow list (`PharmacyGateFilter.java:36-63`). On any other profile the care controller is not a bean. `OpenSecurityConfig` permits every request only when the profile is not `local`, `prod`, or `identity-it` (`OpenSecurityConfig.java:12-20`), and it does not register these routes.

Headers the care methods read: none. The process `RequestIdFilter` copies `X-Request-Id` into the MDC and the response header when the value matches `^[A-Za-z0-9._-]{1,64}$`; otherwise it generates an id (`RequestIds.java:8-19`, `RequestIdFilter.java:24-26`). CORS is process-wide for `/**` (`ApiCorsConfiguration.java:16-30`), not a care rule.

Error JSON from `ApiProblem` and from the filters is a problem document: `type` `about:blank`, `title`, `status`, `detail`, and `requestId`. Filter writes use `application/problem+json` (`ProblemResponses.java:18-29`, `ApiExceptionHandler.java:17-22`). Care `ApiProblem`s are not logged. An unexpected exception becomes 500 title and detail `Unexpected error`, and the handler logs it (`ApiExceptionHandler.java:34-44`).

A path `{id}` that is not a UUID never enters the care method. `ApiExceptionHandler` rethrows `ErrorResponse` (`ApiExceptionHandler.java:35-37`). With `spring.mvc.problemdetails.enabled: true` (`application.yml:21-23`) Spring emits its own problem document. The exact detail string is not defined in this module.

JSON bodies are `JsonNode`. There is no Bean Validation annotation. A missing or unreadable body on a method that has `@RequestBody` is Spring's message-not-readable error, rethrown the same way. The exact detail string is not defined in this module. Parser messages below are what `CareRules` returns when a node does reach it.

No endpoint sets `Location`. No endpoint pages, sorts from the client, accepts an idempotency key, or applies a rate limit. Versioning is the `/api/v1` path only. Lists are ordered in SQL and returned in full. Confidence: High.

Success bodies are the Jackson records in `CareViews`. The controller does not set a content type; `@RestController` writes JSON. Null record fields are not annotated `@JsonInclude`, and this module does not change Jackson inclusion. Confidence: High that nulls are not stripped by care code.

### 4.1 GET `/api/v1/customer/family`

Auth: §4.0. No query, no body.

Success `200` `MemberList`:

| Field | Type | Meaning |
| --- | --- | --- |
| `today` | string | Kolkata date `yyyy-mm-dd` |
| `members` | array | Every family row for this account, self first, then `display_name`, then `id` |
| `members[].id` | UUID | |
| `members[].displayName` | string | |
| `members[].relation` | string | |
| `members[].ageYears` | integer or null | See BR-CARE-040 |
| `members[].birthday` | string or null | `yyyy-mm-dd` |
| `members[].conditions` | string array | Split on comma |
| `members[].allergies` | string array | Split on comma |
| `members[].mobile` | string or null | Stored value, not masked |
| `members[].consent` | boolean | |
| `members[].medicineCount` | integer | Active medicines for that member |
| `members[].dosesTakenToday` | integer | Today's doses with status `taken` |
| `members[].dosesToday` | integer | Today's doses of active medicines |

This call inserts the self member when missing and inserts any missing pending doses for the seven-day window (`CareService.java:46-54`, `428-445`). Counts use only medicines with `completed_at` null (`CareStore.java:140-141`, `CareService.java:254-277`).

Errors: §4.0 only, plus 500 on an unexpected database failure (for example a concurrent self insert that hits the unique index). No 400 from this method.

Paging: none.

Example:

```http
GET /api/v1/customer/family
Authorization: Bearer <customer access token>
```

```json
{
  "today": "2026-12-08",
  "members": [
    {
      "id": "00000000-0000-4000-8000-0000000000b1",
      "displayName": "Example Person",
      "relation": "self",
      "ageYears": null,
      "birthday": null,
      "conditions": [],
      "allergies": [],
      "mobile": null,
      "consent": true,
      "medicineCount": 1,
      "dosesTakenToday": 0,
      "dosesToday": 2
    }
  ]
}
```

### 4.2 POST `/api/v1/customer/family`

Auth: §4.0. `Content-Type: application/json`. Does not create the self row (`createMember` does not call `ensureSelf`).

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `displayName` | string | yes | Trimmed, 1–80 characters | |
| `relation` | string | yes | `mother`, `father`, `spouse`, `son`, `daughter`, `brother`, `sister`, `grandmother`, `grandfather`, `other`. `self` is rejected | |
| `ageYears` | integer | one of age or birthday | 0–120. Not together with `birthday` | null |
| `birthday` | string | one of age or birthday | `yyyy-mm-dd`. Not rejected when it is after today | null |
| `conditions` | string array | no | Each value in `diabetes`, `high_bp`, `thyroid`, `asthma`, `heart`, `cholesterol`, `arthritis`. Duplicates dropped | `[]` |
| `allergies` | string array | no | `penicillin`, `sulfa`, `aspirin`, `painkillers` | `[]` |
| `mobile` | string | no | Indian mobile; stored as `+91` plus 10 digits. Blank clears | null |
| `consent` | boolean | yes | Must be true | false if omitted |

Success `201` `MemberOne`: `{ "member": <Member> }` with `medicineCount`, `dosesTakenToday`, and `dosesToday` all `0` (`CareService.java:66`). That is accurate for a new member, who has no medicines yet.

Errors, all `400` title `Bad request` unless noted:

| Detail | Trigger |
| --- | --- |
| Family member details are required | Parser receives a null or non-object body. A missing HTTP body usually fails earlier as a framework read error |
| Choose a family relation | Relation missing, not text, or not in the family set, including `self` |
| Name is required | Missing, blank, or not text |
| Name must be 80 characters or fewer | Longer than 80 |
| Age must be between 0 and 120 | Not an integer, or outside 0–120 |
| Birthday is not valid | Not a `yyyy-mm-dd` string |
| Give an age or a birthday, not both | Both set |
| Age or birthday is required | Neither set |
| Choose a condition from the list | Not an array, or a value outside the set |
| Choose an allergy from the list | Same for allergies |
| Mobile number must be an Indian mobile | Present, not blank, and `PhoneNumbers.normalize` returns null. Non-text also fails this way |
| Add this person only with their permission | `consent` is not true |
| 404 Family member was not found | Not returned by create |
| §4.0 and 500 | Shared |

Paging: none.

Example request and `201` body use a fake person. The mobile is a reserved-looking test number, not a customer number.

```json
{
  "displayName": "Example Parent",
  "relation": "mother",
  "ageYears": 62,
  "conditions": ["diabetes"],
  "allergies": [],
  "mobile": "9000000001",
  "consent": true
}
```

```json
{
  "member": {
    "id": "00000000-0000-4000-8000-0000000000b2",
    "displayName": "Example Parent",
    "relation": "mother",
    "ageYears": 62,
    "birthday": null,
    "conditions": ["diabetes"],
    "allergies": [],
    "mobile": "+919000000001",
    "consent": true,
    "medicineCount": 0,
    "dosesTakenToday": 0,
    "dosesToday": 0
  }
}
```

### 4.3 GET `/api/v1/customer/family/{id}`

Auth: §4.0. Path `id`: UUID.

Success `200` `MemberOne`. The three counts are always `0`, `0`, `0`. This method does not load medicines or doses (`CareService.java:69-72`). It does not create the self member.

Errors: §4.0; `404` detail `Family member was not found` when the id is not on this account; framework `400` when `id` is not a UUID; `500` unexpected.

Paging: none.

```http
GET /api/v1/customer/family/00000000-0000-4000-8000-0000000000b2
```

The success shape matches §4.2 with the stored member and zero counts even when that member has medicines. Confidence: High.

### 4.4 PATCH `/api/v1/customer/family/{id}`

Auth: §4.0. Path `id`: UUID. JSON body. Omitted fields keep the stored value (`CareRules.parseMember` with `current`). `relation` of the self row must stay `self`. A non-self row cannot be changed to `self`. Any failed relation on update, including a typo, uses the detail `The account holder stays on the schedule` (`CareRules.java:172-174`, `765-782`).

`consent` for self is forced true even if the body sends false (`CareRules.java:222`). Sending `mobile` as `""` or `null` clears it. Sending `conditions` or `allergies` replaces the list; omitting them keeps the stored list.

Success `200` `MemberOne`. Counts are again `0`, `0`, `0` (`CareService.java:83-84`).

Errors: the same `400` details as §4.2, except create-only "Choose a family relation" is replaced by `The account holder stays on the schedule` when relation parsing fails, and `Family member details are required` is not used for an empty object (an empty object keeps current values). `404` `Family member was not found`. The `UPDATE` row count is not checked (`CareStore.java:117-137`). Framework body and UUID errors apply. §4.0 and 500.

Paging: none.

```json
{ "conditions": ["diabetes", "thyroid"] }
```

Response: the member object with the new conditions and zero counts.

### 4.5 GET `/api/v1/customer/dosage`

Auth: §4.0. Query parameters, both optional:

| Param | Type | Constraints | Default |
| --- | --- | --- | --- |
| `memberId` | string | UUID of a member on this account, or blank | all members (`null` in the response) |
| `date` | string | `yyyy-mm-dd`, from today through six days earlier, Kolkata | today |

This call creates the self member and materializes pending doses (`CareService.java:87-109`).

Success `200` `Board`:

| Field | Type | Meaning |
| --- | --- | --- |
| `date` | string | Selected day |
| `today` | string | Kolkata today |
| `memberId` | UUID or null | The filter, or null for all |
| `people` | array of `{id, name, relation}` | All members, not only the filter |
| `progress` | `{taken, total, percent, next}` | **Today**, not the selected day. `percent` is `taken * 100 / total`, or 0. `next` is `name · time label`, or null |
| `week` | 7 objects | Today-6 through today. `{date, weekday, day, complete, today, selected, percent}`. `weekday` is English `EEE`. `complete` is true only when that day has at least one dose and every dose is `taken` |
| `lowStock` | object or null | One medicine with supply of 7 days or fewer. `{medicineId, productId, title, detail}` |
| `groups` | array | **Selected** day's doses, slots `morning`, `afternoon`, `evening`, `night`. Empty slots omitted. `{slot, taken, total, doses[]}`. Dose: `{id, medicineId, name, detail, time, timeLabel, status, due}` |
| `medicines` | array | Active medicines for the filter, sorted by name. `{id, name, summary, stockLine, productId}` |
| `prescriptionId` | UUID or null | Latest saved prescription that still has an unscheduled line |

Slot bounds: 05:00 inclusive to 12:00 morning, 12:00 to 17:00 afternoon, 17:00 to 22:00 evening, otherwise night (`CareRules.java:396-407`). `due` is true only on today, only for a `pending` dose at or before now, and only for the earliest such dose (`CareRules.java:626-641`). `stockLine` appends ` · refill soon` when supply days are 7 or fewer (`CareRules.java:506-512`).

Errors:

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Date must be yyyy-mm-dd | `date` is not a calendar date |
| 400 | Choose a day from this week | Before today-6, or after today |
| 400 | Choose who this schedule is for | `memberId` is not a UUID |
| 404 | Family member was not found | UUID is not this account's member |
| §4.0, 500 | | |

Paging: none. The week is fixed at 7 days.

```http
GET /api/v1/customer/dosage?date=2026-12-08
```

```json
{
  "date": "2026-12-08",
  "today": "2026-12-08",
  "memberId": null,
  "people": [
    { "id": "00000000-0000-4000-8000-0000000000b1", "name": "Example Person", "relation": "self" }
  ],
  "progress": { "taken": 0, "total": 1, "percent": 0, "next": "Example Tablet 5 mg · 8:00 pm" },
  "week": [
    { "date": "2026-12-08", "weekday": "Tue", "day": 8, "complete": false, "today": true, "selected": true, "percent": 0 }
  ],
  "lowStock": {
    "medicineId": "00000000-0000-4000-8000-0000000000c1",
    "productId": "EX-TAB-5",
    "title": "Example Tablet 5 mg · 4 left",
    "detail": "About 4 days of supply"
  },
  "groups": [
    {
      "slot": "evening",
      "taken": 0,
      "total": 1,
      "doses": [
        {
          "id": "00000000-0000-4000-8000-0000000000d1",
          "medicineId": "00000000-0000-4000-8000-0000000000c1",
          "name": "Example Tablet 5 mg",
          "detail": "1 tablet · after food",
          "time": "20:00",
          "timeLabel": "8:00 pm",
          "status": "pending",
          "due": false
        }
      ]
    }
  ],
  "medicines": [
    {
      "id": "00000000-0000-4000-8000-0000000000c1",
      "name": "Example Tablet 5 mg",
      "summary": "1 tablet · 8:00 pm · Every day",
      "stockLine": "4 left · about 4 days · refill soon",
      "productId": "EX-TAB-5"
    }
  ],
  "prescriptionId": null
}
```

A real `week` has seven days, from today-6 through today. The sample shows one of them. `due` is false here because 20:00 is still after a mid-afternoon "now"; the server sets it from the Kolkata clock, not from this example. Confidence: High on the field names. 8 December 2026 is a Tuesday because 30 November 2026 is a Monday (`CareRulesTest.java:105` treats `2026-11-30` as weekday bit 0).

### 4.6 POST `/api/v1/customer/dosage/doses/{id}/taken`

### 4.7 POST `/api/v1/customer/dosage/doses/{id}/skipped`

### 4.8 POST `/api/v1/customer/dosage/doses/{id}/pending`

Auth: §4.0. Path `id`: UUID of a `customer_dose` row on this account. No `@RequestBody`. A JSON body is ignored. These methods do not create the self member and do not check that the dose time has arrived or that the medicine is still active.

Success `200`:

```json
{ "dose": { "id": "00000000-0000-4000-8000-0000000000d1", "status": "taken" } }
```

`status` is the new status. `acted_at` is set to the current instant for `taken` and `skipped`, and set to null for `pending` (`CareService.java:120-121`). Stock changes by `units_per_dose` (see BR-CARE-023). The floor is 0.

```380:389:apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/CareRules.java
    public static Transition transition(String current, String action, BigDecimal units) {
        if ("pending".equals(current) && "taken".equals(action)) {
            return new Transition("taken", units.negate());
        }
        if ("pending".equals(current) && "skipped".equals(action)) {
            return new Transition("skipped", BigDecimal.ZERO);
        }
        if ("taken".equals(current) && "pending".equals(action)) {
            return new Transition("pending", units);
        }
```

`skipped` back to `pending` adds zero stock. Any other pair, including `taken` to `skipped` and repeating the same status, returns null.

Errors: `404` `Dose was not found`; `400` `This dose cannot be changed`; framework `400` for a bad UUID; §4.0; `500`. The `UPDATE` does not require the previous status (`CareStore.java:334-345`), so two overlapping taken calls can both deduct stock (GAP-CARE-002).

Paging: none.

### 4.9 POST `/api/v1/customer/medicines`

Auth: §4.0. JSON body. Creates the self member first.

| Field | Type | Required on create | Constraints | Default |
| --- | --- | --- | --- | --- |
| `memberId` | UUID string | yes | Must already belong to this account | |
| `productId` | string | no | Blank becomes null and skips the catalog. Non-blank must be a drug or FMCG id. Non-text fails as unknown catalogue medicine | null |
| `name` | string | yes | Trimmed, 1–120 | |
| `doseAmount` | number or numeric string | yes | Greater than 0, at most 1000, at most 2 decimal places after trailing zeros are stripped | |
| `doseUnit` | string | yes | `tablet`, `capsule`, `ml` | |
| `food` | string | yes | `before`, `after`, `any` | |
| `weekdays` | string | yes | Seven `0`/`1` characters, Monday first, not `0000000` | |
| `startsOn` | string | yes | `yyyy-mm-dd` | |
| `endsOn` | string | no | `yyyy-mm-dd`, not before `startsOn` | null |
| `stockUnits` | number or numeric string | yes | 0 through 1000, same scale rule. The failure text is always `Stock cannot be negative`, including when the value is missing or above 1000 | |
| `reminders` | boolean | no | | true |
| `note` | string | no | Trimmed, at most 120. Blank becomes null | null |
| `times` | string array | yes | 1 to 6 distinct `HH:mm` values. `8:00` is rejected because the hour must be two digits. Duplicates collapse | |

There is no request field for units per dose. The store writes `units_per_dose` as `dose_amount` (`CareStore.java:199`).

Success `201` `MedicineOne`. `supplyDays` is computed (BR-CARE-028). `times` are `HH:mm`. `completedAt` is not in the JSON.

Errors (`400` unless noted): `Medicine details are required`; `Choose who this medicine is for`; `Medicine was not found in the catalogue`; `Medicine name is required`; `Medicine name must be 120 characters or fewer`; `Choose a dose` (amount or unit); `Choose when the dose is taken`; `Choose at least one day`; `Start date is required`; `Start date is not valid`; `End date is not valid`; `End date is before the start`; `Stock cannot be negative`; `Note must be 120 characters or fewer`; `Add a time`; `A medicine can have at most 6 times`; `404` `Family member was not found`; framework body and `500`; §4.0.

Paging: none.

```json
{
  "memberId": "00000000-0000-4000-8000-0000000000b1",
  "productId": "EX-TAB-5",
  "name": "Example Tablet 5 mg",
  "doseAmount": 1,
  "doseUnit": "tablet",
  "food": "after",
  "weekdays": "1111111",
  "startsOn": "2026-12-08",
  "stockUnits": 10,
  "reminders": true,
  "times": ["08:00", "20:00"]
}
```

`201` includes `supplyDays` 5 for 10 units, one unit per dose, every day, two times (`10 * 7 / 14`). `CareIT` asserts that arithmetic (`CareIT.java:132`). `unitsPerDose` in the body equals the stored dose amount.

### 4.10 GET `/api/v1/customer/medicines/{id}`

Auth: §4.0. Path `id`: UUID. Read-only transaction. Returns the row even when `completed_at` is set (`CareStore.java:167-172`). Does not create the self member.

Success `200` `MedicineOne` with the same medicine fields as create, plus `supplyDays`. `completedAt` is not returned.

Errors: `404` `Medicine was not found`; framework UUID `400`; §4.0; `500`.

Paging: none.

There is no list-medicines route. Active medicines appear on the dosage board. Not found in code: `GET /api/v1/customer/medicines`.

### 4.11 PATCH `/api/v1/customer/medicines/{id}`

Auth: §4.0. Path `id`: UUID. JSON body. Omitted fields keep the stored medicine, including times. Same field rules as create. `memberId` and `productId`, when present, are checked again.

If `completed_at` is already set, the method returns `400` `This medicine course is already complete` before parsing (`CareService.java:156-158`).

On success `200`, times are deleted and reinserted, and pending doses on or after today are deleted (`CareService.java:167-169`). Taken and skipped rows stay. Dose rows are not moved when `memberId` changes. New pending doses appear on the next family or dosage read.

Errors: create's `400` details, `404` `Medicine was not found`, `404` `Family member was not found`, `400` already complete, framework errors, §4.0, `500`.

Paging: none.

### 4.12 POST `/api/v1/customer/medicines/{id}/complete`

Auth: §4.0. Path `id`: UUID. No request body.

Success `200` `MedicineOne`. The store sets `completed_at`, `reminders` false, and `ends_on` from `CareRules.completeEndsOn` (`CareStore.java:153-158`, `CareRules.java:438-447`):

- If `ends_on` is already on or before today, keep it.
- If `starts_on` is after today, set `ends_on` to `starts_on`.
- Otherwise set `ends_on` to today.

Pending doses on or after today are deleted. The response still has no `completedAt`. A second call is `400` `This medicine course is already complete`. The conditional update also returns that detail when the row was completed between the read and the write (`CareService.java:178-185`).

Errors: `404` `Medicine was not found`; `400` already complete; framework UUID `400`; §4.0; `500`.

Paging: none. Bruno has no request for this path.

```http
POST /api/v1/customer/medicines/00000000-0000-4000-8000-0000000000c1/complete
```

```json
{
  "medicine": {
    "id": "00000000-0000-4000-8000-0000000000c1",
    "memberId": "00000000-0000-4000-8000-0000000000b1",
    "productId": "EX-TAB-5",
    "name": "Example Tablet 5 mg",
    "doseAmount": 1,
    "doseUnit": "tablet",
    "food": "after",
    "weekdays": "1111111",
    "startsOn": "2026-12-08",
    "endsOn": "2026-12-08",
    "stockUnits": 9,
    "unitsPerDose": 1,
    "reminders": false,
    "note": null,
    "times": ["08:00", "20:00"],
    "supplyDays": 4
  }
}
```

### 4.13 GET `/api/v1/customer/prescriptions`

Auth: §4.0. No query. Read-only. Does not create rows and does not create the self member.

Success `200`:

```json
{
  "prescriptions": [
    {
      "id": "00000000-0000-4000-8000-0000000000e1",
      "source": "Example Clinic",
      "issuedOn": "2026-12-01",
      "open": true
    }
  ]
}
```

`open` is true when any line has `scheduled` false (`CareStore.java:348-357`). Order is `issued_on` descending, then `created_at` descending, then `id`. An account with no rows gets `{ "prescriptions": [] }`.

Errors: §4.0 and `500` only.

Paging: none. All rows are returned.

How a row is created: not by this module. See §6.

### 4.14 GET `/api/v1/customer/prescriptions/{id}`

Auth: §4.0. Path `id`: UUID. Read-only.

Success `200`:

| Field | Type | Meaning |
| --- | --- | --- |
| `prescription.id` | UUID | |
| `prescription.source` | string | Stored text, 1–80 in the database |
| `prescription.issuedOn` | string | |
| `prescription.lines` | array | Ordered by name, then id |
| `lines[].id` | UUID | |
| `lines[].productId` | string or null | |
| `lines[].name` | string | |
| `lines[].doseLabel` | string | Stored label, not parsed |
| `lines[].scheduled` | boolean | |
| `lines[].rx` | boolean | True only when `productId` is a catalog **drug** and `prescriptionRequired` is true. FMCG, a null product, and an id the catalog does not return are false. A missing catalog id does not fail this read |

`open` is not on this object. The list endpoint has it. Confidence: High (`CareViews.java:88-97`).

Errors: `404` `Prescription was not found`; framework UUID `400`; §4.0; `500` if the catalog lookup throws.

Paging: none.

```json
{
  "prescription": {
    "id": "00000000-0000-4000-8000-0000000000e1",
    "source": "Example Clinic",
    "issuedOn": "2026-12-01",
    "lines": [
      {
        "id": "00000000-0000-4000-8000-0000000000e2",
        "productId": "EX-TAB-5",
        "name": "Example Tablet 5 mg",
        "doseLabel": "1 tablet",
        "scheduled": false,
        "rx": true
      }
    ]
  }
}
```

### 4.15 POST `/api/v1/customer/prescriptions/{id}/schedules`

Auth: §4.0. Path `id`: UUID of a saved prescription on this account. JSON body. Creates the self member. Does not insert dose rows.

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `memberId` | UUID string | yes | Must be this account's member |
| `lines` | array | yes, at least one | |
| `lines[].lineId` | UUID string | yes | Must be a line of **this** prescription. Another id returns `404` `Prescription was not found` |
| `lines[].doseAmount` | number | yes | Same dose rules as a medicine |
| `lines[].doseUnit` | string | yes | `tablet`, `capsule`, `ml` |
| `lines[].food` | string | yes | `before`, `after`, `any` |
| `lines[].weekdays` | string | yes | Seven-bit mask, not all zeros |
| `lines[].days` | integer | yes | 1–365 |
| `lines[].stockUnits` | number | yes | 0–1000 |
| `lines[].times` | string array | yes | 1–6 `HH:mm` values |

The new medicine copies `productId` and `name` from the line, not from the body. `startsOn` is today. `endsOn` is today plus `days` minus 1. `reminders` is true. `note` is null. `prescription_line_id` is the line id. The line's `scheduled` flag is set true (`CareService.java:222-250`). If any line is already scheduled, the method throws `400` `This medicine is already on a schedule` and the transaction rolls back the lines already inserted in that request. A second request for the same line fails the same way (`CareIT.java:253-279`).

Success `200`: `{ "scheduled": <number of lines written> }`.

Errors (`400` unless noted): `Choose at least one medicine` (body, lines, or line id); `Choose who these medicines are for`; `Choose a dose`; `Choose when the dose is taken`; `Choose at least one day`; `Stock cannot be negative`; `Add a time`; `A medicine can have at most 6 times`; `Days must be between 1 and 365`; `This medicine is already on a schedule`; `Medicine was not found in the catalogue` when the line's product id is non-blank and missing; `404` `Prescription was not found`; `404` `Family member was not found`; framework errors; §4.0; `500`.

Paging: none. No idempotency key. The `scheduled` flag is not updated with `WHERE scheduled = FALSE`, and `customer_medicine.prescription_line_id` is not unique (GAP-CARE-003).

```json
{
  "memberId": "00000000-0000-4000-8000-0000000000b1",
  "lines": [
    {
      "lineId": "00000000-0000-4000-8000-0000000000e2",
      "doseAmount": 1,
      "doseUnit": "tablet",
      "food": "after",
      "weekdays": "1111111",
      "days": 5,
      "stockUnits": 5,
      "times": ["08:00"]
    }
  ]
}
```

```json
{ "scheduled": 1 }
```

## 5. Business Rules and Validations

The same checks exist in `CareRules` and again as Postgres `CHECK` constraints in `V37__customer_care.sql` for relation, name length, age, one of age or birthday, mobile pattern, consent, dose unit, food, weekday mask, date span, positive dose, non-negative stock, note length, and dose status. They match for the values the parser allows. They do not match for conditions and allergies: the parser has a closed set, and the database stores any text. Future birthdays pass the parser and the database. Confidence: High.

| ID | Rule | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-CARE-001 | Only an enabled `CUSTOMER` account may use these routes | authorization | `CustomerAccess.java:10-12`; `CareService.java:576-579` | 403 `This action is not allowed.` |
| BR-CARE-002 | On `local`, `prod`, and `identity-it`, missing or rejected sessions never reach a successful care call | authorization | `IdentityConfiguration.java:97-122`; `JwtFilter.java:38-77`; `Current.java:12-16` | 401 as in §4.0 |
| BR-CARE-003 | A pharmacy that is not approved is stopped before the customer check | authorization | `PharmacyGateFilter.java:27-33` | 403 `Pharmacy is not approved` |
| BR-CARE-004 | The HTTP API exists only on those three profiles when `medmate.catalog.url` is set | constraint | `CareController.java:20-21`; `CareService.java:30-31` | Routes are not registered |
| BR-CARE-005 | Family list, dosage, medicine create, and schedule insert a self member when none exists | default | `CareService.java:428-433` | Unique index can fail the request with 500 |
| BR-CARE-006 | Self uses the account display name, trimmed, blank becomes `You`, cut at 80 characters, relation `self`, consent true, no age, birthday, or mobile | default | `CareRules.java:149-162` | None |
| BR-CARE-007 | At most one `self` row per account | constraint | `V37__customer_care.sql:26-27` | Unique violation |
| BR-CARE-008 | New members must use a family relation, never `self`. Updates cannot move self off `self` or anyone else onto `self` | validation | `CareRules.java:765-782` | 400 `Choose a family relation` on create; 400 `The account holder stays on the schedule` on update |
| BR-CARE-009 | Display name is required, trimmed, 1–80 characters | validation | `CareRules.java:176-182`; `V37__customer_care.sql:17` | 400 |
| BR-CARE-010 | Age, when set, is an integer from 0 through 120 | validation | `CareRules.java:183-198`; `V37__customer_care.sql:18` | 400 `Age must be between 0 and 120` |
| BR-CARE-011 | Birthday, when set, must parse as `yyyy-mm-dd` | validation | `CareRules.java:823-838` | 400 `Birthday is not valid` |
| BR-CARE-012 | Age and birthday are mutually exclusive. A non-self member needs one. Self may have neither | validation | `CareRules.java:191-196`; `V37__customer_care.sql:19-21` | 400 |
| BR-CARE-013 | Conditions are the seven codes in `CareRules`, de-duplicated, stored comma-separated | validation | `CareRules.java:54-55`, `200-204`, `528-536` | 400 `Choose a condition from the list` |
| BR-CARE-014 | Allergies are `penicillin`, `sulfa`, `aspirin`, `painkillers` | validation | `CareRules.java:56`, `205-208` | 400 `Choose an allergy from the list` |
| BR-CARE-015 | Mobile is optional. A value must normalize to `+91` and ten digits starting 6–9. Blank clears it | validation | `CareRules.java:209-221`; `PhoneNumbers.java:12-23`; `V37__customer_care.sql:22` | 400 `Mobile number must be an Indian mobile` |
| BR-CARE-016 | Non-self requires `consent` true. Self consent is stored true | validation | `CareRules.java:222-225`; `V37__customer_care.sql:23` | 400 `Add this person only with their permission` |
| BR-CARE-017 | Rows are selected and updated with the caller account id. Another customer's id is not found | authorization | `CareStore` `WHERE account_id = :account` on member, medicine, dose, and prescription | 404, not 403 |
| BR-CARE-018 | "Today" and "now" use `Asia/Kolkata` | default | `CareService.java:34`, `568-573` | None |
| BR-CARE-019 | Dosage `date` is blank for today, or a day from today back through six days | validation | `CareRules.java:457-476` | 400 |
| BR-CARE-020 | Dosage `memberId` blank means all members. Otherwise it is a UUID of this account's member | validation | `CareService.java:536-547` | 400 or 404 |
| BR-CARE-021 | Family list and dosage insert a `pending` dose for each active medicine, each day in the seven-day window, and each stored time, when that day is inside the course and the weekday bit is on. Conflict on `(medicine_id, scheduled_on, scheduled_at)` does nothing | state transition | `CareService.java:435-445`; `CareRules.java:428-436`, `449-454`; `CareStore.java:287-301` | Existing dose kept |
| BR-CARE-022 | Weekday masks are seven bits, Monday in the first character, not all zeros | validation | `CareRules.java:896-907`; `V37__customer_care.sql:79` | 400 `Choose at least one day` |
| BR-CARE-023 | `pending`→`taken` subtracts `units_per_dose`. `pending`→`skipped` changes no stock. `taken`→`pending` adds `units_per_dose`. `skipped`→`pending` changes no stock. Every other pair is rejected | state transition | `CareRules.java:380-393`; `CareService.java:116-124` | 400 `This dose cannot be changed` |
| BR-CARE-024 | Stock is clamped at zero | calculation | `CareStore.java:266` | Stored as 0 |
| BR-CARE-025 | Medicine name, dose, unit, food, dates, stock, note, and 1–6 times follow §4.9 | validation | `CareRules.java:229-308`; medicine `CHECK`s in `V37__customer_care.sql:76-83` | 400 |
| BR-CARE-026 | A non-blank `productId` must be returned by the catalog as a drug or an FMCG item. Blank skips the check | validation | `CareService.java:558-565`; `JdbcCatalogStore.java:292-296` | 400 `Medicine was not found in the catalogue` |
| BR-CARE-027 | Every insert and update sets `units_per_dose` equal to `dose_amount` | default | `CareStore.java:199`, `221` | None |
| BR-CARE-028 | Supply days are `floor(stock / units_per_dose) * 7 / (count of weekday bits * times per day)`. A zero divisor yields 0 | calculation | `CareRules.java:410-426` | Returned as 0 |
| BR-CARE-029 | The low-stock card is the active medicine with supply days of 7 or fewer, choosing fewer days, then less stock, then name | calculation | `CareRules.java:21`, `669-689` | Field null when none qualify |
| BR-CARE-030 | Doses on the selected day are grouped into the four slots. Empty slots are left out. Labels use `½` for exactly 0.5, pluralize `tablet` and `capsule` above 1, and do not pluralize `ml` | calculation | `CareRules.java:396-408`, `493-521`, `557-587` | None |
| BR-CARE-031 | Headline progress and `next` use today. Groups use the selected date. Percent is integer division. A week day is complete only when it has doses and all of them are `taken`. Skipped does not count as taken | calculation | `CareRules.java:542-609`, `724-737` | None |
| BR-CARE-032 | `due` is the earliest pending dose at or before now, and only when the selected day is today | calculation | `CareRules.java:626-641` | false otherwise |
| BR-CARE-033 | A course with `completed_at` set cannot be patched or completed again. Complete stamps `completed_at`, sets reminders false, sets `ends_on` as in §4.12, and deletes pending doses from today forward. Active lists hide it. Get-by-id still returns it | state transition | `CareService.java:156-188`; `CareStore.java:141`, `153-164`, `276-284`; `CareRules.java:438-447` | 400 `This medicine course is already complete` |
| BR-CARE-034 | Updating an active medicine replaces all times and deletes pending doses on or after today. Taken and skipped rows remain | state transition | `CareService.java:167-169`; `CareStore.java:236-245`, `276-284` | None |
| BR-CARE-035 | Omitted `reminders` on create defaults to true. Schedule forces reminders true and note null | default | `CareRules.java:289`; `CareService.java:242` | None |
| BR-CARE-036 | A saved prescription is `open` while any line is not scheduled. The dosage board's `prescriptionId` is the latest open one | calculation | `CareStore.java:348-394` | null when none |
| BR-CARE-037 | Line `rx` is true only for a catalog drug whose `prescriptionRequired` is true | calculation | `CareService.java:396-425` | false for FMCG, null product, or unknown id |
| BR-CARE-038 | Schedule needs a member and at least one line. Days are 1–365. The course starts today and ends today plus days minus one. An already scheduled line is rejected. One database transaction covers the whole request | validation, state transition | `CareRules.java:311-377`; `CareService.java:209-251` | 400 or 404; rollback of that request |
| BR-CARE-039 | The family list counts active medicines and today's doses. Get and patch of one member return those three counts as 0 | calculation | `CareService.java:69-72`, `83-84`, `254-277` | Zeros on the single-member responses |
| BR-CARE-040 | Displayed age is the stored `age_years` when set, otherwise completed years from the birthday. A future birthday or a missing birthday yields null | calculation | `CareRules.java:616-623`; `CareService.java:281-287` | `ageYears` null |
| BR-CARE-041 | No care route accepts page, size, sort, or an idempotency key | constraint | `CareController.java:30-111` | Not found in code |

`BR-CARE-008` is enforced only in the parser on update. The database still allows any listed relation, so a direct SQL update could set a second `self` only if it also cleared the first; the partial unique index blocks two self rows. Confidence: High.

Dose status is also a database check: `pending`, `taken`, `skipped` (`V37__customer_care.sql:104`). The service never writes another value.

## 6. Data Used and Produced

### Reads

| Source | Fields used | When |
| --- | --- | --- |
| `customer_family_member` | id, display name, relation, age, birthday, conditions, allergies, mobile, consent | Family, dosage people, member checks |
| `customer_medicine` | identity, member, product, name, dose, food, weekdays, dates, stock, units per dose, reminders, note, `completed_at` | Board, medicine get, dose stock, complete |
| `customer_medicine_time` | `local_time` per medicine | Board and medicine responses |
| `customer_dose` | id, medicine, member, day, time, status | Board and dose actions. `acted_at` is written and not returned |
| `customer_prescription` | id, source, issued date, created time | List, detail, latest open id |
| `customer_prescription_line` | id, product, name, dose label, scheduled | Detail and schedule |
| Catalog `findMany` | Whether the id is missing; drug `prescriptionRequired` | Create, update, schedule, and prescription detail |
| `AccountPrincipal` | id, account type, disabled, display name | Auth and the self row's name |
| Clock | Instant, zoned to Kolkata | Today, acted_at, created_at |

Care does not read `customer_privacy`, including the `health` flag (`ProfileStore.java:101-112`). Not found in the care tree.

### Writes

| Action | Tables | Condition |
| --- | --- | --- |
| Insert self member | `customer_family_member` | No `relation = self` yet, on list, dosage, medicine create, or schedule |
| Insert member | `customer_family_member` | POST family passes the parser |
| Update member | `customer_family_member` | PATCH family. Row count ignored |
| Insert medicine | `customer_medicine`, `customer_medicine_time` | POST medicine, or one row per scheduled line |
| Update medicine | both | PATCH medicine. Times replaced |
| Complete | `customer_medicine`, delete pending `customer_dose` | POST complete, and only if `completed_at` is null |
| Add stock | `customer_medicine.stock_units` | Dose transition whose delta is not zero |
| Insert dose | `customer_dose` | Window materialization. `ON CONFLICT DO NOTHING` |
| Update dose | `customer_dose.status`, `acted_at` | taken, skipped, pending |
| Delete pending doses | `customer_dose` | PATCH medicine or complete, `status = pending` and `scheduled_on >= today` |
| Mark line | `customer_prescription_line.scheduled` | Schedule success for that line |

No care method inserts `customer_prescription` or `customer_prescription_line`. `CareIT.prescribe` does, with raw SQL (`CareIT.java:282-297`). A repo search for `INSERT INTO customer_prescription` found that test and no production writer. Confidence: High.

No care method deletes a family member or a medicine. Account-row `ON DELETE CASCADE` would remove care rows (`V37__customer_care.sql:3`, `34`, `59`, `97`). `POST /api/v1/customer/profile/delete` does not delete the account row. It deletes `customer_privacy` and `customer_profile` and sets the account disabled (`ProfileService.java:57-62`, `ProfileStore.java:120-126`). Care rows remain. Confidence: High.

### Model

`V37__customer_care.sql` creates the tables. `V51__medicine_completed.sql` adds nullable `customer_medicine.completed_at` and a partial index `customer_medicine_active` on active rows. There is no backfill. Existing rows stay active because the column is null. Confidence: High.

Relationships:

- Member, prescription, medicine, and dose belong to `account`.
- Medicine belongs to one member. Deleting the member cascades medicines and doses.
- Dose belongs to one medicine and stores its own `member_id`. Deleting the medicine cascades doses and times.
- Medicine may point at `customer_prescription_line`. Deleting the line sets that column null. There is no unique constraint on that column.
- Prescription lines cascade with the prescription.
- `product_id` is text. It is not a foreign key. The catalog is another database.

Indexes: one self per account; family by account, name, id; prescriptions by account and issued date; lines by prescription, name, id; medicines by account, member, name, id; active medicines by the same key; dose unique on medicine, day, and time; doses by account, day, and member; times primary key `(medicine_id, local_time)`.

### Transactions

Service methods that insert or update are `@Transactional`. Get member, get medicine, and both prescription reads are `@Transactional(readOnly = true)`. Family list and dosage are read-write because they insert the self row and doses. Isolation is not set, so it is the connection default. No `SELECT FOR UPDATE`. Catalog `findMany` uses the catalog datasource and is not the same database transaction. A catalog failure throws inside the service method; the primary transaction rolls back. Confidence: High on the annotations; Medium on the pool's isolation (not set in this module, Postgres default is read committed).

`ApiProblem` extends `RuntimeException`, so a 400 thrown after an insert in the same method rolls back. Schedule relies on that.

### Events

None published or consumed. Not found in code.

### Sensitive data

This module stores health and identity data in plaintext columns on the primary database. The application code does not encrypt, mask, tokenize, or write an audit row.

| Data | Where | Handling in this module |
| --- | --- | --- |
| Family display name, relation | `customer_family_member` | Returned to the owning customer |
| Age or birthday | same | One of them for anyone who is not self |
| Conditions and allergies | same, comma-separated text | Closed list on write; returned in full |
| Family mobile | same | Normalized `+91` number, returned in full |
| Consent bit | same | Client-supplied boolean. No timestamp, no witness, no document |
| Medicine name, dose, food timing, weekdays, stock, note | `customer_medicine` | Note is free text up to 120 characters |
| Whether a dose was taken or skipped, and when | `customer_dose.status`, `acted_at` | Status is returned. `acted_at` is not returned |
| Prescription source, date, line names, dose labels | `customer_prescription*` | Source is free text up to 80 characters |
| Catalog product id | medicine and line | Sent to the catalog database. Names and phone numbers are not sent there |

Access in the API is the owning customer JWT plus `account_id` on every query. Pharmacy, rider, admin, and staff accounts receive 403 from `CustomerAccess` after they pass the filters. There is no staff route in this module that reads another customer's schedule.

Examples in this document use fictional names, the product id `EX-TAB-5`, and the number `+919000000001`. They are not customer records.

### Lineage

Account id and display name → self member row → family list. Client JSON → `CareRules` → `customer_family_member` and `customer_medicine` → dosage board. Opening the board → pending `customer_dose` rows → taken or skipped → stock delta on `customer_medicine`. Saved prescription rows, written outside this module, → line `rx` via the catalog → schedule → new medicine and `scheduled = true`.

## 7. Logging, Monitoring and Error Handling

The care module does not create a logger. A search for `Logger` and `log.` under `pharmacy_server_care` found no log calls. Confidence: High.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| — | Care does not log | care `src/main` | None | Dose changes, consent, family edits, and catalog misses are not logged by this module |
| warn | `Rejected request` plus the request id | `ApiExceptionHandler.java:27` | request id only. The exception message is not in the template | `IllegalArgumentException`. Care does not throw that type |
| error | `Unhandled error` plus the request id, with the exception | `ApiExceptionHandler.java:40` | request id, and whatever the exception's own message and stack contain | Any non-`ErrorResponse` exception, including database and catalog failures |
| — | `ApiProblem` responses | `ApiExceptionHandler.java:17-22` | Not logged | 400, 403, and 404 from care |

The process log pattern is `%5p [requestId=%X{requestId:-}]` (`application.yml:25-26`). Prod console logging is ECS JSON (`application-prod.yml:1-4`). `RequestIdFilter` puts `requestId` on the MDC. Care does not read it.

Audit logging: absent. No table records who changed a condition, a consent bit, or a dose. Confidence: High.

Metrics and tracing: not found in this module. Process actuator exposes `/actuator/health` and `/actuator/info` only (`application.yml:29-38`). Care does not add a health indicator.

Error handling: care methods do not catch exceptions. `ApiProblem` is the domain error. Database constraint failures, catalog outages, and a unique-index clash on the self row become 500 `Unexpected error`. The 500 body does not include the exception message (`ApiExceptionHandler.java:41`). The log line includes the exception object. This document does not claim that those messages contain column values; that depends on the driver text, which this module does not format. Confidence: High that the exception is logged; Medium on whether a given driver message includes a name or a mobile number.

Sensitive data in logs from care's own statements: none, because care does not log. Severity if a database exception message echoes bound values: High for health and phone data, and unproven from this repo. No success-path log line prints a name, condition, allergy, note, or mobile number.

## 8. Security Considerations

Authentication is the process JWT filter, not a care annotation. Authorization is "enabled customer account", not a permission key and not a role inside the customer account. Queries include `account_id`, so one customer cannot read another's rows by guessing a UUID. The response is 404, which does not say whether the id exists on another account. Confidence: High.

Input is parsed as JSON and written with bound JDBC parameters (`CareStore` uses `:param`). SQL is not concatenated with request text. Conditions and allergies are restricted to a set before they are joined with commas. That blocks a comma inside a tag on the API path. The database does not repeat that check.

The consent rule is a boolean the client sends. Nothing in this module records when it was captured or checks it later. The customer privacy flag `health` is stored by the customer module and is not read here, so turning that flag off does not stop these routes. Confidence: High.

Health rows stay after profile delete because the account row stays (see §6). The disabled account can no longer pass `JwtFilter`, so the same customer cannot call the API. The rows are still in Postgres. Anyone with database access can read names, conditions, allergies, mobiles, medicines, notes, and dose history. Confidence: High.

Dose and schedule updates do not lock the row or compare the old status in the `UPDATE`. A repeated or overlapping call can change stock twice or schedule one line twice (GAP-CARE-002, GAP-CARE-003). That is an integrity issue for the medicine cabinet, not an authentication bypass.

`markDose` will change a dose on a completed course when the dose is still pending and dated before today, because complete only deletes pending doses from today forward (`CareStore.java:276-284`) and `markDose` does not read `completed_at`. Stock still moves. Confidence: High.

No secret is read or written by this module. Prod catalog and database passwords stay in the environment (`application-prod.yml`). They are not repeated here.

CORS and the request id are process filters. Care does not reflect request headers into the body except through the shared problem `requestId`.

## 9. Testing and Quality

| Test | What it covers | What it does not cover |
| --- | --- | --- |
| `CareRulesTest` | Self name truncation, supply days, slot bounds, dose wording, a sample board (progress 2/3 → 66, low stock, groups), date window, `activeOn`, `completeEndsOn`, member and medicine and schedule parsing, the four stock transitions, display age | HTTP, database, catalog |
| `CareControllerTest` | Pharmacy principal on family list gets 403 `This action is not allowed.`; customer family list returns the stubbed self member and today `2026-11-30`; POST medicine `{}` returns 400 `Choose who this medicine is for` | The other 12 routes, real JDBC, catalog misses, dose stock |
| `CareIT` | Full process: pharmacy token gets 403 on family list (detail not asserted); self member appears; create mother; create medicine with catalog id `CARE1`; unknown product 400; board has two doses; take reduces stock by 1; pending restores it; skip; complete hides the medicine and a second complete is 400; a SQL-inserted prescription has `rx` true; schedule once succeeds and the second call is 400 | PATCH family and medicine, dosage `date` and `memberId`, single-member counts, future birthday, concurrent updates, profile delete, reminders |

`CareControllerTest` builds MockMvc without the security chain, so it does not show `JwtFilter`. The slice clock is fixed at `2026-11-30T08:00:00Z`, which is 13:30 in Kolkata, and the asserted date is `2026-11-30` (`CareControllerTest.java:42-63`). The test principal carries a synthetic phone and the name `Priya`. Those fixture values are not copied here.

`CareIT` inserts the prescription itself (`CareIT.java:282-297`). That test shows the read and schedule path. It does not show a production writer.

Untested critical paths: the zero counts on get and patch member; dose transition rejection; stock floor; schedule rollback when a later line fails; complete of a future-start course; member reassignment; the privacy flag; profile delete leaving care rows; catalog FMCG `rx` false; concurrent taken and concurrent schedule.

Code smells: `member()` and `updateMember()` pass literal zeros into `memberView`. `timesOf` and `snaps` load every time row for the account and filter in memory (`CareService.java:474-481`). `ensureDoses` issues an insert per medicine, per day, per time on every family list and dosage read. No `TODO` or `FIXME`. No unused public route. `CareStore` is still a bean if the catalog URL is absent and the profile matches, while the controller is not. Confidence: High.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-CARE-001 | security | Profile delete disables the account and deletes profile and privacy rows. It does not delete the account, so care's `ON DELETE CASCADE` does not run. Conditions, allergies, mobiles, notes, and dose history remain. | `ProfileService.java:57-62`; `V37__customer_care.sql:3` | High | A customer who asked to delete their profile leaves health data in the primary database | Delete or purge care rows in the same operation, or document a retention period and enforce it |
| GAP-CARE-002 | data integrity | `markDose` updates status with no `WHERE status = :expected` and no row lock. Two overlapping `taken` calls can both subtract stock | `CareStore.java:334-345`; `CareService.java:115-124` | High | The cabinet count drifts, and the dose history depends on which write finished last | Update only from the expected status and apply the stock delta in that same conditional update |
| GAP-CARE-003 | data integrity | Scheduling sets `scheduled = true` with no compare, and `prescription_line_id` is not unique. Two overlapping confirms can insert two medicines for one line | `CareStore.java:423-426`; `V37__customer_care.sql:73` | High | Duplicate courses and double reminders data | Conditional update of the line, and a unique index on `prescription_line_id` where it is not null |
| GAP-CARE-004 | contract mismatch | Family list computes medicine and today's dose counts. Get and patch of one member always return 0, 0, 0 | `CareService.java:69-72`, `83-84`, `254-277` | High | A member screen that uses the single-member call shows an empty day | Use the same count path as the list |
| GAP-CARE-005 | missing functionality | Nothing in production Java inserts `customer_prescription`. List, detail, `rx`, and schedule only work for rows written some other way. Tests insert them with SQL | `CareStore.java` has no insert for that table; `CareIT.java:282-297` | High | The prescription half of the API has no writer in this server | Add the writer, or point operators at the system that inserts these rows |
| GAP-CARE-006 | security | No audit of consent, conditions, allergies, notes, or dose status | care `src/main` has no logger and no audit table | High | A later dispute about consent or adherence has no trail | Append an audit row that stores actor, time, and action, without putting the note text into process logs |
| GAP-CARE-007 | rule inconsistency | The selected `date` changes groups and the week highlight. `progress` and `next` stay on today | `CareRules.java:555-609` | Medium | A customer looking at yesterday still sees today's headline | Confirm the product rule, then compute the headline from the same day as the groups if that is the rule |
| GAP-CARE-008 | data integrity | PATCH medicine can change `member_id` on the medicine and does not update existing `customer_dose.member_id`. Today's taken doses still count on the previous member | `CareStore.java:207-233`; `CareService.java:266-273` | Medium | Family totals split one medicine across two people | Update dose rows in the same transaction, or reject member changes after doses exist |
| GAP-CARE-009 | data integrity | Complete and update delete pending doses only from today forward. An older pending dose can still be marked, including on a completed course, and can change stock | `CareStore.java:276-284`; `CareService.java:112-124` | Medium | A finished course still moves stock | Reject dose changes when `completed_at` is set, and decide what happens to older pending rows |
| GAP-CARE-010 | security | `customer_privacy.health` is never read by care | `ProfileStore.java:101-112`; no privacy read under `pharmacy_server_care` | Medium | The health consent switch in privacy settings does not gate this API | If that flag is meant to cover medicines, check it in `requireCustomer` |
| GAP-CARE-011 | logging | Care logs nothing. Validation and 404s are not logged. Unexpected errors are logged only by the shared handler | `ApiExceptionHandler.java:17-44` | Medium | Dose and consent changes are invisible in production logs. A database exception may carry statement text into the error log | Log action and ids, not names, notes, or mobiles |
| GAP-CARE-012 | missing functionality | `reminders` is stored, defaulted, and cleared on complete. No job or sender in this server reads `customer_medicine.reminders` | `CareRules.java:289`; `CareStore.java:157`; repo search for that column | Medium | The flag does not send a reminder | Either send from a job, or stop telling clients that the server will remind them |
| GAP-CARE-013 | performance | Every family list and dosage read inserts doses for the whole window and loads every time row for the account | `CareService.java:435-481` | Medium | Write amplification grows with medicines times times of day | Insert the missing days in one statement, or generate doses when the medicine is saved |
| GAP-CARE-014 | resilience | The care HTTP API is absent unless `medmate.catalog.url` is set, even though the tables live on the primary database | `CareController.java:20-21`; `CareStore.java:21-22` | Medium | A catalog-config miss returns 404 for the schedule with no care-specific error | Register the routes from the primary datasource, and fail only the calls that need the catalog |
| GAP-CARE-015 | error handling | Missing stock, non-numeric stock, and stock above 1000 all return `Stock cannot be negative` | `CareRules.java:285-288` | Medium | Clients cannot tell a missing field from a negative number | Use a distinct detail for "required" and "above 1000" |
| GAP-CARE-016 | validation | A birthday after today is stored. The response then shows `ageYears` null | `CareRules.java:187-190`, `616-623` | Medium | A bad birthday looks like "age unknown" | Reject birthdays after today |
| GAP-CARE-017 | contract mismatch | Completed courses are stored with `completed_at` and that field is not in `Medicine` | `CareViews.java:64-80`; `CareStore.java:153-158` | Low | A client cannot tell "completed" from "reminders off and end date today" except by calling complete and reading the 400 | Return `completedAt` or a boolean |
| GAP-CARE-018 | contract mismatch | Prescription list includes `open`. Prescription detail does not | `CareViews.java:88-97` | Low | A detail screen cannot show the list's open flag without re-reading every line | Add `open` to the detail record |
| GAP-CARE-019 | contract mismatch | Bruno `create-medicine.bru` says stock is whole units and a product id must exist. The parser allows two decimal places and a null product id. The collection has no complete-medicine request | `create-medicine.bru:54-56`; `CareRules.java:241-244`, `872-878`; `CareService.java:558-561`; no `complete` file under `bruno/pharmacy-server/care/` | Low | Manual checks and the server disagree | Align the collection with §4.9 and §4.12 |
| GAP-CARE-020 | error handling | Any rejected relation on update uses `The account holder stays on the schedule`, including a typo on a parent row | `CareRules.java:172-174` | Low | The message blames the account holder when the relation is simply invalid | Use the create message unless the stored relation is `self` |
| GAP-CARE-021 | data integrity | Conditions and allergies are free text in the database | `V37__customer_care.sql:8-9` versus `CareRules.java:54-56` | Low | A row written outside the API can return tags the client cannot edit legally | Add a check, or re-validate on read |
| GAP-CARE-022 | resilience | Two first family or dosage calls can both miss the self row and one hits `customer_family_one_self` | `CareService.java:428-433`; `V37__customer_care.sql:26-27` | Low | One of the two requests is 500 | Insert with `ON CONFLICT DO NOTHING` and re-read |
| GAP-CARE-023 | naming | `units_per_dose` is a stored column and a response field, and every API write copies `dose_amount` into it. Callers cannot set them apart | `CareStore.java:199`, `221` | Low | The name implies a second quantity | Keep one field, or accept both on purpose |
| GAP-CARE-024 | missing functionality | No route deletes a family member or a medicine | `CareController.java:30-111` | Low | Wrong rows stay until complete, and complete still keeps the medicine row | Add delete only if the product needs it. See OQ-CARE-004 |
| GAP-CARE-025 | calculation | Stock is stored as `GREATEST(0, stock + delta)`. Undo of `taken` always adds a full `units_per_dose`, and that value is the medicine's current dose, including after a later edit | `CareStore.java:265-266`, `221`; `CareRules.java:387-388` | High | A short dose that floored the stock, or a dose marked after the amount changed, puts back more than was removed | Store the amount actually removed on the dose row and add that amount back |

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-CARE-001 | Who is allowed to insert `customer_prescription` in production, and is that path still planned inside this server? |
| OQ-CARE-002 | Should headline progress follow the selected day, or is "today" on purpose while the groups follow `date`? |
| OQ-CARE-003 | Is `customer_privacy.health` supposed to cover family conditions, medicines, and doses? |
| OQ-CARE-004 | Should a customer be able to remove a family member or a medicine, and should profile delete erase care rows? |
| OQ-CARE-005 | Are dose reminders a server job, a client notification, or only a stored preference? |
| OQ-CARE-006 | May one saved prescription be scheduled onto any family member, or should the prescription name a single person? The table has no member id. |
| OQ-CARE-007 | Is `Asia/Kolkata` the only zone this product will run in? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Self | The one family row with relation `self`, created from the account name |
| Family relation | A member who is not self. Create allows ten relations. `self` is not one of them |
| Course | A `customer_medicine` row from `starts_on` through `ends_on`, or open-ended |
| Dose | One `customer_dose` at a clock time on a date. Status `pending`, `taken`, or `skipped` |
| Board | The dosage response: week, today's progress, groups, medicines, one low-stock card |
| Supply days | Estimated days of stock from units on hand, units per dose, weekdays, and times per day |
| Low stock | Supply days of 7 or fewer (`LOW_STOCK_DAYS`) |
| Saved prescription | A `customer_prescription` plus lines. Not an uploaded file |
| Upload queue | `prescription_upload` in the prescriptions module. Staff review a file. Care does not read it |
| Open prescription | A saved prescription with at least one line where `scheduled` is false |
| `rx` | The catalog drug flag `prescriptionRequired`, copied onto a line at read time |
| Schedule | POST that creates medicines from unscheduled lines and marks those lines scheduled |
| Complete | POST that stamps `completed_at`, turns reminders off, and shortens `ends_on` |
| Kolkata day | The date of `Clock` in `Asia/Kolkata`, not the server's default zone |

### Files reviewed

Care module, all of `src/main` and `src/test`:

- `apps/pharmacy_server/pharmacy_server_care/pom.xml`
- `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/CareRules.java`
- `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/store/CareStore.java`
- `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java`
- `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareService.java`
- `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareViews.java`
- `apps/pharmacy_server/pharmacy_server_care/src/main/resources/db/migration/V37__customer_care.sql`
- `apps/pharmacy_server/pharmacy_server_care/src/main/resources/db/migration/V51__medicine_completed.sql`
- `apps/pharmacy_server/pharmacy_server_care/src/test/java/in/medmate/pharmacy_server/care/CareRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_care/src/test/java/in/medmate/pharmacy_server/care/web/CareControllerTest.java`

Also read for wiring, auth, errors, and the upload-queue distinction:

- `apps/pharmacy_server/pom.xml` (parent version and Java level)
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/care/CareIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (through the catalog URL keys)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/ApiCorsConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/AccountType.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/BlockRules.java` (the two predicates cited)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/phone/PhoneNumbers.java`
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/CustomerAccess.java`
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/ProfileService.java` (delete)
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/store/ProfileStore.java` (privacy columns and delete)
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogStore.java` (the `Found` record and `findMany`)
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/store/JdbcCatalogStore.java` (`findMany` only)
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java` (route list)
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/resources/db/migration/V40__prescription_upload.sql` (table header)
- `bruno/pharmacy-server/care/create-medicine.bru`
- `bruno/pharmacy-server/care/schedule-prescription.bru`
- `docs/modules/_analyst-brief.md` and the care rows of `docs/modules/_module-inventory.md`
- Git log for `apps/pharmacy_server/pharmacy_server_care` (authors and the latest subject). No `CODEOWNERS` file in the repo.

Route check against the inventory appendix: all 15 care rows match `CareController`. No extra mapping was found. No appendix row was missing.
