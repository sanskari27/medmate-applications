# Module: Leads

Evidence date: 2026-12-08. Scope is `apps/pharmacy_server/pharmacy_server_leads` plus the app process, identity filters, and in-repo callers that change how these routes behave. Claims cite repo-relative paths. Confidence is High unless a line says otherwise.

## 1. Overview

Someone on a public MedMate website can submit a contact, demo, early-access, or pharmacy-partner form. The server stores that submission as a lead. Platform admins and support staff later list those leads, open one, and mark it `new` or `contacted`. A filled honeypot field is discarded and nothing is stored.

The module is a Maven artifact `in.medmate:pharmacy_server_leads` on the pharmacy server reactor (Java 21, Spring Boot 3.5.6). The only process is `pharmacy_server_app`. It component-scans `in.medmate.pharmacy_server`, so the controller is live when its profile matches. HTTP handlers delegate to `LeadService`. Form and status rules are plain types in `LeadRules`. Rows are written with `JdbcClient` into Postgres table `website_leads`. There is no JPA. Errors thrown as `ApiProblem` become `ProblemDetail`.

No `CODEOWNERS` file exists in the repo. Git history for this path is one commit, `03e8254` on 2026-11-25, author Sanskar, message "Add pharmacy_server so the pharmacy API can deploy with Garage uploads." That commit added the server tree. The code does not name a module team.

Maturity: two unit/slice tests live in the module (`LeadRulesTest`, `LeadControllerTest`) and one full-process test lives in the app (`LeadIT`). A search of the module sources found no `TODO`, `FIXME`, or `HACK`. The last commit that touches the path is the 2026-11-25 import above. The route appendix in `docs/modules/_module-inventory.md` lists the same four handlers this file found, and no fifth handler exists on `LeadController`.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound callers are HTTP clients. No other Java module calls `LeadStore`, `LeadService`, or `LeadRules`. No scheduler, queue listener, or domain event in this module was found.

| Direction | Counterpart | Mechanism (HTTP/function/event/DB) | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Any HTTP client, including public site forms | `POST /api/v1/leads` | Store a website form, or drop a honeypot | `LeadController.java:28-30` |
| Inbound | `apps/admin` leads screens | `GET /api/v1/leads`, `GET /api/v1/leads/{id}`, `PATCH /api/v1/leads/{id}` | List, open, and set status | `apps/admin/src/features/leads/leads.api.ts:12-32`; routes `AppRouter.tsx:168-173` |
| Inbound | Bruno collection `bruno/pharmacy-server/leads` | The same four routes | Manual requests. Create sends no auth | `create-lead.bru:7-10`, `list-leads.bru:7-10`, `read-lead.bru:7-10`, `update-lead-status.bru:7-10` |
| Inbound | `pharmacy_server_app` | Component scan, Flyway on `local` / `prod` / `identity-it`, CORS, request id | Hosts the process. Production Java in the app module does not call the lead types | `MedmateServerApplication.java:5-6`, `pharmacy_server_app/pom.xml:82-86` |
| Outbound | `pharmacy_server_shared` | Function calls | `PageQuery`, `ApiProblem`, and the advice that renders it | `LeadService.java:8-9`, `ApiExceptionHandler.java:17-22` |
| Outbound | `pharmacy_server_identity` | Function calls and servlet filters | `AccountPrincipal` for the read check. `JwtFilter` and `PharmacyGateFilter` run before the controller. `Clock` bean is `Clock.systemUTC()` | `LeadAccess.java:3-6`, `IdentityConfiguration.java:39-42`, `IdentityConfiguration.java:90-127` |
| Outbound | Postgres `website_leads` | JDBC `JdbcClient` | Insert, count, page, find, update status | `LeadStore.java:61-153`, `V21__website_leads.sql:1-27` |
| Outbound | Cache, queue, third-party HTTP | Not found in code | This module does not read a cache, publish a message, or call another service | search of the module for logger, scheduler, cache, and HTTP client annotations returned no matches |

The website form code that would POST from `nammamedmate.com` or `medmatepharmacy.com` is not in this repo. CORS for those origins is process-wide (`ApiCorsConfiguration.java:16-25`). `ApiCorsTest` preflights `POST /api/v1/leads` for `https://medmatepharmacy.com` and `https://www.medmatepharmacy.com` (`ApiCorsTest.java:59-70`).

Admin navigation shows Leads to an admin account or a staff account whose subtypes include `support` (`portalAccount.ts:27-30`, `routeConfig.tsx:189`). That matches `LeadAccess` (section 8). Pharmacy, customer, and rider apps in this repo do not call these routes.

```mermaid
flowchart LR
  site[Public form client]
  admin[Admin app]
  controller[LeadController]
  service[LeadService]
  rules[LeadRules]
  access[LeadAccess]
  store[LeadStore]
  db[(website_leads)]
  jwt[JwtFilter]
  gate[PharmacyGateFilter]

  site -->|POST /api/v1/leads| jwt
  admin -->|GET and PATCH| jwt
  jwt --> gate
  gate --> controller
  controller --> service
  service --> rules
  service --> access
  service --> store
  store --> db
```

## 3. What It Contains

```text
pharmacy_server_leads/
  pom.xml
  src/main/java/in/medmate/pharmacy_server/leads/
    LeadAccess.java          who may list, read, and mark
    LeadRules.java           parse, honeypot, per-form checks, status
    store/LeadStore.java     JDBC for website_leads
    web/LeadController.java  four HTTP handlers
    web/LeadService.java     transactions, auth gate, view mapping
    web/LeadViews.java       JSON records
  src/main/resources/db/migration/V21__website_leads.sql
  src/test/java/.../LeadRulesTest.java
  src/test/java/.../web/LeadControllerTest.java
```

App tests that exercise this module, outside the artifact: `pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/leads/LeadIT.java` and `LeadDatabase.java`.

| Class | Responsibility | Evidence |
| --- | --- | --- |
| `LeadController` | Maps the four routes. Reads `Authentication` on list, read, and mark. Create ignores the caller | `LeadController.java:18-58` |
| `LeadService` | Parses, inserts, lists, reads, updates status. Throws `ApiProblem` | `LeadService.java:19-134` |
| `LeadRules` | Pure validation. No Spring | `LeadRules.java:7-271` |
| `LeadAccess` | Admin, or staff with subtype `SUPPORT`, and the account must not be disabled | `LeadAccess.java:12-24` |
| `LeadStore` | SQL insert, count, page, find, status update | `LeadStore.java:16-179` |
| `LeadViews` | `Summary`, `Detail`, `ListResponse`, `One` | `LeadViews.java:11-45` |

Maven dependencies: `pharmacy_server_shared`, `pharmacy_server_identity`, `spring-boot-starter-web`, `spring-boot-starter-jdbc`, and test-scoped `spring-boot-starter-test` (`pom.xml:16-39`). The parent sets Java 21 and Spring Boot 3.5.6 (`apps/pharmacy_server/pom.xml:10`, `apps/pharmacy_server/pom.xml:52`). The reactor lists this module at `apps/pharmacy_server/pom.xml:34`.

Configuration this module reads: none. It has no `@ConfigurationProperties`, no `@Value`, and no feature flag. The beans are gated by `@Profile({"local", "prod", "identity-it"})` on the controller, service, and store (`LeadController.java:19`, `LeadService.java:20`, `LeadStore.java:17`). `IdentityConfiguration` uses the same profile and supplies the `Clock` and the security chain (`IdentityConfiguration.java:34-42`, `IdentityConfiguration.java:89-127`).

Datasource and Flyway are process settings. The default profile excludes datasource auto-config and sets `spring.flyway.enabled: false` (`application.yml:8-14`). Profiles `local`, `prod`, and `identity-it` enable Flyway (`application-local.yml:8-9`, `application-prod.yml:11-12`, `application-identity-it.yml:1-3`). The script ships inside this module at `src/main/resources/db/migration/V21__website_leads.sql`. Spring Boot's default Flyway location is the classpath, so the script is on the app classpath through the Maven dependency. This module does not set a custom Flyway location.

Scheduled jobs, listeners, and message consumers: N/A, because the module has no `@Scheduled`, `@KafkaListener`, `@RabbitListener`, or `@JmsListener`.

On any profile other than `local`, `prod`, and `identity-it`, these beans are not registered. `OpenSecurityConfig` permits every request on those other profiles (`OpenSecurityConfig.java:12-20`) and does not create lead routes.

## 4. Interfaces: Requests and Responses

Four handlers. No event consumer and no public type that another module calls. Versioning is the path prefix `/api/v1`. There is no idempotency key, no rate limit, and no client-controlled sort. `X-Request-Id` is optional. `RequestIdFilter` keeps a header that matches `^[A-Za-z0-9._-]{1,64}$` and otherwise generates a UUID. It stores that value and echoes it (`RequestIds.java:8-19`, `RequestIdFilter.java:16-32`).

JSON field names are the Java record names (camelCase). `createdAt` is a `java.time.Instant`. This module declares no serializer, and `application.yml` does not set `spring.jackson.serialization.write-dates-as-timestamps`. Confidence Medium that the wire value is an ISO-8601 string. No leads test asserts the timestamp format. Null Java fields have no `@JsonInclude` in this module and no `spring.jackson.default-property-inclusion` in `application.yml`. Confidence Medium that a null phone is the JSON value `null` rather than an omitted key.

### Shared error body

`LeadService` throws `ApiProblem`. `ApiExceptionHandler` returns a `ProblemDetail` with that HTTP status, the title it computed, the detail string, and a `requestId` property (`LeadService.java:96-104`, `ApiExceptionHandler.java:17-22`). `ProblemDetail`'s type defaults to `about:blank`. This handler does not set `instance`. Confidence High on the fields the handler assigns. Confidence Medium that clients always see `type` and do not see `instance`.

`JwtFilter` writes a different body through `ProblemResponses`: `type`, `title`, `status`, `detail`, `requestId`, content type `application/problem+json`, and no `instance` (`ProblemResponses.java:18-29`, `JwtFilter.java:51-53`, `JwtFilter.java:101-104`).

| Status | Title | Detail | Writer | Trigger on these routes |
| --- | --- | --- | --- | --- |
| 400 | Bad request | `Lead is not valid` | `ApiExceptionHandler` | Create body failed `LeadRules.parse` |
| 400 | Bad request | `Page is not valid` | `ApiExceptionHandler` | `page` or `size` failed `PageQuery.parse` |
| 400 | Bad request | `Status is not valid` | `ApiExceptionHandler` | List `status` or patch `status` is not `new` or `contacted` |
| 400 | Bad request | `Site is not valid` | `ApiExceptionHandler` | List `site` is not one of the two sites |
| 400 | Bad request | `Form is not valid` | `ApiExceptionHandler` | List `type` is not one of the four forms |
| 401 | Unauthorized | `Session was not accepted` | `JwtFilter` | `Authorization` starts with `Bearer `, and the token does not parse, the account is missing, or the account is disabled |
| 401 | Unauthorized | `This pharmacy is restricted.` | `JwtFilter` | Bearer belongs to a pharmacy staff account whose owner is disabled (`BlockRules.java:60-62`, `JwtFilter.java:75-78`) |
| 403 | Forbidden | `This action is not allowed.` | `ApiExceptionHandler` | List, read, or mark, and `LeadAccess.read` is false |
| 404 | Not found | `Lead was not found` | `ApiExceptionHandler` | Read or mark id is not in `website_leads` |
| 500 | Unexpected error | `Unexpected error` | `ApiExceptionHandler` | Any other exception that is not an `ErrorResponse`. The log line includes the stack (`ApiExceptionHandler.java:34-44`) |

`IdentityConfiguration` also has an authentication entry point detail `Sign in is required` and an access-denied detail `This action is not allowed` (no period) (`IdentityConfiguration.java:116-124`). These routes are `permitAll` (`IdentityConfiguration.java:105-113`), and `LeadIT` records an anonymous GET as 403 with detail `This action is not allowed.` (`LeadIT.java:72-75`). That is the service message, with the period. The entry point and the access-denied handler are not the responses those tests receive.

Malformed JSON, a missing body, an unsupported media type, and a non-UUID `{id}` are not handled in this module. `ApiExceptionHandler.unexpected` rethrows `ErrorResponse` (`ApiExceptionHandler.java:35-37`). `spring.mvc.problemdetails.enabled` is true (`application.yml:21-23`). No leads test records the status or detail for those cases. Confidence Medium that Spring's problem-details support answers a bad id and a bad body with 400, and a non-JSON content type with 415. The detail text was not found in code owned by this module.

### POST /api/v1/leads

Creates one lead, or drops a honeypot.

- Auth: the service does not read `Authentication` (`LeadController.java:28-30`). On `local`, `prod`, and `identity-it` the path is `permitAll` (`IdentityConfiguration.java:105-106`). A request with no `Authorization` header, or a header that does not start with `Bearer `, continues anonymously (`JwtFilter.java:38-41`). A `Bearer` token that fails the checks in the table above is rejected with 401 before `LeadRules` runs, so the row is not inserted.
- Headers: `Content-Type: application/json` is what the tests and Bruno send. `X-Request-Id` is optional.
- Body: one JSON object. Unknown properties are ignored, except `companyWebsite`, which is read and then discarded. There is no Bean Validation annotation.

| Field | JSON type | Required | Constraints | Stored default |
| --- | --- | --- | --- | --- |
| `companyWebsite` | string | optional | Honeypot. Missing, JSON null, or blank after trim continues. A non-empty string of at most 200 characters returns 204 and does not insert. A non-string, or a string longer than 200 after trim, is `Lead is not valid` | not stored |
| `site` | string | yes | After trim, `nammamedmate` or `medmatepharmacy`. Max 200 | — |
| `type` | string | yes | `contact`, `demo`, `early-access`, or `pharmacy-partner`. Max 200. Must be a legal pair with `site` (table below) | — |
| `name` | string | yes, non-empty | Max 200. Whitespace-only fails | — |
| `phone` | string | per form | Max 200. `medmatepharmacy` forms must match `^[6-9][0-9]{9}$`. `nammamedmate` demo and early-access only require non-empty. Contact on `nammamedmate` may omit it | null when empty |
| `email` | string | per form | Max 200. If non-empty, must match `^[^@\s]+@[^@\s]+\.[^@\s]+$`. Required non-empty only for `nammamedmate` + `contact` | null when empty |
| `pharmacyName` | string | per form | Max 200 | null when empty |
| `cityPincode` | string | per form | Max 200. No pincode pattern | null when empty |
| `area` | string | per form | Max 200 | null when empty |
| `city` | string | per form | Max 200 | null when empty |
| `preferredTime` | string | per form | Max 200. No enum | null when empty |
| `monthlySales` | string | per form | Max 200. No enum | null when empty |
| `subject` | string | per form | Max 200 | null when empty |
| `message` | string | per form | Max 2000 | null when empty |
| `source` | string | no | Max 200. Never required by a form | null when empty |
| `notes` | string | no | Max 2000. Never required by a form | null when empty |
| `plan` | string | per form | Max 200. No enum | null when empty |
| `consent` | boolean | per form | Missing or JSON null is stored as null. `true` stores true. `false` stores false. Any other JSON type is `Lead is not valid` | null when absent |

A missing text field is treated as an empty string, then the form rules reject it when that form requires a value (`LeadRules.java:227-238`). A text field that is a number, object, or array is `Lead is not valid`. Values are trimmed before the length check and the pattern check.

Legal pairs and the fields that must be non-empty (`LeadRules.java:186-213`):

| `site` + `type` | Must be non-empty | Also required |
| --- | --- | --- |
| `nammamedmate` + `contact` | `name`, `email`, `subject`, `message` | email must match the pattern |
| `nammamedmate` + `demo` | `name`, `phone`, `pharmacyName`, `cityPincode`, `preferredTime` | phone is any non-empty string within 200 |
| `nammamedmate` + `early-access` | `name`, `phone`, `pharmacyName`, `cityPincode`, `monthlySales` | phone is any non-empty string within 200 |
| `medmatepharmacy` + `contact` | `name`, `phone`, `subject`, `message` | phone matches the 10-digit pattern; `consent` is true |
| `medmatepharmacy` + `pharmacy-partner` | `name`, `phone`, `pharmacyName`, `area`, `city`, `plan`, `preferredTime` | phone matches the 10-digit pattern; `consent` is true |

Any other pair, including `nammamedmate` + `pharmacy-partner`, `medmatepharmacy` + `demo`, and `medmatepharmacy` + `early-access`, is `Lead is not valid` even when `site` and `type` are each in their sets (`LeadRules.java:212`).

Success: **201** with `{"lead": { ...Detail }}`. Status in the body is `new`. `id` is a random UUID. `createdAt` is `clock.instant()` at insert. The 201 body is the in-memory row returned by `insert`, not a follow-up `SELECT` (`LeadService.java:40-41`, `LeadStore.java:94-115`).

Detail fields, in JSON order: `id` (UUID string), `site`, `type`, `status`, `createdAt`, `name`, `phone`, `email`, `pharmacyName`, `cityPincode`, `area`, `city`, `preferredTime`, `monthlySales`, `subject`, `message`, `source`, `notes`, `plan`, `consent` (boolean or null) (`LeadViews.java:21-41`).

Honeypot success: **204** with an empty body (`LeadService.java:34-36`). `LeadIT` asserts `NO_CONTENT` (`LeadIT.java:63-65`).

Errors this route can return from the table: 400 `Lead is not valid`; 401 `Session was not accepted`; 401 `This pharmacy is restricted.`; 500 `Unexpected error`. It does not return 403 or 404. A second successful POST inserts another row. There is no idempotency key.

Paging: N/A, because this route has no page parameters.

Example (sanitized; the phone matches the Indian pattern and is not a fixture value):

```http
POST /api/v1/leads
Content-Type: application/json

{
  "site": "nammamedmate",
  "type": "contact",
  "name": "Example Person",
  "email": "person@example.com",
  "subject": "Order issue",
  "message": "Need help",
  "companyWebsite": ""
}
```

```json
{
  "lead": {
    "id": "00000000-0000-4000-8000-000000000211",
    "site": "nammamedmate",
    "type": "contact",
    "status": "new",
    "createdAt": "2026-11-14T08:00:00Z",
    "name": "Example Person",
    "phone": null,
    "email": "person@example.com",
    "pharmacyName": null,
    "cityPincode": null,
    "area": null,
    "city": null,
    "preferredTime": null,
    "monthlySales": null,
    "subject": "Order issue",
    "message": "Need help",
    "source": null,
    "notes": null,
    "plan": null,
    "consent": null
  }
}
```

The id and timestamp above show the field shapes. The controller test fixes the clock at `2026-11-14T08:00:00Z` (`LeadControllerTest.java:36`). Production uses `Clock.systemUTC()`.

A `medmatepharmacy` partner body that the rules accept needs `site` `medmatepharmacy`, `type` `pharmacy-partner`, non-empty `name`, `phone` `6000000000`, `pharmacyName`, `area`, `city`, `plan`, `preferredTime`, and `"consent": true`.

### GET /api/v1/leads

Lists summaries, newest first.

- Auth: `LeadAccess.read` (section 8). Anonymous, pharmacy, customer, rider, and staff without `SUPPORT` receive 403. Admin and support staff receive 200. A bad `Bearer` token receives 401 before the service.
- Query parameters, all optional strings:

| Name | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `page` | string parsed as int | no | Integer ≥ 1. Blank or non-integer is 400 `Page is not valid` | `1` |
| `size` | string parsed as int | no | Integer from 1 to 100 inclusive. `101` is 400 | `25` |
| `status` | string | no | Blank means no filter. Otherwise `new` or `contacted` after trim. Other values are 400 `Status is not valid` | no filter |
| `site` | string | no | Blank means no filter. Otherwise `nammamedmate` or `medmatepharmacy` | no filter |
| `type` | string | no | Blank means no filter. Otherwise one of the four form ids. The error detail says `Form is not valid` | no filter |

Filters are exact, case-sensitive, and combined with AND (`LeadStore.java:26-31`). There is no search parameter. Sort is fixed: `created_at DESC, id DESC` (`LeadStore.java:128`). Offset is `(page - 1) * size` (`PageQuery.java:12-14`).

Success: **200**.

| Field | Type | Meaning |
| --- | --- | --- |
| `leads` | array of summaries | One element per row on this page |
| `leads[].id` | UUID string | |
| `leads[].site` | string | |
| `leads[].type` | string | form id |
| `leads[].status` | string | `new` or `contacted` |
| `leads[].name` | string | |
| `leads[].phone` | string or null | present on the list, not only on the detail |
| `leads[].email` | string or null | present on the list |
| `leads[].createdAt` | instant | |
| `page` | number | the requested page |
| `size` | number | the requested size |
| `total` | number | count of rows matching the filters, not the page length |

`LeadIT` creates 26 leads, asks for `page=1&size=25`, and expects 25 rows with `total` 26, then one row on page 2 (`LeadIT.java:91-97`). An empty match is still 200: the code always returns `ListResponse` (`LeadService.java:66`). No test asserts the empty array.

Errors: 400 for `page`, `size`, `status`, `site`, or `type`; 401 from `JwtFilter`; 403 from `LeadAccess`; 500 for an unhandled failure. This route does not return 404.

Example:

```http
GET /api/v1/leads?page=1&size=25&site=nammamedmate&status=new
Authorization: Bearer <access-token>
```

```json
{
  "leads": [
    {
      "id": "00000000-0000-4000-8000-000000000211",
      "site": "nammamedmate",
      "type": "contact",
      "status": "new",
      "name": "Example Person",
      "phone": null,
      "email": "person@example.com",
      "createdAt": "2026-11-14T08:00:00Z"
    }
  ],
  "page": 1,
  "size": 25,
  "total": 1
}
```

The admin list sends `page` starting at 1 and `size` 25, and omits a filter when it is blank (`LeadsPage.tsx:48-51`, `leads.api.ts:13-18`).

### GET /api/v1/leads/{id}

- Auth: same as the list.
- Path: `id` is a UUID (`LeadController.java:44-46`).
- Body: none.
- Success: **200** `{"lead": { ...Detail }}` with the same fields as the 201 body (`LeadService.java:69-71`, `LeadViews.java:21-45`).
- Errors: 401, 403, 404 `Lead was not found`, 500, plus the framework response for a non-UUID `id` (not specified in this module).

`LeadIT` GETs `00000000-0000-4000-8000-000000000299` and expects 404 detail `Lead was not found` (`LeadIT.java:117-123`).

Example:

```http
GET /api/v1/leads/00000000-0000-4000-8000-000000000211
Authorization: Bearer <access-token>
```

The success body has the same `lead` object as the 201 example, including the fields that the list omits (`message`, `notes`, `consent`, and the rest of `Detail`).

### PATCH /api/v1/leads/{id}

Sets `status` and returns the full lead. It does not change any other column.

- Auth: same as the list. Support staff and admins are both accepted. `LeadIT` marks with a support token, then sets the same row back to `new` with an admin token (`LeadIT.java:111-115`).
- Path: `id` UUID.
- Body: a JSON object.

| Field | JSON type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `status` | string | yes | After trim, `new` or `contacted`. Empty, missing, or any other value, including `closed`, is 400 `Status is not valid`. Max 200 | none |

Other properties are ignored. The current status is not read. `new` → `contacted`, `contacted` → `new`, and setting the same status again are all updates (`LeadRules.java:159-167`, `LeadStore.java:145-153`). `LeadRulesTest` names this "statusMovesBothWays" (`LeadRulesTest.java:56-60`). The admin detail screen has both buttons (`LeadDetailPage.tsx:94-112`).

Success: **200** `{"lead": { ...Detail }}` after a `SELECT` of the updated row (`LeadStore.java:145-153`).

Errors: 400 `Status is not valid`; 401; 403; 404 `Lead was not found` when the id matches zero rows; 500; framework errors for a bad id or a bad body.

There is no `If-Match`, no version column, and no idempotency key. Two concurrent patches both succeed; the later commit remains.

Example:

```http
PATCH /api/v1/leads/00000000-0000-4000-8000-000000000211
Authorization: Bearer <access-token>
Content-Type: application/json

{ "status": "contacted" }
```

```json
{ "lead": { "id": "00000000-0000-4000-8000-000000000211", "status": "contacted" } }
```

The real body is the full `Detail`. The snippet shows the field this call changes.

## 5. Business Rules and Validations

The same closed sets are enforced in `LeadRules` and again as SQL `CHECK` constraints. They match today: sites `nammamedmate` and `medmatepharmacy`; types `contact`, `demo`, `early-access`, `pharmacy-partner`; statuses `new` and `contacted` (`LeadRules.java:16-18`, `V21__website_leads.sql:22-24`).

Honeypot behavior, quoted because a paraphrase hides the split between "drop" and "invalid":

```64:70:apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/LeadRules.java
        String honeypot = text(body.get("companyWebsite"), TEXT);
        if (honeypot == null) {
            return Parsed.invalid();
        }
        if (!honeypot.isEmpty()) {
            return Parsed.drop();
        }
```

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-LEADS-001 | Lead HTTP and JDBC beans exist only on profiles `local`, `prod`, and `identity-it` | constraint | `LeadController.java:19`, `LeadService.java:20`, `LeadStore.java:17` | On other profiles the routes are not registered |
| BR-LEADS-002 | The create and patch bodies must be JSON objects | validation | `LeadRules.java:60-63`, `LeadRules.java:159-162` | 400 `Lead is not valid` or `Status is not valid` |
| BR-LEADS-003 | A non-empty `companyWebsite` string of at most 200 characters drops the create. The row is not inserted. A non-string or a longer value is invalid | validation | `LeadRules.java:13`, `LeadRules.java:64-70`, `LeadService.java:34-36` | 204 empty body, or 400 `Lead is not valid` |
| BR-LEADS-004 | `site` and `type` must be in the closed sets, and the pair must be one of the five rows in section 4 | validation | `LeadRules.java:16-17`, `LeadRules.java:71-75`, `LeadRules.java:186-213` | 400 `Lead is not valid` |
| BR-LEADS-005 | Each text field must be a string or absent, trimmed, and no longer than 200 characters, except `message` and `notes`, which allow 2000 | validation | `LeadRules.java:13-14`, `LeadRules.java:76-107`, `LeadRules.java:227-238` | 400 `Lead is not valid` |
| BR-LEADS-006 | A non-empty email must match `^[^@\s]+@[^@\s]+\.[^@\s]+$`. An empty email is allowed unless the form requires one | validation | `LeadRules.java:19`, `LeadRules.java:106`, `LeadRules.java:188` | 400 `Lead is not valid` |
| BR-LEADS-007 | `consent` is absent, `true`, or `false`. Absent is stored as null, `true` as true, `false` as false. Any other JSON type fails | validation | `LeadRules.java:241-258` | 400 `Lead is not valid` |
| BR-LEADS-008 | Each legal form requires the non-empty fields in section 4. `medmatepharmacy` forms also require the 10-digit phone pattern `^[6-9][0-9]{9}$` and `consent == true`. `nammamedmate` demo and early-access require a non-empty phone and do not require that pattern or consent | validation | `LeadRules.java:20`, `LeadRules.java:170-213` | 400 `Lead is not valid` for every failure. The detail does not say which field failed |
| BR-LEADS-009 | Empty strings are stored as SQL NULL. `site` and `type` never take this path on success because they must be non-empty. `name` is non-empty for every accepted pair | default | `LeadRules.java:127-144`, `LeadRules.java:261-263` | Successful insert writes nulls for unused optional fields |
| BR-LEADS-010 | A new row's status is the literal `new`. The id is `UUID.randomUUID()`. `created_at` is the injected clock, which on these profiles is `Clock.systemUTC()` | default | `LeadStore.java:62`, `LeadStore.java:69`, `LeadService.java:41`, `IdentityConfiguration.java:39-42` | The client cannot choose the id, status, or timestamp |
| BR-LEADS-011 | Create does not check the caller. List, read, and mark require a non-null, non-disabled principal who is `ADMIN`, or `STAFF` whose subtypes contain `SUPPORT` | authorization | `LeadController.java:28-30`, `LeadAccess.java:12-24`, `LeadService.java:86-89` | Create proceeds. The other three return 403 `This action is not allowed.` |
| BR-LEADS-012 | On `local`, `prod`, and `identity-it`, `/api/v1/leads` and `/api/v1/leads/**` are `permitAll`. `JwtFilter` still rejects a bad, unknown, or disabled bearer, and a pharmacy staff session whose owner is disabled | authorization | `IdentityConfiguration.java:97-115`, `JwtFilter.java:38-80`, `BlockRules.java:60-62` | 401 before the controller. No bearer header continues |
| BR-LEADS-013 | `PharmacyGateFilter` allows every method under `/api/v1/leads` even when the pharmacy is not approved. `LeadAccess` still rejects account type `PHARMACY` | authorization | `PharmacyGateFilter.java:42-43`, `LeadAccess.java:19-20` | An approved or unapproved pharmacy account that presents a valid token receives 403 from the service, not `Pharmacy is not approved` |
| BR-LEADS-014 | List filters: null or blank means no filter. Any other value is trimmed and must be in the closed set. Comparison is case-sensitive | validation | `LeadRules.java:147-157`, `LeadRules.java:216-224`, `LeadService.java:47-58` | 400 with `Status is not valid`, `Site is not valid`, or `Form is not valid` |
| BR-LEADS-015 | `page` defaults to 1 and `size` to 25. Both must be integers. `page` ≥ 1. `size` is from 1 to 100. Offset is `(page - 1) * size` | validation | `PageQuery.java:8-22`, `PageQuery.java:40-56`, `LeadController.java:41` | 400 `Page is not valid` |
| BR-LEADS-016 | List order is `created_at DESC, id DESC` | constraint | `LeadStore.java:126-128`, index `V21__website_leads.sql:27` | The client cannot choose a sort |
| BR-LEADS-017 | Patch status may be `new` or `contacted` with no check of the current value, so the status moves in both directions and a same-value patch still updates | state transition | `LeadRules.java:159-167`, `LeadStore.java:145-153`, `LeadRulesTest.java:56-60`, `LeadIT.java:111-115` | 400 `Status is not valid`, or 404 when the id is missing, or 200 with the stored row |
| BR-LEADS-018 | An unknown id on read or mark is a missing lead | constraint | `LeadService.java:69-83`, `LeadStore.java:138-153` | 404 `Lead was not found` |
| BR-LEADS-019 | The database repeats the site, type, and status sets, and `name` is `NOT NULL` | constraint | `V21__website_leads.sql:7`, `V21__website_leads.sql:22-24` | A row that passed `LeadRules` satisfies these checks. A bypass would surface as an unhandled database error and a 500 |
| BR-LEADS-020 | Each accepted POST inserts a new row. Phone and email are not unique | constraint | `LeadStore.java:61-93`, `V21__website_leads.sql:1-25` (primary key is `id` only) | Repeated submits create repeated leads |

Retries and timeouts: N/A, because this module has no retry loop and no client timeout of its own. The process graceful shutdown is 20 seconds (`application.yml:1-2`, `application.yml:19-20`) and is not lead-specific.

`LeadAccess` does not read `AccountPrincipal.permissions` (`AccountPrincipal.java:18`, `LeadAccess.java:12-24`). `PharmacyPermissions` has no lead key (search for `lead` in that file returned no matches).

## 6. Data Used and Produced

### Reads

| Source | Fields used | When |
| --- | --- | --- |
| Postgres `website_leads` | Every column in the `COLUMNS` list: `id`, `site`, `type`, `status`, `created_at`, `name`, `phone`, `email`, `pharmacy_name`, `city_pincode`, `area`, `city`, `preferred_time`, `monthly_sales`, `subject`, `message`, `source`, `notes`, `plan`, `consent` | Count, page, find, and the select after an update (`LeadStore.java:20-24`, `LeadStore.java:117-153`) |
| Request `Authentication` | `AccountPrincipal`: disabled flag, account type, staff subtypes | List, read, mark (`LeadAccess.java:12-24`) |
| `Clock` | current instant | Insert only |

No file, cache, or external API is read. Env vars for the datasource and JWT belong to the app and identity profiles, not to this module. Secret values are not copied here.

### Writes

| Action | Condition | Columns |
| --- | --- | --- |
| `INSERT` | `LeadRules.parse` returns a draft | All columns. `status` is the SQL literal `'new'`. Optional empties are null (`LeadStore.java:63-93`) |
| `UPDATE` status | Patch id exists and the new status is `new` or `contacted` | `status` only (`LeadStore.java:146-148`) |
| Delete | Not found in code | No `DELETE` statement and no delete route |

`companyWebsite` is never written.

### Table `website_leads`

Defined only in `V21__website_leads.sql`.

| Column | SQL type | Null | Constraint |
| --- | --- | --- | --- |
| `id` | `UUID` | no | primary key |
| `site` | `TEXT` | no | `CHECK` in (`nammamedmate`, `medmatepharmacy`) |
| `type` | `TEXT` | no | `CHECK` in (`contact`, `demo`, `early-access`, `pharmacy-partner`) |
| `status` | `TEXT` | no | `CHECK` in (`new`, `contacted`) |
| `created_at` | `TIMESTAMPTZ` | no | |
| `name` | `TEXT` | no | |
| `phone`, `email`, `pharmacy_name`, `city_pincode`, `area`, `city`, `preferred_time`, `monthly_sales`, `subject`, `message`, `source`, `notes`, `plan` | `TEXT` | yes | |
| `consent` | `BOOLEAN` | yes | |

Index `website_leads_page` on `(created_at DESC, id DESC)` (`V21__website_leads.sql:27`). There is no foreign key and no second index. The table is not related to `account` or to a pharmacy id. Leads are global.

### Transactions and consistency

`create` and `mark` are `@Transactional` (`LeadService.java:31`, `LeadService.java:74`). `list` and `read` are not. `IdentityConfiguration` enables transaction management on the same profiles (`IdentityConfiguration.java:36`). This module does not declare a `PlatformTransactionManager`. The main datasource is the one Spring Boot configures for `local`, `prod`, and `identity-it`. Catalog builds a separate manager for its own database (`JdbcCatalogStore.java:138`); lead SQL does not use that database.

`ApiProblem` extends `RuntimeException` (`ApiProblem.java:5`), so a throw after a write rolls the transaction back. On create, validation throws before `insert`. On mark, a zero-row update returns 404 without a second write. A successful update then `find`s the row inside the same method (`LeadStore.java:145-153`). There is no `SELECT FOR UPDATE`, no version column, and no isolation hint. Concurrent patches are last write wins.

`LeadIT` truncates `website_leads` in its setup (`LeadIT.java:51`). That is test-only.

### Events

N/A, because this module publishes and consumes no messages.

### Sensitive data

The table holds personal data in plaintext: `name`, `phone`, `email`, pharmacy name, area, city, pincode text, and free-text `message` and `notes`. List responses include `phone` and `email` (`LeadViews.java:11-19`). There is no masking, encryption call, or retention column in this module. The public create path can set `notes` and `source`. Staff patch cannot change them.

### Lineage

JSON body → `LeadRules.parse` (trim, honeypot, per-form checks, empty string to null) → `LeadStore.insert` → `website_leads` → `LeadViews.Detail` on 201, or `LeadViews.Summary` on the list, or `Detail` on read and after a status update.

## 7. Logging, Monitoring and Error Handling

This module does not create a logger. A search for `Logger`, `log.`, metrics, and `@Timed` under `pharmacy_server_leads` returned no matches. There is no audit line for create or for a status change. The status update does not store who did it or when.

Process logging still applies. The default pattern is `%5p [requestId=%X{requestId:-}]` (`application.yml:25-27`). Profile `prod` switches the console to ECS JSON (`application-prod.yml:1-4`). `RequestIdFilter` puts `requestId` on the MDC for every request (`RequestIdFilter.java:24-31`).

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| warn | `Rejected request {}` | `ApiExceptionHandler.java:27` | request id only | An `IllegalArgumentException`. Lead code does not throw that type |
| error | `Unhandled error {}` plus the exception | `ApiExceptionHandler.java:40` | request id and stack | Any non-`ErrorResponse` exception that is not `ApiProblem`, including a database failure |

`ApiProblem` responses are not logged by the handler (`ApiExceptionHandler.java:17-22`).

Audit logging: absent.

Metrics and tracing: N/A for this module, because it emits none. Process actuator exposes `health` and `info` only (`application.yml:29-38`). That health check does not query `website_leads`.

Error handling in the module is throw `ApiProblem`, or return 204 for a dropped honeypot. There is no catch, no swallowed error, no retry, and no fallback store. `LeadStore.row` calls `created.toInstant()` with no null check (`LeadStore.java:157-164`). `created_at` is `NOT NULL`, so a normal row does not hit that. A null timestamp would become an unhandled 500.

Sensitive data in logs: this module does not log lead fields. The unhandled-error path logs the exception object. A JDBC exception message can include SQL text. The insert uses bound parameters (`LeadStore.java:74-92`), and this module does not add lead values to a log statement. Severity if a driver message included a bound value: Medium. No test shows that message.

## 8. Security Considerations

Authentication and authorization, in order, on `local`, `prod`, and `identity-it`:

1. `JwtFilter` runs on every path except `POST /auth/admin-bootstrap` (`JwtFilter.java:34-36`). Leads are not in the anonymous-credential bypass (`JwtFilter.java:88-94`).
2. No `Authorization` header, or a header that does not start with `Bearer `, leaves the request unauthenticated (`JwtFilter.java:38-41`).
3. A bearer that does not parse, a missing account, or a disabled account returns 401 `Session was not accepted` (`JwtFilter.java:43-73`).
4. A pharmacy staff principal whose owner account is disabled returns 401 `This pharmacy is restricted.` (`JwtFilter.java:75-78`).
5. `PharmacyGateFilter` then allows `/api/v1/leads` even when the pharmacy is not approved (`PharmacyGateFilter.java:27-43`).
6. Spring Security's `authorizeHttpRequests` permits the path for everyone (`IdentityConfiguration.java:105-113`).
7. `LeadAccess.read` allows a non-disabled `ADMIN`, or a non-disabled `STAFF` whose subtype set contains `SUPPORT` (`LeadAccess.java:12-24`). `AccountType` also has `PHARMACY`, `CUSTOMER`, and `RIDER` (`AccountType.java:5-10`). `StaffSubtype` also has `FINANCE`, `SALES`, `COMPLIANCE`, and `PHARMACIST` (`StaffSubtype.java:5-10`). Those fail the check. The slice test covers anonymous, pharmacy owner, finance staff, and disabled support as 403 (`LeadControllerTest.java:80-92`). `LeadIT` covers anonymous and a pharmacy owner as 403 (`LeadIT.java:72-84`).

Create never calls `LeadAccess`. Anyone who gets past `JwtFilter` can insert a lead.

The disabled check inside `LeadAccess` is reachable in the slice test, which puts a principal on the request without `JwtFilter` and expects 403 (`LeadControllerTest.java:88-92`). On the profiles where the controller exists, `JwtFilter` returns 401 for a disabled account before the controller (`JwtFilter.java:65-72`). See GAP-LEADS-010.

Input: text length caps and the email and phone patterns are the sanitizers. SQL uses named parameters (`LeadStore.java:74-132`). Filter values that reach SQL are either `""` or a member of a closed set. That is parameterized, not concatenated.

The honeypot is the only anti-automation control in this module. There is no rate limiter in `apps/pharmacy_server` (search for `RateLimiter`, `rate-limit`, `Bucket4j`, and `resilience4j` found no matches). CORS allows the configured site origins and `http://localhost:*` (`ApiCorsConfiguration.java:16-30`). CSRF is disabled on the identity chain (`IdentityConfiguration.java:93`). The public route is a JSON POST without a browser session cookie, so the CSRF disable matches the stateless token design. It also means any page that can read the API origin can POST a lead.

Secrets: this module reads none. Local and prod JWT material lives in identity profile files and is not repeated here.

Access-control gaps that the code actually has are GAP-LEADS-001 and GAP-LEADS-002. List and detail are not pharmacy-scoped: every admin and every support staff member sees every site (`list-leads.bru` docs say the same, and `LeadStore` has no pharmacy predicate).

## 9. Testing and Quality

| Test | What it runs | What it shows |
| --- | --- | --- |
| `LeadRulesTest` | Plain JUnit, no Spring | The five forms parse; a missing email, a bad email, a mismatched site/type pair, a bad pharmacy phone together with `consent: false`, an over-long message, and a null body fail with `Lead is not valid`; a filled honeypot is dropped; status moves both ways; filters reject unknown values (`LeadRulesTest.java:13-70`) |
| `LeadControllerTest` | Standalone `MockMvc`, mocked `LeadStore`, real `LeadService` and `ApiExceptionHandler` | 201 stores a contact; honeypot is 204 and does not call `insert` a second time; `{}` is 400 and does not insert; anonymous, pharmacy owner, finance staff, and disabled support are forbidden on the routes that test calls; bad `status` and `size=101` are 400; admin list is 200; missing id is 404; support and admin can patch both statuses (`LeadControllerTest.java:49-129`) |
| `LeadIT` | `@SpringBootTest` on profile `identity-it`, real HTTP and Postgres | Public create, honeypot 204, invalid 400, anonymous and pharmacy owner 403, paging of 26 rows, `site=medmatepharmacy` filter, bad status, `size=101`, support then admin status changes, missing id 404 (`LeadIT.java:56-123`) |
| `ApiCorsTest` | CORS slice, not the lead controller | Preflight of `POST /api/v1/leads` allows the two pharmacy-site origins (`ApiCorsTest.java:59-70`) |

`LeadDatabase` starts Postgres 16 via Testcontainers when `docker info` succeeds, and otherwise points at `jdbc:postgresql://127.0.0.1:5432/medmate_server_it` (`LeadDatabase.java:12-30`). Credentials in that fallback are test configuration, not copied here.

Untested paths that the production code still has:

- Each rejected field is not asserted separately. Several failures share the detail `Lead is not valid`.
- HTTP coverage of a bad `site` or `type` query is only in `LeadRulesTest`, not in `LeadIT`.
- Customer, rider, sales, compliance, and pharmacist principals are not fixtures. `LeadAccess` rejects them because they are not admin and not support.
- Malformed JSON, a missing body, a non-UUID id, and a non-JSON content type.
- Persistence of `source`, `notes`, and a false `consent` on a `nammamedmate` form.
- A database `CHECK` failure and the 500 body.
- Two concurrent patches.

Code smells: the allow-lists exist twice (Java and SQL). `LeadService.detail` copies every column by hand. No method is long enough to call oversized. No dead type was found: `LeadAccess.read`, `LeadRules.parse`, `nextStatus`, and the three filters all have callers. No `TODO` or `FIXME`.

`LeadControllerTest` builds principals with a phone string in the fixture (`LeadControllerTest.java:173-189`). This document does not copy that value.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-LEADS-001 | security | Public create has no rate limit, captcha, or auth. The honeypot is the only drop. A non-empty honeypot returns 204, which is distinct from 201 | `LeadService.java:32-41`; no rate-limit type in `apps/pharmacy_server` | Medium | A client can fill `website_leads` with plaintext personal data | Add a limit at the edge, or accept the risk in an ADR |
| GAP-LEADS-002 | error handling | Create is public only when `Authorization` is absent or not a Bearer token. A present Bearer token that does not parse returns 401 and does not store the form. OTP routes have an explicit bypass. Leads do not | `JwtFilter.java:38-53`, `JwtFilter.java:88-94`, `LeadController.java:28-30` | Medium | A site that sends a stale access token with the form loses the lead | Skip token rejection for `POST /api/v1/leads`, or document that clients must omit `Authorization` |
| GAP-LEADS-003 | missing functionality | There is no delete route, no retention job, and no link from a lead to an account that could erase it. List responses include phone and email | `LeadStore.java` has no `DELETE`; `LeadViews.java:11-19` | Medium | Personal data from a public form stays until someone edits the database | A retention rule and a delete path, if the business needs erasure |
| GAP-LEADS-004 | logging | Status changes write the new status and nothing else. No actor, no time, no log line | `LeadStore.java:146-148`; no logger in the module | Medium | A later reader cannot see who marked a lead contacted | Store the actor and time, or write an audit line that omits the message body |
| GAP-LEADS-005 | data integrity | Patch does not lock the row and does not keep history. The later transaction wins. Status can return from `contacted` to `new` | `LeadStore.java:145-153`, `LeadRules.java:159-167` | Low | Overlapping edits lose the earlier status with no record | A version column, if two people work the same lead |
| GAP-LEADS-006 | rule inconsistency | A honeypot that is not a string, or is longer than 200 characters, is 400 `Lead is not valid`. Only a non-empty string within 200 characters is a silent 204 | `LeadRules.java:64-70`, `LeadRules.java:227-236` | Low | A client can tell the honeypot field is validated | Treat any non-empty honeypot, including a non-string, as a drop |
| GAP-LEADS-007 | naming | The list query parameter is `type`. The 400 detail is `Form is not valid`. The admin control is labeled Form and still sends `type` | `LeadRules.java:12`, `LeadRules.java:155-157`, `LeadsPage.tsx:88-99` | Low | Clients that branch on the detail string must look for "Form", not "Type" | One word in the parameter, the detail, and the label |
| GAP-LEADS-008 | data integrity | Site, type, and status sets are duplicated in Java and in SQL `CHECK`s. They match today. A future edit of only one side makes a valid parse fail at insert | `LeadRules.java:16-18`, `V21__website_leads.sql:22-24` | Low | That failure becomes a 500, because the service does not catch `DataAccessException` | Generate one list, or map the constraint failure to 400 |
| GAP-LEADS-009 | validation | `PageQuery.offset` is a Java `int` multiplication. `page` can be `Integer.MAX_VALUE`. `(page - 1) * size` overflows. The module does not cap `page` | `PageQuery.java:12-20` | Low | A huge `page` can reach SQL as a negative offset and become a 500 | Reject an offset that does not fit in a signed 32-bit value |
| GAP-LEADS-010 | rule inconsistency | A disabled principal is 403 in `LeadAccess` when the slice test attaches it directly. On `local`, `prod`, and `identity-it`, `JwtFilter` returns 401 `Session was not accepted` first | `LeadAccess.java:13-14`, `LeadControllerTest.java:88-92`, `JwtFilter.java:65-72` | Low | Callers see 401 in the running server and 403 only when the filter is absent | One status for a disabled account, and a test through `JwtFilter` |
| GAP-LEADS-011 | performance | The only index is `(created_at DESC, id DESC)`. Filters on `status`, `site`, and `type` are not indexed. The list runs a `COUNT(*)` and a page query | `V21__website_leads.sql:27`, `LeadStore.java:117-128` | Low | Fine while the table is small. A large table filters by scanning | An index on the filter columns when volume shows up |
| GAP-LEADS-012 | rule inconsistency | The server skill says not to add Spring Security or Flyway. This module ships `V21__website_leads.sql`, and these routes are permitted by a `SecurityFilterChain` | `.cursor/skills/medmate-server/SKILL.md` line 21; `V21__website_leads.sql:1`; `IdentityConfiguration.java:90-115`. The inventory records the same skill clash at `docs/modules/_module-inventory.md:105` | Low | A reader who trusts the skill will look for the wrong stack | Update the skill. The code is the source of truth for this module |

Categories with no extra finding beyond the rows above: contract mismatch (admin paths, page base, filter names, and status values match the server), dead code, hardcoded (the closed sets are the business rules, not stray literals), resilience (no retry exists; GAP-LEADS-002 is the public-create failure mode).

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-LEADS-001 | `notes` and `source` are accepted from the anonymous create body and are not editable by staff. Are they public form fields? |
| OQ-LEADS-002 | The same phone or email can be stored many times (BR-LEADS-020). Should a repeat submit update the existing lead? |
| OQ-LEADS-003 | How long should a lead be kept, and who may delete it? The code has no retention job and no delete route (GAP-LEADS-003). |
| OQ-LEADS-004 | `plan`, `monthlySales`, and `preferredTime` are free text. Tests use values such as a plan name and a sales band. The server does not restrict those strings beyond length. Should it? |
| OQ-LEADS-005 | Moving a lead from `contacted` back to `new` is implemented and the admin screen offers both buttons. Is that a correction the desk needs, given that no history is stored? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Lead | One row in `website_leads` |
| Site | `nammamedmate` or `medmatepharmacy` |
| Form / type | `contact`, `demo`, `early-access`, or `pharmacy-partner`. The query parameter is `type`. The 400 detail says "Form" |
| Status | `new` or `contacted` |
| Honeypot | JSON field `companyWebsite`. A non-empty string drops the request |
| Support | `AccountType.STAFF` with `StaffSubtype.SUPPORT` |
| Detail | The full JSON object under `lead` |
| Summary | The shorter object in `leads[]`, which still includes phone and email |

### Files reviewed

Module (all of `src/main` and `src/test`, plus the pom):

- `apps/pharmacy_server/pharmacy_server_leads/pom.xml`
- `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/LeadAccess.java`
- `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/LeadRules.java`
- `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/store/LeadStore.java`
- `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/web/LeadController.java`
- `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/web/LeadService.java`
- `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/web/LeadViews.java`
- `apps/pharmacy_server/pharmacy_server_leads/src/main/resources/db/migration/V21__website_leads.sql`
- `apps/pharmacy_server/pharmacy_server_leads/src/test/java/in/medmate/pharmacy_server/leads/LeadRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_leads/src/test/java/in/medmate/pharmacy_server/leads/web/LeadControllerTest.java`

App and shared behavior that these routes depend on:

- `apps/pharmacy_server/pom.xml` (versions and module list)
- `apps/pharmacy_server/pharmacy_server_app/pom.xml` (dependency on leads)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/ApiCorsConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml` (Flyway and datasource keys only)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (logging, datasource keys, Flyway)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml` (Flyway on)
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/leads/LeadIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/leads/LeadDatabase.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/config/ApiCorsTest.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/AccountPrincipal.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/AccountType.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/StaffSubtype.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/BlockRules.java` (the `staffOfRestrictedPharmacy` method)
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/PageQuery.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`

In-repo client:

- `apps/admin/src/features/leads/leads.api.ts`
- `apps/admin/src/features/leads/model.ts`
- `apps/admin/src/features/leads/pages/LeadsPage/LeadsPage.tsx`
- `apps/admin/src/features/leads/pages/LeadDetailPage/LeadDetailPage.tsx`
- `apps/admin/src/app/routes/routeConfig.tsx` (leads route and `canSupport` call)
- `apps/admin/src/app/routes/AppRouter.tsx` (leads routes)
- `apps/admin/src/features/authentication/utils/portalAccount.ts` (`canSupport`)
- `bruno/pharmacy-server/leads/folder.bru`
- `bruno/pharmacy-server/leads/create-lead.bru`
- `bruno/pharmacy-server/leads/list-leads.bru`
- `bruno/pharmacy-server/leads/read-lead.bru`
- `bruno/pharmacy-server/leads/update-lead-status.bru`
- `docs/modules/_module-inventory.md` (leads rows only)
- `.cursor/skills/medmate-server/SKILL.md` (the security and Flyway sentence)

`target/` and generated files were not reviewed.
