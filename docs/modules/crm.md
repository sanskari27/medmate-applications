# Module: CRM

Evidence date: 2026-12-08. Behavior below is what the Java, SQL, and tests do. Confidence is **High** unless a paragraph says otherwise.

Maven artifact `in.medmate:pharmacy_server_crm` at `apps/pharmacy_server/pharmacy_server_crm`. Java package `in.medmate.pharmacy_server.crm`. It is a library module. `pharmacy_server_app` is the process that mounts it. Spring Boot 3.5.6, Java 21 (`apps/pharmacy_server/pom.xml`).

There is no `CODEOWNERS` file. Git history for this directory is one commit, 2026-11-25, subject "Add pharmacy_server so the pharmacy API can deploy with Garage uploads", author name Sanskar. The email from that commit is omitted here. That commit is the whole server import, so it does not name a CRM maintainer separately.

## 1. Overview

CRM is the pharmacy patient directory. A patient is not created by this module. `PatientService.load` reads every bill and sale return for the signed-in pharmacy through billing's `PatientBills`, then `PatientRules.directory` groups included sales by phone. Profiles, credit repayments, reminders, loyalty redemptions, feedback, and campaigns are rows this module writes.

The HTTP surface is `PatientController`: 13 mappings, 8 under `/pharmacy/patients` and 5 under `/pharmacy/crm`. The controller, `PatientService`, and `CrmStore` are registered only on profiles `local`, `prod`, and `identity-it` (`PatientController.java:18-20`, `PatientService.java:25-26`, `CrmStore.java:15-16`). On those profiles the identity security chain requires a bearer session for these paths (`IdentityConfiguration.java:33-34` and `90-115`). The public matcher list does not include `/pharmacy/patients` or `/pharmacy/crm`.

Phone numbers are the patient key. They are stored and returned in full. Section 8 describes that handling. Examples in this document use `9000000001`. Sample numbers from tests and Bruno are not copied.

Confidence: **High**.

## 2. Where It Is Used

| Caller | How it uses CRM | Evidence |
| --- | --- | --- |
| `pharmacy_server_app` | Maven dependency. Hosts the controller on the profiles above. `PatientIT` calls the live process. | `pharmacy_server_app/pom.xml:64`, `pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/crm/PatientIT.java` |
| `partnerconsole` | Route `/patients` ("CRM - Patients"). The page calls list, one patient, and export. Khata dialog posts a repayment. "Send reminder" opens `https://wa.me/91` plus the phone in the browser. Row actions copy the phone into billing state or `/sales?q=`. | `apps/partnerconsole/src/app/routes/AppRouter.tsx:254-256`, `routeConfig.tsx:79-85`, `patients.api.ts:28-70`, `PatientsPage.tsx:58-81`, `CreditDialog.tsx:105-136`, `patientsView.ts:41-44` |
| `oversight` | No Maven dependency. `InsightStore` counts `patient_profile` consents, groups `patient_reminder` by kind, sums `loyalty_redemption.points`, and counts `crm_campaign` rows and `reach`. Buyer count is `COUNT(DISTINCT patient_phone)` on `bill`, which keeps names this module drops. | `InsightStore.java:205-234` and `317-332` |
| `reports` | No Maven dependency. `ReportStore` loads `credit_repayment` into `ReportBooks.Repayment`. Day book, cash/bank, party ledger, and khata add those amounts. Khata names the patient from the latest bill. | `ReportStore.java:83-90`, `ReportRules.java:340-351`, `452-472`, `966-972`, `1194-1248` |
| billing | Upstream, not a caller. `JdbcPatientBills` supplies sales and refunds. Posting `POST /pharmacy/bills` is what makes a phone appear here. | `JdbcPatientBills.java:25-50`, `PatientService.java:224-240` |

Hooks exported by `patients.api.ts` and unused by any screen: update, remind, redeem, feedback, list/add campaign, list reminders, list feedback, analytics (`patients.api.ts:123-136`; a search of `apps/partnerconsole/src` finds those names only in that file). `messageHref` in `patientsView.ts:46-49` has no caller. `canOpenPatients` allows the page for an owner or for `patients:read` only (`model.ts:137-142`, `AppRouter.tsx:78`).

```mermaid
flowchart LR
  bills["billing bill and sale_return"] --> patientBills["PatientBills"]
  patientBills --> service["PatientService"]
  store["CrmStore"] --> service
  service --> http["PatientController"]
  http --> console["partnerconsole /patients"]
  tables["patient_profile, credit_repayment, patient_reminder, loyalty_redemption, crm_campaign, patient_feedback"] --> store
  tables --> oversight["oversight InsightStore"]
  tables --> reports["reports ReportStore"]
```

Confidence: **High** for the edges above. **Medium** for "no other production caller": the search covered `apps/partnerconsole/src`, `apps/admin`, and `pharmacy_server` Java references to these paths and tables.

## 3. What It Contains

| Path | Role |
| --- | --- |
| `crm/web/PatientController.java` | 13 routes. Reads `Authentication`, passes `JsonNode` bodies through. |
| `crm/web/PatientService.java` | Permission check, load, validation, inserts, JSON view mapping. |
| `crm/web/PatientViews.java` | Response records. Jackson uses the record component names. |
| `crm/PatientRules.java` | Directory math, segments, payment and profile checks. No Spring. |
| `crm/store/CrmStore.java` | JDBC. No in-memory store. |
| `src/main/resources/db/migration/V19__crm.sql` | Tables and the bill pay-mode change. |
| `crm/PatientRulesTest.java` | Directory, tiers, repayment, ledger labels. |
| `crm/web/PatientControllerTest.java` | Standalone MockMvc for read vs update permission. |
| `pharmacy_server_app/.../crm/PatientIT.java` | Full process on profile `identity-it`. |

`pom.xml` depends on `pharmacy_server_shared`, `pharmacy_server_identity`, `pharmacy_server_billing`, `spring-boot-starter-web`, and `spring-boot-starter-jdbc`.

No `@Scheduled`, no cache annotations, no message listener, and no `Logger` in this module. Not found in code. Those are N/A because a search of `pharmacy_server_crm/src` found none.

`PatientRules` permission constants are `patients:read` and `patients:update` (`PatientRules.java:16-17`). The same strings are in `PharmacyPermissions.KEYS` (`PharmacyPermissions.java:45-46`).

Confidence: **High**.

## 4. Interfaces

### 4.0 Shared request handling

Every route takes `Authentication` and calls `Current.require` before the service method (`PatientController.java:36` and the same pattern on each method). `Current.require` throws 401 title `Unauthorized`, detail `Sign in is required`, when the principal is missing or is not an `AccountPrincipal` (`Current.java:12-16`).

On `local`, `prod`, and `identity-it` the filter chain runs first (`IdentityConfiguration.java:90-126`):

| Condition | HTTP | Title | Detail |
| --- | --- | --- | --- |
| No `Authorization` header, or a value that does not start with `Bearer ` | 401 | Unauthorized | Sign in is required |
| Bearer token that does not parse, unknown account, or disabled account | 401 | Unauthorized | Session was not accepted |
| Staff of a restricted pharmacy | 401 | Unauthorized | This pharmacy is restricted. |
| Pharmacy account whose verification status is not approved | 403 | Forbidden | Pharmacy is not approved |
| Signed in, and `Access.pharmacy` rejects the key | 403 | Forbidden | The detail in the route section |

`JwtFilter.java:38-80` and `PharmacyGateFilter.java:27-33` produce the first four rows. `Access.pharmacy` (`Access.java:30-48`) returns false when the account is disabled, the type is not `PHARMACY`, verification is not `APPROVED`, the pharmacy id is missing, or the role is staff and the permission set does not contain the key. An owner of an approved pharmacy passes every key. A customer or other account type passes the gate (the gate returns early unless `accountType` is `PHARMACY`) and then fails `Access.pharmacy`, so the client sees the route's 403 detail.

`PatientService.require` compares the key to `actor.pharmacyId()` on both pharmacy arguments (`PatientService.java:531-542`). The URL has no pharmacy id. Queries pass that same id (`CrmStore` `:pharmacy` parameters, `JdbcPatientBills.java:33`).

Success bodies are JSON records from `PatientViews`. Money fields are decimal strings with scale 2, half up (`PatientService.java:527-528`). Instants are `Instant.toString()` (ISO-8601, `Z`). Error bodies from `ApiProblem` are `ProblemDetail` with `title`, `detail`, and `requestId` (`ApiExceptionHandler.java:17-22`). Filter errors are `application/problem+json` with `type` `about:blank`, `title`, `status`, `detail`, and `requestId` (`ProblemResponses.java:21-28`).

`ApiExceptionHandler` turns any other exception that is not an `ErrorResponse` into 500 title `Unexpected error`, detail `Unexpected error` (`ApiExceptionHandler.java:34-44`). A database check failure takes that path. The exact problem document for malformed JSON is not produced by this module. `spring.mvc.problemdetails.enabled` is true (`application.yml:21-23`). `PatientControllerTest` and `PatientIT` do not assert a parse failure.

List and export call `checkQuery` after the permission check (`PatientService.java:284-290`):

| Input | Detail |
| --- | --- |
| `sort` not blank and not `spent`, `orders`, or `recent` | Sort is not valid |
| `segment` not blank and not in `all`, `chronic`, `high-value`, `lapsed`, `new`, `credit`, `regular` | Filter is not valid |

Phone routes that do not find the phone in the loaded directory throw 404 title `Not found`, detail `Patient was not found` (`PatientService.java:275-281`). A phone that exists only at another pharmacy gets that 404 (`PatientIT.java:105-111`).

Paging exists only on `GET /pharmacy/patients`. `PageQuery.parse` runs as a controller argument, before `PatientService.list` checks the permission (`PatientController.java:36`, `PageQuery.java:16-22`). Defaults: page 1, size 25. Size must be 1 through 100. Blank, non-integer, page below 1, or size outside 1..100 is 400 detail `Page is not valid`. An authenticated caller with a bad page receives that 400 without a `patients:read` check.

There is no idempotency key on any write.

### 4.1 GET `/pharmacy/patients`

Auth: shared filters, then `patients:read`. Failure detail `Patients cannot be read`. Staff with only `patients:update` receive 403 and the bill query is not called (`PatientControllerTest.java:44-49`).

Query fields, all optional strings: `page`, `size`, `q`, `sort`, `segment`.

Success 200 `PatientViews.ListResponse`: `patients` (page of rows), `summary`, `aging`, `page`, `size`, `total`. `total` is the filtered count. `summary` and `aging` are the whole directory, before `q` and `segment` (`PatientService.java:42-51`). A row is `phone`, `name`, `orders`, `spent`, `units`, `lastAt`, `rx`, `points`, `tier`, `segments`, `creditOutstanding`, `daysSince` (`PatientViews.java:9-21`). Summary fields: `named`, `lifetimeSales`, `repeat`, `chronic`, `creditOutstanding`, `active30`, `atRisk`, `refillsDue`, `loyaltyPoints`, `avgRating` (`PatientViews.java:23-33`). `avgRating` is null when the pharmacy has no feedback. Aging is three buckets from rule BR-CRM-008.

Errors: section 4.0, plus sort, segment, and page. An empty directory is 200 with `patients: []`, not 404 (`PatientControllerTest.java:52-58`).

Paging: yes. `page` past the end returns an empty `patients` array and the filtered `total` (`PatientService.java:43-44`).

Example:

```json
GET /pharmacy/patients?page=1&size=25&sort=spent&segment=credit
```

```json
{
  "patients": [{
    "phone": "9000000001",
    "name": "Ada",
    "orders": 2,
    "spent": "290.00",
    "units": 2,
    "lastAt": "2026-11-13T09:00:00Z",
    "rx": false,
    "points": 2,
    "tier": "New",
    "segments": ["high-value"],
    "creditOutstanding": "0.00",
    "daysSince": 0
  }],
  "summary": {
    "named": 1, "lifetimeSales": "290.00", "repeat": 1, "chronic": 0,
    "creditOutstanding": "0.00", "active30": 1, "atRisk": 0,
    "refillsDue": 0, "loyaltyPoints": 2, "avgRating": null
  },
  "aging": [
    {"key": "cur", "label": "0–30 days", "amount": "0.00", "count": 0},
    {"key": "d60", "label": "31–60 days", "amount": "0.00", "count": 0},
    {"key": "d60p", "label": "60+ days", "amount": "0.00", "count": 0}
  ],
  "page": 1, "size": 25, "total": 1
}
```

The numbers in that example follow `PatientRulesTest` for two included cash sales of 250.00 and 40.00. The phone is a stand-in.

### 4.2 GET `/pharmacy/patients/export`

Auth: shared filters, then `patients:update`. Failure detail `Patients cannot be updated`. `patients:read` is rejected and bills are not loaded (`PatientControllerTest.java:36-41`, `PatientIT.java:78-80`).

Query: `q`, `sort`, `segment`. No `page` or `size`.

Success 200 `ExportResponse`: `{ "patients": [ Row, ... ] }` for every filtered patient (`PatientService.java:54-61`). The console builds `patients.csv` or `patients.txt` in the browser from that JSON (`PatientsPage.tsx:78-81`, `patientsView.ts:51-65`).

Errors: section 4.0, plus sort and segment. No paging errors.

Paging: none. The array is the full filter result.

Example: `GET /pharmacy/patients/export?segment=lapsed` → `{ "patients": [] }` when nobody is in that segment.

### 4.3 GET `/pharmacy/patients/{phone}`

Auth: `patients:read`. Detail `Patients cannot be read`.

Path: `phone`, exact string match against directory phones (`PatientService.java:275-278`).

Success 200 `{ "patient": Detail }`. Detail adds `firstAt`, `availablePoints`, `given`, `repaid`, `outstanding`, `profile`, `purchases`, `ledger`, `reminders`, `feedback`, `redemptions` (`PatientViews.java:63-86`). `outstanding` and `creditOutstanding` are both the same outstanding string (`PatientService.java:412-415`). Profile fields: `age`, `gender`, `bloodGroup`, `dob`, `address`, `conditions`, `allergies`, `note`, `consent`. Missing profile is age and strings null and `consent` false (`PatientRules.java:445-446`). Purchases: `number`, `soldAt`, `payable`, `payMode`, `units`. Ledger: `at`, `kind`, `label`, `amount`, `ref`.

Errors: section 4.0, plus 404 `Patient was not found`.

Paging: none. Purchases, ledger, reminders, feedback, and redemptions for that phone are the full lists.

Example: `GET /pharmacy/patients/9000000001` → `{ "patient": { "phone": "9000000001", "outstanding": "0.00", "profile": { "consent": false } } }` with the other detail fields filled from the directory.

### 4.4 PATCH `/pharmacy/patients/{phone}`

Auth: `patients:update`. Detail `Patients cannot be updated`. A reader is rejected before `saveProfile` (`PatientControllerTest.java:66-72`).

Path: `phone`. Body: JSON object. Keys read: `age`, `gender`, `bloodGroup`, `dob`, `address`, `conditions`, `allergies`, `note`, `consent` (`PatientService.java:293-308`). Other keys are ignored. Name and phone are not inputs. Omitted keys keep the current value. A present string that is null or blank becomes null (`PatientRules.merge` via `blankToNull`, `PatientRules.java:204-216` and `560-565`). `age: null` clears age (`clearAge`, `PatientService.java:311-312`). `consent` changes only when the node is a JSON boolean; otherwise the current boolean is kept.

Success 200 `{ "patient": Detail }` using the merged profile in memory (`PatientService.java:80-81`). `PatientIT` saves `note` "morning dose" and `consent` true and reads them back on that response (`PatientIT.java:99-103`).

Errors: section 4.0, 404 when the phone is absent, 400 detail `Profile is not valid` when the body is null or not an object, `age` is present and not an integer, merged age is outside 0..120, or gender is not null and not `Male`, `Female`, or `Other` (`PatientService.java:293-322`, `PatientRules.java:218-225`). Gender comparison is case-sensitive.

Paging: none.

Example:

```json
PATCH /pharmacy/patients/9000000001
{ "note": "Morning dose", "consent": true }
```

### 4.5 POST `/pharmacy/patients/{phone}/repayments`

Auth: `patients:update`. Detail `Patients cannot be updated`.

Path: `phone`. Body fields: `amount` (JSON number), `mode` (`cash`, `upi`, or `card`), `note` (optional string).

Success 201 `{ "repayment": { "code", "phone", "amount", "mode", "note", "at" } }`. The first code for a pharmacy is `CR-001` (`CrmStore.java:80`, `PatientIT.java:92-97`). Amount is stored at scale 2. Blank note is stored as null.

Errors: section 4.0, 404, and 400:

| Condition | Detail |
| --- | --- |
| Amount missing, not a JSON number, scale after stripping trailing zeros greater than 2, amount ≤ 0, or mode outside `cash` / `upi` / `card` | Repayment is not valid |
| Amount greater than current outstanding | Repayment is more than the balance |

`PatientRules.java:152-162`. `PatientIT` posts amount 1 against a zero balance and receives the second detail (`PatientIT.java:87-90`).

Paging: none.

Example:

```json
POST /pharmacy/patients/9000000001/repayments
{ "amount": 10, "mode": "upi", "note": "Counter" }
```

```json
{ "repayment": { "code": "CR-001", "phone": "9000000001", "amount": "10.00", "mode": "upi", "note": "Counter", "at": "2026-12-08T12:00:00Z" } }
```

### 4.6 POST `/pharmacy/patients/{phone}/reminders`

Auth: `patients:update`. Detail `Patients cannot be updated`.

Body: `kind` one of `refill`, `adherence`, `followup`, `winback`; `channel` one of `whatsapp`, `sms`.

Success 201 `{ "reminder": { "id", "phone", "kind", "channel", "at" } }`. `id` is a random UUID. `at` is `Instant.now()`. The method inserts one row (`PatientService.java:106-119`). No SMS or WhatsApp client is called from this module (no such type in `pharmacy_server_crm/src`).

Errors: section 4.0, 404, and 400 detail `Reminder is not valid` when kind or channel is outside the sets (`PatientRules.java:165-169`).

Paging: none.

Example: `POST /pharmacy/patients/9000000001/reminders` with `{ "kind": "followup", "channel": "whatsapp" }`.

### 4.7 POST `/pharmacy/patients/{phone}/redemptions`

Auth: `patients:update`. Detail `Patients cannot be updated`.

No body (`PatientController.java:73-76`).

Success 201 `{ "redemption": { "id", "phone", "points", "at" } }`. `points` is `min(availablePoints, 50)` (`PatientRules.java:228-229`). The row is the only effect. No bill, discount, or rupee balance is written.

Errors: section 4.0, 404, and 400 detail `No points to redeem` when that minimum is 0 (`PatientService.java:126-128`).

Paging: none.

Example: `{ "redemption": { "id": "00000000-0000-4000-8000-000000000001", "phone": "9000000001", "points": 2, "at": "2026-12-08T12:00:00Z" } }`.

### 4.8 POST `/pharmacy/patients/{phone}/feedback`

Auth: `patients:update`. Detail `Patients cannot be updated`.

Body: `rating` (integer 1..5), optional `nps` (integer 0..10), optional `comment`.

Success 201 `{ "feedback": { "id", "phone", "rating", "nps", "comment", "at" } }`. Blank comment is null.

Errors: section 4.0, 404, and 400 detail `Feedback is not valid` when rating is missing, not an integer, or outside 1..5, or when nps is a non-null integer outside 0..10 (`PatientRules.java:172-176`). A present `nps` that is not an integer becomes null and can pass (`PatientService.java:141` and `332-336`). A JSON null `nps` stays null.

Paging: none.

Example: `{ "rating": 5, "nps": 9, "comment": "Quick billing" }`.

### 4.9 GET `/pharmacy/crm/campaigns`

Auth: `patients:read`. Detail `Patients cannot be read`.

No query. Success 200 `{ "campaigns": [ Campaign, ... ] }` sorted by `sentAt` descending (`PatientService.java:268-272`). Campaign fields: `id`, `name`, `segment`, `channel`, `message`, `offerLabel`, `reach`, `sentAt` (`PatientViews.java:102-110`).

Errors: section 4.0. Unknown pharmacy data is an empty list, not 404.

Paging: none.

### 4.10 POST `/pharmacy/crm/campaigns`

Auth: `patients:update`. Detail `Patients cannot be updated`.

Body: `segment`, `channel`, `message`, optional `offerLabel`. Segment must be one of the seven filter values, including `all` and `chronic`. Channel is `whatsapp` or `sms`. Message must be non-blank after trim.

Success 201 `{ "campaign", "first" }`. `name` is chosen by the server (`PatientRules.java:190-201`): `all` → `All blast`, `chronic` → `Chronic care blast`, `high-value` → `High value blast`, `lapsed` → `Lapsed / at-risk blast`, `new` → `New blast`, `credit` → `On credit blast`, `regular` → `Regular blast`. `reach` is the current directory count in that segment (`PatientService.java:168-178`). `first` is `{ "phone", "name" }` of the first patient in directory order (spent descending, then phone) who is in the segment, or null when reach is 0 (`PatientService.java:181-185`). The insert is the whole operation. No message is sent. Bruno's note matches that (`bruno/pharmacy-server/patients/campaign.bru` docs: "The server does not send it.").

Errors: section 4.0 and 400 detail `Campaign is not valid` (`PatientRules.java:179-187`).

Paging: none.

Example:

```json
{ "segment": "all", "channel": "whatsapp", "message": "Visit us this week." }
```

### 4.11 GET `/pharmacy/crm/reminders`

Auth: `patients:read`. Detail `Patients cannot be read`.

Success 200 `{ "reminders": [ ... ] }` for the whole pharmacy, `at` descending (`PatientService.java:188-193`). Each item is the reminder record from 4.6.

Errors: section 4.0. Paging: none.

### 4.12 GET `/pharmacy/crm/feedback`

Auth: `patients:read`. Detail `Patients cannot be read`.

Success 200 `{ "feedback": [ ... ] }` for the whole pharmacy, `at` descending (`PatientService.java:196-201`).

Errors: section 4.0. Paging: none.

### 4.13 GET `/pharmacy/crm/analytics`

Auth: `patients:read`. Detail `Patients cannot be read`.

Success 200 `Analytics`: `averageLifetimeValue` (lifetime sales divided by patient count, half up, scale 2, or `0.00` when there are no patients), `retentionPercent` (`round(repeat * 100 / named)`, or 0), `churnRisk` (the summary at-risk count), `campaignSales`, `rfmLeaders`, `leaders` (`PatientService.java:204-221`). `leaders` is at most 10 patients ordered by RFM score descending then phone (`PatientRules.java:439-442`). `rfmLeaders` is `leaders.size()`. A leader is `phone`, `name`, `r`, `f`, `m`, `score`, `orders`, `spent`, `segments` (`PatientViews.java:120-129`).

`campaignSales` is rule BR-CRM-011.

Errors: section 4.0. Paging: none. The leader list is capped at 10. There is no date query.

Confidence: **High** for status codes and fields that the controller, service, rules, controller test, and `PatientIT` implement. **Low** for the exact JSON of a malformed body, which this module does not build.

## 5. Business Rules

### BR-CRM-001 Patient key

A patient exists when at least one included sale for that phone is in the pharmacy's bills. There is no create-patient route. The key is `patient_phone`. Bill insert already requires ten digits (`V15__bills.sql:21`, `BillRules.java:99-101`). CRM tables repeat that check (`V19__crm.sql` phone constraints). The path parameter is not matched against the regex before the directory lookup; a non-matching string is a 404 when it is not a directory key.

### BR-CRM-002 Who enters the directory

`included` drops a null or blank name, the exact name `Walk-in`, and the exact name `Kiosk (self-order)` (`PatientRules.java:121-124`). Each sale is judged alone. A later named sale on a phone can still create the patient; the excluded sales are left out of orders, units, and spent. `PatientRulesTest` keeps one patient when the other sales use those two names.

### BR-CRM-003 Name, totals, prescription flag

The stored name is the earliest included sale: smallest `soldAt`, then smallest invoice number (`PatientRules.java:248-254`). Later bills do not rename the patient. Orders are the included sale count. Units are the sum of bill-line quantities (`JdbcPatientBills.java:28-31`). Spent is the sum of `payable`, scale 2, half up. `rx` is true when any included sale has `prescribed_by` not null. Returns do not reduce spent, orders, or units (`PatientRules.java:272-284` only adjusts credit state).

### BR-CRM-004 Permission and scope

List, read, campaign list, reminder list, feedback list, and analytics require `patients:read`. Export, profile update, repayment, reminder, redemption, feedback, and campaign create require `patients:update`. Export's 403 detail is `Patients cannot be updated`. Owner bypass is `Access.pharmacy` for role `OWNER`. Data is limited to `actor.pharmacyId()`.

### BR-CRM-005 Filter, sort, and the mixed totals

`q` blank skips filtering. Otherwise the trimmed lower-case needle must be contained in the lower-case name or in the phone (`PatientRules.java:385-393`). Phone match is a substring and is not lower-cased further. Segment blank means `all`. Any other segment keeps patients whose segment list contains that value (`PatientRules.java:395-396`). Sort blank means `spent`. `orders` sorts by order count descending. `recent` sorts by `lastAt` descending. Ties break by phone ascending.

`summary` and `aging` ignore `q`, `sort`, and `segment`. `total` counts the filtered rows. Page slice is `offset = (page - 1) * size` capped to the filtered list (`PatientService.java:42-51`).

### BR-CRM-006 Points, tier, redemption

Points are `floor(spent / 100)` (`PatientRules.java:314-316`). Available points are those points minus the sum of redemption rows for the phone, floored at 0. Tier uses lifetime points: Platinum at 120 and above, Gold at 50, Silver at 12, otherwise New (`PatientRules.java:547-557`). `PatientRulesTest` expects Silver at payable 1200.00, Gold at 5000.00, Platinum at 12000.00, and New at 290.00. One redemption posts `min(available, 50)` points. Another call can post again until available is 0.

### BR-CRM-007 Recency, frequency, monetary, segments

`daysSince` is `floor((nowMillis - lastAtMillis) / 86_400_000)` (`PatientRules.java:18` and `318`). Recency score: 5 when days ≤ 15, 4 when ≤ 30, 3 when ≤ 60, 2 when ≤ 90, otherwise 1. Frequency: 5 at 8 orders, 4 at 5, 3 at 3, 2 at 2, otherwise 1. Monetary compares spent with the pharmacy maximum: 5 at or above 60 percent, 4 at 35 percent, 3 at 18 percent, 2 at 8 percent, otherwise 1 (`PatientRules.java:531-544`). RFM score is the sum of the three.

Segments, in this order, each added when true (`PatientRules.java:322-337`):

| Segment | Condition |
| --- | --- |
| `high-value` | monetary score ≥ 4 |
| `lapsed` | days since last sale > 60 and orders ≥ 2 |
| `credit` | any included credit sale, or any repayment applied to this phone |
| `new` | orders = 1 and days ≤ 30 |
| `regular` | none of the four above were added |

`chronic` is an allowed filter and campaign segment (`PatientRules.java:22-23` and `194-195`). `directory` never adds it. `PatientRulesTest` asserts the sample patient does not contain `chronic`. A pharmacy with one included patient has monetary score 5, so that patient is `high-value`. `credit` stays on the list after outstanding returns to zero, because the flag is set and not cleared.

### BR-CRM-008 Credit, returns, repayments, aging

Outstanding is `max(0, credit payables − credit-bill returns − repayments)` (`PatientRules.java:311-313`). A credit sale adds `given` and a ledger line kind `debit`, label `Credit bill`. A refund counts only when its bill number is a credit bill for that patient (`PatientRules.java:272-284`). Cash-sale refunds are skipped. A repayment whose phone is not in the directory is skipped (`PatientRules.java:290-293`). Ledger label is `Repayment · Cash`, `Repayment · UPI`, or `Repayment · Card`, and the trimmed note is appended when present (`PatientRules.java:138-149`). `PatientRulesTest` expects outstanding 60.00 after a 100.00 credit bill and a 40.00 return, refuses 60.01, accepts 60.00, and refuses 0.

Aging puts each patient with outstanding > 0 into one bucket, using the age of the oldest credit bill that still has a remainder after per-bill returns and FIFO repayment (`PatientRules.java:481-528`). Keys and labels: `cur` / `0–30 days` (age ≤ 30), `d60` / `31–60 days` (age ≤ 60), `d60p` / `60+ days`. The bucket amount is the patient's full outstanding, not a split across bills.

Repayment codes are `CR-` plus the counter, width 3 (`CrmStore.java:62-80`). The counter update uses `SELECT … FOR UPDATE` inside the `@Transactional` repay method. The first insert has no row to lock.

### BR-CRM-009 Profile

Upsert key is `(pharmacy_id, phone)` (`CrmStore.java:26-35`). Age 0..120. Gender null or `Male`, `Female`, `Other`. Consent defaults to false in SQL and in `emptyProfile`. The service does not read `consent` when it inserts a reminder or a campaign.

### BR-CRM-010 Reminders, feedback, campaigns

A reminder or feedback row is written only after the phone is in the directory. Kind, channel, rating, and nps checks are BR-CRM sections in 4.6, 4.8, and 4.10. Campaign `reach` is a snapshot. Later sales do not change it. `sentAt` and reminder `at` are the insert time.

### BR-CRM-011 Summary and campaign sales

```478:478:apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/PatientRules.java
return new Summary(patients.size(), money(lifetime), repeat, 0, money(credit), active, risk, 0, points, rating);
```

`named` is the directory size. `repeat` counts patients with orders > 1. `active30` is days ≤ 30. `atRisk` is days > 60 and orders ≥ 2. `loyaltyPoints` sums available points. `avgRating` is the mean of every feedback rating for the pharmacy, scale 2, or null. The two zeros are `chronic` and `refillsDue`. `PatientControllerTest` and `PatientIT` both expect `summary.chronic` 0.

`campaignSales` adds `payable` for each campaign, for each included sale whose phone is in that campaign's segment today and whose `soldAt` is not before `sentAt` (`PatientRules.java:418-436`). One sale is added once per such campaign.

### BR-CRM-012 Clock and lists

`PatientService.load` passes `Instant.now()` (`PatientService.java:264`). Rules tests pass a fixed instant. Purchase order is `soldAt` descending, then invoice number descending. Ledger order is `at` descending, then `ref` ascending. Patient reminders, feedback, and redemptions on the detail follow `at` descending.

### BR-CRM-013 Profiles that expose the routes

Beans exist on `local`, `prod`, and `identity-it` only. Flyway is enabled on those profiles (`application-local.yml:8-9`, `application-prod.yml:11-12`, `application-identity-it.yml:1-2`) and disabled in the default profile (`application.yml:13-14`). `V19__crm.sql` therefore runs when those profiles migrate.

Confidence: **High**. The rules cite the methods that implement them, and the unit test locks name selection, exclusion, points, tier thresholds, outstanding, repayment rejection, ledger labels, and the absence of `chronic`.

## 6. Data

Flyway script `V19__crm.sql` is the only CRM migration. A search of `apps/pharmacy_server/**/*.sql` shows no later script altering these tables.

`V19__crm.sql:1-2` drops `bill_pay` and replaces it with `pay_mode IN ('cash', 'credit')`. `V15__bills.sql:20` had allowed only `cash`. The effective check is the V19 constraint. `V19__crm.sql:4` adds index `bill_patient_phone` on `bill (pharmacy_id, patient_phone)`.

| Table | Key | Columns that matter | Checks |
| --- | --- | --- | --- |
| `patient_profile` | `(pharmacy_id, phone)` | age, gender, blood_group, dob, address, conditions, allergies, note, consent | phone `^[0-9]{10}$`; age null or 0..120; gender null or Male/Female/Other; consent default false |
| `credit_repayment_counter` | `pharmacy_id` | `last_number` | `last_number > 0` |
| `credit_repayment` | `(pharmacy_id, code)` | phone, amount, mode, note, recorded_at | amount > 0; mode cash/upi/card; phone 10 digits |
| `patient_reminder` | `id` UUID | pharmacy_id, phone, kind, channel, recorded_at | kind refill/adherence/followup/winback; channel whatsapp/sms; phone 10 digits |
| `loyalty_redemption` | `id` UUID | pharmacy_id, phone, points, recorded_at | points > 0; phone 10 digits |
| `crm_campaign` | `id` UUID | pharmacy_id, name, segment, channel, message, offer_label, reach, sent_at | channel whatsapp/sms; reach ≥ 0. Segment has no SQL check |
| `patient_feedback` | `id` UUID | pharmacy_id, phone, rating, nps, comment, recorded_at | rating 1..5; nps null or 0..10; phone 10 digits |

Every CRM table references `pharmacy(id)` `ON DELETE CASCADE`. There is no foreign key from phone to `bill`. There is no `account_id` column on any write. `dob`, address, conditions, allergies, note, comment, message, and offer label are unbounded text. `dob` is `TEXT`, not a date.

Reads of reminders, redemptions, campaigns, and feedback filter `pharmacy_id` and have no secondary index on `pharmacy_id` (primary key is `id`). `credit_repayment` and `patient_profile` lead with `pharmacy_id`, so the pharmacy predicate can use the primary key. Sale and refund reads pull every row for the pharmacy (`JdbcPatientBills.java:25-48`) with no SQL limit. The directory is built in memory on each load (`PatientService.java:224-265`).

Phone handling in storage: plaintext `TEXT`, full 10 digits, no country code, no hash, no mask. The same value is copied into profile, repayment, reminder, redemption, and feedback rows. Bill phones live in billing's `bill.patient_phone` under the same regex.

`sale_return.amount` is what CRM subtracts (`JdbcPatientBills.java:41-48`). Reports prefer the sum of return lines when lines exist (`ReportRules.java:1210-1216`). This document does not claim the two outstanding figures are always equal. See OQ-CRM-002.

N/A for a second CRM database or for JPA entities: persistence is `JdbcClient` only.

Confidence: **High** for columns and checks in `V19__crm.sql`. **Medium** for runtime equality with the reports khata, which is OQ-CRM-002.

## 7. Logging

Not found in `pharmacy_server_crm/src`: no logger and no log call.

The process still attaches a request id. `RequestIdFilter` copies `X-Request-Id` when it matches `^[A-Za-z0-9._-]{1,64}$`, otherwise a random UUID, and puts it on the MDC key `requestId` (`RequestIdFilter.java:24-28`, `RequestIds.java:8-19`). The default pattern prints that MDC value (`application.yml:25-26`). Profile `prod` switches the console to ECS JSON (`application-prod.yml:1-4`).

`ApiExceptionHandler` does not log `ApiProblem`. It logs `Rejected request` plus the request id for `IllegalArgumentException`, without the exception message (`ApiExceptionHandler.java:26-27`). It logs `Unhandled error`, the request id, and the exception for everything else (`ApiExceptionHandler.java:40`). A constraint failure can therefore land in the log with the driver's SQL text. CRM does not redact that.

List, export, and detail return phone, name, address, conditions, and allergies with no audit line in this module.

N/A for domain metrics and traces: this module does not register any.

Confidence: **High**.

## 8. Security

Authentication and authorization are section 4.0 and BR-CRM-004. CSRF is disabled and the session policy is stateless on the chain that serves these routes (`IdentityConfiguration.java:93-96`).

PII in this module:

| Data | Where it goes |
| --- | --- |
| 10-digit phone | Path parameter, every patient and activity JSON, plaintext columns in section 6, `bill.patient_phone`, reports party text when no name is found (`ReportRules.java:348`) |
| Patient name | Directory JSON, campaign `first`, billing `patient_name`. CRM keeps the earliest included name |
| Address, date of birth, blood group, conditions, allergies, note | `patient_profile` and the detail `profile` object |
| Feedback comment | `patient_feedback.comment` and feedback JSON |

There is no mask, tokenization, or field-level encryption in `CrmStore` or `PatientViews`. Export returns the same row shape as the list, for every filtered patient, and writes no audit record. The partner console then puts name and phone into a client-side CSV or text file (`patientsView.ts:51-65`).

`consent` is stored and returned. `remind` and `addCampaign` do not read it (BR-CRM-009). The console reminder button does not call the reminder route; it opens `wa.me` with the phone (`patientsView.ts:41-44`).

Writes do not record which account acted. Repayment, reminder, feedback, redemption, and campaign inserts have no idempotency key, so a retried repayment inserts another row while outstanding still covers it (BR-CRM-008).

This module's source contains no password, token, or API key. Datasource passwords and JWT secrets live in app profile files and are not copied here.

Pharmacy isolation holds for the queries that were read: every store method takes `pharmacyId` from the principal. `PatientIT` shows another approved pharmacy gets an empty list and 404 for the first pharmacy's phone.

Confidence: **High**.

## 9. Testing

| Test | What it locks | What it leaves open |
| --- | --- | --- |
| `PatientRulesTest` | Exclusion of the two reserved names, earliest name, points, tiers, credit outstanding after a return, repayment bounds, ledger labels, no `chronic` segment | Filters, RFM boundaries, aging, campaigns, feedback, profile |
| `PatientControllerTest` | Reader cannot export; updater cannot list; reader can list an empty directory and sees `chronic` 0; updater can export; reader cannot patch | Success bodies for repay, remind, redeem, feedback, campaigns, analytics. Uses a mock store, so SQL is not involved |
| `PatientIT` (`identity-it`, Flyway, `BillDatabase`) | Credit bill creates one patient; reader lists it; updater is forbidden to list; reader is forbidden to export with detail `Patients cannot be updated`; a full return of `INV-0001` sets outstanding to `0.00`; repayment above that balance is 400 `Repayment is more than the balance`; the next credit bill accepts a 10 UPI repayment as `CR-001`; patch saves note and consent; another pharmacy gets 404 and an empty list | Reminders, redemptions, feedback, campaigns, analytics, sort, segment, paging, bad JSON |

`PatientIT` signs staff in with the two permission keys. This document does not copy the fixture phones or the PIN from that test.

Bruno collection `bruno/pharmacy-server/patients/` has list, read, update, repay, remind, redeem, campaign, and feedback. It has no file for export, reminder list, feedback list, or analytics. Several Bruno URLs embed a 10-digit phone; those digits are not repeated here.

No CRM test asserts a sent SMS. `PatientIT` injects `RecordingSmsSender` and uses it for login OTP only (`PatientIT.java:214-222`).

Confidence: **High**.

## 10. Gaps

### Critical

None found. The routes sit behind the bearer chain, and queries use the principal's pharmacy id.

### High

| ID | Category | Evidence |
| --- | --- | --- |
| GAP-CRM-001 | missing functionality | `chronic` is a legal segment and has a campaign name, and `directory` never assigns it. `summary` hardcodes `chronic` and `refillsDue` to 0 (`PatientRules.java:178-201` and `478`). A chronic campaign's reach is 0. |
| GAP-CRM-002 | data integrity | `campaignSales` adds a sale once per campaign whose current segment contains the phone (`PatientRules.java:418-436`). Two `all` campaigns count the later sales twice. Membership is today's segment, not the segment at `sentAt`. |
| GAP-CRM-003 | missing functionality | Reminder and campaign handlers insert a row with a channel and a timestamp (`PatientService.java:116-119` and `171-180`). The module never calls an SMS, WhatsApp, or push sender. `sentAt` is the insert time. |
| GAP-CRM-004 | logging | Section 7. List, detail, and export return phone and clinical profile fields with no audit record of who read them. |
| GAP-CRM-005 | resilience | Writes take no idempotency key (`PatientService` repay, remind, redeem, feedback, addCampaign). A timeout after a successful repayment, followed by a retry, inserts a second `credit_repayment` while balance remains. |

### Medium

| ID | Category | Evidence |
| --- | --- | --- |
| GAP-CRM-006 | security | `consent` is persisted (`V19__crm.sql:17`, patch in `PatientService.java:306-308`) and is not an input to `remind` or `addCampaign`. |
| GAP-CRM-007 | security | The phone is the URL key and the `phone` field on every row (`PatientViews.java:9-11`). The JSON value is the same 10 digits stored in the tables. |
| GAP-CRM-008 | performance | Every list, detail, export, analytics call, and write reloads all bills, returns, profiles, repayments, reminders, redemptions, and feedback, then pages in memory (`PatientService.java:224-265` and `37-51`). |
| GAP-CRM-009 | missing functionality | Redemption inserts `loyalty_redemption` and lowers available points only (`PatientService.java:123-133`). It does not change a bill or a rupee balance. |
| GAP-CRM-010 | validation | Non-integer `nps` is treated as absent and can be stored null (`PatientService.java:141` and `332-336`). Non-boolean `consent` is ignored and the previous value is kept (`PatientService.java:306-308`). |
| GAP-CRM-011 | resilience | The first repayment for a pharmacy inserts `credit_repayment_counter` when the `FOR UPDATE` read finds no row (`CrmStore.java:62-73`). Two concurrent first calls can both insert; the primary key makes one fail, and that failure is the generic 500. |
| GAP-CRM-012 | data integrity | Spent and points ignore returns (BR-CRM-003, BR-CRM-006). `PatientRulesTest` expects points 1 after a 40.00 return on 110.00 of payables. Outstanding does fall. |
| GAP-CRM-013 | rule inconsistency | `credit` remains after the balance is zero (BR-CRM-007). Monetary score is relative to the top spender, so the only included patient is always `high-value` (`PatientRules.java:304-308` and `531-533`). |
| GAP-CRM-014 | contract mismatch | CRM name is the earliest included bill (BR-CRM-003). Reports khata keeps the name on the latest bill (`ReportRules.java:1198-1202`). |
| GAP-CRM-015 | contract mismatch | List `summary` and `aging` ignore the filter; `total` does not (BR-CRM-005). The console binds the stat cards to `summary` while the table uses `patients` (`PatientsPage.tsx:58-62`). |
| GAP-CRM-016 | contract mismatch | The page calls list, read, export, and repay. "Send reminder" is a `wa.me` link (`CreditDialog.tsx:127-136`). Update, remind, redeem, feedback, campaigns, and analytics are unused hooks (`patients.api.ts:123-136`). The route guard requires `patients:read`, so staff who only hold `patients:update` can call export and still get sent to `/dashboard` (`AppRouter.tsx:78` and `254-256`). |

### Low

| ID | Category | Evidence |
| --- | --- | --- |
| GAP-CRM-017 | naming | Export is a GET that requires `patients:update` and returns detail `Patients cannot be updated` (`PatientService.java:54-55`). |
| GAP-CRM-018 | naming | `/pharmacy/patients/export` returns JSON rows. The console button labeled Text calls `downloadExport("pdf")` and writes `patients.txt` (`PatientsPage.tsx:78-81` and `156-160`). |
| GAP-CRM-019 | performance | `patient_reminder`, `loyalty_redemption`, `crm_campaign`, and `patient_feedback` primary keys are the UUID `id` (`V19__crm.sql`). Pharmacy-scoped selects do not have an index on `pharmacy_id`. |
| GAP-CRM-020 | contract mismatch | Oversight buyer count includes every non-empty bill phone (`InsightStore.java:205-209`). CRM drops two names (BR-CRM-002). Oversight `pointsRedeemed` sums redeemed points (`InsightStore.java:231-232`). CRM `loyaltyPoints` sums unredeemed available points (BR-CRM-011). |
| GAP-CRM-021 | data integrity | Inserts do not store the acting account id. Section 6 tables have no such column. |
| GAP-CRM-022 | validation | `PageQuery.parse` runs before the permission check (`PatientController.java:36`). Profile strings, campaign message, and notes have no maximum length in Java or in `V19__crm.sql`. |

Confidence: **High** for each row's code citation. Severity is a reading of impact (money, bulk PII, a field that is always zero), not a separate bug tracker.

## 11. Open Questions

| ID | Question | Why the code does not answer it |
| --- | --- | --- |
| OQ-CRM-001 | Should `daysSince`, lapsed, new, and aging use Asia/Kolkata calendar dates? | The server divides UTC epoch millis by 86_400_000 (`PatientRules.java:318` and `528`). The console formats visit dates in `Asia/Kolkata` (`patientsView.ts:13-19`). Both are implemented. They are not the same boundary. |
| OQ-CRM-002 | Must CRM outstanding equal the reports khata outstanding for the same pharmacy? | CRM subtracts `sale_return.amount` and names the earliest bill. Reports sum return lines when present and name the latest bill (`ReportRules.java:1198-1236`). No test compares the two totals. |

N/A for an owner question: section 1 states what git shows, and there is no CODEOWNERS entry to resolve.

Confidence: **High** that these two are unresolved. **Low** on which behavior a product owner wants.

## 12. Appendix

### Route index

| Method | Path | Permission | Success |
| --- | --- | --- | --- |
| GET | `/pharmacy/patients` | `patients:read` | 200 |
| GET | `/pharmacy/patients/export` | `patients:update` | 200 |
| GET | `/pharmacy/patients/{phone}` | `patients:read` | 200 |
| PATCH | `/pharmacy/patients/{phone}` | `patients:update` | 200 |
| POST | `/pharmacy/patients/{phone}/repayments` | `patients:update` | 201 |
| POST | `/pharmacy/patients/{phone}/reminders` | `patients:update` | 201 |
| POST | `/pharmacy/patients/{phone}/redemptions` | `patients:update` | 201 |
| POST | `/pharmacy/patients/{phone}/feedback` | `patients:update` | 201 |
| GET | `/pharmacy/crm/campaigns` | `patients:read` | 200 |
| POST | `/pharmacy/crm/campaigns` | `patients:update` | 201 |
| GET | `/pharmacy/crm/reminders` | `patients:read` | 200 |
| GET | `/pharmacy/crm/feedback` | `patients:read` | 200 |
| GET | `/pharmacy/crm/analytics` | `patients:read` | 200 |

Handler count is 13. The inventory line that says 14 (`docs/modules/_module-inventory.md` module table) does not match `PatientController`. The inventory route appendix lists the same 13.

### Files read in full

`pharmacy_server_crm` `pom.xml`, all five `src/main` Java files, `V19__crm.sql`, both `src/test` Java files, and `pharmacy_server_app/.../crm/PatientIT.java`.

Related files were read at the cited line ranges: `PatientBills.java`, `JdbcPatientBills.java`, `PageQuery.java`, `Current.java`, `ApiProblem.java`, `ApiExceptionHandler.java`, `ProblemResponses.java`, `Access.java`, `PharmacyPermissions.java`, `IdentityConfiguration.java` (security chain), `JwtFilter.java`, `PharmacyGateFilter.java`, `RequestIdFilter.java`, `RequestIds.java`, `V15__bills.sql`, `BillRules.java` phone and pay-mode checks, `InsightStore.java` patient and CRM queries, `InsightViews.java` CRM records, `ReportStore.java` repayment query, `ReportRules.java` repayment and khata sections, partnerconsole `patients.api.ts`, `model.ts`, `patientsView.ts`, `PatientsPage.tsx` (the data hooks and export), `CreditDialog.tsx` (repay and the WhatsApp link), `AppRouter.tsx` and `routeConfig.tsx` patient route, Bruno files under `bruno/pharmacy-server/patients/`, and the four `application*.yml` files for Flyway and problem details.

### Enumerations

Segments: `all`, `chronic`, `high-value`, `lapsed`, `new`, `credit`, `regular`. Sorts: `spent`, `orders`, `recent`. Repayment modes: `cash`, `upi`, `card`. Bill pay modes that reach this module: `cash`, `credit`. Reminder kinds: `refill`, `adherence`, `followup`, `winback`. Channels: `whatsapp`, `sms`. Genders: `Male`, `Female`, `Other`. Tiers: `New`, `Silver`, `Gold`, `Platinum`. Ledger kinds written by the rules: `debit`, `return`, `repayment`.

### N/A

Schedulers, caches, and outbound messaging are N/A inside this module because the source has none (section 3). A separate CRM database is N/A because the tables share the pharmacy Flyway catalog (section 6).

```json
{"module":"crm","doc_path":"docs/modules/crm.md","endpoints_count":13,"rules_count":13,"gaps":{"critical":0,"high":5,"medium":11,"low":6},"depends_on":["shared","identity","billing"],"used_by":["pharmacy_server_app","partnerconsole","oversight","reports"],"unverified_sections":[],"files_not_reviewed":[]}
```
