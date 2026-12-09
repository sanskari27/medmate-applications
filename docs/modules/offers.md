# Module: Offers

Evidence date: 2026-12-08. Scope is `apps/pharmacy_server/pharmacy_server_offers` plus the call sites that read or guard it. Behavior below is what the code does.

This module is the pharmacy's in-store offer book: staff define a percent or flat discount, for every inventory product or for one product, and counter billing reads the active rows when it prices a bill. Rider dispatch is a different feature in the orders module (`RideOfferController`, `OfferScheduler`, tables `order_offers` and `rider_ride_offers`). Nothing under `pharmacy_server_orders` imports `in.medmate.pharmacy_server.offers`. Customer-catalog "nearest pharmacy" pricing is a third type, `CatalogOfferRules`, and it does not read these tables either.

## 1. Overview

A pharmacy stores named discounts so the counter can take money off a bill. Each offer has a title, a coupon string, a discount that is either a percent (`pct`) or a fixed amount (`flat`), a scope of the whole inventory (`all`) or one product (`product`), and an active flag. The server assigns an id such as `OFR-001`. Deleting an offer does not recycle that number. Creating an offer always stores it as active. Pausing it is a later update.

The Maven artifact is `in.medmate:pharmacy_server_offers:1.0.0` (`apps/pharmacy_server/pharmacy_server_offers/pom.xml:13-14`). It is a library module on the single `pharmacy_server_app` process. Java 21 and Spring Boot 3.5.6 come from the parent POM (`apps/pharmacy_server/pom.xml:8-10`, `apps/pharmacy_server/pom.xml:52`). The controller is a thin `@RestController`. Rules that do not need Spring live in `OfferRules`. Persistence is `JdbcClient`, not JPA. SQL migrations are Flyway scripts in this module. Beans are registered only on profiles `local`, `prod`, and `identity-it` (`OfferController.java:17-18`).

No `CODEOWNERS` file is in the repo. Git history for this path is one commit, `03e8254`, dated 2026-11-25, author Sanskar, subject "Add pharmacy_server so the pharmacy API can deploy with Garage uploads." That commit adds the server tree. A standing module team is not named. Confidence: High that this is the only commit and that no CODEOWNERS file exists. Confidence: Low that the commit author is the ongoing owner.

Maturity: 7 production Java files and 2 module tests, plus a full-process `OfferIT` in `pharmacy_server_app`. A search for `TODO`, `FIXME`, and `HACK` under this module returned no matches. The last change visible from `git log -1` for this path is 2026-11-25 (`03e8254`).

## 2. Where It Is Used (Consumers and Dependencies)

Inbound HTTP is four routes on `OfferController`. The partner console calls them. Bruno documents the same four calls. In-process, billing asks `ActiveOffers.list` for the active discounts while pricing `POST /pharmacy/bills`. Orders, cart, customer, and catalog do not call this module. Confidence: High (import search across `apps/pharmacy_server`).

The route appendix in `docs/modules/_module-inventory.md` lists these four routes and no others. The controller matches that list. No extra mapping was found.

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | `apps/partnerconsole` offers API | HTTP JSON | List, create, update, delete `/pharmacy/offers` | `apps/partnerconsole/src/features/offers/offers.api.ts:11-36` |
| Inbound | Bruno `pharmacy-server/offers` | HTTP JSON | The same four calls, with a saved bearer token | `bruno/pharmacy-server/offers/*.bru` |
| Inbound | `pharmacy_server_billing` `BillService` | In-process `ActiveOffers.list` | Active discounts for one counter bill | `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/BillService.java:33-40`, `BillService.java:122-132` |
| Outbound | `pharmacy_server_identity` | Servlet filters and `Access.pharmacy` / `Current.require` | Session, approval gate, permission check | `JwtFilter.java`, `PharmacyGateFilter.java`, `Access.java:30-48`, `Current.java:12-17` |
| Outbound | `pharmacy_server_stock` `InventoryNames` | In-process method | Product must exist; `itemCount` uses inventory product ids | `OfferService.java:106-116`, `JdbcInventoryNames.java:20-32` |
| Outbound | `pharmacy_server_shared` | `ApiProblem` thrown, `ApiExceptionHandler` writes `ProblemDetail` | 400, 403, 404 bodies from this module | `OfferService.java:141-150`, `ApiExceptionHandler.java:17-22` |
| Outbound | Postgres primary datasource | JDBC `JdbcClient` | Rows in `offer` and `offer_code`; `SELECT ... FOR UPDATE` on `pharmacy` | `OfferStore.java:37-139` |
| Outbound | Cache, queue, third-party HTTP | None in this module | No `@Cacheable`, no messaging listener, no HTTP client | production sources of this module |

Same permission keys are reused outside this module. That is not a call into offer types:

- Pharmacy coupons authorize with `offers:read`, `offers:create`, and `offers:update` (`apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/CouponAccess.java:9-11`). `offers:delete` is not one of those constants.
- Inventory read is allowed when the actor has `offers:read`, `inventory:read`, or `billing:read` (`apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockService.java:839-843`).

Billing, after it receives the list, picks one winning offer per bill line. That logic is in billing, not in this module. A product-scoped offer matches that product id. A scope of `all` matches every product. Percent saving is MRP times value divided by 100, half-up to two decimals. Flat saving is the minimum of the offer value and the MRP. The larger saving wins. A tie prefers product scope over `all`, then the higher number parsed from the id (`BillRules.java:302-358`). A flat amount above MRP becomes a zero unit price in the billing test (`BillRulesTest.java:42-48`). A 10 percent offer on MRP 30 becomes unit price 27 (`BillRulesTest.java:52-59`). The coupon string is not one of the fields copied into `BillRules.Offer` (`BillService.java:124-131`).

```mermaid
flowchart TB
  partner[partnerconsole offers API]
  jwt[JwtFilter]
  gate[PharmacyGateFilter]
  ctrl[OfferController]
  svc[OfferService]
  rules[OfferRules]
  store[OfferStore]
  names[JdbcInventoryNames]
  active[JdbcActiveOffers]
  bill[BillService]
  price[BillRules.price]
  db[(offer and offer_code)]
  pharmacy[(pharmacy row)]
  inv[(inventory_product)]

  partner --> jwt --> gate --> ctrl --> svc
  svc --> rules
  svc --> store
  store --> db
  store --> pharmacy
  svc --> names --> inv
  active --> store
  bill --> active
  bill --> price
```

Rider ride offers stay outside this graph. Their HTTP routes are `POST /api/v1/rider/ride-offer/poll`, `POST /api/v1/rider/ride-offer/{orderId}/approve`, and `POST /api/v1/rider/ride-offer/{orderId}/deny` (`RideOfferController.java:23-35`). `OfferScheduler.poke` runs on a 2 second delay and calls orders stores (`OfferScheduler.java:64-67`). Their tables are `order_offers` and `rider_ride_offers` (`V60__order_offers.sql:18`, `V61__rider_ride_offers.sql:1`).

## 3. What It Contains

```text
apps/pharmacy_server/pharmacy_server_offers/
  pom.xml
  src/main/java/in/medmate/pharmacy_server/offers/
    ActiveOffers.java          public list of active discounts for other modules
    JdbcActiveOffers.java      loads rows and drops inactive ones
    OfferRules.java            permission keys, validation, id format, item count
    store/OfferStore.java      JDBC reads and writes
    web/OfferController.java   four HTTP mappings
    web/OfferService.java      auth, transaction, orchestration
    web/OfferViews.java        JSON records
  src/main/resources/db/migration/
    V11__offers.sql            creates offer and offer_code
    V12__drop_offer_online.sql drops offer.online
  src/test/java/.../offers/
    OfferRulesTest.java
    web/OfferControllerTest.java
```

Full-process coverage lives outside the module at `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/offers/OfferIT.java` and `OfferDatabase.java`.

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `OfferController` | Maps the four routes, requires an `AccountPrincipal`, returns 201 on create and 204 on delete | `OfferController.java:27-46` |
| `OfferService` | Checks the permission, validates, locks the pharmacy, writes, reloads the row, computes `itemCount` | `OfferService.java:33-116` |
| `OfferRules` | Pure checks and the `OFR-` id format | `OfferRules.java:32-129` |
| `OfferStore` | SQL for list, find, insert, update, delete, id allocation, pharmacy lock | `OfferStore.java:37-139` |
| `ActiveOffers` / `JdbcActiveOffers` | Billing port. Returns active rows only. The coupon is omitted | `ActiveOffers.java:7-11`, `JdbcActiveOffers.java:20-29` |
| `OfferViews` | Response field names | `OfferViews.java:10-23` |

Configuration this module reads: none. There is no `@Value`, no `@ConfigurationProperties`, and no feature flag in these sources. The only switch is `@Profile({"local", "prod", "identity-it"})` on the controller, service, store, and `JdbcActiveOffers`. On any other profile those beans are absent, so these routes are not registered. The default profile also leaves Flyway off and excludes datasource auto-config (`application.yml:8-14`). Profiles `local` and `prod` enable the primary Postgres datasource and Flyway (`application-local.yml:4-9`, `application-prod.yml:6-12`). This module does not read the catalog datasource.

Scheduled jobs, listeners, and message consumers owned here: none. `OfferScheduler` is the orders ride-offer job cited above.

`pharmacy_server_app` component-scans `in.medmate.pharmacy_server`, so the profile-matched controller is picked up (`MedmateServerApplication.java:5-6`).

## 4. Interfaces: Requests and Responses

Beans and the identity security chain exist together on `local`, `prod`, and `identity-it` (`IdentityConfiguration.java:33-34` and `IdentityConfiguration.java:90-127`). On those profiles every request that is not on the permit list must be authenticated. `/pharmacy/offers` is not on that permit list (`IdentityConfiguration.java:97-115`). `OpenSecurityConfig` permits every request and is registered only when the profile is none of `local`, `prod`, or `identity-it` (`OpenSecurityConfig.java:12-20`). The offers beans are not registered on that permit-all profile.

There is no pagination, sort parameter, filter parameter, idempotency key, rate limit, or path version. List order is fixed in SQL. Extra query parameters are not bound. Extra JSON fields are not read. Confidence: High.

The response renames two stored columns. The quote is the whole mapping.

```94:103:apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/web/OfferService.java
        return new OfferViews.OfferView(
                row.code(),
                row.title(),
                row.coupon(),
                row.type(),
                row.value(),
                row.scope(),
                row.productId(),
                row.active(),
                OfferRules.itemCount(row.scope(), present, ids.size()));
```

`OfferView` field order is `id`, `title`, `code`, `type`, `value`, `scope`, `target`, `active`, `itemCount` (`OfferViews.java:10-19`). So JSON `id` is the stored `offer.code` (`OFR-001`). JSON `code` is the stored `offer.coupon` (`NAMMA25`). JSON `target` is `offer.product_id`. The path `{code}` is the stored `offer.code`, because `OfferStore.find` compares the path to column `code` (`OfferStore.java:78-88`).

Success bodies use Jackson's default serialization of the records. `value` is a `BigDecimal` set to scale 2 before it is stored (`OfferRules.java:191-196`), so the JSON value is a number. `target` is JSON `null` when the scope is `all` (the integration test asserts `target` is null). Confidence: High for the field names. The integration test compares the number by decimal value, not by JSON text (`OfferIT.java:159`).

Problem bodies from this module are `ApiProblem`, mapped by `ApiExceptionHandler` to `ProblemDetail` with the exception title, the exception message as `detail`, and a `requestId` property (`ApiExceptionHandler.java:17-22`, `ApiProblem.java:10-13`). `ProblemDetail.forStatusAndDetail` sets `type` to `about:blank`. Filter failures use the same five fields written by `ProblemResponses.write`: `type`, `title`, `status`, `detail`, `requestId`, with content type `application/problem+json` (`ProblemResponses.java:18-29`). `requestId` is the `X-Request-Id` header when that header matches `^[A-Za-z0-9._-]{1,64}$`; otherwise it is a random UUID (`RequestIds.java:7-19`, `RequestIdFilter.java:24-27`).

### Shared failures

These apply to every route below. The detail string changes with the route.

| Status | Title | Detail | Trigger |
| --- | --- | --- | --- |
| 401 | Unauthorized | `Sign in is required` | No `Authorization: Bearer` token. `JwtFilter` leaves the request anonymous (`JwtFilter.java:38-41`). The security chain's entry point writes this body (`IdentityConfiguration.java:116-122`). |
| 401 | Unauthorized | `Session was not accepted` | Bearer token does not parse, the account row is missing, or the account is disabled (`JwtFilter.java:44-53`, `JwtFilter.java:56-57`, `JwtFilter.java:65-72`). |
| 401 | Unauthorized | `This pharmacy is restricted.` | Staff whose pharmacy owner is restricted (`JwtFilter.java:75-78`). The period is in the source string. |
| 401 | Unauthorized | `Sign in is required` | `Current.require` when `Authentication` is missing or the principal is not an `AccountPrincipal` (`Current.java:12-17`). On `local`, `prod`, and `identity-it` the entry point above runs first for a missing token, so this controller check is the path when a principal of some other type is present. |
| 403 | Forbidden | `Pharmacy is not approved` | Authenticated pharmacy account whose verification status is not approved, and the path is not on the gate allow-list. These offer paths are not on that list (`PharmacyGateFilter.java:27-33`). |
| 403 | Forbidden | `Offers cannot be read` or `created` or `updated` or `deleted` | `Access.pharmacy` returns false (`OfferService.java:123-138`, `Access.java:30-48`). Conditions: account disabled, account type other than `PHARMACY`, verification not `APPROVED`, null pharmacy id, or role `STAFF` without that exact permission key. Role `OWNER` is allowed for every key. On the registered chain, disabled and unapproved pharmacy accounts are rejected by the filters above with the filter's detail, before this message. An approved admin, platform staff, customer, or rider reaches this 403. Confidence: High on the two code paths. The non-pharmacy 403 is not covered by `OfferIT`. |
| 500 | Unexpected error | `Unexpected error` | Any other exception that is not an `ErrorResponse`. The handler logs it at error with the request id (`ApiExceptionHandler.java:34-44`). A constraint failure from Postgres takes this path. This module has no 409 mapping. |

A missing or unreadable JSON body on POST and PATCH is an `ErrorResponse`. The handler rethrows it (`ApiExceptionHandler.java:35-37`). `spring.mvc.problemdetails.enabled` is true (`application.yml:21-23`). The status code and detail text for that case are not asserted in the offers tests. Not found in the offers tests.

### GET /pharmacy/offers

List offers for the signed-in pharmacy.

- Auth: bearer session, then permission `offers:read`. An approved owner passes without the key. Staff need the key (`OfferRules.java:10`, `Access.java:45-48`).
- Headers: `Authorization`. `X-Request-Id` is optional and is not read by this controller.
- Path, query, body: none.
- Success: 200. Body `{"offers":[ OfferView, ... ]}`. `OfferView` fields:

| Field | JSON type | Meaning |
| --- | --- | --- |
| id | string | Stored `offer.code`, for example `OFR-001` |
| title | string | Title |
| code | string | Stored coupon, upper case |
| type | string | `pct` or `flat` |
| value | number | Discount, scale 2 in Java |
| scope | string | `all` or `product` |
| target | string or null | Product id, or null when scope is `all` |
| active | boolean | Stored flag, including inactive rows |
| itemCount | number | See BR-OFFERS-018 |

- Order: `created_at DESC, code DESC` (`OfferStore.java:65-72`). Inactive rows are included. There is no page size.
- Errors: the shared failures, with detail `Offers cannot be read` for the permission check. List does not return 404 when the pharmacy row is missing; the query returns an empty `offers` array. Confidence: High from `OfferService.list` (`OfferService.java:33-36`), which never calls `lockPharmacy`.
- Example request: `GET /pharmacy/offers` with `Authorization: Bearer <token>` and `Accept: application/json`.
- Example 200 body:

```json
{
  "offers": [
    {
      "id": "OFR-002",
      "title": "Crocin offer",
      "code": "CROCIN5",
      "type": "flat",
      "value": 5.00,
      "scope": "product",
      "target": "med-a",
      "active": true,
      "itemCount": 1
    }
  ]
}
```

The ids and the newest-first order are what `OfferIT` asserts (`OfferIT.java:85-106`). The sample value's trailing zeros are the Java scale; the test compares by decimal value.

### POST /pharmacy/offers

Create one offer. The server assigns the id.

- Auth: permission `offers:create`. Owner bypasses the key. Staff need the key.
- Headers: `Authorization`, `Content-Type: application/json`. No `consumes` annotation is declared; the body is a Jackson `JsonNode`.
- Body fields:

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| title | string | required | Trimmed. Empty or whitespace is rejected. A missing or JSON null field is rejected | none |
| code | string | required | Coupon text. Trimmed, then upper-cased with `Locale.ROOT`. Empty is rejected. Not the `OFR-` id. No length or character-class check. Not unique | none |
| type | string | required | `pct` or `flat` only. Any other text, including a missing field, is rejected | none |
| value | number or numeric string | required | Greater than zero. At most two decimal places. At most 10 digits to the left of the decimal. Stored with scale 2, rounding mode `UNNECESSARY` | none |
| scope | string | optional | `all` or `product` | `all` when the field is missing or JSON null |
| target | string | required when the resulting scope is `product` | Trimmed. Must be a product id returned by `InventoryNames.contains` for this pharmacy. When scope is `all`, the stored target is null even if the client sent one | null |
| active | ignored | ignored | `prepareCreate` always stores `true` | `true` |

`present` treats a missing field and a JSON null the same (`OfferRules.java:240-242`). A body that is null or not a JSON object fails with `Title is required` (`OfferRules.java:46-49`). Validation runs before the pharmacy-row check (`OfferService.java:41-47`).

- Success: 201. Body `{"offer": OfferView}` for the new row, re-read from the database (`OfferController.java:32-35`, `OfferService.java:49-50`).
- Errors, plus the shared failures (permission detail `Offers cannot be created`):

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | `Title is required` | Body is not a JSON object, title missing, null, blank, or whitespace |
| 400 | `Coupon code is required` | Coupon field `code` missing, null, or blank |
| 400 | `Discount type is not recognised` | `type` missing, null, or not `pct` or `flat` |
| 400 | `Discount is invalid` | `value` missing, null, not numeric, more than two decimal places, or more than 10 digits before the decimal |
| 400 | `Discount must be greater than zero` | `value` less than or equal to zero |
| 400 | `Scope is not recognised` | `scope` present and not `all` or `product` |
| 400 | `Product is required` | Scope `product` and target missing, null, or blank |
| 400 | `Product was not found` | Scope `product` and `InventoryNames.contains` is false |
| 404 | `Pharmacy was not found` | `SELECT id FROM pharmacy WHERE id = :id FOR UPDATE` returns no row, after the body was accepted |

- Example request:

```json
POST /pharmacy/offers
Content-Type: application/json

{"title":"Monsoon Health Sale","code":"namma25","type":"pct","value":10,"scope":"all","target":"med-a"}
```

- Example 201 `offer` object: `id` `OFR-001` for the first number this pharmacy allocates, `code` `NAMMA25`, `scope` `all`, `target` null, `active` true, `itemCount` equal to the number of inventory products. `OfferIT` creates this shape and asserts `itemCount` 2 when two inventory rows exist (`OfferIT.java:63-83`).

### PATCH /pharmacy/offers/{code}

Replace the stored fields that the body includes. `{code}` is the `OFR-` id, not the coupon.

- Auth: permission `offers:update`.
- Path: `code` string, required by the mapping, compared exactly to `offer.code` for this pharmacy. No pattern check. A coupon string in the path finds a row only when that string equals the stored id.
- Body: JSON object. Every field is optional. A missing or JSON null field keeps the stored value. Fields that are present use the same constraints as create, with these differences:
  - `scope` has no default. An omitted scope stays as stored. A present scope must be `all` or `product` (`OfferRules.java:111-116`).
  - `active`, when present, must be a JSON boolean. Otherwise detail `Status is not recognised`. Omitted `active` keeps the stored flag (`OfferRules.java:123-128`).
  - A product target that is already stored, on a row that is already scope `product`, is not looked up again when the body does not include `target` (`OfferRules.java:131-145`).
  - Changing scope to `all` stores a null target.
  - A JSON body that is not an object, including JSON `null`, keeps the current draft and still runs the update (`OfferRules.java:80-82`).
- The pharmacy lock and the row lookup run before body validation (`OfferService.java:56-63`). A bad body for a missing id returns 404, not 400.
- Success: 200. Body `{"offer": OfferView}` re-read after the update.
- Errors, plus shared failures (permission detail `Offers cannot be updated`): the same 400 details as create for each field that is present and invalid, plus `Status is not recognised`, plus:

| Status | Detail | Trigger |
| --- | --- | --- |
| 404 | `Pharmacy was not found` | Pharmacy row lock misses |
| 404 | `Offer was not found` | No row for this pharmacy id and path code. Another pharmacy's id hits this after the caller's own pharmacy row locks (`OfferIT.java:172-179`) |

- Example request: `PATCH /pharmacy/offers/OFR-001` with body `{"title":"Winter Sale","active":false}`.
- Example 200 `offer`: title `Winter Sale`, `active` false, other fields unchanged. `OfferIT` also updates coupon, type, value, and scope in one body and asserts coupon `WINTER10` and value 12 (`OfferIT.java:138-161`).

### DELETE /pharmacy/offers/{code}

Hard-delete one row. The id counter is not decreased.

- Auth: permission `offers:delete`.
- Path: same `{code}` rule as PATCH. No body.
- Success: 204. Empty body (`OfferController.java:43-46`). `OfferIT` asserts `NO_CONTENT` (`OfferIT.java:163-166`).
- Errors, plus shared failures (permission detail `Offers cannot be deleted`):

| Status | Detail | Trigger |
| --- | --- | --- |
| 404 | `Pharmacy was not found` | Pharmacy row lock misses |
| 404 | `Offer was not found` | No matching row. The delete statement is not run (`OfferService.java:71-75`) |

The store does not check the JDBC update count (`OfferStore.java:134-138`). The find-then-delete pair runs in one transaction after the pharmacy lock, so a row that was found is the row deleted unless the statement itself throws.

A following create uses the next number. After `OFR-001` and `OFR-002` exist and `OFR-002` is deleted, the next id is `OFR-003` (`OfferIT.java:163-170`).

### ActiveOffers.list

Public function other modules call. Not HTTP.

- Signature: `List<Discount> list(UUID pharmacyId)` (`ActiveOffers.java:7-11`).
- Auth: none on the method. The caller is `BillService.create`, which has already required `billing:create` (`BillService.java:44-45`). Any code that can inject `ActiveOffers` can list every active offer for a pharmacy id.
- Success: each active row becomes `Discount(id, title, type, value, scope, target)` where `id` is `offer.code` and `target` is `product_id` (`JdbcActiveOffers.java:21-28`). Inactive rows are skipped. The coupon is not copied. There is no paging.
- Errors: SQL exceptions propagate. No `ApiProblem` in this class.
- The Spring bean exists on `local`, `prod`, and `identity-it` only, which is the same profile set as `BillService` (`BillService.java:25-26`).

## 5. Business Rules and Validations

The same money, type, scope, and target checks run in `OfferRules` for the HTTP body and again as Postgres `CHECK` constraints on insert and update. The Java check rejects more than two decimal places before the write. The column is `NUMERIC(12, 2)`. The Java check allows at most 10 digits before the decimal, which matches `NUMERIC(12, 2)`. Neither layer caps a percent at 100. See GAP-OFFERS-001.

| ID | Rule | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-OFFERS-001 | A caller without a bearer session, or with a token the server does not accept, does not reach the offer rules | authorization | `JwtFilter.java:38-72`; entry point `IdentityConfiguration.java:116-122`; controller `Current.java:12-17` | 401. Detail is `Sign in is required` or `Session was not accepted` |
| BR-OFFERS-002 | A pharmacy account that is not approved cannot call these routes | authorization | `PharmacyGateFilter.java:27-33`. `Access.pharmacy` repeats the approved check (`Access.java:39`) | Gate response is 403 `Pharmacy is not approved`. The service message is not what that client receives on this chain |
| BR-OFFERS-003 | A disabled account, and staff of a restricted pharmacy, are rejected before the controller | authorization | `JwtFilter.java:65-78` | 401 `Session was not accepted`, or 401 `This pharmacy is restricted.` |
| BR-OFFERS-004 | The actor must be an enabled, approved pharmacy account with a pharmacy id. Owner may list, create, update, and delete. Staff may do only the action whose key they hold: `offers:read`, `offers:create`, `offers:update`, `offers:delete` | authorization | `OfferService.java:123-138`, `Access.java:30-48`, keys `OfferRules.java:10-13`, catalog `PharmacyPermissions.java:35-38` | 403 with `Offers cannot be read`, `created`, `updated`, or `deleted` |
| BR-OFFERS-005 | Title is required on create, and on update when `title` is present. The value is trimmed. Blank is rejected | validation | `OfferRules.java:50-53`, `OfferRules.java:83-88`, `OfferRules.java:156-161` | 400 `Title is required` |
| BR-OFFERS-006 | The coupon (`JSON code`) is required on create, and on update when `code` is present. It is trimmed and stored in upper case | validation | `OfferRules.java:54-57`, `OfferRules.java:90-96`, `OfferRules.java:164-167` | 400 `Coupon code is required` |
| BR-OFFERS-007 | Discount type is `pct` or `flat` | validation | `OfferRules.java:58-61`, `OfferRules.java:97-102`, `OfferRules.java:169-177`. DB `offer_type` (`V11__offers.sql:14`) | 400 `Discount type is not recognised`. A direct SQL write that skips Java fails the check constraint |
| BR-OFFERS-008 | Discount value is greater than zero, has at most two decimal places and at most 10 digits before the decimal, and is stored at scale 2 | validation | `OfferRules.java:191-215`. DB `discount_value NUMERIC(12, 2)` and `offer_value` (`V11__offers.sql:7`, `V11__offers.sql:16`) | 400 `Discount is invalid` or `Discount must be greater than zero` |
| BR-OFFERS-009 | Scope is `all` or `product`. Create uses `all` when scope is omitted | default | `OfferRules.java:66-69`, `OfferRules.java:180-188`. DB `offer_scope` (`V11__offers.sql:15`) | 400 `Scope is not recognised` |
| BR-OFFERS-010 | Scope `all` stores a null product. A client-supplied target is discarded. `itemCount` for that row is the number of distinct inventory product ids | constraint | `OfferRules.java:70-76`, `OfferRules.java:39-44`. DB `offer_target` (`V11__offers.sql:17-19`) | Stored target null. Create still returns 201 |
| BR-OFFERS-011 | Scope `product` needs a non-empty target that exists in this pharmacy's `inventory_product`. An update that leaves the same product target, and does not send `target`, does not check existence again | validation | `OfferRules.java:131-145`. Lookup `JdbcInventoryNames.contains` (`JdbcInventoryNames.java:30-32`) which loads `StockStore.product` (`StockStore.java:315-326`) | 400 `Product is required` or `Product was not found` |
| BR-OFFERS-012 | Create stores `active` true. The request body cannot create a paused offer | default | `OfferRules.java:75-76` | 201 with `active` true |
| BR-OFFERS-013 | Update changes only fields that are present and not JSON null. `active`, when present, must be a JSON boolean. A non-object body keeps the current draft and the update still runs | validation | `OfferRules.java:79-129` | 400 for an invalid present field, including `Status is not recognised`. A non-object body returns 200 and rewrites the same values |
| BR-OFFERS-014 | The id is `OFR-` plus the next per-pharmacy integer. Numbers under 1000 are zero-padded to three digits. 1000 and above are `OFR-` plus the decimal number. Delete does not return the number to the counter | constraint | `OfferRules.java:32-37`, `OfferStore.java:45-62`, `OfferService.java:48`, `OfferService.java:69-76` | Next create gets a new id. Collision on the primary key is an unmapped database error (500) |
| BR-OFFERS-015 | Create, update, and delete require the pharmacy row. The row is locked with `FOR UPDATE` before the id is allocated or the offer row is written. The id counter row is also locked with `FOR UPDATE` | constraint | `OfferStore.java:37-43`, `OfferStore.java:45-49` | 404 `Pharmacy was not found` |
| BR-OFFERS-016 | Rows are always filtered by the caller's pharmacy id. There is no pharmacy id in the URL. Another pharmacy's id is invisible | authorization | `OfferStore.java:65-88`, `OfferService.java:33-36` | Update or delete returns 404 `Offer was not found`. List returns only this pharmacy's rows |
| BR-OFFERS-017 | List returns every offer for the pharmacy, including inactive ones, newest `created_at` then `code` descending | default | `OfferStore.java:65-72`. Index `offer_created` matches that order (`V11__offers.sql:29`) | 200 with the full array. No page parameters are read |
| BR-OFFERS-018 | `itemCount` is the inventory product-id count when scope is `all`. It is 1 when scope is `product` and that id is still in the inventory set loaded for the response, and 0 otherwise | calculation | `OfferRules.java:39-44`, `OfferService.java:92-111` | Returned on list, create, and update. Not stored |
| BR-OFFERS-019 | The billing port returns only rows with `active` true, and it does not include the coupon | constraint | `JdbcActiveOffers.java:21-28` | Inactive offers stay in the table and in the HTTP list. They are absent from `ActiveOffers.list` |
| BR-OFFERS-020 | The database requires a positive id counter, a non-null title and coupon, and the type, scope, value, and target shape above. Primary key is `(pharmacy_id, code)`. Deleting the pharmacy deletes its offers and its counter | constraint | `V11__offers.sql:1-27` | Postgres rejects a write that violates a check. This module turns that into 500 |
| BR-OFFERS-021 | Create, update, and delete each run in one transaction. `ApiProblem` is a `RuntimeException`, so a failure after the counter increment rolls the increment back. List is not transactional | state transition | `OfferService.java:38`, `OfferService.java:53`, `OfferService.java:69`. `@EnableTransactionManagement` is on the same profiles (`IdentityConfiguration.java:33-36`) | Client receives the `ApiProblem` status. The counter does not move when the insert throws |

`OfferIT` agrees with the production paths it covers: upper-case coupon, scope `all` clears target, `itemCount`, permission failure, unknown product, update, delete, id not reused, and cross-pharmacy 404 (`OfferIT.java:56-183`). No test in this module disagrees with the production source that was read.

## 6. Data Used and Produced

Reads:

| Source | Fields used | When |
| --- | --- | --- |
| `offer` | `code`, `title`, `coupon`, `discount_type`, `discount_value`, `scope`, `product_id`, `active`, and `created_at` for ordering | List and find (`OfferStore.java:65-88`) |
| `offer_code` | `last_number` | Create (`OfferStore.java:45-49`) |
| `pharmacy` | `id` existence | Create, update, delete lock (`OfferStore.java:37-42`) |
| `inventory_product` | `product_id` for the existence check; list loads the full product row and this module keeps only `product_id` | Create and update validation; every list, create, and update response (`JdbcInventoryNames.java:20-32`, `StockStore.java:284-295`, `OfferService.java:106-111`) |

Writes:

| Action | Condition | Effect |
| --- | --- | --- |
| Insert `offer_code` or update `last_number` | Create, and no row yet versus a row exists | Sets `last_number` to the new id (`OfferStore.java:50-61`) |
| Insert `offer` | Create, after validation and lock | One row. `created_at` is `Instant.now()`. `active` true. `product_id` null when scope is `all` (`OfferStore.java:91-111`) |
| Update `offer` | Update, after the row was found | Rewrites title, coupon, type, value, scope, product id, and active. Does not change `created_at` or the id (`OfferStore.java:114-131`) |
| Delete `offer` | Delete, after the row was found | Hard delete. Counter unchanged (`OfferStore.java:134-138`) |

`V11__offers.sql` creates both tables. `offer.pharmacy_id` references `pharmacy(id)` `ON DELETE CASCADE`. `offer_code` does the same. `V12__drop_offer_online.sql` is `ALTER TABLE offer DROP COLUMN online`. The Java insert list has no `online` column, so it matches the schema after V12. V12 does not copy `online` into another table. Flyway is on for `local`, `prod`, and `identity-it`. No `spring.flyway.locations` override was found; Boot's default `classpath:db/migration` loads these scripts with the other modules' scripts. `V11` and `V12` filenames were found only in this module. The catalog database uses `db/catalog` and is not where these tables live.

Transactions: create, update, and delete are `@Transactional` with the Spring default (rollback on `RuntimeException`, no explicit isolation or timeout). The pharmacy row lock and the counter lock are the only locks. Two creates for the same pharmacy serialize on those locks. Two creates for different pharmacies do not lock each other. List takes no lock. There is no `@Version` and no `updated_at`.

Events and messages: none published or consumed.

Sensitive data: titles, coupon strings, discount amounts, product ids, and pharmacy UUIDs. No patient, phone, or credential field is stored here. Coupon text is returned to any caller who can list offers. It is not a secret in this code. Unhandled SQL exceptions are logged with the exception by `ApiExceptionHandler` (`ApiExceptionHandler.java:40`). Spring's JDBC exception text commonly includes the SQL. Confidence: Medium that a failed write would put offer fields into that log line, because this pass did not capture a sample exception.

Lineage: JSON body → `OfferRules.prepareCreate` or `prepareUpdate` → `OfferRules.Draft` → `OfferStore` → table `offer` → `OfferStore.find` or `list` → `OfferView`. In parallel, `JdbcActiveOffers` → `BillService.offerLines` → `BillRules.price` → bill line `offerId` and `offerTitle`. The coupon stops at the HTTP response and the `offer.coupon` column.

## 7. Logging, Monitoring and Error Handling

This module has no logger and no log statement. Confidence: High (every production file was read).

Process logging still applies. `RequestIdFilter` puts `requestId` on the SLF4J MDC (`RequestIdFilter.java:24-31`). The default pattern prints it (`application.yml:25-27`). Profile `prod` switches the console to ECS JSON (`application-prod.yml:1-4`).

| Level | Message / event | Location | Context fields | Trigger |
| --- | --- | --- | --- | --- |
| warn | `Rejected request` plus the request id | `ApiExceptionHandler.java:26-27` | request id only. The exception message is not in this log line | An `IllegalArgumentException`. Offer code does not throw that type |
| error | `Unhandled error` plus the request id, with the stack | `ApiExceptionHandler.java:39-40` | request id, exception | Any non-`ErrorResponse` exception, including database failures |
| none | `ApiProblem` 400, 403, and 404 | `ApiExceptionHandler.java:17-22` | `requestId` is on the HTTP body, not in a log line from this handler | Validation, permission, missing pharmacy, missing offer |

Audit logging of who created, changed, or deleted an offer: absent. The table stores `created_at` and does not store an actor id or `updated_at`.

Metrics and tracing specific to offers: none. The process exposes actuator `health` and `info` only (`application.yml:29-38`). That is process-wide, not an offer metric.

Error handling in this module is `throw new ApiProblem(...)`. There is no catch, no swallowed exception, no retry, and no fallback store. `JdbcActiveOffers` has no fallback when the database is down.

Sensitive data in logs: the module does not log request bodies. The error path in GAP-OFFERS-010 can log a JDBC exception. Severity: Low. No offer log line includes a token. The `Authorization` header is not logged by this module.

## 8. Security Considerations

Authentication is the bearer access token handled by `JwtFilter`. Authorization is `Access.pharmacy` plus the four keys in `PharmacyPermissions`. The pharmacy id comes from the principal. The client cannot pass a different pharmacy id. Queries bind that id as a parameter (`OfferStore.java:38-40` and the other statements). Confidence: High that SQL parameters are bound and that the path code is a bound parameter, not concatenated SQL.

Input is checked in `OfferRules` before insert. There is no length cap on title or coupon (the columns are `TEXT`). There is no percent cap (GAP-OFFERS-001). A product id is accepted when it exists in `inventory_product` for that pharmacy at create time, with the update exception in BR-OFFERS-011.

Access-control gaps:

- `offers:read`, `offers:create`, and `offers:update` are also the pharmacy coupon permissions (`CouponAccess.java:9-11`). `offers:read` also satisfies inventory read (`StockService.java:839-843`). Granting offer access grants those other actions. `offers:delete` is not shared with coupons.
- `ActiveOffers.list` does not check a caller. Isolation depends on billing passing the actor's pharmacy id (`BillService.java:124`).
- List returns coupon strings to anyone with `offers:read`, including a staff account that holds only that key.
- The security chain on `local`, `prod`, and `identity-it` is authenticated-by-default. This module does not add a second check at the URL. A profile outside those three does not register the controller (`OfferController.java:17-18`).

Secrets: this module reads none. Datasource passwords and JWT secrets live in profile YAML and environment variables for the process. They are not copied here.

## 9. Testing and Quality

| Test | What it covers | What it does not cover |
| --- | --- | --- |
| `OfferRulesTest` | Create: title required and blank, coupon upper-cased, zero value, a third decimal place, scope `all` clears target and does not call the product lookup, product required, unknown product | Update, `active`, `formatCode`, `itemCount`, percent above 100, duplicate coupon, scope and type strings other than the happy path |
| `OfferControllerTest` | Standalone `MockMvc` (not `@WebMvcTest`). List JSON has `offers` and no `products`. Each route returns 403 and does not call the store when the staff key is a different offer key | Success create, update, delete. 400 and 404. Filters. Owner role |
| `OfferIT` (`pharmacy_server_app`, profile `identity-it`) | Full HTTP: first ids `OFR-001` and `OFR-002`, coupon upper-cased, target cleared, `itemCount`, newest-first list, staff reader forbidden to create, unknown product 400 and no extra row, update, delete 204, next id `OFR-003`, other pharmacy sees an empty list and gets 404 on patch | Percent above 100, inactive rows hidden from billing, pharmacy-not-approved gate, missing bearer token, duplicate coupon, paused create |
| `BillRulesTest` | How billing ranks offers it was given, including a flat amount larger than MRP | Not an offers-module test. It builds `BillRules.Offer` in memory. It does not load `JdbcActiveOffers` |

`OfferDatabase` starts Testcontainers Postgres 16 when `docker info` succeeds, and otherwise points the IT at a local database (`OfferDatabase.java:12-30`). Credentials for that fallback are in the test source and are not copied here.

`JdbcActiveOffers` has no test in this module. `prepareUpdate` has no test. The controller test does not boot the security chain; `OfferIT` does.

Code smells: the controller slice is built with `MockMvcBuilders.standaloneSetup` while the server rule for HTTP tests says `@WebMvcTest`. `OfferService.ids` loads every inventory product, including name and other columns, and keeps the ids (`OfferService.java:106-111`, `StockStore.java:284-295`). No `TODO` or `FIXME` text was found. No unused production type was found: `ActiveOffers` is injected by `BillService`.

Tests were read and not executed in this pass.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-OFFERS-001 | validation | A `pct` value has no maximum. `moneyProblem` checks the sign, the scale, and the number of integer digits. It does not compare the value to 100. Billing's manual percent adjustment rejects a percent above 100 (`BillRules.java:266-267`). Offer percent saving is MRP times value divided by 100 with no cap (`BillRules.java:353-356`), and the unit price is MRP minus that saving (`BillRules.java:187-189`). A percent above 100 makes that unit price negative. A flat offer above MRP is capped at MRP in billing (`BillRulesTest.java:42-48`). | `OfferRules.java:198-215`, `BillRules.java:187-189`, `BillRules.java:266-267`, `BillRules.java:353-356` | High | A stored percent offer can drive a counter bill's unit price below zero. | Reject `pct` values above 100 in `OfferRules`, and add a check constraint that matches. |
| GAP-OFFERS-002 | missing functionality | The coupon is required, stored, and returned as JSON `code`. `ActiveOffers.Discount` has no coupon field. `BillService` copies id, title, type, value, scope, and target. Counter billing then auto-selects the largest matching saving. No offers or billing source reads `offer.coupon` while pricing. | `JdbcActiveOffers.java:21-28`, `BillService.java:122-131`, `BillRules.java:302-320` | Medium | The string behaves as a label. A bill can take the discount with no coupon entered. Several active offers can apply as "best saving per line" at the same time. | Decide whether the coupon must be presented at the counter. If it must, billing has to receive it and match it. |
| GAP-OFFERS-003 | naming | Three different values are called code. JSON `id` and path `{code}` are `offer.code` (`OFR-001`). JSON `code` is `offer.coupon`. `ActiveOffers.Discount.id` is again `offer.code`. | `OfferViews.java:10-19`, `OfferService.java:94-103`, `OfferStore.java:78-88` | Medium | A client that puts the coupon in the URL updates nothing and receives 404. The partner console uses `id` in the URL (`offers.api.ts:23-33`), which matches the server. | Document the three names at the API boundary, or rename the JSON coupon field so it is not `code`. |
| GAP-OFFERS-004 | data integrity | Coupon text is not unique per pharmacy. The primary key is `(pharmacy_id, code)` on the `OFR-` id. Two rows can store the same upper-cased coupon. | `V11__offers.sql:2-13`. No unique index in `V11` or `V12` | Medium | Staff can create two offers that show the same coupon. Billing will not see the collision, because it does not read the coupon. | Add a unique constraint if one coupon must mean one offer. |
| GAP-OFFERS-005 | data integrity | `product_id` has no foreign key to `inventory_product`. An update that does not send `target` skips the existence check when the stored scope is already `product` and the target is unchanged. Deleting the product leaves the offer in place. List then reports `itemCount` 0. `JdbcActiveOffers` still returns the row if it is active. | `V11__offers.sql:9`, `OfferRules.java:138-145`, `JdbcActiveOffers.java:24-27` | Medium | A product offer can point at an id the pharmacy no longer stocks. Billing will not match a line for that id, and the offer still looks active. | Check the product on every product-scoped save, and decide whether deleting a product should block or deactivate the offer. |
| GAP-OFFERS-006 | data integrity | Update writes the full draft with no version column and no `updated_at`. Two concurrent patches both read the current row and the later commit overwrites the earlier one. | `OfferStore.java:114-131`. No version field in `V11__offers.sql` | Medium | One staff edit disappears. The client still receives 200. | Send a version or `updated_at` and return 409 when it does not match. |
| GAP-OFFERS-007 | security | The offer permission keys also authorize other modules. Coupon read, create, and update use `offers:read`, `offers:create`, and `offers:update`. Inventory read succeeds when the actor has `offers:read`. | `CouponAccess.java:9-11`, `StockService.java:839-843`, `PharmacyPermissions.java:35-38` | Medium | A staff grant to manage in-store offers also manages pharmacy coupons and can read inventory, including for an account that has no `inventory:read` key. | Split the keys if those actions are meant to be granted separately. |
| GAP-OFFERS-008 | performance | Every list, and the response after create and update, loads every `inventory_product` row for the pharmacy, including name, composition, pack, and prices, then keeps the product ids for `itemCount`. The offer list itself has no page size. | `OfferService.java:83-111`, `StockStore.java:284-295`, `OfferStore.java:65-75` | Medium | A large inventory makes offer screens read a wide product table on every call. The offer list grows without a cap. | Count product ids in SQL, or select `product_id` only, and page the offer list if pharmacies accumulate many rows. |
| GAP-OFFERS-009 | validation | Create ignores `active`. The stored row is active even when the body says `false`. | `OfferRules.java:75-76` | Low | A client cannot stage a paused offer. The 201 body shows `active: true`. | Read `active` on create, or reject the field when it is present and false. |
| GAP-OFFERS-010 | error handling | Constraint failures and other persistence exceptions are not mapped. The shared handler returns 500 `Unexpected error` and logs the exception. | `ApiExceptionHandler.java:34-44`. No catch in `OfferStore` | Low | A primary-key collision or a check failure looks like an outage. The log can contain the SQL text. | Map `DataIntegrityViolationException` to a 409 or 400 with a fixed detail, and keep the SQL out of the client body. |
| GAP-OFFERS-011 | logging | Business failures are not logged. There is no audit of actor, action, or offer id. | No logger in this module. `ApiExceptionHandler.java:17-22` does not log `ApiProblem` | Low | Support cannot see who paused or deleted an offer from application logs. | Log offer id, pharmacy id, and action at info, without the coupon if it is treated as sensitive. |
| GAP-OFFERS-012 | resilience | POST has no idempotency key. A retry allocates another `OFR-` id and inserts another row, even when the coupon text is the same. There is no retry inside the module. | `OfferService.java:48-49` | Low | A duplicated client request creates a second active offer. Billing can then pick either of them. | Require an idempotency key on create, or treat a repeated coupon as a conflict. |
| GAP-OFFERS-013 | contract mismatch | The Bruno folder text says the discounts are "stored for a later billing module." `BillService` already calls `ActiveOffers` while creating a bill. | `bruno/pharmacy-server/offers/folder.bru` docs section, `BillService.java:122-132` | Low | A reader of the Bruno collection thinks billing does not use the rows yet. | Update the Bruno folder note. |
| GAP-OFFERS-014 | rule inconsistency | An unapproved pharmacy is rejected by the gate with `Pharmacy is not approved`. `Access.pharmacy` would reject the same actor with `Offers cannot be ...` if the request reached the service. Disabled accounts are 401 at the filter and would be 403 inside `Access.pharmacy`. | `PharmacyGateFilter.java:27-33`, `Access.java:39`, `JwtFilter.java:65-72` | Low | Clients see different status codes and details for the same business state depending on which layer runs. The registered chain hits the filter first. | Keep one detail for "not allowed to operate" and use it in both layers. |
| GAP-OFFERS-015 | validation | PATCH with a JSON body that is not an object keeps the current offer and returns 200 after writing that draft back. Create with a non-object body returns 400 `Title is required`. | `OfferRules.java:46-49`, `OfferRules.java:80-82` | Low | A client that sends `null` or an array to PATCH thinks the update was applied. The row is rewritten unchanged. | Reject a non-object patch body with 400. |
| GAP-OFFERS-016 | data integrity | V11 adds `online BOOLEAN NOT NULL`. V12 drops the column and does not write the values anywhere else. No current Java field reads `online`. The partner console methods named as online offers call `/pharmacy/coupons`, which is the coupons module. | `V11__offers.sql:10`, `V12__drop_offer_online.sql:1`, `offers.api.ts:37-52` | Low | Any `online` flag stored before V12 is gone. This module can no longer mark an offer as online. | Confirm the drop was intended and that coupons replaced it. The SQL itself does not move the flag. |
| GAP-OFFERS-017 | error handling | Create validates the body before it checks that the pharmacy row exists. Update and delete lock and load the row before they validate the body. | `OfferService.java:41-47`, `OfferService.java:56-63` | Low | The same bad JSON returns 400 on create and 404 on update when the id or the pharmacy is missing. | Validate the body first on all three writes, then lock. |

Dead code: none found in this module. `ActiveOffers` is used by billing. The `online` column is removed by V12, not left unread in Java.

Hardcoded values that are rules rather than stray secrets: the `OFR-` prefix and the three-digit pad (`OfferRules.java:32-36`), the permission key strings, and `active = true` on create. No timeout, no retry count, and no magic percent cap exist in this module.

## 11. Open Questions for Business or Engineering

| ID | Question | Why the code cannot answer it |
| --- | --- | --- |
| OQ-OFFERS-001 | Should a percent offer above 100 be rejected, and should a flat offer be rejected when it is already above the product MRP? | This module stores any positive value that fits the numeric rules. Billing caps flat at MRP later and does not cap percent. |
| OQ-OFFERS-002 | Is the coupon a code the customer must present, or only a label on an automatic discount? | It is stored and returned. The only in-process consumer does not read it and applies the best active offer by itself. |
| OQ-OFFERS-003 | May several offers be active at once, and should a product offer and a store-wide offer stack? | The table allows many active rows. Billing keeps one winner per line. |
| OQ-OFFERS-004 | Should an offer expire by date, or is the active flag the only on/off switch? | The table has `created_at` and `active`. It has no start or end column. |
| OQ-OFFERS-005 | Should `offers:read`, `offers:create`, and `offers:update` keep authorizing coupons and inventory read? | The keys are shared in code. No comment in this module says that was the product decision. |
| OQ-OFFERS-006 | Should in-store offers apply on customer checkout and online orders? | Only `BillService.create` calls `ActiveOffers`. The orders module does not. |
| OQ-OFFERS-007 | Was dropping `offer.online` in V12 meant to retire online discounts, with coupons as the replacement? | V12 is a single `DROP COLUMN`. It does not copy rows. The partner console's online-offer calls target `/pharmacy/coupons`. |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Offer | One row in `offer` for a single pharmacy. In-store discount definition. |
| Id / `OFR-` code | Server-assigned identifier. JSON `id`. Path `{code}`. Column `offer.code`. |
| Coupon | Staff-entered text. JSON `code`. Column `offer.coupon`. Upper case. |
| `pct` | Percent of MRP, applied later by billing as value divided by 100. |
| `flat` | Currency amount off the unit MRP, later capped at MRP by billing. |
| Scope `all` | Applies to every product. Stored `product_id` is null. `itemCount` is the inventory product count. |
| Scope `product` | Applies to one inventory product id, JSON `target`. |
| Active | Boolean column. Inactive rows stay in the HTTP list and are omitted from `ActiveOffers`. |
| `itemCount` | Computed count. Not a column. |
| Ride offer | Orders-module rider dispatch. Different routes, types, and tables. |
| Online offer | Not a column on `offer` after V12. The partner console uses that name for `/pharmacy/coupons`. |

### Files reviewed

Production, this module:

- `apps/pharmacy_server/pharmacy_server_offers/pom.xml`
- `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/ActiveOffers.java`
- `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/JdbcActiveOffers.java`
- `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/OfferRules.java`
- `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/store/OfferStore.java`
- `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/web/OfferController.java`
- `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/web/OfferService.java`
- `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/web/OfferViews.java`
- `apps/pharmacy_server/pharmacy_server_offers/src/main/resources/db/migration/V11__offers.sql`
- `apps/pharmacy_server/pharmacy_server_offers/src/main/resources/db/migration/V12__drop_offer_online.sql`

Tests, this module and the app IT:

- `apps/pharmacy_server/pharmacy_server_offers/src/test/java/in/medmate/pharmacy_server/offers/OfferRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_offers/src/test/java/in/medmate/pharmacy_server/offers/web/OfferControllerTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/offers/OfferIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/offers/OfferDatabase.java`

Call sites and shared behavior, read for the claims above:

- `apps/pharmacy_server/pom.xml` (parent version, Java version, module list)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml` (datasource and Flyway switches only; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (same)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml` (Flyway on; secret values not copied)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/PharmacyPermissions.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/InventoryNames.java`
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/JdbcInventoryNames.java`
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/store/StockStore.java` (`products` and `product` only)
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockService.java` (`requireInventory` only)
- `apps/pharmacy_server/pharmacy_server_billing/pom.xml` (dependency on this artifact)
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/BillService.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/BillRules.java` (offer record and `price` / winner / unit saving)
- `apps/pharmacy_server/pharmacy_server_billing/src/test/java/in/medmate/pharmacy_server/billing/BillRulesTest.java` (offer ranking tests)
- `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/CouponAccess.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RideOfferController.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OfferScheduler.java` (class declaration and `poke`)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/resources/db/migration/V60__order_offers.sql` (table header)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/resources/db/migration/V61__rider_ride_offers.sql` (table header)
- `apps/partnerconsole/src/features/offers/offers.api.ts`
- `apps/partnerconsole/src/features/offers/model.ts`
- `bruno/pharmacy-server/offers/folder.bru`
- `bruno/pharmacy-server/offers/list-offers.bru`
- `bruno/pharmacy-server/offers/create-offer.bru`
- `bruno/pharmacy-server/offers/update-offer.bru`
- `bruno/pharmacy-server/offers/delete-offer.bru`
- `docs/modules/_module-inventory.md` (offers row and route appendix, re-checked against the controller)

Git: `git log` and `git ls-files '*CODEOWNERS'` for this path. Tests were not executed.

### Files not reviewed

- `apps/pharmacy_server/pharmacy_server_offers/target/**` (build output)
- `apps/partnerconsole/src/features/offers/pages/**`
- `apps/partnerconsole/src/features/offers/components/**`
- `apps/partnerconsole/src/features/offers/online.ts` and `online.test.ts`
- `BillRules.java` outside the offer record and the pricing methods cited above
- `OfferScheduler.java` below the `poke` method that was read
- Customer `CatalogOfferRules` body (only enough to see it does not import this module)
