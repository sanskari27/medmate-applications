# Module: Coupons

Evidence date: 2026-12-08. Scope is `apps/pharmacy_server/pharmacy_server_coupons` plus the cart and order call sites that use it. Claims cite the current tree. Confidence is High unless marked.

## 1. Overview

Platform staff and a pharmacy create named discount codes for the customer app. A customer can see which codes a pharmacy currently accepts and can ask what a code would take off an order total. The cart asks the same calculator before it stores a code and again when it prices each pharmacy group. Nothing in this repository writes a redemption row, so a use limit stored on the coupon stays at whatever is already in `coupon_redemption`.

The module is the Maven artifact `in.medmate:pharmacy_server_coupons` (Java 21, Spring Boot 3.5.6). It is a Spring MVC controller, a service, a plain rules type, and a JDBC store. It is not a separate process. `MedmateServerApplication` scans `in.medmate.pharmacy_server`, so these beans are part of `pharmacy_server_app` (`apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java:6-11`, `apps/pharmacy_server/pom.xml:9-10`, `apps/pharmacy_server/pom.xml:52`). Persistence is `JdbcClient`, not JPA. Schema changes are Flyway scripts in this module. Banner bytes go through identity's `DocumentStore`. Errors are `ApiProblem`, rendered as `ProblemDetail`. The controller, service, and store exist only on profiles `local`, `prod`, and `identity-it` (`CouponController.java:26-27`). On any other profile those beans are absent, so these routes are not registered. `.cursor/skills/medmate-server/SKILL.md:21` says the server has no Flyway or S3. This module ships Flyway SQL and stores banners in the document store, which is S3 when an upload bucket is set (`S3StorageClients.java:19-23`).

No `CODEOWNERS` file was found. Git history for `apps/pharmacy_server/pharmacy_server_coupons` is 5 commits, all authored by Sanskar. The latest is `e099bf3` on 2026-11-28, message "Add online offers functionality to partner console".

Maturity: 6 production Java files (1,517 lines) and 4 test classes (954 lines). `CouponRulesTest` exercises parsing, banners, and the discount math without Spring. Three MockMvc slices cover the controller with a mocked store. There is no `*IT` and no JDBC test in this module. A search of this module for `TODO`, `FIXME`, and `HACK` returned no matches.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound HTTP is the nine mappings on `CouponController`. Inbound in-process use is `CouponService.quoteFor`, called by cart. Orders copy the coupon code off the cart view and do not call this module.

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Admin console and sales staff | HTTP `GET/POST /api/v1/coupons`, `GET/PUT /api/v1/coupons/{id}` | Create and maintain platform coupons (`owner_pharmacy_id` null) | `CouponController.java:35-64`, `CouponService.java:287-292` |
| Inbound | Pharmacy owner or staff | HTTP `GET/POST /pharmacy/coupons`, `PUT /pharmacy/coupons/{id}` | Create and maintain coupons owned by that pharmacy | `CouponController.java:66-87`, `CouponService.java:111-163` |
| Inbound | Customer app | HTTP `GET /api/v1/customer/pharmacies/{pharmacyId}/coupons` | List codes that pharmacy accepts right now | `CouponController.java:89-92`, `CouponStore.java:212-230` |
| Inbound | Customer app | HTTP `POST /api/v1/customer/coupons/preview` | Price one code against an order total | `CouponController.java:94-97`, `CouponService.java:196-225` |
| Inbound | `pharmacy_server_cart` | Java `CouponService.quoteFor` | Attach a code, then price each selected pharmacy group | `CartService.java:144-152`, `CartService.java:280-316`, `apps/pharmacy_server/pharmacy_server_cart/pom.xml:33-36` |
| Inbound | `pharmacy_server_app` `CartIT` | HTTP cart coupon route against a row inserted into `coupon` | One flat code of 50.00 on merchandise 270.00 yields discount 50.00 and payable 220.00 | `CartIT.java:146-151`, `CartIT.java:320-326` |
| Outbound | `pharmacy_server_shared` | Java `ApiProblem`, `PageQuery` | Error body and platform list paging | `CouponService.java:395-404`, `CouponController.java:40` |
| Outbound | `pharmacy_server_identity` | Java `Current`, `Access`, `DocumentStore`, `MedmateIdentityProperties`, `Clock` | Sign-in principal, platform and pharmacy checks, banner bytes, banner key prefix, clock | `CouponAccess.java:15-35`, `CouponService.java:36-41`, `IdentityConfiguration.java:39-42`, `IdentityConfiguration.java:74-77` |
| Outbound | `pharmacy_server_customer` | Java `CustomerAccess.allowed` | Customer routes require an enabled customer account | `CouponAccess.java:37-39`, `CustomerAccess.java:10-12` |
| Outbound | Postgres `coupon`, `coupon_pharmacy`, `coupon_redemption`, read of `pharmacy` | JDBC | Store the definition, pharmacy links, and read use counts | `CouponStore.java:66-96`, `V31__coupons.sql:1-52` |
| Downstream, no call into this module | `pharmacy_server_orders` | Reads `cart.coupon().code()` while inserting an order | Persists the code and the cart's already computed discount | `OrderService.java:105-106`, `OrderService.java:129` |

Route appendix rows for coupons: all nine were found on `CouponController`. No extra mapping was found in this module. These paths from the assignment are not mapped: `PUT /api/v1/coupons` without an id, `PUT /pharmacy/coupons` without an id, `GET /pharmacy/coupons/{id}`, and any `DELETE`. Not found in code.

`quoteFor` is the contract cart uses (`CouponService.java:165-178`):

- The code argument is matched with SQL `c.code = :code`. This method does not trim or uppercase. Preview uppercases before that lookup (`CouponRules.java:294-303`). Cart uppercases before it calls `quoteFor` (`CartService.java:697-708`).
- `Optional.empty()` means no row has that exact code. Cart turns that into HTTP 400 detail `Coupon is not recognised` on attach, and into the cart-level problem `Coupon is not recognised` while pricing (`CartService.java:147-148`, `CartService.java:280-283`).
- A present `Quote` whose `problem` is set still counts as "the code exists". Attach stores the code. Pricing copies `problem` onto that pharmacy group and leaves the group discount at 0.00 (`CartService.java:304-316`).
- A present `Quote` with a null problem supplies `discount`. Cart uses that amount. Cart does not use `quote.payable()`. Group payable is merchandise minus that discount, plus the group's delivery (`CartRules.java:136-138`).
- Cart calls `quoteFor` once per selected pharmacy group, passing that group's merchandise and that pharmacy id. Each call is independent. `CartRulesTest` expects a flat 50.00 coupon to discount a 180.00 group by 50.00 and a 90.00 group by 50.00 (`CartRulesTest.java:22-43`).
- The existence probe uses order total `1` and a null pharmacy id (`CartService.java:147`). An inactive, expired, not-yet-started, minimum-not-met, use-limited, or selected-pharmacy code still attaches, because those outcomes are a `Quote` with a problem, not an empty optional.
- `customerId` is the account id. It is used only to count `coupon_redemption` rows.

```mermaid
flowchart LR
  admin["Admin or sales staff"] --> platform["/api/v1/coupons"]
  pharmacy["Pharmacy owner or offers staff"] --> pharmacyApi["/pharmacy/coupons"]
  customer["Customer account"] --> customerApi["Customer coupon routes"]
  platform --> service["CouponService"]
  pharmacyApi --> service
  customerApi --> service
  cart["CartService"] -->|"quoteFor"| service
  service --> rules["CouponRules"]
  service --> store["CouponStore"]
  service --> docs["DocumentStore"]
  service --> access["CouponAccess"]
  access --> identity["identity Access"]
  access --> customerAccess["CustomerAccess"]
  store --> db["Postgres coupon tables"]
  docs --> objects["S3 or memory"]
  cart --> cartView["Cart JSON"]
  cartView --> orders["OrderService copies code"]
```

## 3. What It Contains

```text
pharmacy_server_coupons/
  pom.xml                          Maven deps: shared, identity, customer, web, jdbc
  src/main/java/.../coupons/
    CouponAccess.java              Who may manage, edit, or preview
    CouponRules.java               Parse, banner checks, quote math
    store/CouponStore.java         JDBC reads and writes
    web/CouponController.java      Nine HTTP mappings
    web/CouponService.java         Orchestration, banners, quoteFor
    web/CouponViews.java           Response records
  src/main/resources/db/migration/
    V31__coupons.sql               coupon, coupon_pharmacy, coupon_redemption
    V39__coupon_owner.sql          owner_pharmacy_id
  src/test/java/.../coupons/
    CouponRulesTest.java           Rules without Spring
    web/CouponControllerTest.java  Platform and customer-list slice
    web/CouponPreviewControllerTest.java
    web/PharmacyCouponControllerTest.java
```

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `CouponController` | Maps HTTP, requires a principal, reads the banner part | `CouponController.java:25-108` |
| `CouponService` | Auth checks, persistence, banner put/delete, views, `quoteFor` | `CouponService.java:27-178` |
| `CouponRules` | Field checks and discount math with no Spring types | `CouponRules.java:15-185` |
| `CouponStore` | SQL for coupon rows, pharmacy links, existence, use counts | `CouponStore.java:19-259` |
| `CouponAccess` | Platform `sales`, pharmacy `offers:*`, customer account | `CouponAccess.java:8-39` |
| `CouponViews` | JSON records for list, detail, pharmacy desk, store list, preview | `CouponViews.java:11-87` |

Configuration this module reads: `MedmateIdentityProperties.uploadPrefix()`, which is `medmate.uploads.prefix` or the default `app-uploads/medmate-server` (`CouponService.java:370-372`, `MedmateIdentityProperties.java:24-28`). The banner key is `{prefix}/coupon-banners/{couponId}`. No `medmate.coupon` keys were found. No feature flag was found. The process multipart limits are 6MB per file and 40MB per request (`application.yml:15-18`). This module does not read those properties. Local and identity-it set `medmate.uploads.bucket` to an empty string (`application-local.yml:23-25`). Prod reads `S3_BUCKET` or `APP_UPLOADS_BUCKET`, defaulting to empty (`application-prod.yml:27-29`). An empty bucket selects `MemoryDocumentStore` (`S3StorageClients.java:19-23`).

Scheduled jobs, listeners, and message consumers: not found in this module. Caching annotations: not found in this module.

Flyway is off on the default profile and on for `local` and `prod` (`application.yml:13-14`, `application-local.yml:8-9`, `application-prod.yml:11-12`). The YAML does not set a custom Flyway location. These scripts sit on the classpath at `db/migration`.

## 4. Interfaces: Requests and Responses

Nine HTTP handlers. One in-process function, `quoteFor`, is documented after them. Beans exist on `local`, `prod`, and `identity-it` only.

### Auth chain on those profiles

`IdentityConfiguration` registers a stateless chain: CSRF off, coupon paths absent from `permitAll`, every other request authenticated (`IdentityConfiguration.java:90-126`). `JwtFilter` runs first (`JwtFilter.java:32-81`):

| Condition | Status | Title | Detail |
| --- | --- | --- | --- |
| No `Authorization: Bearer` header | 401 | Unauthorized | `Sign in is required` |
| Bearer token not accepted, or account missing, or account disabled | 401 | Unauthorized | `Session was not accepted` |
| Pharmacy staff whose owner is restricted | 401 | Unauthorized | `This pharmacy is restricted.` |
| Pharmacy account whose verification is not approved. Coupon paths are not on the gate allow-list | 403 | Forbidden | `Pharmacy is not approved` |

Filter bodies are `application/problem+json` with `type`, `title`, `status`, `detail`, and `requestId` (`ProblemResponses.java:18-29`). `requestId` is the `X-Request-Id` header when it matches `^[A-Za-z0-9._-]{1,64}$`; otherwise a new UUID (`RequestIds.java:7-19`).

`OpenSecurityConfig` permits every request and is active only when the profile is none of `local`, `prod`, and `identity-it` (`OpenSecurityConfig.java:12-20`). On those other profiles the coupon controller is not registered.

`Current.require` is a second check inside the controller: a principal that is not an `AccountPrincipal` throws 401 `Sign in is required` (`Current.java:12-17`). The MockMvc slices hit this path because they do not install the filter chain. On `local`, `prod`, and `identity-it`, a missing bearer is rejected by the entry point with the same detail before the controller runs.

`ApiProblem` from this module becomes `ProblemDetail`: `title`, `detail`, HTTP status, and `requestId`. Title is `Bad request`, `Forbidden`, or `Not found` for 400, 403, and 404 (`CouponService.java:395-404`, `ApiExceptionHandler.java:17-22`). An `ErrorResponse` thrown by Spring MVC is rethrown (`ApiExceptionHandler.java:34-38`). Any other exception becomes 500 title `Unexpected error`, detail `Unexpected error`, and is logged with the request id (`ApiExceptionHandler.java:34-44`).

Framework failures this module does not map (confidence Medium on the status, High that the module does not catch them): a non-UUID `{id}` on the platform and pharmacy id routes; a missing `coupon` part; a body that is not `multipart/form-data` on create and update; a preview body that is not JSON; a part larger than 6MB or a request larger than 40MB.

Idempotency keys, rate limits, and sorting or filtering query parameters: not found in this module. Versioning is the `/api/v1` prefix on platform and customer routes. Pharmacy routes have no version prefix. Money in responses is a string with two decimal places, half-up, or JSON null when the stored value is null (`CouponService.java:406-411`). Instants are record fields. This module sets no Jackson date format. Success bodies are the record JSON, field names matching the record components.

### GET `/api/v1/coupons`

Platform list. Auth: chain above, then `CouponAccess.manage`. Allowed: enabled `ADMIN`, or enabled `STAFF` whose subtypes include `SALES` (`CouponAccess.java:15-19`, `Access.java:10-26`). The slice shows a missing principal as 401, finance staff as 403 detail `This action is not allowed.`, and sales and admin as 200 (`CouponControllerTest.java:62-76`). A pharmacy account fails the same check because `Access.platform` accepts only `ADMIN` or `STAFF` (`Access.java:14-18`).

Query: `page` optional, default `1`. `size` optional, default `25`, maximum `100`. Both are strings parsed as integers. Blank, non-numeric, `page < 1`, or `size` outside `1..100` is 400 title `Bad request`, detail `Page is not valid` (`PageQuery.java:7-22`, `PageQuery.java:55-57`). No other query parameters are read.

Success 200 `CouponViews.ListResponse`: `coupons` (array of summary), `page`, `size`, `total`. `total` is the count of rows with `owner_pharmacy_id` null, including rows outside this page (`CouponService.java:44-49`, `CouponStore.java:167-180`). Sort is `created_at DESC, id DESC`. A page past the end is 200 with `coupons: []` and the same total. Summary fields:

| Field | Type | Notes |
| --- | --- | --- |
| `id` | UUID | |
| `code`, `title`, `discountType` | string | `discountType` is `pct` or `flat` |
| `discountValue`, `maxDiscount`, `minOrder` | string or null | two decimals |
| `startsAt`, `endsAt` | instant or null | |
| `maxRedemptions`, `maxPerCustomer` | integer or null | null means no cap in the quote rules |
| `pharmacyScope` | string | `all` or `selected` |
| `pharmacyCount` | integer | rows in `coupon_pharmacy` |
| `active` | boolean | |
| `redemptions` | integer | count of `coupon_redemption` |
| `banner.contentType`, `banner.url` | string | URL from `DocumentStore.url` |

`pharmacyIds` are not in the summary. They are loaded only for a single read when scope is `selected` (`CouponService.java:227-229`).

Errors: auth rows above; 403 `This action is not allowed.`; 400 `Page is not valid`.

Example:

```http
GET /api/v1/coupons?page=1&size=25
Authorization: Bearer <token>
```

```json
{
  "coupons": [{
    "id": "00000000-0000-4000-8000-0000000000d1",
    "code": "WELCOME10",
    "title": "Welcome offer",
    "discountType": "pct",
    "discountValue": "10.00",
    "maxDiscount": null,
    "minOrder": null,
    "startsAt": null,
    "endsAt": null,
    "maxRedemptions": null,
    "maxPerCustomer": null,
    "pharmacyScope": "all",
    "pharmacyCount": 0,
    "active": true,
    "redemptions": 0,
    "banner": { "contentType": "image/png", "url": "https://files.example/banner.png" }
  }],
  "page": 1,
  "size": 25,
  "total": 1
}
```

The sample URL is the test double. The real URL shape is in section 6.

### GET `/api/v1/coupons/{id}`

Platform read. Same auth as the list. Path `id` is a UUID.

Success 200 `CouponViews.One`: `{ "coupon": <detail> }`. Detail matches the summary, with `pharmacyIds` (UUID array) instead of `pharmacyCount`, plus `createdAt` and `updatedAt` (`CouponViews.java:31-49`). Scope `all` returns `pharmacyIds: []` even if link rows existed; the service loads links only when the stored scope is `selected` (`CouponService.java:227-229`).

Errors: auth rows; 403 `This action is not allowed.`; 404 `Coupon was not found` when the id is missing or the row has an owner pharmacy (`CouponService.java:287-292`, `CouponService.java:391-393`).

```http
GET /api/v1/coupons/00000000-0000-4000-8000-0000000000d1
```

```json
{ "coupon": { "id": "00000000-0000-4000-8000-0000000000d1", "code": "WELCOME10", "pharmacyScope": "all", "pharmacyIds": [], "active": true, "redemptions": 0 } }
```

No paging.

### POST `/api/v1/coupons`

Platform create. Same auth as the list. `consumes` `multipart/form-data`.

| Part | Required | Type | Constraints |
| --- | --- | --- | --- |
| `coupon` | yes | JSON object, bound as `JsonNode` | Fields below. Tests send `application/json` |
| `banner` | yes for create | file bytes | JPEG, PNG, or WebP, including `image/jpg`. Maximum 2,097,152 bytes |

`coupon` fields. Omitted means the default in the last column. A present null is treated as omitted (`CouponRules.java:509-511`).

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `code` | string | yes | Trimmed, uppercased, `[A-Z0-9-]{4,20}` | |
| `title` | string | yes | Trimmed, 1 to 80 characters | |
| `discountType` | string | yes | Exact `pct` or `flat` | |
| `discountValue` | number or string | yes | Greater than 0, at most 2 decimal places, at most 10 digits before the decimal | |
| `maxDiscount` | number or string | no | Same money rules. Allowed only when type is `pct`. Blank string clears | null |
| `minOrder` | number or string | no | Same money rules. Blank string clears | null |
| `startsAt`, `endsAt` | string | no | `Instant.parse`. Blank string clears. If both are set, end must be after start | null |
| `maxRedemptions`, `maxPerCustomer` | integer or string | no | Integer 1 through 1,000,000. Blank string clears | null |
| `pharmacyScope` | string | no | `all` or `selected` | `all` |
| `pharmacyIds` | array of UUID strings | when scope is `selected` | Duplicates collapse. Every id must exist in `pharmacy`. Scope `all` discards the ids after they parse | `[]` |
| `active` | boolean | no | A present non-boolean is rejected | `true` |

Success 201 `CouponViews.One`, same detail shape as GET by id. The new id is `UUID.randomUUID()`. `owner_pharmacy_id` is stored as null (`CouponService.java:71-76`).

Errors, all 400 title `Bad request` unless noted:

| Detail | Trigger |
| --- | --- |
| `This action is not allowed.` | 403, caller is not admin or sales |
| `Title is required` | Coupon JSON is null, not an object, or the title is blank. A missing `coupon` part is the framework error in the preamble |
| `Coupon code is required` | Code missing or blank |
| `Coupon code is not valid` | Code fails the pattern |
| `Title is too long` | Title longer than 80 |
| `Discount type is not recognised` | Missing or not `pct` / `flat` |
| `Discount is invalid` | Missing, not a number, more than 2 decimals, or more than 10 integer digits |
| `Discount must be greater than zero` | Zero, negative, or missing value after parse |
| `Percent discount cannot exceed 100` | `pct` value greater than 100 |
| `Maximum discount is invalid` / `Maximum discount must be greater than zero` | Bad or non-positive cap |
| `Maximum discount is only for a percent coupon` | Cap set on a `flat` coupon |
| `Minimum order is invalid` / `Minimum order must be greater than zero` | Bad or non-positive minimum |
| `Start is invalid` / `End is invalid` | Unparseable instant |
| `End must be after the start` | End equal to or before start |
| `Use limit is invalid` / `Per-customer limit is invalid` | Not an integer in `1..1000000` |
| `Pharmacy scope is not recognised` | Value other than `all` or `selected` |
| `Pharmacy is not valid` | `pharmacyIds` not an array, or an item that is not a UUID |
| `Choose at least one pharmacy` | Scope `selected` and no ids |
| `Active is not valid` | `active` present and not a boolean |
| `Banner is required` | Banner part missing or empty |
| `Banner must be an image` | Content type not jpeg, png, or webp, or the part bytes could not be read (`CouponController.java:99-107`) |
| `Banner is too large` | More than 2,097,152 bytes |
| `Pharmacy was not found` | A selected pharmacy id is not in `pharmacy` |
| `Coupon code is already in use` | Unique `code` conflict. The banner object just stored is deleted (`CouponService.java:75-79`) |

A database failure that is not a duplicate key leaves the method as an uncaught exception and becomes 500 `Unexpected error`. The banner object is deleted only in the duplicate-key catch.

```http
POST /api/v1/coupons
Content-Type: multipart/form-data

coupon: {"code":"welcome10","title":"Welcome offer","discountType":"pct","discountValue":10}
banner: <png bytes>
```

```json
{ "coupon": { "code": "WELCOME10", "title": "Welcome offer", "discountType": "pct", "discountValue": "10.00", "pharmacyScope": "all", "pharmacyIds": [], "active": true, "redemptions": 0 } }
```

No paging. A retry with the same code is 400, not a replay of the first response.

### PUT `/api/v1/coupons/{id}`

Platform replace. Same auth and the same `coupon` and `banner` parts. Banner is optional. An omitted or empty banner keeps the stored key and content type (`CouponRules.java:88-90`, `CouponService.java:98-105`).

The body is parsed as a new draft. The stored row is used for the code check and for the previous banner key. It is not used to fill omitted fields (`CouponRules.java:187-277`, `CouponRules.java:280-291`). Omitted `pharmacyScope` becomes `all`. Omitted `active` becomes `true`. Omitted limits, dates, `maxDiscount`, and `minOrder` become null. Sending a different code, or a code that fails the pattern, is 400 `Coupon code cannot be changed`. The `UPDATE` statement does not set `code` (`CouponStore.java:113-128`).

Success 200 `CouponViews.One`.

Errors: the create list, plus 404 `Coupon was not found` when the id is missing, owned by a pharmacy, or the update matches zero rows (`CouponService.java:106-108`). `Banner is required` is not produced, because the banner is optional. `Coupon code is required` and `Coupon code is not valid` are not produced on update; those inputs become `Coupon code cannot be changed`.

```http
PUT /api/v1/coupons/00000000-0000-4000-8000-0000000000d1

coupon: {"code":"WELCOME10","title":"Welcome offer","discountType":"pct","discountValue":10,"active":false}
```

```json
{ "coupon": { "code": "WELCOME10", "active": false } }
```

No paging.

### GET `/pharmacy/coupons`

Pharmacy list. Auth chain, then `CouponAccess.pharmacy` with key `offers:read`. Allowed: enabled pharmacy account, verification `APPROVED`, and either role `OWNER` or role `STAFF` whose permission set contains `offers:read` (`CouponAccess.java:9-11`, `CouponAccess.java:22-35`, `Access.java:30-48`). The pharmacy id is the principal's pharmacy, passed as both the account pharmacy and the target pharmacy. A staff member with only `offers:create` receives 403 `Coupons cannot be read` (`PharmacyCouponControllerTest.java:61-65`).

No query parameters. Success 200 `{ "coupons": [ ... ] }` in `created_at DESC, id DESC` order. Each item is a pharmacy coupon: id, code, title, discount type, discount value, max discount, min order, start, end, max redemptions, max per customer, active, redemptions, banner. Scope, pharmacy ids, and timestamps are not in this view (`CouponViews.java:69-83`). The query keeps rows whose `owner_pharmacy_id` equals the caller (`CouponStore.java:183-189`).

Errors: auth chain; 403 `Coupons cannot be read`. An empty list is 200.

```json
{ "coupons": [{ "id": "00000000-0000-4000-8000-0000000000d1", "code": "WELCOME10", "discountType": "pct", "discountValue": "10.00", "active": true, "redemptions": 0, "banner": { "contentType": "image/png", "url": "https://files.example/banner.png" } }] }
```

No paging. The response has no `total`.

### POST `/pharmacy/coupons`

Pharmacy create. Auth key `offers:create`. Failure detail `Coupons cannot be created`. Same multipart parts as platform create.

Before validation, an object body is rewritten: `pharmacyScope` becomes `selected` and `pharmacyIds` becomes a one-element array of the caller's pharmacy id (`CouponService.java:313-321`). A client value of `all` or another pharmacy id is overwritten. The test sends `pharmacyScope: all` and an empty id list and the stored draft is `selected` with that pharmacy (`PharmacyCouponControllerTest.java:77-94`).

The caller's pharmacy must exist or the response is 400 `Pharmacy was not found`. Success 201 `{ "coupon": <pharmacy coupon> }`. `owner_pharmacy_id` is the caller's pharmacy (`CouponService.java:274-280`).

Errors: the platform create validation list, with the scope and pharmacy-id checks applied to the rewritten body. Duplicate code is 400 `Coupon code is already in use`, and the new banner object is deleted. The unique index is global, so a pharmacy code cannot repeat a platform code (`V31__coupons.sql:19`).

```http
POST /pharmacy/coupons

coupon: {"code":"welcome10","title":"Welcome offer","discountType":"pct","discountValue":10,"pharmacyScope":"all","pharmacyIds":[]}
banner: <png bytes>
```

```json
{ "coupon": { "code": "WELCOME10", "discountValue": "10.00", "active": true } }
```

No paging.

### PUT `/pharmacy/coupons/{id}`

Pharmacy replace. Auth key `offers:update`. Failure detail `Coupons cannot be updated`. Path `id` is a UUID. Banner optional, same as platform update.

The row must already be owned by the caller's pharmacy. Any other id is 404 `Coupon was not found` (`CouponService.java:140-141`, `CouponStore.java:192-197`). The body is rewritten to `selected` plus the caller's pharmacy before the same full-replace parse as platform update. Omitted `active` becomes `true`. The code still cannot change.

Success 200 `{ "coupon": <pharmacy coupon> }`. The slice sets `active` to false and expects that value (`PharmacyCouponControllerTest.java:106-116`).

Errors: platform update validation, 403 `Coupons cannot be updated`, 404 `Coupon was not found`. This method does not call `pharmaciesExist`.

```http
PUT /pharmacy/coupons/00000000-0000-4000-8000-0000000000d1

coupon: {"code":"WELCOME10","title":"Welcome offer","discountType":"pct","discountValue":10,"active":false}
```

```json
{ "coupon": { "code": "WELCOME10", "active": false } }
```

`GET /pharmacy/coupons/{id}`: not found in code. The list payload already includes the pharmacy coupon fields.

### GET `/api/v1/customer/pharmacies/{pharmacyId}/coupons`

Customer list for one pharmacy. Auth chain, then `CouponAccess.customer`: principal non-null, not disabled, account type `CUSTOMER` (`CustomerAccess.java:10-12`). A pharmacy principal is 403 `This action is not allowed.` A missing principal on the slice is 401 (`CouponControllerTest.java:152-165`).

Path `pharmacyId` is a string. Blank or not a UUID is 404 `Pharmacy was not found`. A UUID that is not in `pharmacy` is the same 404 (`CouponService.java:184-187`, `CouponService.java:380-388`).

Success 200 `{ "coupons": [ { id, code, title, discountType, discountValue } ] }`. `discountValue` is the configured amount, two decimals, not a computed saving. Rows are active, `starts_at` null or `<= now`, `ends_at` null or `> now`, and either scope `all` or linked to this pharmacy (`CouponStore.java:212-230`). Platform and pharmacy-owned rows both qualify. Use limits and minimum order are not filters. Sort is `created_at DESC, id DESC`.

```http
GET /api/v1/customer/pharmacies/00000000-0000-4000-8000-0000000000b1/coupons
```

```json
{ "coupons": [{ "id": "00000000-0000-4000-8000-0000000000d1", "code": "WELCOME10", "title": "Welcome offer", "discountType": "pct", "discountValue": "10.00" }] }
```

No paging.

### POST `/api/v1/customer/coupons/preview`

Customer quote. Same customer auth. JSON body, not multipart.

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `code` | string | yes | Same pattern and uppercasing as create |
| `orderTotal` | number or string | yes | Money rules, and greater than zero |
| `pharmacyId` | string | no | UUID when present |

Success 200:

| Field | Type |
| --- | --- |
| `code`, `title`, `discountType` | string |
| `discountValue` | string, the configured value |
| `orderTotal`, `discount`, `payable` | string, two decimals |
| `banner.contentType`, `banner.url` | string |

`payable` is the rounded order total minus the discount. It does not add delivery or cart fees.

Errors 400, from the slice and from `previewRequest` / `quote`:

| Detail | Trigger |
| --- | --- |
| `Coupon code is required` | JSON null, a non-object, or a blank code. An absent HTTP body is the framework error in the preamble |
| `Coupon code is not valid` | Pattern fail |
| `Order total is invalid` | Missing or bad money |
| `Order total must be greater than zero` | Zero or negative |
| `Pharmacy is not valid` | Present `pharmacyId` is not a UUID |
| `Coupon is not recognised` | No row for the uppercased code |
| `Coupon is not active` | `active` false |
| `Coupon has not started` | `now` is before `startsAt` |
| `Coupon has expired` | `now` is at or after `endsAt` |
| `Choose a pharmacy` | Scope `selected` and `pharmacyId` omitted |
| `Coupon does not apply at this pharmacy` | Scope `selected` and id not in the link list |
| `Coupon has reached its use limit` | Total redemption rows `>= maxRedemptions` |
| `You have already used this coupon` | This account's rows `>= maxPerCustomer` |
| `Order total is below the minimum` | Rounded total `< minOrder` |

403 `This action is not allowed.` for a non-customer, including sales staff (`CouponPreviewControllerTest.java:64-90`).

```http
POST /api/v1/customer/coupons/preview
Content-Type: application/json

{"code":"welcome10","orderTotal":"500"}
```

```json
{
  "code": "WELCOME10",
  "title": "Welcome offer",
  "discountType": "pct",
  "discountValue": "10.00",
  "orderTotal": "500.00",
  "discount": "50.00",
  "payable": "450.00",
  "banner": { "contentType": "image/png", "url": "https://files.example/banner.png" }
}
```

No paging. The handler does not insert a redemption. Confidence High.

### `CouponService.quoteFor` (in-process)

```text
Optional<CouponRules.Quote> quoteFor(UUID customerId, String code, BigDecimal orderTotal, UUID pharmacyId)
```

No auth check inside the method. Cart has already required a customer. Returns empty only when `findByCode` misses. Otherwise returns `CouponRules.quote` of the row, the row's total redemption count, the count for `customerId`, the given total, the given pharmacy, and `clock.instant()` (`CouponService.java:165-177`). `Quote` is `(orderTotal, discount, payable, problem)`. On failure the first three are null and `problem` is one of the preview strings above. `quote` itself does not reject a zero or negative total; preview does that earlier (`CouponRules.java:124-126` versus `CouponRules.java:162-168`). A null `orderTotal` is not guarded and would throw while setting scale. Cart passes `BigDecimal.ONE` or a merchandise total.

## 5. Business Rules and Validations

Let `T` be the order total after `setScale(2, HALF_UP)`. Let `V` be `discountValue` and `M` be `maxDiscount`.

Percent (`discountType` is `pct`):

```text
D = round_half_up(T * V / 100, 2)
if M is set and D > M: D = round_half_up(M, 2)
```

Anything else, including `flat`:

```text
D = round_half_up(V, 2)
```

Then if `D > T`, `D = T`. Payable `P = round_half_up(T - D, 2)`.

```171:180:apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/CouponRules.java
    private static BigDecimal discount(Snapshot coupon, BigDecimal orderTotal) {
        BigDecimal discount;
        if ("pct".equals(coupon.discountType())) {
            discount = orderTotal.multiply(coupon.discountValue()).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            if (coupon.maxDiscount() != null && discount.compareTo(coupon.maxDiscount()) > 0) {
                discount = coupon.maxDiscount().setScale(2, RoundingMode.HALF_UP);
            }
        } else {
            discount = coupon.discountValue().setScale(2, RoundingMode.HALF_UP);
        }
```

The order-total cap is the next branch (`CouponRules.java:181-184`). Worked examples from `CouponRulesTest`: 10% of 500.00 is 50.00, payable 450.00. 10% of 500.00 with max 30.00 is 30.00, payable 470.00. 10% of 10.05 is 1.01 (1.005 half up), payable 9.04. Flat 40.00 on 80.00 is 40.00, payable 40.00. Flat 100.00 on 80.00 is 80.00, payable 0.00 (`CouponRulesTest.java:127-155`).

The same checks exist in Java and, for a subset, as database checks. The database checks match the Java checks for type, scope, positive value, percent at most 100, positive cap only on `pct`, positive minimum, end after start, and positive use limits (`V31__coupons.sql:20-29`). The database does not enforce the code pattern, the 80-character title, the 2MB banner, the image types, or the 1,000,000 use ceiling.

| ID | Rule | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-COUPONS-001 | Platform list, read, create, and update require an enabled admin, or enabled staff whose subtypes include sales | authorization | `CouponAccess.java:15-19`, `Access.java:10-26`, `CouponService.java:374-377` | 403 `This action is not allowed.` |
| BR-COUPONS-002 | Pharmacy list requires an enabled approved pharmacy owner, or staff with `offers:read` | authorization | `CouponAccess.java:22-34`, `CouponService.java:111-112` | 403 `Coupons cannot be read` |
| BR-COUPONS-003 | Pharmacy create requires `offers:create` under the same pharmacy check | authorization | `CouponService.java:120-121` | 403 `Coupons cannot be created` |
| BR-COUPONS-004 | Pharmacy update requires `offers:update` under the same pharmacy check | authorization | `CouponService.java:137-139` | 403 `Coupons cannot be updated` |
| BR-COUPONS-005 | Customer list and preview require an enabled customer account | authorization | `CouponAccess.java:37-39`, `CustomerAccess.java:10-12` | 403 `This action is not allowed.` |
| BR-COUPONS-006 | A missing bearer or a non-account principal is unsigned | authorization | `IdentityConfiguration.java:116-122`, `Current.java:12-17` | 401 `Sign in is required` |
| BR-COUPONS-007 | A rejected, unknown, or disabled session stops in the JWT filter. Restricted pharmacy staff stop there too | authorization | `JwtFilter.java:44-78` | 401 `Session was not accepted` or `This pharmacy is restricted.` |
| BR-COUPONS-008 | An unapproved pharmacy account is stopped by the pharmacy gate on these paths | authorization | `PharmacyGateFilter.java:27-34` | 403 `Pharmacy is not approved` |
| BR-COUPONS-009 | Create code is trimmed, uppercased, and must match `[A-Z0-9-]{4,20}` | validation | `CouponRules.java:21`, `CouponRules.java:294-311` | 400 `Coupon code is required` or `Coupon code is not valid` |
| BR-COUPONS-010 | Update keeps the stored code. A missing code on update is kept. A different or invalid code is refused. SQL does not update `code` | validation | `CouponRules.java:280-291`, `CouponStore.java:113-128` | 400 `Coupon code cannot be changed` |
| BR-COUPONS-011 | `code` is unique across platform and pharmacy rows | constraint | `V31__coupons.sql:19`, `CouponService.java:75-79`, `CouponService.java:279-283` | 400 `Coupon code is already in use`, and the new banner object is deleted |
| BR-COUPONS-012 | Title is required, trimmed, and at most 80 characters. A non-object body fails this check | validation | `CouponRules.java:19`, `CouponRules.java:187-201` | 400 `Title is required` or `Title is too long` |
| BR-COUPONS-013 | Discount type is exactly `pct` or `flat` | validation | `CouponRules.java:314-322`, `V31__coupons.sql:20` | 400 `Discount type is not recognised`. Database check rejects other stored values |
| BR-COUPONS-014 | Discount value is greater than 0, at most 2 decimal places, at most 10 digits before the decimal, then stored at scale 2 | validation | `CouponRules.java:386-400`, `V31__coupons.sql:6`, `V31__coupons.sql:22` | 400 `Discount is invalid` or `Discount must be greater than zero` |
| BR-COUPONS-015 | A percent value is at most 100. 100 is allowed. 100.01 is refused | validation | `CouponRules.java:213-215`, `V31__coupons.sql:23` | 400 `Percent discount cannot exceed 100` |
| BR-COUPONS-016 | Maximum discount is optional, must be positive money, and is allowed only for `pct` | validation | `CouponRules.java:216-222`, `V31__coupons.sql:24-25` | 400 as in section 4 |
| BR-COUPONS-017 | Minimum order is optional positive money | validation | `CouponRules.java:223-226`, `V31__coupons.sql:26` | 400 `Minimum order is invalid` or `Minimum order must be greater than zero` |
| BR-COUPONS-018 | Start and end are optional instants. Blank clears. Both set requires end after start | validation | `CouponRules.java:227-237`, `CouponRules.java:463-491`, `V31__coupons.sql:27` | 400 `Start is invalid`, `End is invalid`, or `End must be after the start` |
| BR-COUPONS-019 | Use limits are optional integers from 1 through 1,000,000. Blank clears them | validation | `CouponRules.java:20`, `CouponRules.java:423-435` | 400 `Use limit is invalid` or `Per-customer limit is invalid`. The database allows any positive integer (`V31__coupons.sql:28-29`) |
| BR-COUPONS-020 | Scope defaults to `all`. `selected` needs at least one UUID. Duplicates collapse. Scope `all` drops ids after parsing | validation | `CouponRules.java:246-257`, `CouponRules.java:325-352` | 400 `Pharmacy scope is not recognised`, `Pharmacy is not valid`, or `Choose at least one pharmacy` |
| BR-COUPONS-021 | Every pharmacy id on a platform write, and the caller's pharmacy on pharmacy create, must exist. An empty id list passes | validation | `CouponStore.java:238-246`, `CouponService.java:68-70`, `CouponService.java:130-132` | 400 `Pharmacy was not found` |
| BR-COUPONS-022 | Omitted `active` is stored as true. A present non-boolean is refused | default | `CouponRules.java:258-276` | 400 `Active is not valid`, otherwise the draft is active |
| BR-COUPONS-023 | Create requires a banner. Update does not. Types are `image/jpeg`, `image/png`, `image/webp`. `image/jpg` is stored as `image/jpeg`. Parameters after `;` are stripped. Maximum length is 2,097,152 bytes | validation | `CouponRules.java:17`, `CouponRules.java:22`, `CouponRules.java:88-109` | 400 `Banner is required`, `Banner must be an image`, or `Banner is too large` |
| BR-COUPONS-024 | A pharmacy write forces scope `selected` and a single pharmacy id, the caller's | authorization | `CouponService.java:313-321`, `PharmacyCouponControllerTest.java:91-94` | Client scope and ids are replaced, then BR-COUPONS-020 runs on the replacement |
| BR-COUPONS-025 | Platform list and read see rows whose `owner_pharmacy_id` is null. A pharmacy-owned id reads as missing | authorization | `CouponStore.java:167-180`, `CouponService.java:287-292` | 404 `Coupon was not found` on read. The list omits owned rows |
| BR-COUPONS-026 | A pharmacy lists and updates only rows it owns | authorization | `CouponStore.java:183-197`, `CouponService.java:140-141` | 404 `Coupon was not found` for another pharmacy's id |
| BR-COUPONS-027 | A quote requires the coupon active, start reached, and end not reached. Start is inclusive (`now` before start fails; `now` equal to start passes). End is exclusive (`now` before end passes; `now` equal to end fails). The customer list SQL uses `starts_at <= now` and `ends_at > now` | calculation | `CouponRules.java:139-147`, `CouponStore.java:220-222`, `CouponRulesTest.java:163-170` | 400 `Coupon is not active`, `Coupon has not started`, or `Coupon has expired`. The list omits rows that fail the window |
| BR-COUPONS-028 | Scope `selected` requires a pharmacy id that is in the link list. Any other scope skips the pharmacy check | calculation | `CouponRules.java:148-155` | 400 `Choose a pharmacy` or `Coupon does not apply at this pharmacy` |
| BR-COUPONS-029 | Total uses greater than or equal to `maxRedemptions`, or this customer's uses greater than or equal to `maxPerCustomer`, reject the quote. Null limits skip the check | calculation | `CouponRules.java:156-161`, `CouponStore.java:249-258` | 400 `Coupon has reached its use limit` or `You have already used this coupon` |
| BR-COUPONS-030 | After rounding, a total below `minOrder` is rejected. A total equal to the minimum passes | calculation | `CouponRules.java:162-165`, `CouponRulesTest.java:187-192` | 400 `Order total is below the minimum` |
| BR-COUPONS-031 | Discount and payable follow the formulas above. The result cannot exceed the rounded order total | calculation | `CouponRules.java:162-184` | Amounts on the quote, or a problem from an earlier check |
| BR-COUPONS-032 | Preview requires a positive order total. `quote` does not repeat that check | validation | `CouponRules.java:120-126` | 400 `Order total is invalid` or `Order total must be greater than zero` |
| BR-COUPONS-033 | The customer pharmacy list returns active, in-window coupons scoped to all pharmacies or linked to that pharmacy | state transition | `CouponStore.java:212-230` | 404 when the pharmacy id is blank, not a UUID, or missing. Otherwise 200, including an empty array |
| BR-COUPONS-034 | Platform list page defaults are 1 and 25, size at most 100, sort `created_at DESC, id DESC` | default | `PageQuery.java:9-22`, `CouponStore.java:167-170` | 400 `Page is not valid` |
| BR-COUPONS-035 | Response money is scale 2 half-up, or null | default | `CouponService.java:406-411` | Null stays null. Non-null values render as plain strings |
| BR-COUPONS-036 | `quoteFor` is empty only when the exact code is absent. A rule failure is a present quote with a problem | calculation | `CouponService.java:165-177` | Cart attach rejects only the empty case (`CartService.java:147-148`) |
| BR-COUPONS-037 | Platform and pharmacy updates replace optional fields with the defaults in BR-COUPONS-016 through BR-COUPONS-022 when the client omits them | default | `CouponRules.java:216-276` | A platform update that omits `pharmacyScope` stores `all` and the link rewrite clears `coupon_pharmacy` (`CouponStore.java:261-264`) |
| BR-COUPONS-038 | This module reads redemption counts and has no insert into `coupon_redemption` | constraint | `CouponStore.java:249-258`. Repository search for `INSERT INTO coupon_redemption` found only the table definition | Counts stay at the rows already in the table. Preview and checkout do not add a row |

Cart pricing is outside this module and uses BR-COUPONS-036: each selected pharmacy group is quoted on its own merchandise, and a flat amount can apply in full to every group that passes (`CartService.java:304-319`, `CartRulesTest.java:22-43`).

## 6. Data Used and Produced

Reads:

| Source | Fields used | When |
| --- | --- | --- |
| `coupon` | All columns in `CouponStore.COLUMNS`, plus correlated counts | List, read, update, preview, quote, customer list |
| `coupon_pharmacy` | `pharmacy_id` | Detail and quote when scope is `selected`; customer list existence check; count on platform summary |
| `coupon_redemption` | `COUNT(*)` by coupon, and by coupon plus customer | Every row read includes the total. Preview and `quoteFor` also count one customer |
| `pharmacy` | `id` | Existence check on create |
| `medmate.uploads.prefix` | prefix string | Banner key |
| `Clock` | `instant()` | `created_at`, `updated_at`, quote window, customer list window |
| Object store | `url(key)` on read; bytes on write | Banner link and banner body |

Writes:

| Write | Condition |
| --- | --- |
| `INSERT INTO coupon` | Platform create (`owner_pharmacy_id` null) or pharmacy create (owner set) |
| `UPDATE coupon` | Platform or pharmacy update. Does not change `code` or `owner_pharmacy_id` |
| `DELETE` then `INSERT` `coupon_pharmacy` | Every insert and update, inside `replacePharmacies` |
| Object `put` | Create always. Update when a non-empty banner is sent. Key `{prefix}/coupon-banners/{id}` |
| Object `delete` | Update replaces a banner (delete current key, then put). Duplicate-key create deletes the key just written |
| `coupon_redemption` insert, coupon delete | Not found in code |

Models (`V31__coupons.sql:1-52`, `V39__coupon_owner.sql:1-4`):

| Table | Columns | Constraints and indexes |
| --- | --- | --- |
| `coupon` | `id` UUID PK; `code` text; `title` text; `discount_type` text; `discount_value` numeric(12,2); `max_discount` numeric(12,2) null; `min_order` numeric(12,2) null; `starts_at`, `ends_at` timestamptz null; `max_redemptions`, `max_per_customer` integer null; `pharmacy_scope` text; `active` boolean; `banner_key`, `banner_content_type` text; `created_at`, `updated_at` timestamptz; `owner_pharmacy_id` UUID null added in V39 | Unique `code`. Checks: type `pct`/`flat`; scope `all`/`selected`; value `> 0`; percent `<= 100`; cap null or `> 0` and only for `pct`; minimum null or `> 0`; end null, start null, or end after start; use limits null or `> 0`. Index `coupon_created (created_at DESC, id DESC)`. Index `coupon_owner (owner_pharmacy_id, created_at DESC, id DESC)`. Owner FK to `pharmacy(id)` with no `ON DELETE` clause |
| `coupon_pharmacy` | `coupon_id`, `pharmacy_id` | PK both columns. Coupon FK `ON DELETE CASCADE`. Pharmacy FK with no `ON DELETE` clause |
| `coupon_redemption` | `id` UUID PK; `coupon_id`; `customer_id`; `pharmacy_id` null; `order_total` numeric(12,2); `discount` numeric(12,2); `redeemed_at` timestamptz | Totals `>= 0`. FKs to `coupon`, `account`, and `pharmacy` with no `ON DELETE` clause. Indexes on `coupon_id` and on `(coupon_id, customer_id)` |

Transactions: create and both updates are `@Transactional` (`CouponService.java:57`, `CouponService.java:83`, `CouponService.java:119`, `CouponService.java:137`). No isolation, lock, or timeout is set on those annotations. List, read, preview, customer list, and `quoteFor` are not transactional. `page` and `count` are two statements (`CouponService.java:46-49`). Update does not compare `updated_at`, so two writers: the later commit replaces the row. `replacePharmacies` deletes links and inserts the new set in the same transaction as the coupon write.

The banner `put` and `delete` run inside the transactional method and outside the database (`CouponService.java:72-79`, `CouponService.java:100-104`). A duplicate key rolls the insert back because `ApiProblem` leaves the method, and that catch deletes the object. Any other failure after `put` leaves the object in place while the database rolls back. An update deletes the stored object before the `UPDATE`. The new key equals the old key when the prefix is unchanged, because the key is the coupon id (`CouponService.java:370-372`).

Events published or consumed: not found in this module.

Sensitive data: coupon codes and discount amounts are stored and returned in plaintext to staff, the owning pharmacy, and customers who can see or preview the code. `coupon_redemption.customer_id` references `account` and is an account id. No handler returns that id. Banner bytes are not logged by this module. The local profile file contains a database password and a JWT secret; this module does not read those values. They are not copied here.

Banner URL (confidence High):

- Empty bucket, which is the local profile and the prod default when `S3_BUCKET` and `APP_UPLOADS_BUCKET` are unset: `MemoryDocumentStore.url` builds `/pharmacies/{middle}/documents/{last}` from the last two path segments (`MemoryDocumentStore.java:26-31`). A coupon key `{prefix}/coupon-banners/{id}` therefore becomes `/pharmacies/coupon-banners/documents/{id}`. The only download route is `GET /pharmacies/{pharmacyId}/documents/{slot}` with `pharmacyId` as a UUID (`DocumentController.java:23-26`).
- Bucket set: `S3DocumentStore.url` returns a presigned GET that lasts 15 minutes (`S3DocumentStore.java:14-15`, `S3DocumentStore.java:52-58`).

Lineage: JSON plus banner bytes, validated by `CouponRules`, inserted as `coupon` and `coupon_pharmacy`, with bytes at the banner key. Reads map the row through `money()` and `DocumentStore.url` into the view records. Preview and cart add redemption counts and `CouponRules.quote`, and return either a problem string or `discount` and `payable`.

## 7. Logging, Monitoring and Error Handling

`CouponController`, `CouponService`, `CouponRules`, `CouponStore`, and `CouponAccess` do not create a logger. A search of those files found no log call.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| — | No module log line | coupons main sources | — | Create, update, preview, quote, and auth failures in this module |

Audit logging: not found in this module. Metrics and traces for coupons: not found in this module. The process logs a `requestId` MDC value (`application.yml:25-26`) and prod console logging is ECS JSON (`application-prod.yml:1-4`). `ApiProblem` responses are not logged. `IllegalArgumentException` is logged at warn by the shared handler with the request id and no exception text (`ApiExceptionHandler.java:25-27`). This module does not throw `IllegalArgumentException` for its validation; it returns problem strings. Any other exception is logged at error with the request id and the exception (`ApiExceptionHandler.java:39-40`). That log can include a database or object-store message. Coupon codes, banner bytes, and customer ids are not written by this module's own code. Confidence High for the absence of a logger in this module. Confidence Medium that an unexpected SQL exception's message reaches the process log, because that logging is in the shared handler.

Error handling in this module:

- Validation and auth throw `ApiProblem`. There is no catch that drops the exception.
- `IOException` while reading the banner becomes 400 `Banner must be an image` (`CouponController.java:103-107`). The original IO failure is not the detail text.
- `DuplicateKeyException` becomes 400 `Coupon code is already in use` and deletes the new banner key. The constraint name is not returned.
- Other persistence and object-store exceptions are uncaught and become 500 `Unexpected error`.
- No retry and no fallback were found.

## 8. Security Considerations

Authentication is the identity filter plus `Current.require`, described in section 4. Authorization is `CouponAccess` after that. The security matcher does not grant coupon routes by role; a signed-in customer who calls a platform route gets 403 from `CouponAccess.manage`. A signed-in admin who calls a customer route gets 403 from `CouponAccess.customer`.

Pharmacy id is taken from the principal. The body cannot choose another pharmacy, because pharmacy writes overwrite scope and ids (BR-COUPONS-024). Platform reads of a pharmacy-owned coupon return 404, the same detail as a missing id (BR-COUPONS-025).

SQL uses bound parameters (`CouponStore.java:66-95` and the other statements). The `IN (:ids)` existence check is parameterized. Banner size is capped at 2MB after the bytes are read into memory, and only if the servlet accepted the part. The 6MB servlet cap is larger than the 2MB rule, so a 3MB file reaches `bannerProblem` and is refused. Content type is the client header after stripping parameters. The bytes are not inspected. `image/png` with a non-image body is stored.

Preview tells the caller whether a code exists (`Coupon is not recognised` versus a later rule). No rate limit was found. Codes are 4 to 20 characters from `A-Z`, digits, and hyphen.

`offers:read`, `offers:create`, and `offers:update` are the pharmacy permission keys (`PharmacyPermissions.java:35-38`, `CouponAccess.java:9-11`). `offers:delete` is not consulted. There is no `coupons:` key. A person who can manage in-store offers can manage coupons.

Banner objects are stored with the client content type and no encryption parameter in the `put` this module calls (`S3DocumentStore.java:28-36`). Presigned URLs last 15 minutes when S3 is active. The memory URL described in section 6 does not address the coupon object.

Secrets: this module reads the upload prefix only. It does not log tokens. Test phones and the local JWT secret are not copied here.

## 9. Testing and Quality

| Test | What it covers |
| --- | --- |
| `CouponRulesTest` | Uppercased code, optional limits, several invalid drafts, code immutable on update, banner type and size, percent ceiling and half-up, flat cap at the order total, each quote rejection including the end boundary | 
| `CouponControllerTest` | Admin and sales may list; finance is 403; missing principal is 401; banner required, wrong type, and too large; sales create and admin banner replace; duplicate code deletes the banner; customer list auth, bad pharmacy id, missing pharmacy, and the offer fields |
| `CouponPreviewControllerTest` | 10% of 500 returns discount 50.00 and payable 450.00; guest and staff forbidden; each preview rejection including use limits and pharmacy scope |
| `PharmacyCouponControllerTest` | `offers:create` cannot list; `offers:read` cannot create; owner create forces `selected` and the caller pharmacy; list; update of an unknown id is 404; update can set `active` false |
| `CartRulesTest` (cart module) | A flat coupon quotes independently for two pharmacy groups |
| `CartIT` (app module) | HTTP attach of a flat 50.00 code on one pharmacy group changes discount and payable |

The slices build `MockMvc` without `JwtFilter` or `PharmacyGateFilter`. Filter behavior is not covered by these tests. Not covered in this module: `GET /api/v1/coupons/{id}`, paging, `quoteFor` itself, JDBC, the redemption table, a pharmacy duplicate code, a platform update that omits `pharmacyScope`, and banner URL contents. `CartControllerTest` mocks `CouponService` and has no `quoteFor` assertion.

No `TODO`, `FIXME`, or `HACK`. `CouponService` repeats the banner replace and the draft preparation for platform and pharmacy (create around lines 57-81 and 119-134, update around 83-109 and 137-163). The controller stays a thin delegate aside from reading the file bytes.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-COUPONS-001 | data integrity | `coupon_redemption` is created and counted, and no Java statement inserts a row. Checkout copies the code and the cart discount onto the order and does not write a redemption | `V31__coupons.sql:38-48`, `CouponStore.java:249-258`, `OrderService.java:105-129`. Search for `INSERT INTO coupon_redemption` found the table only | High | `maxRedemptions` and `maxPerCustomer` never increase through the product flow, so a limited code can be previewed and priced on every order | Write the redemption in the same transaction as a successful checkout, or stop advertising the limits |
| GAP-COUPONS-002 | rule inconsistency | Each `quoteFor` call applies the full percent or flat discount to the total it is given. Cart calls it once per pharmacy group. A flat 50 is 50 on every eligible group | `CouponRules.java:171-184`, `CartService.java:304-316`, `CartRulesTest.java:22-43` | Medium | A multi-pharmacy cart can subtract a flat coupon more than once, and can do the same with a percent coupon on each group's merchandise | Decide whether the discount is once per checkout, and if so quote the checkout once |
| GAP-COUPONS-003 | contract mismatch | Platform PUT parses a full draft. Omitted scope becomes `all`, omitted `active` becomes true, and omitted limits become null. Pharmacy PUT keeps the caller's pharmacy, and still turns omitted `active` into true | `CouponRules.java:246-276`, `CouponService.java:313-321`, `CouponStore.java:261-273` | Medium | A client that sends only a new title can widen a selected coupon to every pharmacy or turn a paused coupon back on | Treat PUT as a merge of omitted fields, or require every field and reject a partial body |
| GAP-COUPONS-004 | resilience | Banner put and delete are not database operations. Only the duplicate-key path deletes the object it just stored. Update deletes the current object before the `UPDATE` | `CouponService.java:72-79`, `CouponService.java:100-105` | Medium | A failed insert leaves an orphan object. A failed update can remove the banner the row still points at | Put the new object, commit the row, then delete a replaced key. Delete the new key when the transaction rolls back |
| GAP-COUPONS-005 | contract mismatch | With an empty upload bucket, banner URLs are `/pharmacies/coupon-banners/documents/{id}`. The document route requires a pharmacy UUID. Local sets the bucket to empty. Prod's bucket defaults to empty. When a bucket is set, the URL is a 15-minute presigned GET | `MemoryDocumentStore.java:26-31`, `CouponService.java:370-372`, `DocumentController.java:23-26`, `application-local.yml:23-25`, `application-prod.yml:27-29`, `S3DocumentStore.java:14-15` | High | Customers and staff receive a banner link that does not serve the stored image unless S3 is configured, and a configured link expires in 15 minutes | Give coupon banners a download the memory store can serve, and refresh presigned URLs when they are returned |
| GAP-COUPONS-006 | naming | Pharmacy coupon actions use `offers:read`, `offers:create`, and `offers:update`. `offers:delete` is unused here. No `coupons:` permission exists | `CouponAccess.java:9-11`, `PharmacyPermissions.java:35-38` | Medium | Staff who can edit in-store offers can create coupons. The duties cannot be granted separately | Add coupon permission keys if those duties differ |
| GAP-COUPONS-007 | logging | Create, update, preview, and denied access write no audit or application log in this module | Section 7. No logger in the coupons main sources | Low | A disputed discount has no coupon-side record of who changed the code or who previewed it | Log coupon id, actor id, and the result at info, without banner bytes |
| GAP-COUPONS-008 | security | Banner type is the client content type. Preview distinguishes an unknown code from a known code, with no rate limit | `CouponRules.java:88-94`, `CouponService.java:204-205` | Low | A non-image can be stored under an image type. A caller can probe codes | Sniff the image bytes. Limit preview attempts if codes are meant to be hard to guess |
| GAP-COUPONS-009 | error handling | An unread banner is reported as `Banner must be an image`. A pharmacy path that is not a UUID is 404 `Pharmacy was not found`, the same detail as a missing pharmacy. Persistence errors other than duplicate key become 500 `Unexpected error` | `CouponController.java:103-107`, `CouponService.java:380-388`, `ApiExceptionHandler.java:34-44` | Low | Clients cannot tell a broken upload from a bad type, or a bad id from a missing pharmacy. Operators see a generic 500 for a foreign-key race | Use a distinct detail for IO failures and for a malformed pharmacy id. Map constraint failures to 400 |
| GAP-COUPONS-010 | performance | Pharmacy list and customer list have no limit. Every list row runs two correlated counts. A customer list or preview with S3 presigns one URL per row or per call | `CouponStore.java:22-28`, `CouponStore.java:183-190`, `CouponStore.java:212-230`, `CouponService.java:330-331` | Low | A large active set is returned in one response, and each platform page pays per-row counts | Page the customer and pharmacy lists, or cap them. Compute counts in one grouped query |
| GAP-COUPONS-011 | validation | `quote` prices a zero or negative total. Preview rejects those totals first. Cart's existence probe passes `1`, so a code with a minimum still attaches | `CouponRules.java:124-126`, `CouponRules.java:162-168`, `CartService.java:147` | Low | A future caller of `quoteFor` can receive a zero-total discount. Attach succeeds for codes that cannot price the current cart | Reject a non-positive total inside `quote`, and decide whether attach should require a successful quote |
| GAP-COUPONS-012 | missing functionality | There is no delete, no `GET /pharmacy/coupons/{id}`, and no redemption API. Pausing a coupon is `active: false` on PUT, which is a full replace | `CouponController.java:35-97` | Low | A coupon row and its banner remain until a database change. Callers that expect a single-coupon pharmacy GET will not find a route | Add a delete that removes the row and the banner if the business needs one. The list already returns the pharmacy coupon body |

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-COUPONS-001 | At which moment should a use be consumed, and should `coupon_redemption` be that record? Checkout currently stores the code on the order and leaves the redemption table unchanged. |
| OQ-COUPONS-002 | Should a flat or percent coupon apply once per checkout, or once per pharmacy group? The cart tests encode once per group. |
| OQ-COUPONS-003 | Should coupon management stay on the `offers:*` permissions? |
| OQ-COUPONS-004 | Is platform PUT intended to reset omitted scope, active, and limits? |
| OQ-COUPONS-005 | Should platform codes and pharmacy codes share one unique namespace? |
| OQ-COUPONS-006 | Are banner images required in local and in prod-without-S3, and is a 15-minute presigned URL what the customer app should cache? |
| OQ-COUPONS-007 | Should preview `payable` stay "order total minus discount", with delivery and fees left to the cart? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Platform coupon | Row with `owner_pharmacy_id` null. Managed under `/api/v1/coupons` |
| Pharmacy coupon | Row owned by one pharmacy. Managed under `/pharmacy/coupons`. Scope is forced to that pharmacy |
| `pct` | Discount is a percent of the rounded order total, optionally capped by `maxDiscount` |
| `flat` | Discount is `discountValue`, capped at the order total. `maxDiscount` is rejected |
| Scope `all` | Quote skips the pharmacy check. Customer list includes the row for every existing pharmacy |
| Scope `selected` | Quote and customer list require a `coupon_pharmacy` link |
| Redemption | A `coupon_redemption` row. This module only counts them |
| Preview | A customer quote that does not store a use |
| Banner | Image bytes at `{uploadPrefix}/coupon-banners/{couponId}` |

### Files reviewed

- `apps/pharmacy_server/pharmacy_server_coupons/pom.xml`
- `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/CouponAccess.java`
- `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/CouponRules.java`
- `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/store/CouponStore.java`
- `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponController.java`
- `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponService.java`
- `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponViews.java`
- `apps/pharmacy_server/pharmacy_server_coupons/src/main/resources/db/migration/V31__coupons.sql`
- `apps/pharmacy_server/pharmacy_server_coupons/src/main/resources/db/migration/V39__coupon_owner.sql`
- `apps/pharmacy_server/pharmacy_server_coupons/src/test/java/in/medmate/pharmacy_server/coupons/CouponRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_coupons/src/test/java/in/medmate/pharmacy_server/coupons/web/CouponControllerTest.java`
- `apps/pharmacy_server/pharmacy_server_coupons/src/test/java/in/medmate/pharmacy_server/coupons/web/CouponPreviewControllerTest.java`
- `apps/pharmacy_server/pharmacy_server_coupons/src/test/java/in/medmate/pharmacy_server/coupons/web/PharmacyCouponControllerTest.java`
- `apps/pharmacy_server/pom.xml` (parent version and Java version)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml` (upload bucket and Flyway flag; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (upload and Flyway keys; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/PharmacyPermissions.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/MedmateIdentityProperties.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/documents/DocumentStore.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/documents/MemoryDocumentStore.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/documents/S3DocumentStore.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/documents/S3StorageClients.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/DocumentController.java`
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/CustomerAccess.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/PageQuery.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_cart/pom.xml` (coupons dependency)
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartController.java` (coupon mappings)
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartService.java` (coupon methods)
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/CartRules.java` (`payable`)
- `apps/pharmacy_server/pharmacy_server_cart/src/test/java/in/medmate/pharmacy_server/cart/CartRulesTest.java` (flat coupon per group)
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/cart/CartIT.java` (coupon insert and one attach assertion)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderService.java` (coupon code copied from the cart)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/OrderSplitRules.java` (class comment and share fields)
- `bruno/pharmacy-server/coupons/list-coupons.bru`
- `bruno/pharmacy-server/coupons/create-coupon.bru`
- `bruno/pharmacy-server/coupons/update-coupon.bru`
- `bruno/pharmacy-server/coupons/preview-coupon.bru`
- `bruno/pharmacy-server/coupons/list-pharmacy-coupons.bru`
- `bruno/pharmacy-server/coupons/create-pharmacy-coupon.bru`
- `bruno/pharmacy-server/coupons/update-pharmacy-coupon.bru`
- `bruno/pharmacy-server/customer/pharmacy-coupons.bru`
- `docs/modules/_analyst-brief.md`
- `docs/modules/_module-inventory.md` (coupons route appendix)
- `.cursor/skills/medmate-server/SKILL.md` (Flyway and S3 sentence compared with this module)

Bruno update URLs put the coupon id in the variable `examplePharmacyId`. The collection text says to replace that variable with the coupon id (`bruno/pharmacy-server/coupons/update-coupon.bru:8`, `bruno/pharmacy-server/coupons/update-coupon.bru:38`). The server path is the coupon id.
