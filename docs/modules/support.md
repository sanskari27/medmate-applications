# Module: Support

Evidence date: 2026-12-08. Scope is `apps/pharmacy_server/pharmacy_server_support` plus the identity, shared, and app types those classes call. Behavior below is what the code does. Confidence is High unless a sentence says otherwise.

## 1. Overview

Pharmacy owners, customers, and riders can open a support case, either as a ticket with a category or as a live chat. Platform staff whose subtype is support claim a waiting case, exchange messages, and resolve it. The same module holds a short FAQ list that an approved pharmacy owner can read and that an admin or a support agent can edit, hide, and reorder.

An approved pharmacy owner sees only that pharmacy's cases. A customer or a rider sees only the personal cases they opened (no pharmacy is stored on those rows). An admin can read every case and edit FAQs, and cannot claim, reply, resolve, or open a case. Six pharmacy-oriented FAQs are inserted by the migration.

Technical summary. Java 21 and Spring Boot 3.5.6 (`apps/pharmacy_server/pom.xml:8-10`, `apps/pharmacy_server/pom.xml:52`). Maven artifact `in.medmate:pharmacy_server_support` depends on `pharmacy_server_shared` and `pharmacy_server_identity` (`apps/pharmacy_server/pharmacy_server_support/pom.xml:16-26`) plus Spring Web, JDBC, and WebSocket (`pom.xml:27-38`). The HTTP controller delegates to `SupportService`. `JdbcSupportService` is the implementation on profiles `local`, `prod`, and `identity-it`; `ClosedSupportService` answers on every other profile. Persistence is `JdbcClient`, not JPA. Rules that do not need Spring live in `SupportRules` and `SupportAccess`. After a committed write, `SupportHub` pushes a text frame to allowed WebSocket sessions. There is no JPA, no message broker, and no call into another feature module's service.

Module owner or team. Not found in code. No `CODEOWNERS` file in the repo. Git history for this path ends at `4ddb693` on 2026-12-06, author Sanskar, message "Add image support to support messages". That is a committer, not a declared team. Confidence: Low that the commit author is the owner.

Maturity. Unit tests cover the rule and access types. A `@WebMvcTest` covers status mapping with the service mocked. Two full-process tests (`SupportFlowIT`, `SupportStreamIT`) run on profile `identity-it`. No `TODO`, `FIXME`, or `HACK` in this module. Photo upload, FAQ create, and FAQ reorder are not in those full-process tests. The JDBC store has no test of its own.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound. Nothing else in `apps/pharmacy_server` imports `in.medmate.pharmacy_server.support` from production code. The process is `pharmacy_server_app`, which depends on this artifact (`apps/pharmacy_server/pharmacy_server_app/pom.xml:29`) and component-scans `in.medmate.pharmacy_server`. Callers found in this repo:

- `apps/admin` calls FAQ list/create/update/reorder, case list and detail, JSON messages, claim, and resolve (`apps/admin/src/features/support/support.api.ts:10-51`) and opens `/support/stream` (`apps/admin/src/features/support/useSupportStream.ts:22-30`).
- `apps/partnerconsole` calls FAQ list, case list and detail, create case, JSON messages, and resolve (`apps/partnerconsole/src/features/support/support.api.ts:10-39`) and the same socket (`apps/partnerconsole/src/features/support/useSupportStream.ts:22-30`).
- Bruno requests under `bruno/pharmacy-server/support/` call the HTTP paths. `create-ticket.bru` and `send-message.bru` were read; the other files in that folder were not.
- `SupportFlowIT` and `SupportStreamIT` call the routes on profile `identity-it`.
- Customer and rider account types are accepted by `SupportAccess`. No customer or rider UI in this repo calls `/support`. Confidence: High that no such caller exists under `apps/` TypeScript.

The route appendix lists 11 HTTP handlers and the WebSocket `/support/stream`. Those 11 match `SupportController`. The socket is registered in `SupportConfiguration.java:35-40`.

Outbound. `AccountDirectory.displayNames`, `pharmacyNames`, `load`, and `ownerAccountDisabled` (`apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/session/AccountDirectory.java:29-58`). `AccessTokens.parse` for the socket (`AccessTokens.java:58-71`). `Current.require`, `PageQuery`, `ApiProblem`, and `ProblemResponses` in shared and identity. Postgres tables `support_faq`, `support_case`, and `support_message`, with foreign keys to `pharmacy` and `account`. No cache, queue, mail, push, or HTTP client in this module.

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Admin web app | HTTP JSON | FAQs, all-case desk, claim, reply, resolve | `apps/admin/src/features/support/support.api.ts:10-51` |
| Inbound | Partner console | HTTP JSON | Published FAQs, own-pharmacy cases, open, reply, resolve | `apps/partnerconsole/src/features/support/support.api.ts:10-39` |
| Inbound | Admin and partner console | WebSocket text frames | Auth, then `case.updated` / `message.created` | `useSupportStream.ts:22-30` in both apps; `SupportHub.java:31-37` |
| Inbound | Customer or rider account | HTTP JSON | Open, list, read, reply, resolve a personal case | `SupportAccess.java:63-66`, `JdbcSupportService.java:106-140` |
| Inbound | Bruno collection | HTTP | Manual calls for the same routes | `bruno/pharmacy-server/support/create-ticket.bru:7-26` |
| Outbound | identity `AccountDirectory` | In-process | Display names, pharmacy names, socket principal | `JdbcSupportService.java:177`, `AccountDirectory.java:37-58` |
| Outbound | identity `AccessTokens` | In-process | Verify the socket access token | `SupportSocketHandler.java:81-82`, `AccessTokens.java:58-71` |
| Outbound | identity `JwtFilter`, `PharmacyGateFilter` | Servlet filter | Bearer session and unapproved-pharmacy block on HTTP | `IdentityConfiguration.java:90-126` |
| Outbound | shared `PageQuery`, `ApiProblem` | In-process | Page bounds and HTTP problem bodies | `PageQuery.java:16-22`, `ApiExceptionHandler.java:17-22` |
| Outbound | Postgres | JDBC | FAQ, case, and message rows | `SupportStore.java:41-265` |

```mermaid
flowchart LR
  admin[Admin app]
  partner[Partner console]
  person[Customer or rider HTTP client]
  controller[SupportController]
  service[JdbcSupportService]
  rules[SupportRules and SupportAccess]
  store[SupportStore]
  db[(Postgres)]
  directory[AccountDirectory]
  hub[SupportHub]
  socket[SupportSocketHandler]
  admin --> controller
  partner --> controller
  person --> controller
  controller --> service
  service --> rules
  service --> store
  store --> db
  service --> directory
  service --> hub
  admin --> socket
  partner --> socket
  socket --> directory
  socket --> hub
  hub --> socket
```

On profiles other than `local`, `prod`, and `identity-it`, the JDBC service, the store, and the socket beans are absent. `ClosedSupportService` is the `SupportService` (`ClosedSupportService.java:12-14`).

## 3. What It Contains

`apps/pharmacy_server/pharmacy_server_support/`

| File | Purpose |
| --- | --- |
| `pom.xml` | Module descriptor. Depends on shared, identity, web, JDBC, websocket. |
| `src/main/java/.../web/SupportController.java` | Eleven HTTP handlers under `/support/faqs` and `/support/cases`. |
| `src/main/java/.../web/SupportService.java` | Interface the controller calls. |
| `src/main/java/.../web/JdbcSupportService.java` | Auth checks, rules, store, names, and socket notify. Profiles `local`, `prod`, `identity-it`. |
| `src/main/java/.../web/ClosedSupportService.java` | Every method throws 503. The other profiles. |
| `src/main/java/.../web/SupportViews.java` | JSON records for FAQ, message, case summary, case detail, and case page. |
| `src/main/java/.../web/SupportExceptionHandler.java` | Maps `SupportProblem` to a `ProblemDetail`. |
| `src/main/java/.../access/SupportAccess.java` | Who may read, edit, open, reply, claim, resolve, and connect. |
| `src/main/java/.../access/SupportRules.java` | Kind, category, lengths, photo type, and status transitions. |
| `src/main/java/.../access/SupportProblem.java` | Bad-request or conflict exception used by the rules. |
| `src/main/java/.../store/SupportStore.java` | JDBC reads and writes. Same profiles as the JDBC service. |
| `src/main/java/.../stream/SupportHub.java` | In-memory socket map and event fan-out. |
| `src/main/java/.../stream/SupportSocketHandler.java` | First-frame auth and a 5-second close. |
| `src/main/java/.../config/SupportConfiguration.java` | Hub, socket handler, and `/support/stream` registration. |
| `src/main/resources/db/migration/V5__support.sql` | Tables, indexes, status check, six seed FAQs. |
| `src/main/resources/db/migration/V65__support_personal_cases.sql` | `pharmacy_id` becomes nullable. Index on opener. |
| `src/main/resources/db/migration/V66__support_message_image.sql` | Optional image columns and a pair check. |
| `src/test/java/.../access/SupportRulesTest.java` | Rules unit tests. |
| `src/test/java/.../access/SupportAccessTest.java` | Access unit tests. |

App-module tests that hit this module: `pharmacy_server_app/src/test/java/.../support/web/SupportControllerTest.java`, `SupportFlowIT.java`, `SupportStreamIT.java`, `SupportDatabase.java`.

Key types. `SupportController` maps HTTP and checks that FAQ `published` is present. `JdbcSupportService` is the only writer. `SupportRules.Status` is `WAITING`, `OPEN`, `RESOLVED`, wired as `waiting`, `open`, `resolved` (`SupportRules.java:24-31`). `SupportHub` is not a Spring stereotype; `SupportConfiguration` constructs it.

Configuration, environment, feature flags. This module reads no `medmate.*` key and no environment variable of its own. Not found in code: a support feature flag. What it does depend on:

- Profile `local`, `prod`, or `identity-it` selects the JDBC beans and the socket (`JdbcSupportService.java:27-28`, `SupportStore.java:13-14`, `SupportConfiguration.java:17-18`). Any other profile selects `ClosedSupportService` (`ClosedSupportService.java:12-13`).
- Those three profiles also register identity's security chain and a UTC `Clock` (`IdentityConfiguration.java:34-40`). The JDBC service stamps `created_at`, `updated_at`, and `resolved_at` from that clock (`JdbcSupportService.java:60`, `JdbcSupportService.java:211`).
- Process multipart limits are 6MB per file and 40MB per request (`apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:16-18`). The photo rule then rejects a body over 2_000_000 bytes (`SupportRules.java:20`, `SupportRules.java:121-123`).
- Flyway is off by default and on for `local`, `prod`, and `identity-it` (`application.yml:13-14`, `application-local.yml:8-9`, `application-prod.yml:11-12`, `application-identity-it.yml:1-2`). No custom Flyway location is set in those files. `SupportFlowIT` sees the six seed FAQs, so these scripts run on `identity-it` (`SupportFlowIT.java:74-75`).
- The socket verifies tokens with identity's JWT MAC. Secret keys, values not copied: `medmate.jwt.secret` at `application-local.yml:13` and `application-identity-it.yml:11`; `MEDMATE_JWT_SECRET` at `application-prod.yml:16`. Datasource passwords are process config (`spring.datasource.password` at `application-local.yml:7`, `SPRING_DATASOURCE_PASSWORD` at `application-prod.yml:10`) and are not read by this module.

Scheduled jobs. N/A, because this module has no `@Scheduled` method and no broker consumer. The socket starts one daemon thread named `support-socket-auth` and schedules a 5-second close per connection (`SupportSocketHandler.java:31-48`). That executor has no shutdown method in this module.

## 4. Interfaces: Requests and Responses

Auth below is the chain on `local`, `prod`, and `identity-it`. CSRF is disabled and the session policy is stateless (`IdentityConfiguration.java:92-96`). `/support/stream` is `permitAll` at the HTTP layer (`IdentityConfiguration.java:97-114`). Every other path requires an authenticated request.

Shared HTTP errors for every controller route on those profiles:

| Status | Trigger | Body |
| --- | --- | --- |
| 401 | No `Authorization: Bearer` token. The filter continues, then the chain's entry point rejects the unauthenticated request. | `ProblemResponses.write`: `type` `about:blank`, `title` `Unauthorized`, `status` 401, `detail` `Sign in is required`, `requestId`. Content-Type `application/problem+json`. (`IdentityConfiguration.java:116-122`, `ProblemResponses.java:18-29`) |
| 401 | Bearer token present, `AccessTokens.parse` returns null, the account row is missing, or the account is disabled. | Same shape, `detail` `Session was not accepted`. (`JwtFilter.java:44-73`) |
| 401 | Pharmacy staff whose owner account is disabled. | Same shape, `detail` `This pharmacy is restricted.` (`JwtFilter.java:75-78`) |
| 403 | Account type pharmacy and verification status is not approved. `/support` is not on the gate allow-list. | `title` `Forbidden`, `detail` `Pharmacy is not approved`. (`PharmacyGateFilter.java:27-34`) |
| 403 | `SupportAccess` returns false. | `ApiProblem`: `title` `Forbidden`, `detail` `This action is not allowed.`, plus `requestId`. (`JdbcSupportService.java:336-338`, `ApiExceptionHandler.java:17-22`) |
| 500 | An exception that is not `ApiProblem`, `SupportProblem`, `IllegalArgumentException`, or an `ErrorResponse`. | `title` `Unexpected error`, `detail` `Unexpected error`, `requestId`. The exception is logged. (`ApiExceptionHandler.java:34-44`) |

`requestId` is the `X-Request-Id` request attribute when it matches `^[A-Za-z0-9._-]{1,64}$`; otherwise a new UUID (`RequestIds.java:7-19`, `ProblemResponses.java:32-38`).

On every other profile, `OpenSecurityConfig` permits all requests and the JWT filter is not registered (`OpenSecurityConfig.java:12-20`, `IdentityConfiguration.java:34`). `Current.require` then returns 401 `Sign in is required` when the principal is not an `AccountPrincipal` (`Current.java:12-17`). A principal that is an `AccountPrincipal` reaches `ClosedSupportService` and gets 503 `title` `Unavailable`, `detail` `Support is not available.` (`ClosedSupportService.java:69-71`).

`SupportProblem` (rules) becomes 400 `title` `Bad request` or 409 `title` `Conflict`, `detail` equal to the exception message, plus `requestId` (`SupportExceptionHandler.java:17-24`). `ApiProblem` uses the status and title stored on the exception (`ApiExceptionHandler.java:17-22`). Neither handler sets `instance`.

Malformed JSON, a non-UUID path id, and a file over the 6MB servlet limit are not mapped in this module. `ApiExceptionHandler` rethrows an `ErrorResponse` (`ApiExceptionHandler.java:35-37`) and problem details are enabled (`application.yml:21-23`). The exact status text for those three cases is not asserted by a support test. Confidence: Low for the body a client sees.

Pagination, sort, filter, idempotency, rate limit, versioning. Only `GET /support/cases` takes `page` and `size`. Order is fixed. There is no status, assignee, or text filter on any route. Not found in code: an idempotency key, a rate limiter, or a path version. Repeating `POST /support/cases` inserts another row. Success status for every controller method is 200. Nothing sets 201. `SupportFlowIT` asserts `HttpStatus.OK` (`SupportFlowIT.java:229-232`).

Timestamps are `Instant` fields on the view records. No support test asserts the JSON encoding. Confidence: Medium that Spring Boot's default `ObjectMapper` writes an ISO-8601 string. Null `pharmacyId`, `assigneeId`, `assigneeName`, `resolvedAt`, and `imageUrl` are omitted or sent as JSON null by Jackson's default inclusion. This module does not set `@JsonInclude`. A missing display name becomes `""` (`JdbcSupportService.java:308-312`). `pharmacyName` is `""` when `pharmacyId` is null (`JdbcSupportService.java:284-288`).

### GET /support/faqs

Auth. Shared errors, then `SupportAccess.faqs`: approved pharmacy owner, admin, or staff subtype `SUPPORT` (`SupportAccess.java:15-17`, `SupportAccess.java:68-86`). Customers, riders, pharmacy staff, other staff subtypes, unapproved owners, and disabled accounts are 403.

Request. No query or body.

Success. 200, a JSON array of `{id: uuid, question: string, answer: string, position: int, published: boolean}`, ordered by `position`, then `id` (`SupportStore.java:41-45`, `SupportViews.java:11`). Owners receive `published = true` only. Admin and support staff receive unpublished rows too (`JdbcSupportService.java:44-49`).

Other errors. None beyond the shared set. The JDBC method does not throw 404.

Example.

```http
GET /support/faqs
Authorization: Bearer <access-token>
```

```json
[
  {
    "id": "00000000-0000-4000-8000-000000000101",
    "question": "How do I add a new medicine to inventory?",
    "answer": "Go to Inventory, then add a product or record a purchase.",
    "position": 1,
    "published": true
  }
]
```

The answer text above is shortened. The stored answer is the seed row (`V5__support.sql:41-48`).

### POST /support/faqs

Auth. Shared errors, then `SupportAccess.editFaqs` (admin or `SUPPORT` staff). Owners are 403 (`SupportAccess.java:19-21`).

Request body `FaqRequest` (`SupportController.java:107`). Unknown JSON properties: not asserted here.

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `question` | string | required | Trimmed, not blank, length ≤ 300 | none |
| `answer` | string | required | Trimmed, not blank, length ≤ 4000 | none |

Success. 200, one `FaqView`. `published` is true. `position` is `max(position) + 1`, or 1 when the table is empty (`SupportStore.java:59-77`). `id` is a random UUID.

Errors. 400 `Question is required.`, `Answer is required.`, `Question is too long.`, or `Answer is too long.` (`SupportRules.java:134-143`).

Example. `POST /support/faqs` with `{"question":"How do I renew?","answer":"Open Subscription."}` returns 200 and `published: true`.

### PATCH /support/faqs/{id}

Auth. Same as create.

Path. `id` UUID.

Body `FaqUpdate` (`SupportController.java:109`).

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `question` | string | required | Same as create | none |
| `answer` | string | required | Same as create | none |
| `published` | boolean | required | JSON null is 400 before the service runs | none |

There is no partial update. Hiding a FAQ still sends the current question and answer. The full-process test does that (`SupportFlowIT.java:132-146`).

Success. 200, the updated `FaqView`. `position` is unchanged. `updated_at` is set (`SupportStore.java:80-92`).

Errors. 400 `title` `Bad request`, `detail` `Published is required.` when `published` is null (`SupportController.java:44-46`). 400 from the question and answer rules. 404 `FAQ was not found.` when the id is missing (`JdbcSupportService.java:72-74`, `JdbcSupportService.java:352-354`).

Example. `PATCH /support/faqs/00000000-0000-4000-8000-000000000101` with the existing question and answer and `"published": false` returns 200 and `published: false`. An owner list then omits that row (`SupportFlowIT.java:144-146`).

### POST /support/faqs/order

Auth. Same as create.

Body `FaqOrder` (`SupportController.java:111`): `ids`, array of UUID. Required in the sense that null, a wrong length, or a set that is not exactly every current FAQ id returns 400 `FAQ order is incomplete.` (`JdbcSupportService.java:86-89`). Duplicates fail that set check because the list size would not match the set of existing ids.

Success. 200, the full FAQ array in the new order. Positions are rewritten to `1..n` in the submitted order (`JdbcSupportService.java:90-93`). `updated_at` is not changed (`SupportStore.java:95-99`).

Errors. 400 as above. No 404 for an unknown id; a foreign id fails the set check.

Example. `POST /support/faqs/order` with `{"ids":["<every faq uuid, first to last>"]}` returns 200 and the first item has `position` 1.

### POST /support/cases

Auth. Shared errors, then `SupportAccess.createCase`: approved owner, active customer, or active rider (`SupportAccess.java:27-29`). Admin, `SUPPORT` staff, other staff, pharmacy staff, and unapproved owners are 403. The unit test records that (`SupportAccessTest.java:26`, `SupportAccessTest.java:47-52`, `SupportAccessTest.java:65`, `SupportAccessTest.java:79`).

Body `CaseRequest` (`SupportController.java:113`).

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `kind` | string | required | `chat` or `ticket` | none |
| `subject` | string | required | Trimmed, not blank, length ≤ 140 | none |
| `category` | string | required for `ticket`, ignored for `chat` | Must be one of the lists below | none |
| `details` | string | optional | Blank becomes no message. Otherwise trimmed, length ≤ 4000 | no first message |

Category lists (`SupportRules.java:11-15`, `SupportRules.java:46-54`):

- Pharmacy owner, and a null account type: `Billing`, `Inventory`, `Online store`, `Payments`, `Account`, `Other`.
- Customer: `Orders`, `Delivery`, `Prescriptions`, `Payments`, `Account`, `Other`.
- Rider: `Orders`, `Payout`, `Account`, `Safety`, `Other`.

Success. 200, a case detail. New status is `waiting`. `assigneeId` and `assigneeName` are null. `resolvedAt` is null. `ticketNumber` is `TKT-` plus the database identity (`JdbcSupportService.java:291-305`, `SupportStore.java:102-128`). `messages` contains one item when ticket details are non-blank, and is empty for chat or blank details (`JdbcSupportService.java:108-110`, `SupportRules.java:56-66`). Pharmacy id is the caller's pharmacy for account type `PHARMACY`, and null for customer and rider (`JdbcSupportService.java:106`). After commit, sockets receive `case.updated`.

Errors. 400 `Support case kind is not recognised.`, `Category is not recognised.`, `Subject is required.`, `Subject is too long.`, or `Details are too long.`

Example.

```http
POST /support/cases
Authorization: Bearer <access-token>
Content-Type: application/json

{"kind":"ticket","subject":"GST rate","category":"Billing","details":"One line is wrong."}
```

```json
{
  "id": "00000000-0000-4000-8000-000000000401",
  "ticketNumber": "TKT-1",
  "pharmacyId": "00000000-0000-4000-8000-000000000301",
  "pharmacyName": "Sri Sai Medicals",
  "openedByName": "Ada",
  "subject": "GST rate",
  "category": "Billing",
  "status": "waiting",
  "assigneeId": null,
  "assigneeName": null,
  "createdAt": "2026-12-08T12:00:00Z",
  "resolvedAt": null,
  "messages": [
    {
      "id": "00000000-0000-4000-8000-000000000402",
      "authorId": "00000000-0000-4000-8000-000000000311",
      "authorName": "Ada",
      "body": "One line is wrong.",
      "createdAt": "2026-12-08T12:00:00Z",
      "imageUrl": null
    }
  ]
}
```

Ids and the timestamp are illustrative. The full-process test asserts `waiting`, a `TKT-` prefix, and one message body (`SupportFlowIT.java:90-94`). A customer ticket with category `Inventory` is 400 (`SupportFlowIT.java:156-161`). Chat with subject `Need a person` returns category `Live chat` and zero messages (`SupportFlowIT.java:101-106`).

### GET /support/cases

Auth. Shared errors, then `SupportAccess.listCases` (FAQ readers, plus active customer or rider) (`SupportAccess.java:23-25`).

Query.

| Param | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `page` | string, parsed as int | optional | Integer ≥ 1. Blank or non-numeric is 400 | `1` |
| `size` | string, parsed as int | optional | Integer from 1 to 100 inclusive | `25` |

`PageQuery.parse` (`PageQuery.java:9-22`). 400 `detail` `Page is not valid` (`PageQuery.java:55-57`). The slice test asserts `size=0` (`SupportControllerTest.java:62-66`). Offset is `(page - 1) * size` (`PageQuery.java:12-14`).

Success. 200, `{cases: CaseSummary[], page: int, size: int, total: int}` (`SupportViews.java:45`). Each summary has the case-detail fields except `messages`. Sort is `created_at DESC, id DESC` (`SupportStore.java:138-153`).

Who is in the list (`JdbcSupportService.java:122-140`):

- Admin or `SUPPORT` staff (`editFaqs`): every case, `COUNT(*)` with no pharmacy predicate.
- Pharmacy owner: `pharmacy_id` equals their pharmacy.
- Customer or rider: `opened_by` equals them and `pharmacy_id` is null.

A page past the end is an empty `cases` array and the real `total`. That empty page is what the SQL `OFFSET` returns. Not covered by a test. Confidence: High from the SQL.

Errors. 400 for a bad page. 403 when list access is false.

Example. `GET /support/cases?page=1&size=25` returns `page` 1, `size` 25, and `cases` as an array (`SupportControllerTest.java:50-58`, `SupportFlowIT.java:96-99`).

### GET /support/cases/{id}

Auth. Shared errors, then list access, then `SupportAccess.readCase` (`JdbcSupportService.java:144-151`, `SupportAccess.java:31-38`).

- Admin or `SUPPORT` staff: any case.
- Owner: `pharmacy_id` equals their pharmacy. A personal case (`pharmacy_id` null) is 403.
- Customer or rider: `pharmacy_id` is null and `opened_by` is themselves. Another person's case is 403 (`SupportFlowIT.java:186-188`).

Success. 200, case detail including every message, oldest first (`SupportStore.java:254-263`). Each message's image is a `data:<type>;base64,<bytes>` URL, or null (`SupportRules.java:127-131`).

Errors. 404 `Support case was not found.` (`JdbcSupportService.java:348-350`). 403 when `readCase` is false.

Example. `GET /support/cases/00000000-0000-4000-8000-000000000401` returns the same shape as create.

### POST /support/cases/{id}/messages (JSON)

Consumes `application/json` (`SupportController.java:79-83`). Passes a null image.

Auth. List access, then `SupportAccess.reply` (`JdbcSupportService.java:159-165`, `SupportAccess.java:41-48`).

- `SUPPORT` staff: any case, including one they have not claimed.
- Owner: their pharmacy's case.
- Customer or rider: their own personal case.
- Admin: 403. `reply` is false for admin (`SupportAccessTest.java:63`).

Body `MessageRequest`: `text` string. Required when there is no photo. Trimmed, not blank, length ≤ 4000 (`SupportRules.java:90-106`).

Success. 200, one `MessageView`: `{id, authorId, authorName, body, createdAt, imageUrl}`. `imageUrl` is null. The case status is not changed. After commit, sockets receive `message.created` and `case.updated` (`JdbcSupportService.java:178-183`).

Errors. 400 `Message is required.` or `Message is too long.` 404 unknown case. 409 `This chat is already resolved.` when the status is already resolved (`SupportRules.java:76-80`) or when the insert matches zero rows because the row is resolved (`SupportStore.java:213-228`, `JdbcSupportService.java:174-176`). The full-process test asserts that 409 (`SupportFlowIT.java:128-130`).

Reply is allowed while status is `waiting` or `open` (`SupportRulesTest.java:71-76`). Claim is not required.

Example. `POST /support/cases/<id>/messages` with `{"text":"We corrected the slab."}` returns 200 and that body (`SupportFlowIT.java:120-122`).

### POST /support/cases/{id}/messages (multipart)

Consumes `multipart/form-data` (`SupportController.java:85-95`). Same auth, success record, and conflict rule as JSON.

| Part | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `text` | form string | optional | Same length rules when non-blank. Blank or missing is allowed only when a photo is stored | empty caption |
| `image` | file | optional | Empty or missing is treated as no photo. Otherwise JPEG, PNG, or WebP, ≤ 2_000_000 bytes | no photo |

`image/jpg` is stored as `image/jpeg`. A content-type parameter after `;` is stripped (`SupportRules.java:108-124`). The unit test covers `image/jpg; charset=binary` (`SupportRulesTest.java:102-103`). The servlet can accept a file up to 6MB before this rule runs (`application.yml:16-18`). Both parts missing, or text blank and no photo, is 400 `Message is required.`

Success body includes `imageUrl` as a data URL. The stored `body` is `""` when the caption is blank (`SupportRules.java:98-102`). The database check requires image type and bytes together, types `image/jpeg`, `image/png`, or `image/webp`, and length 1..2000000 (`V66__support_message_image.sql:4-10`).

`image.getBytes()` is declared as throwing `IOException` (`SupportController.java:91-92`). That exception is not an `ErrorResponse` in this module's handler, so it becomes the shared 500. Not covered by a test.

No in-repo client posts this content type. Admin and partner message calls send JSON (`support.api.ts` in both apps). Both UIs render `imageUrl` when it is present. No support test posts a file.

Example. A multipart body with part `image` (`Content-Type: image/png`, bytes under the limit) and no `text` returns 200, `body` `""`, and `imageUrl` starting with `data:image/png;base64,`.

### POST /support/cases/{id}/claim

Auth. `SupportAccess.claim` is `SUPPORT` staff only (`SupportAccess.java:51-53`). Admin is 403 (`SupportFlowIT.java:116-118`). No request body. The controller does not declare `@RequestBody`.

Success. 200, case detail with `status` `open` and `assigneeId` the caller. `assigneeName` comes from `AccountDirectory`. The full-process test expects the staff display name `Nia` (`SupportFlowIT.java:108-110`). After commit, `case.updated`.

Errors. 404 unknown case. 409 `This chat has already been picked up.` when status is not `waiting` (`SupportRules.java:69-73`) or when the conditional update matches zero rows (`SupportStore.java:186-196`, `JdbcSupportService.java:194-196`). A second claim by the same agent is 409 (`SupportFlowIT.java:112-114`). Resolve is not required to have happened; any non-waiting status takes this path at the rules layer. A resolved case fails `claim` before the SQL, because status is not `waiting`.

Example. `POST /support/cases/<id>/claim` with an empty JSON object returns 200 and `"status": "open"`.

### POST /support/cases/{id}/resolve

Auth. `SupportAccess.resolve` is the same predicate as reply (`SupportAccess.java:55-57`). Admin is 403. The opener can resolve. No request body.

Success. 200, case detail with `status` `resolved` and `resolvedAt` set. The assignee is left as it was (`SupportRules.java:83-87`, `SupportStore.java:199-210`). `resolved_by` is stored as the caller and is not a field on `CaseDetail` (`SupportViews.java:30-43`). Waiting cases can be resolved without a claim: the rules reject only `RESOLVED`, and the SQL accepts any status other than `resolved`. After commit, `case.updated`.

Errors. 404 unknown case. 409 `This chat is already resolved.` from the rules or from a zero-row update.

Example. `POST /support/cases/<id>/resolve` returns 200 and `"status": "resolved"`. The full-process test resolves as the pharmacy owner after a support reply (`SupportFlowIT.java:124-126`).

### WebSocket /support/stream

Registered only on `local`, `prod`, and `identity-it` (`SupportConfiguration.java:35-40`). Allowed origin patterns are `*` (`SupportConfiguration.java:39`). The HTTP security chain permits this path without a bearer header (`IdentityConfiguration.java:100`). What an upgrade does on the closed profile is not tested. Not found in code: a handler registration outside `SupportConfiguration`.

Handshake. No auth query parameter. The server waits 5 seconds (`SupportSocketHandler.java:47-48`). The client must send one text frame `{"type":"auth","accessToken":"<jwt>"}`. Admin and partner do that on open (`useSupportStream.ts:25`). Further text frames after success are ignored (`SupportSocketHandler.java:54-56`).

Accept when `AccessTokens.parse` returns an account id (`AccessTokens.java:58-71`: MAC verify, expiration strictly after now, subject is a UUID; any exception returns null), `AccountDirectory.load` returns a principal, `ownerAccountDisabled` is false, and `SupportAccess.connect` is true (`SupportSocketHandler.java:81-91`). `connect` is `listCases` (`SupportAccess.java:59-61`). Failure, bad JSON, or the timeout closes the socket with `CloseStatus.POLICY_VIOLATION` (`SupportSocketHandler.java:94-98`). The full-process test sees a close for token `not-a-token` and a `ready` frame for a pharmacy owner (`SupportStreamIT.java:66-81`).

Success frame, exact bytes: `{"type":"ready"}` (`SupportSocketHandler.java:72`).

Server events, JSON object (`SupportHub.java:39-47`):

| Field | Type | When |
| --- | --- | --- |
| `type` | string | `case.updated` or `message.created` |
| `caseId` | string UUID | always |
| `pharmacyId` | string UUID or null | null for a personal case |
| `openedBy` | string UUID or null | the opener; insert always sets a non-null opener |

A connection receives the frame only when `SupportAccess.readCase` is true for that pharmacy and opener (`SupportHub.java:51-54`). A support reply on a pharmacy chat is delivered to that pharmacy's owner socket (`SupportStreamIT.java:83-84`). The event does not include message text.

Create, claim, resolve, and a new message schedule the push after commit (`JdbcSupportService.java:113`, `JdbcSupportService.java:178-181`, `JdbcSupportService.java:199`, `JdbcSupportService.java:216`). A message schedules both event types.

## 5. Business Rules and Validations

The same status words are enforced in `SupportRules`, in the conditional SQL, and in the check constraint. Length limits for text are enforced only in `SupportRules`. The image type and the 2_000_000-byte cap are enforced in `SupportRules` and again by `support_message_image_pair`.

| ID | Rule | Type | Where enforced | Failure |
| --- | --- | --- | --- | --- |
| BR-SUPPORT-001 | An HTTP call needs an account session. | authorization | `JwtFilter.java:38-42`; entry point `IdentityConfiguration.java:116-122`. On the closed profile, `Current.java:12-17` | 401 `Sign in is required` |
| BR-SUPPORT-002 | A bearer token that fails `AccessTokens.parse`, a missing account, or a disabled account is rejected. Pharmacy staff of a restricted owner are rejected. | authorization | `JwtFilter.java:44-78`; parse `AccessTokens.java:58-71` | 401 `Session was not accepted` or `This pharmacy is restricted.` |
| BR-SUPPORT-003 | A pharmacy account that is not approved cannot call `/support`. | authorization | `PharmacyGateFilter.java:27-34`. `SupportAccess.owner` also requires `APPROVED` (`SupportAccess.java:68-74`) | 403 `Pharmacy is not approved` from the gate, so the access detail is not what that caller sees |
| BR-SUPPORT-004 | FAQ read is an approved owner, an admin, or staff subtype `SUPPORT`, and the account is not disabled. | authorization | `SupportAccess.java:15-17`, `SupportAccess.java:68-90` | 403 `This action is not allowed.` |
| BR-SUPPORT-005 | Readers who cannot edit FAQs get published rows only. Admin and support staff get every row. | authorization | `JdbcSupportService.java:44-49`; SQL `SupportStore.java:41-44` | Hidden rows are absent from the owner array. Not an error |
| BR-SUPPORT-006 | Only an admin or `SUPPORT` staff may create, update, or reorder FAQs. | authorization | `SupportAccess.java:19-21`; `JdbcSupportService.java:55`, `69`, `83` | 403 |
| BR-SUPPORT-007 | Question is required, trimmed, at most 300 characters. Answer is required, trimmed, at most 4000. | validation | `SupportRules.java:134-143` | 400 with `Question is required.`, `Answer is required.`, `Question is too long.`, or `Answer is too long.` |
| BR-SUPPORT-008 | A new FAQ is inserted published, at `max(position)+1`. | default | `SupportStore.java:59-77` | No client-facing failure. Two concurrent creates can pick the same position. See GAP-SUPPORT-008 |
| BR-SUPPORT-009 | Patch requires a non-null `published`. Question and answer are still required. | validation | `SupportController.java:44-46`; `SupportRules.faq` | 400 `Published is required.` or the FAQ text errors |
| BR-SUPPORT-010 | Reorder `ids` must be exactly the set of existing FAQ ids, same length. Positions become 1..n in that order. | validation | `JdbcSupportService.java:86-93` | 400 `FAQ order is incomplete.` |
| BR-SUPPORT-011 | A case may be opened by an approved owner, an active customer, or an active rider. | authorization | `SupportAccess.java:27-29`, `SupportAccess.java:63-74` | 403 |
| BR-SUPPORT-012 | `kind` must be `chat` or `ticket`. | validation | `SupportRules.java:57-62` | 400 `Support case kind is not recognised.` |
| BR-SUPPORT-013 | Chat stores category `Live chat`, ignores the submitted category and details, and stores no first message. Subject is still required. | default | `SupportRules.java:57-59`; `JdbcSupportService.java:108-110` | Subject errors as BR-SUPPORT-015. Extra fields are dropped, not rejected |
| BR-SUPPORT-014 | A ticket category must be in the list for that account type. | validation | `SupportRules.java:46-65` | 400 `Category is not recognised.` Customer `Inventory` is rejected (`SupportFlowIT.java:156-161`) |
| BR-SUPPORT-015 | Subject is required, trimmed, at most 140 characters. Non-blank ticket details are trimmed, at most 4000, and become the first message. | validation | `SupportRules.java:146-162` | 400 `Subject is required.`, `Subject is too long.`, or `Details are too long.` |
| BR-SUPPORT-016 | A pharmacy opener stores that pharmacy id. A customer or rider stores null. `opened_by` is the caller. | constraint | `JdbcSupportService.java:106-107`; column nullability `V65__support_personal_cases.sql:1` | No separate error. The wrong audience then fails read/reply |
| BR-SUPPORT-017 | A new case is `waiting`, with no assignee. The identity value is returned as `TKT-` plus the number. | default | `SupportStore.java:102-128`; prefix `JdbcSupportService.java:295` | Database failure would be the shared 500. Not asserted |
| BR-SUPPORT-018 | Admin and support staff list every case. An owner lists that pharmacy. A customer or rider lists only personal cases they opened. | authorization | `JdbcSupportService.java:122-140`. The all-case branch calls `editFaqs` | 403 if list access is false. Otherwise the other rows are omitted |
| BR-SUPPORT-019 | `page` defaults to 1, `size` defaults to 25, and `size` must be 1..100. Order is `created_at DESC, id DESC`. No status or text filter. | validation | `PageQuery.java:9-22`; `SupportStore.java:138-153` | 400 `Page is not valid` |
| BR-SUPPORT-020 | One case is readable by admin or support staff always; by an owner only for that pharmacy; by a customer or rider only for their own personal case. | authorization | `SupportAccess.java:31-38`; `JdbcSupportService.java:148-151` | 403, or 404 if the id does not exist (the 404 is thrown before the audience check, `JdbcSupportService.java:148-150`) |
| BR-SUPPORT-021 | Reply is allowed for support staff on any case, for the owner on that pharmacy's case, and for the customer or rider on their personal case. Admin cannot reply. Claim is not required. | authorization | `SupportAccess.java:41-48`; `JdbcSupportService.java:163-165` | 403 |
| BR-SUPPORT-022 | A resolved case accepts no new message. | state transition | `SupportRules.java:76-80` and `SupportStore.java:213-241` | 409 `This chat is already resolved.` |
| BR-SUPPORT-023 | Message text is required unless a photo is stored. Text is trimmed and at most 4000 characters. A photo with a blank caption stores `body` `""`. | validation | `SupportRules.java:90-106`; controller `SupportController.java:89-94` | 400 `Message is required.` or `Message is too long.` |
| BR-SUPPORT-024 | A photo must be JPEG, PNG, or WebP after `image/jpg` is normalized and parameters are stripped, and at most 2_000_000 bytes. | validation | `SupportRules.java:108-124`; SQL `V66__support_message_image.sql:4-10` | 400 `Photo must be a JPEG, PNG, or WebP.` or `Photo is too large.` A file over 6MB fails in the servlet before this rule |
| BR-SUPPORT-025 | Only `SUPPORT` staff can claim, and only from `waiting`. Status becomes `open` and `assignee_id` becomes the caller. | state transition | `SupportAccess.java:51-53`; `SupportRules.java:69-74`; `SupportStore.java:186-196` | 403, or 409 `This chat has already been picked up.` |
| BR-SUPPORT-026 | Resolve uses the reply audience. `waiting` or `open` can be resolved without a claim. A second resolve conflicts. `resolved_by` and `resolved_at` are stored. | state transition | `SupportAccess.java:55-57`; `SupportRules.java:83-88`; `SupportStore.java:199-210` | 403, or 409 `This chat is already resolved.` |
| BR-SUPPORT-027 | Outside `local`, `prod`, and `identity-it`, every support operation is unavailable. | constraint | `ClosedSupportService.java:69-71` | 503 `Support is not available.` after a principal is present |
| BR-SUPPORT-028 | The socket must receive a valid `auth` frame within 5 seconds, and the account must be allowed to list cases. | authorization | `SupportSocketHandler.java:47-72`, `SupportSocketHandler.java:81-91` | Close with policy violation. No HTTP body |
| BR-SUPPORT-029 | `case.updated` and `message.created` go only to sockets that pass `readCase` for that pharmacy and opener. | authorization | `SupportHub.java:31-54` | The frame is skipped. A send failure drops that connection (`SupportHub.java:55-59`) |
| BR-SUPPORT-030 | Stored status is only `waiting`, `open`, or `resolved`. | constraint | `V5__support.sql:23`; enum `SupportRules.java:24-31` | A value outside the check cannot be inserted by this store. `Status.parse` would throw `IllegalArgumentException`, which the shared handler maps to 400 and logs at warn (`ApiExceptionHandler.java:25-31`) |

`SupportRules.claim`, `reply`, and `resolve` return a new `Phase`. `JdbcSupportService` ignores the return value and writes the new status in SQL. The guards match: claim requires `waiting` in both places; reply and resolve reject `resolved` in both places. The SQL is the race guard. Two claims that both read `waiting` still produce one success and one 409, because the update requires `status = 'waiting'` and checks the row count (`SupportStore.java:186-196`).

Pharmacy permission keys `support:read` and `support:write` are not read by `SupportAccess`. See GAP-SUPPORT-001.

## 6. Data Used and Produced

Reads.

| Source | Fields used | When |
| --- | --- | --- |
| `support_faq` | `id`, `question`, `answer`, `position`, `published` | FAQ list, reorder check, reload after write |
| `support_case` | `id`, `ticket_number`, `pharmacy_id`, `opened_by`, `subject`, `category`, `status`, `assignee_id`, `created_at`, `resolved_at`, `resolved_by` | List, detail, claim, resolve, message guard |
| `support_message` | `id`, `case_id`, `author_id`, `body`, `created_at`, `image_type`, `image_bytes` | Case detail. List does not load messages |
| `account` via `AccountDirectory.displayNames` | display name for opener, assignee, and authors | Summaries, detail, the new message view |
| `pharmacy` via `AccountDirectory.pharmacyNames` | pharmacy name | Summaries and detail when `pharmacy_id` is not null |
| Access token | account id | HTTP filter and socket auth. This module does not persist the token |

`resolved_by` is selected into `CaseRow` (`SupportStore.java:25-36`, `SupportStore.java:267-271`) and is not copied onto `CaseDetail`.

Writes.

| Write | Condition |
| --- | --- |
| Insert `support_faq` | Admin or support staff creates an FAQ. `published` true |
| Update `support_faq` question, answer, published, `updated_at` | FAQ patch |
| Update `support_faq.position` only | Reorder |
| Insert `support_case` status `waiting` | Create. `ticket_number` is `GENERATED ALWAYS AS IDENTITY` (`V5__support.sql:13`) |
| Insert `support_message` | Non-blank ticket details, or a later message, and the case is not resolved |
| Update case to `open` and set `assignee_id` | Claim while `waiting` |
| Update case to `resolved`, set `resolved_at` and `resolved_by` | Resolve while not resolved |

No delete statement in this module. Deleting a pharmacy deletes its cases (`pharmacy_id` `ON DELETE CASCADE`, `V5__support.sql:14`). Deleting a case deletes its messages (`ON DELETE CASCADE`, `V5__support.sql:31`). `opened_by`, `author_id`, `assignee_id`, and `resolved_by` reference `account` with no `ON DELETE` clause (`V5__support.sql:15-22`, `V5__support.sql:32`).

Models.

`support_faq` (`V5__support.sql:1-9`): `id` UUID primary key; `question` and `answer` text not null; `position` int not null; `published` boolean not null default true; `created_at` and `updated_at` timestamptz not null. No unique constraint on `position`. No length check in SQL.

`support_case` (`V5__support.sql:11-27`, `V65__support_personal_cases.sql:1-3`): `id` UUID primary key; `ticket_number` bigint identity unique; `pharmacy_id` UUID null, foreign key to `pharmacy`; `opened_by` UUID not null, foreign key to `account`; `subject` and `category` text not null; `status` text not null; `assignee_id` UUID null; `created_at` timestamptz not null; `resolved_at` timestamptz null; `resolved_by` UUID null. Check: `status IN ('waiting', 'open', 'resolved')` (`V5__support.sql:23`). Indexes: `(created_at DESC, id DESC)`, `(pharmacy_id, created_at DESC)`, `(opened_by, created_at DESC)`.

`support_message` (`V5__support.sql:29-37`, `V66__support_message_image.sql:1-11`): `id` UUID primary key; `case_id` UUID not null; `author_id` UUID not null; `body` text not null; `created_at` timestamptz not null; `image_type` text null; `image_bytes` bytea null. Image columns are both null or a type in `image/jpeg`, `image/png`, `image/webp` with length 1..2000000. Index `(case_id, created_at, id)`.

Seed FAQs, all published, positions 1 through 6 (`V5__support.sql:39-94`). Questions, in order: how to add a medicine to inventory; how GST is calculated on invoices; hiding medicines from the online store; reordering from a distributor; sharing reports with a CA; what happens when a subscription expires. The CA answer says email is not sent automatically. This module has no mail sender. Fixed ids `00000000-0000-4000-8000-000000000101` through `...106`.

Transactions. Create FAQ, update FAQ, reorder, create case, message, claim, and resolve are `@Transactional` (`JdbcSupportService.java:53`, `66`, `81`, `97`, `156`, `187`, `204`). Reads are not. Isolation is not set on the annotation. Confidence: Medium that Postgres uses its default read committed; the code does not say so. `SupportProblem` and `ApiProblem` extend `RuntimeException`, so a thrown rule failure rolls the transaction back. Socket notify runs in `afterCommit`, or immediately when no synchronization is active (`JdbcSupportService.java:323-333`). Case detail reads the case, then the messages, then names, with no single transaction (`JdbcSupportService.java:224-232`).

Events. No broker publish and no `@EventListener`. The only messages are the in-process WebSocket frames in section 4. Create, claim, and resolve emit `case.updated`. A message emits `message.created` and `case.updated`.

Sensitive data. Message text is free text. Categories include prescriptions, payments, payout, and safety, so the body can describe health or payment issues. The code does not detect or mask that. Photos are stored as `bytea` and returned in full as a data URL to anyone who passes `readCase`, including every admin and every support agent. Display names are joined from identity. Phone numbers are not selected by this module. Tokens are not written to the support tables. No column encryption in the SQL.

Lineage. HTTP JSON or multipart → `SupportRules` trim and limits → `SupportStore` insert → later `SupportStore` read → display names and pharmacy names from identity → `SupportViews` JSON. Writes also fan out case id, pharmacy id, and opener id to allowed sockets after commit. Images go bytes → `bytea` → base64 data URL on read. They are not sent on the socket.

## 7. Logging, Monitoring and Error Handling

This module does not create a logger. Not found in code: `Logger`, `log.`, Micrometer, `@Timed`, or an audit logger under `pharmacy_server_support`.

Process format, which applies when some other type logs a support failure: default pattern is level plus `requestId` (`application.yml:25-26`). Profile `prod` switches the console to ECS JSON (`application-prod.yml:1-4`).

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| warn | `Rejected request {}` | `ApiExceptionHandler.java:25-27` | `requestId` only. The exception message is the HTTP detail, not this log line | `IllegalArgumentException`, including `SupportRules.Status.parse` on a status the enum does not know |
| error | `Unhandled error {}` | `ApiExceptionHandler.java:39-40` | `requestId` and the exception stack | Any other exception that is not an `ErrorResponse`, including `IOException` from reading an upload |
| none | `SupportProblem` and `ApiProblem` are not logged | `SupportExceptionHandler.java:17-24`; `ApiExceptionHandler.java:17-22` | The HTTP body carries `detail` and `requestId`. Nothing is written to the log | Validation, forbidden, not found, conflict, and the closed-profile 503 |
| none | Socket JSON failure returns | `SupportHub.java:48-49` | Nothing | `ObjectMapper` throws `IOException` |
| none | Socket send failure removes the session | `SupportHub.java:55-59` | Nothing | `IOException` or `IllegalStateException` on send |
| none | Auth close | `SupportSocketHandler.java:94-101` | Nothing. A close `IOException` unregisters the session and is not logged | Bad auth, timeout, bad JSON |

Audit. Not found in code: an audit log or an audit table. `created_at`, `updated_at`, `resolved_at`, and `resolved_by` are columns. `resolved_by` is written and not returned. Reorder does not change `updated_at`.

Metrics and tracing. N/A for this module, because it registers no meter and no span. Process actuator exposes `/actuator/health` and `/actuator/info` only (`application.yml:29-38`). That is not a support metric. Correlation for HTTP errors is the `requestId` property above. WebSocket frames do not include it.

Error strategy. Rules throw `SupportProblem`. The service throws `ApiProblem` for authz, missing rows, bad FAQ order, and the SQL losing a race. There is no retry. The hub swallows send and serialization failures. The conditional `UPDATE` / `INSERT ... WHERE EXISTS` is the fallback when two requests pass the in-memory status check. `ClosedSupportService` is the fallback when the database profile is off.

PII in logs. This module does not log message text, names, image bytes, or tokens. The unhandled-error path logs the exception object (`ApiExceptionHandler.java:40`). A JDBC or multipart exception could include a parameter or a path. That is not specific to a log statement in this module. Severity if it happens: Medium, because a message body could contain the free text the user typed. The swallowed socket errors mean a failed push is invisible. Severity of the gap: Medium. See GAP-SUPPORT-004.

## 8. Security Considerations

Authentication. HTTP on `local`, `prod`, and `identity-it` uses the bearer JWT filter in section 4. The socket does not use that filter. It takes the access token in the first text frame and verifies it with the same `AccessTokens.parse` (`SupportSocketHandler.java:81-82`). The token is not placed on the WebSocket URL by `SupportConfiguration`. Admin and partner also put it in the frame, not the query string (`useSupportStream.ts:25`).

Authorization is `SupportAccess`, not the pharmacy permission catalog. Staff subtype `SUPPORT` is the desk role (`SupportAccess.java:80-86`, `StaffSubtype.java:5-7`). `Access.platform(..., "support")` matches that subtype for other modules (`Access.java:24`). This module does not call `Access.platform`.

`PharmacyPermissions` lists `support:read` and `support:write` (`PharmacyPermissions.java:12-13`). `SupportAccess` never reads the principal's permission set. An approved owner is allowed without those keys. A pharmacy staff account is rejected even if the keys are assigned (`SupportAccessTest.java:37-49`). `IdentityFlowIT` checks `GET /probe/permission/support:write` (`IdentityFlowIT.java:1363-1368`), which is an identity probe, not a support route.

Input. SQL uses named parameters (`SupportStore` passim). No string concatenation in the store. Text is trimmed and length-capped. It is not HTML-sanitized; responses are JSON. Photo acceptance trusts the multipart content type. The bytes are not inspected (`SupportRules.java:108-124`).

Secrets. This module does not embed a key. The socket depends on the identity JWT secret named in section 3. Values are not repeated here.

Access-control gaps. See GAP-SUPPORT-001, GAP-SUPPORT-003, and GAP-SUPPORT-006. In addition, an unknown case id returns 404 before the audience check (`JdbcSupportService.java:148-150`), so a caller who may list cases can distinguish a missing id from a case they cannot read. A caller who fails `listCases` gets 403 for every id. Admin and support sockets receive events for every case, including customer and rider personal cases, because `readCase` returns true for them (`SupportAccess.java:31-33`).

The HTTP CORS list is the process allow-list (`ApiCorsConfiguration.java:16-31`). The socket sets origin patterns to `*` (`SupportConfiguration.java:39`), which is wider than that list.

## 9. Testing and Quality

| Test | What it covers |
| --- | --- |
| `SupportRulesTest` | Ticket trim and first message; blank details; chat ignores category; unknown category; customer and rider categories; blank subject; unknown kind; null account type uses the pharmacy category list; claim and second claim; reply on waiting and open; resolve; caption; photo types, empty body, gif, oversize, data URL (`SupportRulesTest.java:14-123`) |
| `SupportAccessTest` | Owner, other pharmacy, personal-case denial for an owner; pharmacy staff and unapproved owner; admin read versus claim/reply/resolve/create; disabled admin; support staff versus finance; customer and rider isolation (`SupportAccessTest.java:19-107`) |
| `SupportControllerTest` | 401 with no principal and security filters off; case page JSON; `size=0` → 400; FAQ array; mocked 400, 403, 404, and 409 (`SupportControllerTest.java:31-33`, `SupportControllerTest.java:44-123`). The test named `anAdminClaimIsForbidden` attaches an owner principal and a mocked 403 (`SupportControllerTest.java:96-102`). It does not prove the admin rule. `SupportFlowIT` does (`SupportFlowIT.java:116-118`) |
| `SupportFlowIT` | Seed FAQ count and first question; ticket and chat; list page; claim; second claim 409; admin claim 403; reply; owner resolve; message after resolve 409; hide FAQ so the owner sees 5 and support sees 6; customer category rejection; personal cases; list isolation; rider cannot read the customer case; support claims a customer case; customer reply (`SupportFlowIT.java:65-196`) |
| `SupportStreamIT` | Bad token closes the socket; owner receives `message.created` after a support reply (`SupportStreamIT.java:65-85`) |

Untested critical paths. Multipart upload, including the SQL image check. FAQ create, FAQ text limits, and reorder. Resolve while still `waiting`. Customer or rider resolve. Concurrent claim. The 5-second socket timeout. `ClosedSupportService` 503. `SupportStore` without the full application. A page past the end. WebSocket delivery to a customer or rider socket.

Smells. `GET /support/cases` treats "see every case" as `SupportAccess.editFaqs` (`JdbcSupportService.java:122-128`). FAQ length rules have no unit test; `SupportRulesTest` never calls `faq`. The socket executor is never shut down (`SupportSocketHandler.java:31-35`). `CaseRow.resolvedBy` is loaded and dropped. No `TODO` or `FIXME`. The controller stays thin except the null `published` check, which the service cannot express because the parameter is a primitive `boolean` (`SupportService.java:14-15`).

`SupportDatabase` starts Postgres 16 in Docker when `docker info` succeeds, and otherwise points at `jdbc:postgresql://127.0.0.1:5432/medmate_server_it` with username `pharmacy` (`SupportDatabase.java:12-21`). The password is a test fixture in that file; the value is not copied here.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-SUPPORT-001 | contract mismatch | `support:read` and `support:write` can be stored on pharmacy staff. This module never checks them. Owners are allowed by role. Pharmacy staff are rejected by role. | `PharmacyPermissions.java:12-13`; `SupportAccess.java:15-90`; `SupportAccessTest.java:37-49` | Medium | An operator can grant a key that does not open these routes. An owner is not limited by the key. | Decide whether pharmacy staff should use the key, and check one predicate in `SupportAccess`. |
| GAP-SUPPORT-002 | performance | Case detail loads every `image_bytes` value and returns each photo as a base64 data URL. A message schedules a socket event that makes the admin and partner clients refetch the case. | `SupportStore.java:254-263`; `JdbcSupportService.java:234-241`; `SupportRules.java:127-131`; `useSupportStream.ts:28-31` | High | A few 2MB photos make a multi-megabyte JSON body on every open and every reply, for every reader. | Serve a separate authenticated image response and keep the case JSON to an id. |
| GAP-SUPPORT-003 | security | Photo type is the client `Content-Type`. Bytes are not checked. The servlet accepts 6MB and the rule rejects above 2_000_000 only after `getBytes()`. No support test posts a file. | `SupportRules.java:108-124`; `SupportController.java:92-94`; `application.yml:16-18` | Medium | A non-image payload with an image content type is stored and echoed. A 2–6MB upload is fully buffered and then rejected. | Sniff the bytes, reject before buffering past the rule, and add one multipart IT. |
| GAP-SUPPORT-004 | logging | Validation, forbidden, not found, conflict, socket auth failure, and fan-out failure produce no log line. The hub swallows `IOException`. | `SupportExceptionHandler.java:17-24`; `ApiExceptionHandler.java:17-22`; `SupportHub.java:48-59`; `SupportSocketHandler.java:94-101` | Medium | A broken desk socket or a burst of 409s is invisible. | Log status, case id, and `requestId`. Do not log the message body or the token. |
| GAP-SUPPORT-005 | naming | The branch that lists every case is `SupportAccess.editFaqs`. Admin can edit FAQs, so admin also sees every customer and rider case. | `JdbcSupportService.java:122-128` | Medium | A change to who may edit FAQs also changes who sees every case. | Use a named "desk" check for the unfiltered list. |
| GAP-SUPPORT-006 | security | The socket handshake allows every origin and does not require the HTTP bearer filter. The principal is the object loaded at auth time and is not reloaded. | `SupportConfiguration.java:39`; `IdentityConfiguration.java:100`; `SupportSocketHandler.java:71`, `SupportSocketHandler.java:90` | Medium | Any origin can open the socket. It still needs a valid token within 5 seconds. A disabled account keeps receiving events until the socket closes. | Align origins with `ApiCorsConfiguration`, and drop connections whose account is no longer allowed. |
| GAP-SUPPORT-007 | resilience | Create case and create message have no rate limit, idempotency key, or size cap on how many cases one account may open. | `SupportController.java:56-64`, `SupportController.java:79-95`. Not found in code: a limiter | Medium | A signed-in customer or owner can insert an unbounded number of rows. | Add a per-account limit or an idempotency key if duplicate tickets are a problem. |
| GAP-SUPPORT-008 | data integrity | FAQ position is `max+1` with no lock and no unique constraint. Reorder does not set `updated_at`. `resolved_by` is stored and omitted from the API. | `SupportStore.java:73-77`, `SupportStore.java:95-99`; `V5__support.sql:6`; `JdbcSupportService.java:291-305` | Low | Two creates can share a position. Clients cannot see who resolved a case. Order ties fall through to `id`. | Unique `(position)` or a single reorder statement, and either return `resolvedBy` or stop selecting it. |
| GAP-SUPPORT-009 | missing functionality | Shipped admin and partner clients never post multipart, and no IT covers photo persistence. The UIs only render `imageUrl` when a response already has one. | `apps/admin/src/features/support/support.api.ts:37-43`; `apps/partnerconsole/src/features/support/support.api.ts:29-35`; no multipart call under `src/test` | Medium | The photo columns and the 2MB check can ship without an end-to-end proof. A client outside this repo may be the only caller. | Add one multipart IT, or remove the path until a client sends it. |

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-SUPPORT-001 | Should pharmacy staff with `support:read` or `support:write` use this desk, or are those keys reserved for a screen that is not this module? |
| OQ-SUPPORT-002 | Should reply and resolve be blocked until a support agent has claimed the case? The code allows both while status is `waiting`, and it allows the opener to resolve. |
| OQ-SUPPORT-003 | Which customer and rider applications call `/support/cases`? This repo accepts those account types and has no UI for them. |
| OQ-SUPPORT-004 | Should admins, who cannot reply, receive every personal-case event? `readCase` says yes. |
| OQ-SUPPORT-005 | Are the six seeded FAQ answers still true, including the lines about subscription pause and email not being sent? The module does not send mail, and it does not check those products. |

## 12. Appendix

Glossary.

| Term | Meaning in this module |
| --- | --- |
| FAQ | A row in `support_faq`. Published rows are visible to an approved pharmacy owner. |
| Ticket | A case opened with `kind` `ticket`, a category from the account's list, and an optional first message. |
| Live chat | The category stored for `kind` `chat`. Not a separate table. |
| Case | A row in `support_case`. Status `waiting`, `open`, or `resolved`. |
| Personal case | `pharmacy_id` null. Opened by a customer or a rider. |
| Claim | Support staff move `waiting` to `open` and set themselves as assignee. |
| Desk | Admin and staff subtype `SUPPORT`. They list every case. Only the support subtype claims and replies. |
| Ticket number | `TKT-` plus `ticket_number`. The prefix is not stored. |
| Data URL | `data:<image type>;base64,<bytes>`, built on read. |

Files reviewed.

- `apps/pharmacy_server/pharmacy_server_support/pom.xml`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportService.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/JdbcSupportService.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/ClosedSupportService.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportViews.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/access/SupportAccess.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/access/SupportRules.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/access/SupportProblem.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/store/SupportStore.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/stream/SupportHub.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/stream/SupportSocketHandler.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/config/SupportConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/resources/db/migration/V5__support.sql`
- `apps/pharmacy_server/pharmacy_server_support/src/main/resources/db/migration/V65__support_personal_cases.sql`
- `apps/pharmacy_server/pharmacy_server_support/src/main/resources/db/migration/V66__support_message_image.sql`
- `apps/pharmacy_server/pharmacy_server_support/src/test/java/in/medmate/pharmacy_server/support/access/SupportRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_support/src/test/java/in/medmate/pharmacy_server/support/access/SupportAccessTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/support/web/SupportControllerTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/support/SupportFlowIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/support/SupportStreamIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/support/SupportDatabase.java`
- `apps/pharmacy_server/pom.xml` (version and module list)
- `apps/pharmacy_server/pharmacy_server_app/pom.xml` (dependency on this module, line 29)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml` (lines 1-30; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (lines 1-20)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml` (lines 1-20)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/ApiCorsConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/session/AccountDirectory.java` (lines 1-80)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/session/AccessTokens.java` (lines 58-72)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/PharmacyPermissions.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java` (lines 1-40)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/StaffSubtype.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/PageQuery.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/identity/IdentityFlowIT.java` (lines 1363-1368 and the `support:write` assertion at 566)
- `apps/admin/src/features/support/support.api.ts`
- `apps/admin/src/features/support/useSupportStream.ts`
- `apps/admin/src/features/support/supportSocket.ts`
- `apps/partnerconsole/src/features/support/support.api.ts`
- `apps/partnerconsole/src/features/support/useSupportStream.ts`
- `bruno/pharmacy-server/support/create-ticket.bru`
- `bruno/pharmacy-server/support/send-message.bru`
- `docs/modules/_module-inventory.md` (support rows only)
- `docs/modules/_analyst-brief.md`

Skipped. `target/` and generated files. Bruno files in that folder other than the two named above. `AccountDirectory.principal` after line 80. Framework classes for malformed JSON and oversize uploads were not opened, so those HTTP bodies stay unverified.
