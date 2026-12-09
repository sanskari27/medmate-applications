# Module: Customer

Evidence date: 2026-12-08. Artifact `in.medmate:pharmacy_server_customer` at `apps/pharmacy_server/pharmacy_server_customer`. Java 21 and Spring Boot 3.5.6 are the parent reactor settings (`apps/pharmacy_server/pom.xml:9-10`, `apps/pharmacy_server/pom.xml:52`). This module's controllers are component-scanned by `pharmacy_server_app` only when that process runs.

Confidence is High unless a sentence says otherwise. Behavior below is what the code does.

## 1. Overview

A customer is a person who orders medicine in the app. This module stores that person's profile, privacy choices, delivery addresses, and wallet, and it shows nearby pharmacies, a pharmacy's shelf, the products those pharmacies can sell, and the home-screen sections staff publish.

The implementation is Spring MVC controllers, plain rule types, and Spring `JdbcClient` repositories. There is no JPA and no in-memory store pair in this module. Rules do not need Spring. HTTP errors are `ApiProblem`, rendered as `ProblemDetail` by shared `ApiExceptionHandler`. Images for app sections go through identity's `DocumentStore` (memory when no bucket is configured, S3 otherwise). Distance is a SQL haversine over pharmacy coordinates. This module does not read `medmate.maps.api-key`.

Module owner or team: Not found in code. Git history was not consulted. No `CODEOWNERS` file is in the repo.

Maturity: seventeen test classes live under this module's `src/test`, and `pharmacy_server_app` has `AvailableCatalogIT`. A search of this module for `TODO`, `FIXME`, and `HACK` returned no matches. Last significant change: Not found in code (git history was not consulted).

Controllers, services, and stores are beans only on profiles `local`, `prod`, and `identity-it` (`@Profile` on each controller and store). The catalog, shelf, and app-section beans also require property `medmate.catalog.url` (`@ConditionalOnProperty`). `application-identity-it.yml` sets `medmate.catalog.maximum-pool-size` and does not set `medmate.catalog.url`, so those three controllers are not registered on `identity-it`. `application-local.yml` and `application-prod.yml` do set `medmate.catalog.url`.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound HTTP is the 23 routes in section 4. No scheduler, listener, or message consumer is declared in this module.

Other modules call these types in-process:

| Caller | What it calls | Evidence |
| --- | --- | --- |
| cart | `CustomerAccess.allowed`, `DeliveryChargePolicy.quote`, `NearbyRules.MAX_DISTANCE_KM`, `AddressStore.selected`, `NearbyStore.within` | `cart/web/CartService.java:212`, `cart/web/CartService.java:527-528`, `cart/web/CartService.java:726`, `cart/StackRules.java:162` |
| orders | `CustomerAccess.allowed`, `AddressStore.selected`, `AddressStore.find`, `WalletService.onOrderPlaced`, `WalletService.rewardForOrder` | `orders/web/OrderService.java:87`, `orders/web/OrderService.java:115`, `orders/web/OrderService.java:299`, `orders/web/OrderService.java:326`, `orders/web/OrderService.java:480-486`, `orders/web/OrderService.java:940` |
| coupons | `CustomerAccess.allowed` via `CouponAccess.customer` | `coupons/CouponAccess.java:37-38` |
| care | `CustomerAccess.allowed` | `care/web/CareService.java:577` |
| prescriptions | `CustomerAccess.allowed` in `PrescriptionService`; `AddressStore.find` in `MedicineRequestService` | `prescriptions/web/PrescriptionService.java:330`, `requests/web/MedicineRequestService.java:83-84` |
| notifications | Reads `customer_privacy.notifications` directly. Does not call a customer Java type | `notifications/store/PushTokenStore.java:74-82`, `notifications/PushSender.java:31-33` |

`WalletService.applyToPayment` is called from `WalletControllerTest` only. No production caller was found.

Outbound:

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Outbound | shared | function | `ApiProblem`, `PageQuery`, request id on problem bodies | `shared/error/ApiExceptionHandler.java:17-23`, `shared/web/PageQuery.java:16-22` |
| Outbound | identity | function | `Current.require`, `AccountPrincipal`, `IdentityStore` display name and disable, `PhoneNumbers.normalize`, `PharmacyRules.OpeningHour`, `DocumentStore`, `MedmateIdentityProperties.uploadPrefix`, `CatalogAccess` is catalog but staff check uses identity `Access` | `customer/web/ProfileService.java:40-52`, `identity/phone/PhoneNumbers.java:12-23`, `identity/documents/S3StorageClients.java:19-23` |
| Outbound | identity tables | JDBC | `pharmacy`, `pharmacy_hours`, `pharmacy_document` for nearby search | `customer/store/NearbyStore.java:67-87`, `customer/store/NearbyStore.java:103-109` |
| Outbound | catalog | function | Product pages, product detail, canonical category names | `customer/web/CustomerCatalogService.java:68-90`, `customer/web/AppSectionService.java:233-234` |
| Outbound | stock | function | In-stock product ids and online listings for the current month | `customer/web/CustomerCatalogService.java:67`, `stock/store/StockStore.java:78-88` |
| Outbound | Postgres | JDBC | Tables in section 6. Flyway scripts in this module | `src/main/resources/db/migration/` |
| Outbound | object storage | `DocumentStore.put` / `delete` / `url` | App-section images and pharmacy logo/banner URLs | `customer/web/AppSectionService.java:218-226`, `customer/web/NearbyService.java:74-78` |
| Outbound | maps | none from this module | `medmate.maps.api-key` is `${MEDMATE_MAPS_API_KEY:}` in app YAML. Orders reads it. Customer distance does not | `pharmacy_server_app/src/main/resources/application.yml:55-56`, `orders/maps/RoadMatrixConfiguration.java:14` |

Maven dependencies are shared, identity, catalog, and stock (`pharmacy_server_customer/pom.xml:16-36`).

```mermaid
flowchart LR
  apps[Customer and staff apps] --> http[Customer controllers]
  cartMod[cart] --> pub[CustomerAccess stores rules]
  ordersMod[orders] --> pub
  couponsMod[coupons] --> access[CustomerAccess]
  careMod[care] --> access
  rxMod[prescriptions] --> access
  rxMod --> addr[AddressStore]
  http --> svc[Services]
  svc --> pub
  svc --> pg[(Postgres)]
  svc --> cat[catalog]
  svc --> stk[stock]
  svc --> idn[identity accounts and documents]
  notes[notifications] --> privacy[(customer_privacy)]
```

## 3. What It Contains

Package `in.medmate.pharmacy_server.customer`. Web types are under `.web`. JDBC repositories are under `.store`.

| File | Purpose |
| --- | --- |
| `pom.xml` | Maven module. Depends on shared, identity, catalog, stock, web, jdbc | 
| `CustomerAccess.java` | Customer principal check |
| `ProfileRules.java` | Profile field checks |
| `PrivacyRules.java` | Seven boolean privacy flags |
| `PartnerRules.java` | Partner-interest field checks |
| `AddressRules.java` | Address field checks and the 560 pincode pattern |
| `WalletRules.java` | Referral codes, quote math, credit amounts |
| `NearbyRules.java` | Nearby query bounds, open/closed hours, 24-hour flag |
| `DeliveryChargePolicy.java` | Free within 3 km, else 20.00 |
| `AvailableCatalogRules.java` | Category and search-text checks for the customer catalog |
| `CatalogOfferRules.java` | Picks the nearest in-stock listing per product |
| `AppSectionRules.java` | Section JSON and image checks |
| `web/ProfileController.java` | Profile, delete, partner interest, privacy |
| `web/ProfileService.java` | Those use cases |
| `web/ProfileViews.java` | Profile, interest, and privacy JSON |
| `web/AddressController.java` | Address list, create, patch, select |
| `web/AddressService.java` | Those use cases |
| `web/AddressViews.java` | Address JSON |
| `web/WalletController.java` | Wallet, entries, referral, quote |
| `web/WalletService.java` | Those use cases plus order credit and payment debit |
| `web/WalletViews.java` | Wallet JSON |
| `web/NearbyController.java` | Nearby pharmacies |
| `web/NearbyService.java` | Nearby use case |
| `web/NearbyViews.java` | Nearby JSON |
| `web/CustomerCatalogController.java` | Customer catalog list and detail |
| `web/CustomerCatalogService.java` | Catalog use case |
| `web/CustomerCatalogViews.java` | Catalog JSON |
| `web/PharmacyShelfController.java` | One pharmacy shelf |
| `web/PharmacyShelfService.java` | Shelf use case |
| `web/PharmacyShelfViews.java` | Shelf JSON |
| `web/AppSectionController.java` | Staff and customer app sections |
| `web/AppSectionService.java` | App-section use case |
| `web/AppSectionViews.java` | App-section JSON |
| `store/ProfileStore.java` | `customer_profile`, `customer_privacy`, `customer_partner_interest` |
| `store/AddressStore.java` | `customer_delivery_address` |
| `store/WalletStore.java` | `customer_wallet`, `wallet_entry` |
| `store/NearbyStore.java` | Nearby and within-radius pharmacy queries |
| `store/AppSectionStore.java` | `app_section` and category image rows |
| `db/migration/V28__customer_delivery_addresses.sql` | Address table |
| `db/migration/V29__customer_address_pin_required.sql` | Pin columns become required |
| `db/migration/V32__app_sections.sql` | First app-section table |
| `db/migration/V33__customer_wallet.sql` | Wallet and ledger |
| `db/migration/V38__app_section_categories.sql` | Title, banner, categories, images |
| `db/migration/V43__customer_profile.sql` | Profile and partner interest |
| `db/migration/V44__customer_privacy.sql` | Privacy flags |

No `@Scheduled` method, no cache annotation, and no logger field were found in this module. No memory implementation of `ProfileStore`, `AddressStore`, `WalletStore`, `NearbyStore`, or `AppSectionStore` was found. Each store is `@Repository` and `@Profile({"local", "prod", "identity-it"})`.

Configuration this module reads:

| Key | Where | What the code does with it |
| --- | --- | --- |
| `medmate.catalog.url` | `@ConditionalOnProperty` on catalog, shelf, and app-section controller and service | Bean is created only when the property is set. Local and prod set it. `identity-it` does not |
| `medmate.uploads.prefix` via `MedmateIdentityProperties.uploadPrefix()` | App-section object keys | Default `app-uploads/medmate-server` when blank (`MedmateIdentityProperties.java:24-28`). Key shape is `{prefix}/app-sections/{sectionId}/{name}-{uuid}` |
| `medmate.maps.api-key` | Not read here | Env name `MEDMATE_MAPS_API_KEY`. Value is not copied in this document |
| `spring.servlet.multipart.max-file-size` / `max-request-size` | App YAML `6MB` / `40MB` | Container limit. Section rules allow 2 MB per image (`application.yml:16-18`) |
| Clock bean | `IdentityConfiguration.clock()` returns `Clock.systemUTC()` | Birthday "today", pharmacy hours, and stock month use `Asia/Kolkata` |

Document storage is identity's bean: blank bucket selects `MemoryDocumentStore`; a bucket selects `S3DocumentStore` (`S3StorageClients.java:19-23`). This module does not choose that.

## 4. Interfaces: Requests and Responses

The route appendix in `docs/modules/_module-inventory.md` lists 23 customer handlers. All 23 are present. No extra mapping was found on these controllers.

### Shared HTTP behavior

**When the beans exist.** Profile, address, wallet, and nearby controllers exist on `local`, `prod`, and `identity-it`. Catalog, shelf, and app-section controllers exist on those profiles only when `medmate.catalog.url` is set. On any other profile the customer controllers are not registered.

**Authentication on `local`, `prod`, and `identity-it`.** `IdentityConfiguration` registers a stateless chain: CSRF off, `anyRequest().authenticated()`, with an allow-list that does not include `/api/v1/customer/**` or `/api/v1/app-sections` (`IdentityConfiguration.java:90-127`). `JwtFilter` runs first.

| Trigger | Status | Body |
| --- | --- | --- |
| No `Authorization: Bearer` header | 401 | `ProblemResponses.write`: `type` `about:blank`, `title` `Unauthorized`, `status` 401, `detail` `Sign in is required`, `requestId` (`JwtFilter.java:38-41` continues anonymous; the chain entry point writes the body, `IdentityConfiguration.java:116-122`) |
| Bearer token that does not parse, or account missing, or account disabled | 401 | `title` `Unauthorized`, `detail` `Session was not accepted` (`JwtFilter.java:44-73`) |
| Authenticated principal is not an `AccountPrincipal` | 401 | `ApiProblem` via `Current.require`: `title` `Unauthorized`, `detail` `Sign in is required` (`Current.java:12-16`) |

`PharmacyGateFilter` only blocks `AccountType.PHARMACY` that is not approved. A customer principal passes through (`PharmacyGateFilter.java:27-31`).

**Customer role, after authentication.** `CustomerAccess.allowed` is true only when the principal is non-null, not disabled, and `accountType` is `CUSTOMER` (`CustomerAccess.java:10-12`). Failure is 403 `title` `Forbidden`, `detail` `This action is not allowed.` Profile, address, wallet, and nearby services throw 401 if the principal is null and 403 otherwise (`ProfileService.java:132-138`). Catalog, shelf, and the customer app-section list throw 403 for a null principal as well (`CustomerCatalogService.java:58-59`, `AppSectionService.java:389-392`). On the live chain, `Current.require` already returned 401 before those services see a null principal. Controller tests that pass a disabled customer principal observe 403, because those tests do not run `JwtFilter`. On the live chain a disabled account is 401 in the filter.

**Staff role for app-section writes and the staff list.** `CatalogAccess.write` is true for a non-disabled `ADMIN`, or for a non-disabled `STAFF` whose subtypes include `SALES` (`CatalogAccess.java:10-15`, `Access.java:10-27`). Anyone else, including a customer, gets 403 `This action is not allowed.`

**Problem body from this module.** `ApiExceptionHandler` sets `ProblemDetail` status, title, detail, and property `requestId` (`ApiExceptionHandler.java:17-22`). It does not set `instance` in that method. Uncaught exceptions that are not `ErrorResponse` become 500 `title` `Unexpected error`, `detail` `Unexpected error`, plus `requestId`, and the handler logs the exception (`ApiExceptionHandler.java:34-43`). `IllegalArgumentException` becomes 400 `title` `Bad request` with the exception message (`ApiExceptionHandler.java:25-31`). Customer HTTP methods do not throw `IllegalArgumentException`. The wallet in-process methods do.

**Malformed JSON.** A body that is not JSON is a Spring `ErrorResponse`. The handler rethrows those (`ApiExceptionHandler.java:36-37`). With `spring.mvc.problemdetails.enabled: true` (`application.yml:21-23`), Spring writes that problem. This module does not set its detail text.

**Pagination defaults** come from `PageQuery`: page default 1, size default 25, size maximum 100. Blank page or size, a non-integer, or a value outside that range is 400 `detail` `Page is not valid` (`PageQuery.java:9-22`, `PageQuery.java:40-56`).

**Not found in this module:** idempotency keys, rate limits, `ETag`, and a version header. The path prefix `/api/v1` is the only version. No endpoint accepts a sort parameter. Sort is fixed in SQL or in the service, as each route notes.

**PII in examples** is fictional.

### GET `/api/v1/customer/profile`

Auth: customer gate above. Evidence: `ProfileController.java:23-26`, `ProfileService.java:38-42`.

Request: no query and no body. Header `Authorization` as in the shared gate.

Success: 200 `ProfileViews.ProfileResponse`.

| Field | Type | Notes |
| --- | --- | --- |
| `displayName` | string | From the account row, not from `customer_profile` |
| `email` | string or null | |
| `birthday` | string `YYYY-MM-DD` or null | |
| `gender` | string or null | Stored lowercase |
| `bloodGroup` | string or null | Stored uppercase |
| `allergies` | string array | Empty when no row or blank column. Split on comma |
| `allergyNote` | string or null | |
| `emergencyName` | string or null | |
| `emergencyPhone` | string or null | Stored as `+91` plus 10 digits |

No profile row returns the display name and nulls, with `allergies` `[]` (`ProfileService.java:105-108`).

Errors: shared 401 and 403. 404 `title` `Not found`, `detail` `Account was not found` when `IdentityStore.findAccount` is empty.

Pagination, sort, filter, idempotency, rate limit: none. Version: `/api/v1`.

Example:

```http
GET /api/v1/customer/profile
Authorization: Bearer <token>
```

```json
{
  "displayName": "Asha Rao",
  "email": "asha.rao@example.com",
  "birthday": "1992-04-03",
  "gender": "female",
  "bloodGroup": "B+",
  "allergies": ["penicillin"],
  "allergyNote": null,
  "emergencyName": "Ravi Rao",
  "emergencyPhone": "+919800011122"
}
```

### PUT `/api/v1/customer/profile`

Auth: customer gate. Evidence: `ProfileController.java:28-31`, `ProfileService.java:44-55`.

Request body: JSON object. `Content-Type: application/json`.

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `displayName` | string | yes | Trimmed, 1 to 80 characters. Blank or missing: `Full name is required`. Longer: `Full name is too long` | none |
| `email` | string | no | Omitted, null, or blank stores null. Otherwise trim, max 160, must match `^[^@\s]+@[^@\s]+\.[^@\s]+$`, stored lower case. Failure: `Email is not valid` | null |
| `birthday` | string | no | Omitted, null, or blank stores null. Else ISO local date from `1900-01-01` through today in `Asia/Kolkata`. Failure: `Date of birth is not a valid date` | null |
| `gender` | string | no | Omitted, null, or blank stores null. Else `female`, `male`, or `other`, case-insensitive, stored lower case. Other text: `Choose Female, Male, or Other` | null |
| `bloodGroup` | string | no | Omitted, null, or blank stores null. Else `A+`, `A-`, `B+`, `B-`, `AB+`, `AB-`, `O+`, `O-`, stored upper case. Other text: `Choose a blood group` | null |
| `allergies` | string array | no | Omitted or null stores none. Each item must be `penicillin`, `sulfa`, `aspirin`, `painkillers`, or `none`. Duplicates dropped. `none` with any other item: `None known cannot be combined with another allergy`. Bad shape or value: `Allergy is not recognised` | empty |
| `allergyNote` | string | no | Omitted leaves null on a create-shaped save (the whole object is the new row). Blank stores null. Trimmed length over 120: `Any other allergy is too long` | null |
| `emergencyName` | string | conditional | If both name and phone are blank, both stored null. If either is set, name is required, trimmed, max 80 | null |
| `emergencyPhone` | string | conditional | With a name, must normalize as an Indian mobile (`PhoneNumbers`: 10 digits starting 6-9, or already `+91` plus those digits). Stored `+91` national. Failure: `Emergency mobile number is not valid` or `Emergency contact name is required` or `Emergency contact name is too long` | null |

Non-object body, including a JSON array: 400 `Profile details are required`.

Success: 200, same shape as GET, after `IdentityStore.updateDisplayName` and `ProfileStore.save` upsert. The transaction is `@Transactional`.

Errors: shared 401 and 403, 404 `Account was not found`, and 400 with the detail strings above. A duplicate-key failure is not mapped in this method; the account id is the primary key and the write is an upsert (`ProfileStore.java:50-63`).

Pagination, sort, filter, idempotency, rate limit: none. Repeating the same body overwrites the row. Version: `/api/v1`.

Example request body: `{"displayName":"Asha Rao","email":"Asha.Rao@Example.com","gender":"Female","allergies":["penicillin"]}`. Response `email` is `asha.rao@example.com` and `gender` is `female`.

### POST `/api/v1/customer/profile/delete`

Auth: customer gate. Evidence: `ProfileController.java:33-36`, `ProfileService.java:57-63`.

Request: no body.

Success: 200 with an empty body. The method returns `void`. The controller test expects `isOk()`.

What it writes: deletes `customer_privacy` and `customer_profile` for the account, then `IdentityStore.setDisabled(id, true)`. It does not delete addresses, wallet, ledger, or partner-interest rows. The account row stays, so `ON DELETE CASCADE` on those tables does not run. See GAP-CUSTOMER-001.

Errors: shared 401 and 403. 404 `Account was not found` before any delete. A disabled bearer token does not reach this method; `JwtFilter` returns 401.

Pagination and the other cross-cutting controls: none. Not idempotent after success: the account is disabled, so a second call does not pass the filter. Version: `/api/v1`.

Example: `POST /api/v1/customer/profile/delete` with a bearer token. Response status 200, empty body.

### POST `/api/v1/customer/partner-interest`

Auth: customer gate. Evidence: `ProfileController.java:38-41`, `ProfileService.java:65-80`. This method does not call `findAccount`. A missing account fails as a database foreign-key error, which the handler turns into 500 `Unexpected error`.

Request body:

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `pharmacyName` | string | yes | Text node, trimmed, 1 to 120. Blank: `Pharmacy name is required`. Longer: `Pharmacy name is too long`. Non-text: treated as missing | none |
| `area` | string | yes | Text node, trimmed, 1 to 120. Blank: `Area in Bengaluru is required`. Longer: `Area in Bengaluru is too long` | none |
| `phone` | string | yes | Text node, Indian mobile via `PhoneNumbers.normalize`. Failure: `Mobile number is not valid`. Stored as `+91` plus 10 digits | none |

Non-object body: 400 `Pharmacy details are required`.

Success: 200 `{"id":"<uuid>"}`. A new UUID is inserted every call. There is no uniqueness check and no read API.

Errors: shared 401 and 403, and the 400 details above.

Pagination, sort, filter, idempotency, rate limit: none. Each call inserts another row. Version: `/api/v1`.

Example body: `{"pharmacyName":"Example Pharmacy","area":"Sample Layout","phone":"9800011122"}`. Response: `{"id":"6f1c2b8e-1d4a-4e5b-9c0d-112233445566"}`.

### GET `/api/v1/customer/privacy`

Auth: customer gate. Evidence: `ProfileController.java:43-46`, `ProfileService.java:83-87`.

Request: none.

Success: 200.

| Field | Type | When no row exists |
| --- | --- | --- |
| `permissions.location` | boolean | false |
| `permissions.notifications` | boolean | false |
| `permissions.camera` | boolean | false |
| `consents.health` | boolean | false |
| `consents.usage` | boolean | false |
| `consents.offers` | boolean | false |
| `consents.payments` | boolean | false |

Errors: shared 401 and 403. 404 `Account was not found`.

Pagination and the other controls: none. Version: `/api/v1`.

Example response when no row exists: permissions and consents all `false`.

### PUT `/api/v1/customer/privacy`

Auth: customer gate. Evidence: `ProfileController.java:48-51`, `PrivacyRules.java:20-45`.

Request body: JSON object with objects `permissions` and `consents`. Every flag below is required and must be a JSON boolean. A missing flag, a non-boolean, a missing object, or a non-object body is 400 `Privacy settings are required`. There is one detail string for every failure.

| Field | Type | Required | Default |
| --- | --- | --- | --- |
| `permissions.location` | boolean | yes | none |
| `permissions.notifications` | boolean | yes | none |
| `permissions.camera` | boolean | yes | none |
| `consents.health` | boolean | yes | none |
| `consents.usage` | boolean | yes | none |
| `consents.offers` | boolean | yes | none |
| `consents.payments` | boolean | yes | none |

Success: 200, same shape as GET, after upsert. `@Transactional`.

Errors: shared 401 and 403, 404 `Account was not found`, 400 `Privacy settings are required`.

Idempotency: repeating the same body overwrites the row. No rate limit. Version: `/api/v1`.

This module does not read the flags again except to return them. Notifications reads `notifications` from the table when sending a customer push (section 2). The other six flags have no reader outside this module.

Example body: `{"permissions":{"location":true,"notifications":false,"camera":false},"consents":{"health":true,"usage":false,"offers":false,"payments":false}}`.

### GET `/api/v1/customer/addresses`

Auth: customer gate. Evidence: `AddressController.java:27-30`, `AddressStore.java:55-59`.

Request: none.

Success: 200 `{"addresses":[ ... ]}`. Sort is `updated_at DESC, id DESC`. No page parameters. At most 10 rows can exist (the create cap).

Each `addresses[]` item:

| Field | Type |
| --- | --- |
| `id` | UUID string |
| `label` | `home`, `work`, or `other` |
| `line1`, `line2`, `city`, `pincode`, `receiverName`, `receiverPhone` | string |
| `landmark`, `riderNote` | string or null |
| `latitude`, `longitude` | number. Both required after V29 |
| `callOnArrival`, `leaveWithSecurity`, `dontRingBell`, `liftNotWorking`, `selected` | boolean |
| `createdAt`, `updatedAt` | ISO-8601 instant |

Errors: shared 401 and 403. An empty book is 200 `{"addresses":[]}`.

Example item: label `home`, line1 `12 Sample Street`, line2 `Sample Layout`, city `Bengaluru`, pincode `560001`, latitude `12.9716`, longitude `77.5946`, receiverName `Asha Rao`, receiverPhone `+919800011122`, selected `true`.

### POST `/api/v1/customer/addresses`

Auth: customer gate. Evidence: `AddressController.java:32-35`, `AddressService.java:36-52`.

Success: 201 `{"address":{ ... }}` with the same address fields as the list item.

If the caller already has 10 rows: 409 `title` `Conflict`, `detail` `You can save up to 10 addresses`. The count is checked before validation.

Body must be a JSON object. Otherwise 400 `Address details are required`.

| Field | Type | Required on create | Constraints | Default |
| --- | --- | --- | --- | --- |
| `label` | string | yes | `home`, `work`, or `other`, case-insensitive, stored lower case. Else `Save as Home, Work, or Other` | none |
| `line1` | string | yes | Trimmed, 1 to 120. Empty: `Flat, house or building is required`. Longer: `Flat, house or building is too long` | none |
| `line2` | string | yes | 1 to 160. Messages use `Area and street` | none |
| `landmark` | string | no | Null or omitted stores null. Trimmed empty stores null. Over 120: `Landmark is too long` | null |
| `city` | string | yes | 1 to 80. Messages use `City`. Not forced to the string Bengaluru | none |
| `pincode` | string | yes | Spaces removed, then `^560[0-9]{3}$`. Else `We deliver across Bengaluru (pincodes starting 560)` | none |
| `latitude` | number | yes | JSON number, -90 to 90. Missing or null: `Pin the delivery spot on the map`. Non-number or out of range: `Latitude is out of range` | none |
| `longitude` | number | yes | JSON number, -180 to 180. Same pin messages, or `Longitude is out of range`. One of the pair null and the other set: `A pin needs both latitude and longitude` | none |
| `receiverName` | string | yes | 1 to 80. Messages use `Name` | none |
| `receiverPhone` | string | yes | Indian mobile. Stored `+91` form. Else `Enter an Indian mobile number` | none |
| `callOnArrival`, `leaveWithSecurity`, `dontRingBell`, `liftNotWorking`, `selected` | boolean | no | Omitted or null becomes false. Non-boolean: `Flag is not recognised` | false |
| `riderNote` | string | no | Null or omitted or blank stores null. Over 140: `Rider note is too long` | null |

If `selected` is true, other rows for that account are cleared inside the same transaction, then this row is inserted selected.

Errors: shared 401 and 403, 409 at the cap, 400 with the details above. A concurrent double-select can hit the partial unique index. That exception is not mapped here; the shared handler returns 500. Confidence High that the index exists (`V28__customer_delivery_addresses.sql:30-31`); Medium that the HTTP status is 500 rather than a constraint mapper, because no mapper was found.

Not idempotent: each call inserts a new id. No rate limit. Version: `/api/v1`.

Example body: `{"label":"Home","line1":"12 Sample Street","line2":"Sample Layout","city":"Bengaluru","pincode":"560 001","latitude":12.9716,"longitude":77.5946,"receiverName":"Asha Rao","receiverPhone":"9800011122","selected":true}`. Stored pincode `560001`, phone `+919800011122`, label `home`.

### PATCH `/api/v1/customer/addresses/{id}`

Auth: customer gate. `{id}` is a UUID. Evidence: `AddressController.java:37-41`, `AddressRules.java:51-56`.

A path segment that is not a UUID fails Spring conversion before this method. This module does not catch that exception. See GAP-CUSTOMER-010. Confidence Medium on the resulting 500.

Success: 200 `{"address":{ ... }}`.

Omitted fields keep the stored value. A JSON `null` body is not an object, so `prepareUpdate` returns the current values and the service still writes them, which refreshes `updated_at` (`AddressRules.java:51-54`, `AddressService.java:63-67`). An empty object `{}` keeps every field.

Sending `latitude: null` or `longitude: null`, or only one coordinate, is 400 `Pin the delivery spot on the map` or `A pin needs both latitude and longitude`. Field rules match create when the field is present.

If the merged `selected` is true, other selected rows are cleared, then this row is updated.

Errors: shared 401 and 403. 404 `title` `Not found`, `detail` `Address was not found` when the id is not on this account. 400 for field rules. Another customer's id is 404, not 403.

No idempotency key. Repeating the same patch is safe aside from `updated_at`. Version: `/api/v1`.

Example: `PATCH /api/v1/customer/addresses/6f1c2b8e-1d4a-4e5b-9c0d-112233445566` body `{"riderNote":"Leave at the door"}`.

### POST `/api/v1/customer/addresses/{id}/select`

Auth: customer gate. No body. Evidence: `AddressController.java:43-46`, `AddressService.java:70-76`.

Success: 200 `{"address":{ ... }}` with `selected` true. The service clears every selected row for the account, then marks this id and sets `updated_at`.

Errors: shared 401 and 403. 404 `Address was not found` when the id is missing or belongs to another account. Invalid UUID: same conversion note as PATCH.

Version: `/api/v1`. No rate limit.

Example: `POST /api/v1/customer/addresses/6f1c2b8e-1d4a-4e5b-9c0d-112233445566/select`.

There is no delete-address route.

### GET `/api/v1/customer/wallet`

Auth: customer gate. Evidence: `WalletController.java:22-25`, `WalletService.java:41-45`.

This GET inserts a wallet when the customer has none (`ensure`, `WalletService.java:176-192`). Balance starts at 0. The referral code is 8 characters from `ABCDEFGHJKMNPQRSTVWXYZ23456789` (`WalletRules.java:18-33`). Up to 8 insert attempts run. If all collide, the method throws `IllegalStateException`, which the handler returns as 500 `Unexpected error`.

Success: 200.

| Field | Type |
| --- | --- |
| `balance` | integer. Whole credits, not paise. Never negative in the database |
| `referralCode` | string. This customer's code |
| `referrerCode` | string or null. The referrer's code when `referred_by` is set |

Errors: shared 401 and 403. 500 if a code cannot be allocated.

Sort, page, filter: none. The GET is not free of writes. Version: `/api/v1`.

Example: `{"balance":15,"referralCode":"AB23CD45","referrerCode":null}`.

### GET `/api/v1/customer/wallet/entries`

Auth: customer gate. Evidence: `WalletController.java:27-30`, `WalletStore.java:134-144`.

Also calls `ensure`, so the first read can insert a wallet.

Success: 200 `{"entries":[ ... ]}` ordered by `created_at DESC, id DESC`. No page parameters. Every ledger row for the customer is returned.

| Field | Type |
| --- | --- |
| `id` | UUID |
| `amount` | integer. Positive credit or negative payment |
| `kind` | `order`, `referral`, or `payment` |
| `orderId` | UUID or null. Null for `referral` |
| `createdAt` | ISO-8601 instant |

`related_customer_id` is not in the JSON.

Errors: shared 401 and 403.

Example entry: `{"id":"6f1c2b8e-1d4a-4e5b-9c0d-112233445566","amount":15,"kind":"order","orderId":"aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee","createdAt":"2026-12-08T10:00:00Z"}`.

### POST `/api/v1/customer/wallet/referral`

Auth: customer gate. Evidence: `WalletController.java:32-35`, `WalletService.java:56-79`.

Body:

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `code` | string or number (read with `asText`) | yes | Trimmed, upper-cased, must match 8 characters from the alphabet above. Missing, null, or wrong shape: 400 `Enter a referral code` |

The method opens a wallet if needed, takes the ledger lock, then applies `WalletRules.linkProblem` in this order (`WalletRules.java:50-66`, `WalletService.java:221-228`):

| Condition | Status | Detail |
| --- | --- | --- |
| No wallet has that code | 404 | `Referral code was not found` |
| The code is the caller's own | 400 | `You cannot use your own referral code` |
| `referred_by` is already set | 409 | `A referral code is already saved` |
| A ledger row with `kind = order` exists for the caller | 400 | `Referral codes can only be used before your first order` |
| The code owner was referred by the caller | 400 | `You cannot use each other's referral codes` |
| `setReferredBy` updates 0 rows | 409 | `A referral code is already saved` |

Success: 200, the wallet object. `referrerCode` is the code just saved. No credits move on this call. Credits move later in `onOrderPlaced`.

The update is conditional on `referred_by IS NULL` (`WalletStore.java:70-80`). The database also rejects a self reference (`V33__customer_wallet.sql:10`).

Not idempotent: the second call is 409. No rate limit. Version: `/api/v1`.

Example body: `{"code":"ab23cd45"}`. Stored lookup uses `AB23CD45`.

### POST `/api/v1/customer/wallet/quote`

Auth: customer gate. Evidence: `WalletController.java:37-40`, `WalletRules.java:69-109`.

Body field `payable`: required number or numeric string. This call does not change the balance.

| Check | Detail |
| --- | --- |
| Missing, null, blank, or not a decimal | `Payable is invalid` |
| More than 2 decimal places | `Payable is invalid` |
| Less than or equal to 0 | `Payable must be greater than zero` |
| More than 10 digits before the decimal point | `Payable is invalid` |
| Whole-rupee floor above `Integer.MAX_VALUE` | `Payable is invalid` |

Success: 200 `{"balance":<int>,"applied":<int>,"due":"<money>"}`. `applied` is `min(balance, floor(payable rupees))`. `due` is payable minus applied, two decimal places. Paise are not paid with credits. A balance of 0 returns `applied` 0 and `due` equal to the payable at two decimals.

Errors: shared 401 and 403, and 400 with the details above. `ensure` can still 500 if the wallet cannot be created.

Example: balance 15, body `{"payable":"249.50"}` returns `applied` 15 and `due` `"234.50"`.

### GET `/api/v1/customer/pharmacies/nearby`

Auth: customer gate, including the service-level 401 for a null principal. Evidence: `NearbyController.java:20-27`, `NearbyService.java:33-46`.

Query:

| Param | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `latitude` | decimal string | yes | Finite, -90 to 90. Blank: `Latitude is required`. Unparseable or out of range: `Latitude is out of range` | none |
| `longitude` | decimal string | yes | Finite, -180 to 180. Same pattern with `Longitude` | none |
| `limit` | integer string | no | Blank or omitted: 20. Below 1 or not an integer: `Limit is out of range`. Above 50 is accepted and clamped to 50 | 20 |

Success: 200 `{"pharmacies":[ ... ]}`. The SQL keeps approved pharmacies that have coordinates, computes haversine kilometres (earth radius 6371), drops rows farther than 40 km, orders by distance then id, and limits (`NearbyStore.java:60-94`). `accept_online_orders` is not required for this list. The response includes pharmacies that do not accept online orders, with that boolean on the object.

Each pharmacy:

| Field | Type |
| --- | --- |
| `pharmacyId` | UUID |
| `name`, `address`, `city`, `state`, `pincode` | string |
| `latitude`, `longitude` | number |
| `distanceKm` | number rounded to 3 decimal places, then used for the delivery quote |
| `acceptOnlineOrders` | boolean |
| `licenceNumber`, `pharmacistName` | string or null |
| `openingHours` | array of `{day, closed, opensAt, closesAt}` from `pharmacy_hours` |
| `closed` | boolean. True unless today's `Asia/Kolkata` time is inside an open window whose open time is before its close time |
| `closesOn` | string or null. The `closesAt` text when open |
| `deliveryCharge.amount` | string `0.00` or `20.00` |
| `deliveryCharge.distanceKm` | the rounded distance |
| `image`, `banner` | `{url}` or null when the pharmacy has no logo or banner object key |
| `openAllHours` | boolean. True only when all seven weekdays are open from `00:00` through `23:59` |

Errors: shared 401 and 403, and 400 with the query details. An empty list is 200 `{"pharmacies":[]}`.

No rate limit. Version: `/api/v1`. Filter is the coordinate and the 40 km cap. Sort is nearest first.

Example: `GET /api/v1/customer/pharmacies/nearby?latitude=12.9716&longitude=77.5946&limit=5`.

### GET `/api/v1/customer/catalog`

Bean only when `medmate.catalog.url` is set. Auth: `Current.require`, then `CustomerAccess` (403, including a disabled customer if the principal is already attached). Evidence: `CustomerCatalogController.java:23-31`, `CustomerCatalogService.java:56-76`.

Query:

| Param | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `category` | string | no | Trimmed. Over 80 characters: 400 `Category is not valid`. Empty means no category filter | empty |
| `q` | string | no | Empty is allowed. If non-empty, length must be 2 to 80. Else 400 `Query is not valid` | empty |
| `page` | string | no | `PageQuery`. Default 1. Invalid: 400 `Page is not valid` | 1 |
| `size` | string | no | Default 25, max 100 | 25 |

The service loads every in-stock product id from stock for the current `Asia/Kolkata` `YYYY-MM`, then asks catalog to page those ids. Offers are attached only for the page of items, from online pharmacies within 40 km of the selected address that accept online orders (`NearbyStore.within`, no row cap). No selected address, or no such pharmacies, means offer fields are null. The chosen pharmacy is the nearest with `availableQty > 0`. A distance tie uses the smaller pharmacy UUID (`CatalogOfferRules.java:45-51`).

Success: 200.

| Field | Type |
| --- | --- |
| `items[]` | product rows |
| `items[].productId`, `name`, `displayName`, `image`, `marketerName`, `pack`, `productForm`, `composition` | strings from catalog. Several may be null as catalog returns them |
| `items[].price` | number. Catalog price, not the pharmacy online price |
| `items[].rxRequired` | boolean |
| `items[].pharmacyId` | UUID or null |
| `items[].pharmacyName` | string or null |
| `items[].distanceKm` | number or null. Not rounded in this path |
| `items[].onlineMrp`, `onlinePrice` | string money or null |
| `items[].deliveryCharge` | `{amount, distanceKm}` or null. Amount uses the unrounded distance |
| `page`, `size`, `total` | integers from catalog |

Errors: 401 from `Current.require`, 403 from `CustomerAccess`, 400 from browse rules or `PageQuery`.

Example: `GET /api/v1/customer/catalog?category=Pain&q=crocin&page=1&size=25`.

### GET `/api/v1/customer/catalog/{productId}`

Same bean and auth gate. Evidence: `CustomerCatalogController.java:33-36`, `CustomerCatalogService.java:78-98`.

`productId` is a path string, trimmed. Empty after trim is 404. The id must be in `stock.availableProductIds` for the current month and must resolve as a drug or an FMCG product in catalog. Otherwise 404 `title` `Not found`, `detail` `Product was not found`.

Success: 200 `CustomerCatalogViews.Detail`.

| Field | Type | Drug | FMCG |
| --- | --- | --- | --- |
| `productId`, `name`, `displayName`, `marketerName`, `pack`, `productForm`, `composition` | string or null | from the drug document | from the FMCG document. Composition joins ingredient names with ` + ` |
| `rxRequired` | boolean | catalog flag | always false |
| `categories`, `images`, `uses` | string arrays | drug categories, images, uses | categories, images, highlights |
| `introduction`, `benefits`, `howToUse` | string or null | drug copy | information, benefits joined by newline, directions |
| `ifMiss`, `storage` | string or null | drug copy | null |
| `mrp` | string or null | | |
| `sideEffects` | string array | drug list | empty |
| `safety[]` | `{topic, level, detail}` | drug safety notes that have detail | one note per safety line, topic and level null |
| `questions[]` | `{question, answer}` | drug Q&A with both sides present | empty |
| `offers[]` | see below | pharmacies near the selected address | same |
| `similar[]` | catalog item shape | up to 8 other in-stock products in the first category | empty when there is no category |

Offer objects: `pharmacyId`, `pharmacyName`, `distanceKm` (unrounded SQL value), `onlineMrp`, `onlinePrice`, `deliveryCharge`, `licenceNumber`, `pharmacistName`, `city`, `closesOn` (null when closed), `closed`. Pharmacies that do not accept online orders are skipped. The candidate set is `NearbyStore.nearby` with limit 50, which is a different query from the list (see GAP-CUSTOMER-003). Offers are sorted by distance, then pharmacy id. No selected address, or a pin with a null coordinate, returns `offers: []`.

Errors: 401, 403, 404 as above. No query parameters. No rate limit. Version: `/api/v1`.

Example: `GET /api/v1/customer/catalog/EXAMPLE-PRODUCT-1`.

### GET `/api/v1/customer/pharmacies/{pharmacyId}/catalog`

Same bean condition and customer gate as the catalog. Evidence: `PharmacyShelfController.java:23-33`, `PharmacyShelfService.java:56-92`.

Path `pharmacyId` is a string. Blank or not a UUID is 404 `Pharmacy was not found` (the service catches the parse, unlike address ids).

The selected address must have both coordinates, and the pharmacy must appear in `nearby` (limit 50, 40 km) with `acceptOnlineOrders` true. Otherwise 404 `Pharmacy was not found`. A pharmacy that is online but outside the nearest 50 is 404.

Query:

| Param | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `q` | string | no | Trimmed and passed to catalog. This route does not apply the 2-to-80 check | empty |
| `rx` | string | no | Blank: no filter. `required` keeps prescription products. `otc` keeps the rest. Case-insensitive. Anything else: 400 `Prescription filter is not valid` | none |
| `category` | string | no | Blank: preview mode. Otherwise the category name, case-insensitive | empty |
| `page`, `size` | string | no | Used only when `category` is non-blank. `PageQuery` rules. Invalid: 400 `Page is not valid` | page 1, size 25 |

Listings need a non-null online MRP, a non-null online price, and available quantity above 0 for the current month. Products catalog does not return are dropped. A product with no primary category is grouped as `Other`.

Preview mode (`category` empty): success `page` is 1, `size` is the preview length, `total` is the count of matching items. Each group contributes at most 3 items, except a group named `everyday essentials` (any case), which contributes at most 9. Group order is everyday essentials, then other names A to Z, then `Other`.

Category mode: `categories` still lists every group name and its full count. `items` is one page of that group. Unknown category: `items` empty and `total` 0, with the real category list. Empty stock: categories empty; preview returns `page` 1, `size` 0, `total` 0.

Item fields: `productId`, `name`, `displayName`, `image`, `rxRequired`, `pack`, `category`, `onlineMrp`, `onlinePrice`. Money is half-up to two decimals.

Errors: 401, 403, 404, 400 for `rx` or page. The shelf loads every listing for that pharmacy into memory before paging. See GAP-CUSTOMER-005.

Example: `GET /api/v1/customer/pharmacies/6f1c2b8e-1d4a-4e5b-9c0d-112233445566/catalog?rx=otc&category=Everyday%20essentials&page=1&size=25`.

### GET `/api/v1/app-sections`

Bean only when `medmate.catalog.url` is set. Auth: admin, or staff with sales subtype. A customer is 403. Evidence: `AppSectionController.java:37-40`, `AppSectionService.java:55-58`, `AppSectionService.java:383-386`.

Success: 200 `{"sections":[ ... ]}` ordered by `position`, then lower-case title, then id. Same payload the customer list returns.

Section fields: `id`, `title`, `position`, `image` `{contentType, url}`, `banner` `{contentType, url}`, `categories[]` of `{id, category, position, images[]}`. Each image is `{id, contentType, url}`. URLs come from `DocumentStore.url`.

Errors: 401 from the chain or `Current.require`. 403 when `CatalogAccess.write` is false.

No pagination. Version: `/api/v1`.

### GET `/api/v1/customer/app-sections`

Same bean condition. Auth: customer gate, 403 from `CustomerAccess` (a null principal is 403 inside the service; the controller still 401s first). Evidence: `AppSectionController.java:42-45`.

Success: 200, the same list shape as the staff GET. There is no published-versus-draft flag. Customers see every section.

Errors: 401 and 403.

Example: `GET /api/v1/customer/app-sections`.

### POST `/api/v1/app-sections`

Same bean condition. Auth: admin or sales staff. `Consumes: multipart/form-data`. A different content type is Spring's unsupported-media response, not an `ApiProblem` from this module.

Parts:

| Part | Required | Constraints |
| --- | --- | --- |
| `section` | yes | JSON object described below. Missing part is Spring's missing-part error |
| `image` | yes on create | jpeg, png, or webp, max 2,097,152 bytes. Empty file is treated as missing: `Image is required`. Wrong type: `Image must be an image`. Too big: `Image is too large`. `image/jpg` is stored as `image/jpeg`. Read failure: 400 `Image must be an image` |
| `banner` | yes on create | Same rules with the word `Banner` |
| `categoryImage` | one file per slot marked `"file": true`, in order | Same byte rules with the words `Category image`. Count must equal the number of new slots. Else `Category images do not match` |

`section` JSON (`AppSectionRules.java:51-84`):

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `title` | string | yes | Trimmed, 1 to 80. Empty: `Name is required`. Longer: `Name is not valid` | none |
| `position` | integer or digit string | no | Omitted or null: 0. Must be 0 to 10,000. A digit string longer than 5 characters is invalid. Else `Position is not valid` | 0 |
| `categories` | array | yes | 1 to 12 items. Empty: `Add a category`. More: `Too many categories` | none |
| `categories[].category` | string | yes | 1 to 80. Must resolve through `CatalogStore.canonicalCategory`. Unknown: `Category was not found`. Duplicate in the body, case-insensitive: `Category is already listed` | none |
| `categories[].images` | array | yes | 1 to 6 objects. Empty: `Each category needs an image`. More: `Too many category images` | none |
| `categories[].images[].file` | boolean | one of file or id | `true` means a new upload and `id` must be absent | |
| `categories[].images[].id` | UUID string | one of file or id | Must be a UUID. On create there is no owned image, so an id fails `Category image is not valid` | |

A duplicate title (unique index on `lower(title)`) is 400 `Name is already listed`. A duplicate category name across the whole table (unique index on `lower(category)`) is 400 `Category is already listed` (`AppSectionService.java:371-380`, `V38__app_section_categories.sql:18-31`).

Success: 201 `{"section":{ ... }}` with new ids and document URLs. The database write is `@Transactional`. Object storage writes happen inside that method and are not rolled back by the database. See GAP-CUSTOMER-007.

Errors: 401, 403, 400 with the details above.

Not idempotent. No rate limit. Version: `/api/v1`.

Example `section` part: `{"title":"Seasonal","position":1,"categories":[{"category":"Pain","images":[{"file":true}]}]}` plus an `image` file, a `banner` file, and one `categoryImage` file.

### PUT `/api/v1/app-sections/{id}`

Same auth and multipart contract. `{id}` is a UUID. A non-UUID path fails conversion before this method (GAP-CUSTOMER-010).

Image and banner parts are optional. Omitted or empty keeps the stored object. Category image slots may pass an existing image `id` that belongs to this section. An id from another section, a repeated id, or a malformed id is 400 `Category image is not valid`. New slots still need `categoryImage` files in order.

The service replaces every category row: it deletes categories for the section and inserts new ids (`AppSectionStore.java:165-168`). Image object keys that are no longer referenced are deleted after the write.

Success: 200 `{"section":{ ... }}`.

Errors: 401, 403, 404 `Section was not found`, 400 as on create. A missing section on the update after a concurrent delete is also 404.

Example: `PUT /api/v1/app-sections/6f1c2b8e-1d4a-4e5b-9c0d-112233445566` with a new `banner` part and a `section` part that keeps `{"id":"<existing image uuid>"}`.

### DELETE `/api/v1/app-sections/{id}`

Auth: admin or sales staff. Evidence: `AppSectionController.java:80-84`.

Success: 204 empty body. Deletes the section row (categories and images cascade) and deletes every object key it had stored.

Errors: 401, 403, 404 `Section was not found`. Invalid UUID: GAP-CUSTOMER-010.

Example: `DELETE /api/v1/app-sections/6f1c2b8e-1d4a-4e5b-9c0d-112233445566`.

### In-process API other modules call

These are not HTTP routes.

**`CustomerAccess.allowed(AccountPrincipal)`** returns boolean. No throw. Used as the customer check by cart, orders, coupons, care, and prescriptions.

**`DeliveryChargePolicy.quote(double distanceKm)`** returns amount `0.00` when distance is less than or equal to 3, otherwise `20.00`, and echoes the distance. No validation of negative distance. Cart and this module's nearby and catalog paths call it.

```12:16:apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/DeliveryChargePolicy.java
    public static Quote quote(double distanceKm) {
        BigDecimal amount =
                distanceKm > 3 ? new BigDecimal("20.00") : BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
        return new Quote(amount, distanceKm);
    }
```

**`AddressStore.selected(accountId)`** and **`find(accountId, id)`** return the row or empty. Orders checkout stores the selected address id. Medicine requests load the address the customer named and fail in that module when it is missing.

**`NearbyStore.within(latitude, longitude, maxKm)`** returns approved pharmacies that accept online orders, within `maxKm`, nearest first, with no SQL limit. Cart and the catalog list use `MAX_DISTANCE_KM` (40). **`nearby(...)`** is the limited query and does not require `accept_online_orders`.

**`WalletService.onOrderPlaced(customerId, orderId)`** is `@Transactional`. Null ids throw `IllegalArgumentException` with message `Order credit needs a customer and an order`. Otherwise it ensures both wallets, locks the ledger, inserts an `order` entry of +15 once per `(customer, order)`, and if `referred_by` is set and no referral entry exists for this customer, inserts a `referral` entry of +100 on the referrer's wallet. Unique indexes make a repeat a no-op (`V33__customer_wallet.sql:30-37`). Orders calls this on the first cash-on-delivery slice only, and once for the original id when an online payment settles (`OrderService.java:113-116`, `OrderService.java:298-326`).

**`WalletService.rewardForOrder(customerId, orderId)`** returns `{earned, walletBalance}`. `earned` is the order-entry amount, or 0. Orders puts this on the order view. Null ids throw `IllegalArgumentException` `Order reward needs a customer and an order`.

**`WalletService.applyToPayment(customerId, orderId, payable)`** debits `min(balance, floor(payable))` as a negative `payment` entry once per order and returns the applied amount and the due money. A second call returns the stored debit. Zero applied writes nothing. Invalid payable throws `ApiProblem` 400. No production caller was found.

**`AddressRules.delivers(pincode)`** is true for `^560[0-9]{3}$`. Production address checks use the same pattern inside `prepare`. No production caller of `delivers` was found.

## 5. Business Rules and Validations

The same customer check appears in each service and again in cart, orders, care, coupons, and prescriptions. The copies call `CustomerAccess.allowed`. They match. Catalog and shelf do not add the extra null-to-401 branch that profile, address, wallet, and nearby use. On HTTP, `Current.require` makes that branch unreachable.

`JwtFilter` rejects a disabled account before the service's 403. Both layers exist. They do not return the same status.

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-CUSTOMER-001 | A customer route allows only an enabled account whose type is `CUSTOMER` | authorization | `CustomerAccess.java:10-12`, each service `requireCustomer` | 403, or 401 when the service checks a null principal |
| BR-CUSTOMER-002 | Profile and privacy reads and writes require an account row | constraint | `ProfileService.java:40-47`, `ProfileService.java:83-92` | 404 `Account was not found` |
| BR-CUSTOMER-003 | Display name is required, trimmed, and at most 80 characters | validation | `ProfileRules.java:14`, `ProfileRules.java:42-45` | 400 `Full name is required` or `Full name is too long` |
| BR-CUSTOMER-004 | Email is optional, at most 160 characters, must look like an email, and is stored in lower case | validation | `ProfileRules.java:17`, `ProfileRules.java:119-142` | 400 `Email is not valid` |
| BR-CUSTOMER-005 | Birthday is optional and must be from 1900-01-01 through today in Asia/Kolkata | validation | `ProfileRules.java:18`, `ProfileRules.java:145-161`, `ProfileService.java:25-26` | 400 `Date of birth is not a valid date` |
| BR-CUSTOMER-006 | Gender is optional and one of female, male, other, stored lower case | validation | `ProfileRules.java:19`, `ProfileRules.java:54-57` | 400 `Choose Female, Male, or Other` |
| BR-CUSTOMER-007 | Blood group is optional and one of the eight ABO/Rh values, stored upper case | validation | `ProfileRules.java:20`, `ProfileRules.java:58-61` | 400 `Choose a blood group` |
| BR-CUSTOMER-008 | Allergies are a fixed set. Duplicates are dropped. `none` cannot be combined | validation | `ProfileRules.java:21`, `ProfileRules.java:191-212` | 400 `Allergy is not recognised` or `None known cannot be combined with another allergy` |
| BR-CUSTOMER-009 | Allergy note is optional and at most 120 characters. Blank clears it | validation | `ProfileRules.java:15`, `ProfileRules.java:67-70` | 400 `Any other allergy is too long` |
| BR-CUSTOMER-010 | Emergency name and mobile are both set or both empty. The mobile must be an Indian number | validation | `ProfileRules.java:215-228`, `PhoneNumbers.java:12-23` | 400 name required, name too long, or mobile not valid |
| BR-CUSTOMER-011 | Saving a profile updates the account display name and upserts `customer_profile` | state transition | `ProfileService.java:52-54`, `ProfileStore.java:50-63` | Database error becomes 500 |
| BR-CUSTOMER-012 | Delete removes profile and privacy rows and disables the account. It leaves addresses, wallet, and partner interest | state transition | `ProfileService.java:57-62`, `ProfileStore.java:120-127` | 200. Later calls from that token are 401 in `JwtFilter` |
| BR-CUSTOMER-013 | Partner interest needs a name and area of at most 120 characters and a valid mobile | validation | `PartnerRules.java:17-39` | 400 with the field detail |
| BR-CUSTOMER-014 | Privacy save requires all seven flags as JSON booleans | validation | `PrivacyRules.java:20-45` | 400 `Privacy settings are required` |
| BR-CUSTOMER-015 | A missing privacy row is returned as every flag false | default | `ProfileService.java:121-126` | 200 with falses |
| BR-CUSTOMER-016 | A customer can store at most 10 addresses | constraint | `AddressRules.java:11`, `AddressService.java:39-41`, no matching SQL check | 409 `You can save up to 10 addresses` |
| BR-CUSTOMER-017 | Label is home, work, or other | validation | `AddressRules.java:20`, `AddressRules.java:133-140`. SQL check in V28 | 400 `Save as Home, Work, or Other` |
| BR-CUSTOMER-018 | Line 1 max 120, line 2 max 160, city max 80, receiver name max 80, landmark max 120. The first four are required on create | validation | `AddressRules.java:14-18`, `AddressRules.java:68-83` | 400 required or too long |
| BR-CUSTOMER-019 | Pincode must match `560` plus three digits, after spaces are removed | validation | `AddressRules.java:19`, `AddressRules.java:194-202`. SQL check in V28 | 400 `We deliver across Bengaluru (pincodes starting 560)` |
| BR-CUSTOMER-020 | Latitude and longitude are both required and inside world ranges. V29 made the columns non-null | validation | `AddressRules.java:212-235`, `V29__customer_address_pin_required.sql:3-13` | 400 pin or range detail |
| BR-CUSTOMER-021 | Receiver phone is an Indian mobile stored as `+91` and 10 digits | validation | `AddressRules.java:275-289` | 400 `Enter an Indian mobile number` |
| BR-CUSTOMER-022 | Instruction flags are booleans. Rider note is at most 140 characters | validation | `AddressRules.java:12`, `AddressRules.java:292-299`. SQL note length in V28 | 400 `Flag is not recognised` or `Rider note is too long` |
| BR-CUSTOMER-023 | At most one address per customer is selected | constraint | `AddressService.java:46-48`, partial unique index `V28__customer_delivery_addresses.sql:30-31` | Service clears others first. A race is an unmapped database error |
| BR-CUSTOMER-024 | Address get, update, and select require the row to belong to the caller | authorization | `AddressStore.java:69-74` | 404 `Address was not found` |
| BR-CUSTOMER-025 | A patch keeps omitted fields. Clearing either coordinate is rejected | validation | `AddressRules.java:51-56`, `AddressRules.java:212-226` | 400, or 200 with the merged row |
| BR-CUSTOMER-026 | The first wallet read inserts balance 0 and a referral code | default | `WalletService.java:176-192`, `WalletStore.java:56-67` | 200, or 500 after 8 code collisions |
| BR-CUSTOMER-027 | A referral code is 8 characters from an alphabet that omits I, L, O, U, 0, and 1 | validation | `WalletRules.java:18-47`. SQL check `V33__customer_wallet.sql:9` | 400 `Enter a referral code` |
| BR-CUSTOMER-028 | A code can be saved once, not for yourself, not if you already referred each other, and only before any order credit exists | state transition | `WalletRules.java:50-66`, `WalletService.java:64-78` | 404, 400, or 409 as in section 4 |
| BR-CUSTOMER-029 | An order credit is 15, once per customer and order id | calculation | `WalletRules.java:12`, `WalletService.java:104-108`. SQL amount check in V33 | Repeat insert does nothing |
| BR-CUSTOMER-030 | The referrer receives 100 once for that referred customer, on the same call as the order credit | calculation | `WalletRules.java:13`, `WalletService.java:109-125`. Unique index on `related_customer_id` | Repeat does nothing |
| BR-CUSTOMER-031 | A quote spends whole rupees only. Paise stay in `due` | calculation | `WalletRules.java:99-108` | 200 with `applied` and `due` |
| BR-CUSTOMER-032 | Payable must be greater than zero, at most two decimal places, and fit the documented digit limits | validation | `WalletRules.java:79-96` | 400 `Payable is invalid` or `Payable must be greater than zero` |
| BR-CUSTOMER-033 | A payment debit is one negative ledger row per order. A repeat returns the stored debit | state transition | `WalletService.java:151-172`. No HTTP route calls it | In-process result, or 400 for a bad payable |
| BR-CUSTOMER-034 | Balance cannot go below zero | constraint | `WalletStore.java:173-185`. SQL check `V33__customer_wallet.sql:8` | `IllegalStateException`, then 500 if it escapes |
| BR-CUSTOMER-035 | Referral link, order credit, and payment debit take one advisory lock for the whole ledger | constraint | `WalletStore.java:35-39`, key `480948510` | Callers wait on that lock |
| BR-CUSTOMER-036 | Nearby latitude and longitude are required and in range. Limit defaults to 20 and clamps at 50 | validation | `NearbyRules.java:16-17`, `NearbyRules.java:83-103` | 400, or a clamped limit |
| BR-CUSTOMER-037 | Nearby results are approved pharmacies with coordinates, within 40 km, nearest then id | constraint | `NearbyRules.java:18`, `NearbyStore.java:80-86` | Rows outside the radius are omitted |
| BR-CUSTOMER-038 | The pharmacy is closed unless Asia/Kolkata local time is inside today's open-before-close window. Overnight windows are ignored | calculation | `NearbyRules.java:32-55` | `closed` true and `closesOn` null |
| BR-CUSTOMER-039 | Delivery is `0.00` at 3 km or less and `20.00` above 3 km | calculation | `DeliveryChargePolicy.java:12-16` | The amount is returned on nearby, catalog, and cart |
| BR-CUSTOMER-040 | Customer catalog category is at most 80 characters. A non-empty query is 2 to 80 characters. Page size is 1 to 100 | validation | `AvailableCatalogRules.java:9-18`, `PageQuery.java:16-22` | 400 `Category is not valid`, `Query is not valid`, or `Page is not valid` |
| BR-CUSTOMER-041 | Stock counts only batches with quantity above 0 whose expiry is blank or at least the current Asia/Kolkata month | constraint | `CustomerCatalogService.java:66-67`, `StockStore.java:78-88` | The product is absent from the catalog and detail is 404 |
| BR-CUSTOMER-042 | The list offer is the nearest in-stock online pharmacy within 40 km. Equal distance uses the smaller pharmacy id. No selected address means no offer | calculation | `CatalogOfferRules.java:21-51`, `CustomerCatalogService.java:336-370`, `NearbyStore.java:146-152` | Offer fields null |
| BR-CUSTOMER-043 | Product detail requires the id to be in stock. Similar products are at most 8 others in the first category | constraint | `CustomerCatalogService.java:39`, `CustomerCatalogService.java:87-97`, `CustomerCatalogService.java:201-216` | 404, or `similar` empty |
| BR-CUSTOMER-044 | A shelf exists only when the pharmacy is among the nearest 50 within 40 km and accepts online orders, and the customer has a pinned selected address | authorization | `PharmacyShelfService.java:103-114` | 404 `Pharmacy was not found` |
| BR-CUSTOMER-045 | Shelf preview shows 3 items per category, or 9 for everyday essentials. `rx=required` and `rx=otc` filter prescription products. Uncategorized products are `Other` | calculation | `PharmacyShelfService.java:36-39`, `PharmacyShelfService.java:167-175`, `PharmacyShelfService.java:233-244` | 400 for a bad `rx`. Empty groups are omitted |
| BR-CUSTOMER-046 | App-section beans exist only when `medmate.catalog.url` is set. Writes and the staff list require an enabled admin or sales staff | authorization | `AppSectionController.java:26-28`, `AppSectionService.java:383-386` | Bean absent, or 403 |
| BR-CUSTOMER-047 | A section needs a title of at most 80 characters, a position from 0 to 10,000, and 1 to 12 categories that exist in the catalog. A category name is unique in the whole table | validation | `AppSectionRules.java:13-14`, `AppSectionRules.java:51-84`, `V38__app_section_categories.sql:18` | 400 with the name or category detail |
| BR-CUSTOMER-048 | Section image, banner, and category images are jpeg, png, or webp and at most 2 MB. Create requires image and banner. Category files must match new slots | validation | `AppSectionRules.java:13`, `AppSectionRules.java:19`, `AppSectionRules.java:161-175`, `AppSectionService.java:111-127` | 400 required, type, or size detail |
| BR-CUSTOMER-049 | On local, prod, and identity-it, these routes require an authenticated session. The open permit-all chain is not active on those profiles | authorization | `IdentityConfiguration.java:33-34`, `IdentityConfiguration.java:97-115`, `OpenSecurityConfig.java:12-19` | 401 from the chain or `JwtFilter` |
| BR-CUSTOMER-050 | Customer push is skipped unless `customer_privacy.notifications` is true. A missing row is treated as false | authorization | `PushTokenStore.java:74-82`, `PushSender.java:31-33` | Push is not sent. This module does not perform that check |

`AddressRules.delivers` matches BR-CUSTOMER-019 and is not called on the write path. The write path checks the same pattern itself.

## 6. Data Used and Produced

Reads and writes use the main Postgres datasource. Flyway in the app process is off by default and on for `local` and `prod` (`application.yml:13-14`). These scripts ship on the classpath under `db/migration` and run with that Flyway. Catalog product rows are a second database, read through `CatalogStore`, not through these scripts.

**`customer_profile`** (`V43__customer_profile.sql`). One row per account. Columns: `account_id` PK and FK to `account` with `ON DELETE CASCADE`, `email`, `birthday`, `gender`, `blood_group`, `allergies` default `''`, `allergy_note`, `emergency_name`, `emergency_phone`, `updated_at`. Checks: gender in `female|male|other` or null; blood group in the eight values or null. Written by profile save. Deleted by profile delete. Allergies are stored as a comma-joined string.

**`customer_privacy`** (`V44__customer_privacy.sql`). One row per account, same cascade. Seven booleans default false, plus `updated_at`. Written by privacy save. Deleted by profile delete. `notifications` is also read by `PushTokenStore`.

**`customer_partner_interest`** (`V43__customer_profile.sql:18-25`). `id` PK, `account_id` FK cascade, `pharmacy_name`, `area`, `phone`, `created_at`. Insert only. No unique key. No update or delete method in this module.

**`customer_delivery_address`** (`V28`, altered by `V29`). UUID PK, `account_id` FK cascade, label, two lines, landmark, city, pincode, latitude, longitude (NOT NULL after V29, with range checks), receiver name and phone, four instruction booleans default false, rider note, `selected` default false, timestamps. Partial unique index on `(account_id) WHERE selected`. Index on `(account_id, updated_at DESC, id DESC)`. V29 deletes rows that had a null pin before setting the columns NOT NULL. This module never deletes address rows.

**`customer_wallet`** (`V33__customer_wallet.sql`). PK `customer_id` FK cascade, `balance` integer `>= 0`, unique `referral_code` matching the 8-character alphabet, `referred_by` FK `ON DELETE SET NULL` and not equal to `customer_id`, `created_at`. Inserted by `ensure`. `referred_by` updated by the referral route. Balance updated by order credit and by `applyToPayment`.

**`wallet_entry`**. UUID PK, `customer_id` FK to the wallet cascade, `amount` not zero, `kind` in `order|referral|payment`, optional `order_id`, optional `related_customer_id`. The shape check requires: order means amount 15, an order id, and no related customer; referral means amount 100, no order id, and a related customer; payment means a negative amount, an order id, and no related customer. Partial unique indexes: one order credit per customer and order, one payment per customer and order, one referral per related customer. List index `(customer_id, created_at DESC, id DESC)`.

**`app_section`**, **`app_section_category`**, **`app_section_category_image`** (`V32` then `V38`). V38 renames `category` to `title`, adds a required banner, and copies the old image into a category row and an image row. Title is unique case-insensitively. Category name is unique case-insensitively across every section. Positions are `>= 0`. Category and image rows cascade on section delete. `replaceCategories` deletes and reinserts categories for one section.

**Identity tables read, not owned here:** `account` (display name, disabled flag), `pharmacy`, `pharmacy_hours`, `pharmacy_document`. **Catalog database** for products and category names. **Stock tables** `inventory_batch` and `inventory_product` through `StockStore`.

Transactions: profile save, delete, interest, and privacy save; address create, update, and select; wallet read, entries, link, quote, order credit, reward, and payment; app-section create, update, and delete are `@Transactional`. Nearby, catalog, and shelf reads are not. Wallet mutations that change who referred whom, or that insert credits, call `pg_advisory_xact_lock(480948510)` so they serialize on one key for the whole process (`WalletStore.java:35-39`). Address select is not under that lock. There is no row lock on `customer_delivery_address`.

No domain event is published. Orders calls `WalletService` in the same process.

Sensitive data:

| Data | Handling |
| --- | --- |
| Display name, email, birthday, gender, blood group, allergies, emergency name and phone | Stored in `account` and `customer_profile`. Returned only on the caller's profile route. Email stored lower case. Emergency phone stored as `+91` national form |
| Address lines, landmark, receiver name and phone, coordinates | Stored in `customer_delivery_address`. Queries always filter `account_id`. Phone stored normalized. Returned on the caller's address routes and copied into orders by the orders module |
| Partner pharmacy name, area, phone | Inserted in `customer_partner_interest`. The HTTP response is only the new id. Phone stored normalized |
| Privacy flags | Stored as booleans. Returned to the caller. Only `notifications` is read by another module |
| Wallet balance and referral codes | Not phone numbers. Ledger JSON omits `related_customer_id` |
| App-section images | Object keys and content types. URLs are returned to every customer on the customer list |

Profile delete does not remove address, wallet, or partner-interest rows. Those rows still hold phone numbers and coordinates after the account is disabled. Confidence High.

Lineage: JSON body or query → rule type → JDBC upsert or insert → response record. Catalog list adds stock ids and a nearest-offer join in memory. Nearby adds haversine, hours, and a delivery quote.

`medmate.maps.api-key` (`MEDMATE_MAPS_API_KEY`) is not an input to this lineage.

## 7. Logging, Monitoring and Error Handling

This module does not create a logger. A search for `Logger`, `log.`, and `System.out` in its `src/main` found no log calls.

Process logging is the app pattern: level plus `requestId` from MDC (`application.yml:25-27`). Prod console format is outside this module. No metric, trace span, or audit table is written here. Problem bodies include `requestId` from header `X-Request-Id` or a generated id (`RequestIds.java:8-9`, `ProblemResponses.java:32-38`).

| Level | Message / event | Location | Context fields | Trigger |
| --- | --- | --- | --- | --- |
| warn | `Rejected request` plus request id | `ApiExceptionHandler.java:27` | request id. The exception message is not in that warn line | `IllegalArgumentException`. Customer HTTP methods do not throw it. Wallet in-process methods can, if orders passes null ids |
| error | `Unhandled error` plus request id and the exception | `ApiExceptionHandler.java:40` | request id and stack. A database exception can include bound values | Any other exception that is not an `ErrorResponse`, including `IllegalStateException` from wallet code allocation or a failed balance update, and a unique-index failure on addresses |
| none | profile, address, phone, email | Not found in this module | | |

`ApiProblem` is not logged. Validation failures are only the HTTP problem body.

There is no retry. Wallet code allocation tries 8 times, then fails. App-section image cleanup is a loop of `documents.delete` with no retry (`AppSectionService.java:300-305`). A failure while saving a section deletes keys uploaded during that attempt and rethrows (`AppSectionService.java:159-164`). That cleanup is not undone if the database transaction rolls back after some deletes have already succeeded.

Customer services do not catch `DataIntegrityViolationException` or `DuplicateKeyException` except app sections, which map a duplicate key to 400. Other constraint failures become 500 `Unexpected error`. The 500 detail does not include the exception message. The log can.

Sensitive data in logs: this module does not log PII on the success path. Severity for the module's own code is low. Severity for an unhandled SQL exception is medium, because the shared handler logs the exception object and JDBC exceptions can echo parameters. That handler is shared, not owned here.

## 8. Security Considerations

Authentication is the identity bearer filter plus `authenticated()` on the three profiles that load these controllers. Authorization for customer data is the account id on the principal, not an id in the body. Address and profile queries pass `actor.id()` into SQL. A customer cannot pass another account id.

App-section writes are admin or sales staff, not pharmacy staff. The staff list and the customer list return the same sections, including image URLs.

Input checks are hand-written on `JsonNode`. There is no Bean Validation starter in this module's `pom.xml`. SQL uses bound parameters. Dynamic SQL in the stores is limited to a fixed column list plus a fixed `WHERE` clause. That is not string-built from user text.

Phone numbers are normalized before storage. The API still returns them to the owning customer. Partner-interest phones are stored and never returned by an endpoint in this module, and nothing in this module authorizes a staff read.

Profile delete disables the login and deletes `customer_profile` (including the emergency contact) and `customer_privacy`. Address rows, the wallet, and partner-interest phones remain. That is GAP-CUSTOMER-001.

Privacy flags do not gate nearby search, catalog, or address storage. A customer who has `location: false` can still call nearby with coordinates. Only push consults `notifications`.

`medmate.maps.api-key` is an environment placeholder in app YAML. This document does not copy a value. This module does not load the key. Upload credentials are identity configuration (`S3_ACCESS_KEY`, `S3_SECRET_KEY`, and related variables on prod). This module receives an already-built `DocumentStore`.

No rate limit was found on partner interest, referral attempts, or address creates. Referral failures do not lock the account.

The open security chain that permits every request is `@Profile("!local & !prod & !identity-it")` (`OpenSecurityConfig.java:12`). Customer controllers are not registered on that profile, so the permit-all chain does not expose these routes.

## 9. Testing and Quality

Module tests are JUnit. Rule tests do not start Spring. Controller tests are MockMvc slices with mocked stores. They are evidence of expected status codes where they match the production methods above.

| Test | What the test names cover |
| --- | --- |
| `ProfileRulesTest` | A full profile, blanks clearing optional fields, each invalid field |
| `PrivacyRulesTest` | All flags stored; non-booleans rejected |
| `PartnerRulesTest` | Name, area, and mobile required |
| `AddressRulesTest` | Create validation, trim and phone normalize, patch keeps fields and rejects a cleared pin. Also calls `delivers` |
| `WalletRulesTest` | 15 and 100 credits, quote paise, bad payable, code alphabet, link problems |
| `NearbyRulesTest` | Limit clamp, bad coordinates, open and closed windows, `openAllHours` |
| `DeliveryChargePolicyTest` | Free at 3 km, 20.00 above 3. This file was read in full |
| `AvailableCatalogRulesTest` | Blank filters allowed; a one-character query rejected |
| `CatalogOfferRulesTest` | Nearest listing wins |
| `AppSectionRulesTest` | Name, banner, and category images |
| `ProfileControllerTest` | Guest and non-customer 401/403, save, 404 on a missing account, delete disables, partner interest, privacy defaults |
| `AddressControllerTest` | Auth, create selected, bad pincode, the 10-address conflict, update and select stay on the account |
| `WalletControllerTest` | Auth, empty wallet, referral once, quote, order credit once, payment debit once, paise-only payment does not debit |
| `NearbyControllerTest` | Auth and nearest-first response, including `openAllHours` |
| `CustomerCatalogControllerTest` | Customer-only list, short query does not read stock, drug detail with offers and similar, missing product, FMCG copy |
| `PharmacyShelfControllerTest` | Auth, bad pharmacy id 404, missing address 404, preview and one category |
| `AppSectionControllerTest` | Staff and customer lists, create validation, duplicate and delete, update keeps an image |
| `AvailableCatalogIT` in `pharmacy_server_app` | Full process: in-stock catalog, and a nearby online listing adds a delivery charge. Not read in full |

Untested in this module's tests, from the production paths:

- `WalletService.applyToPayment` is tested in the slice and is not called by orders.
- JDBC stores have no database test in this module. `AvailableCatalogIT` covers the catalog path against a database, not profile, address, or wallet SQL.
- Concurrent selected-address inserts, referral lock behavior, and the 8-attempt code failure are not covered by a test name found here.
- Invalid UUID paths for addresses and app sections are not covered. The shelf's non-UUID pharmacy id is covered and expects 404.
- Profile delete does not assert that addresses or partner-interest rows remain.

Code smells, stated as structure rather than taste: `CustomerCatalogService` and `PharmacyShelfService` are long mapping methods; `requireCustomer` is copied in four services with two different null behaviors; `AddressRules.delivers` has no production caller. No `TODO` or `FIXME` was found. `applyToPayment` is live code with tests and no production caller.

Controller slices that were not read end to end are listed in the completion JSON under `files_not_reviewed`. Their `@Test` method names were searched and are the basis of the table above.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-CUSTOMER-001 | security | Profile delete disables the account and deletes `customer_profile` and `customer_privacy` only. Addresses, wallet, ledger, and partner-interest rows stay. The account row is not deleted, so `ON DELETE CASCADE` does not run. Phone numbers and coordinates remain for a disabled account | `ProfileService.java:57-62`, `ProfileStore.java:120-127`, `V28__customer_delivery_addresses.sql:3` | High | A "delete my account" action leaves delivery PII and partner phone numbers in the database | Delete or anonymize those rows in the same transaction, or delete the account row if the product requirement is erasure |
| GAP-CUSTOMER-002 | missing functionality | `applyToPayment` can debit credits, and `POST /wallet/quote` shows the debit, but orders never calls `applyToPayment`. Checkout still grants credits through `onOrderPlaced` | `WalletService.java:140-174`; repo search for `applyToPayment` finds only `WalletControllerTest` and the method itself. Orders calls `onOrderPlaced` and `rewardForOrder` only (`OrderService.java:115`, `OrderService.java:486`) | High | Customers accumulate credits that no order path spends | Wire checkout to `applyToPayment`, or remove the quote and debit API until a product decision exists |
| GAP-CUSTOMER-003 | rule inconsistency | Catalog list offers use `NearbyStore.within` (every online pharmacy within 40 km). Product offers and the shelf use `nearby` with limit 50 and, for offers, skip pharmacies that do not accept online orders after the limit is applied. A pharmacy can be the list offer and be missing from the product, or the shelf can 404 | `CustomerCatalogService.java:345-346`, `CustomerCatalogService.java:159-175`, `PharmacyShelfService.java:108-114`, `NearbyStore.java:60-86` versus `NearbyStore.java:126-152` | High | The same customer sees a price on the list and a different set, or no shelf, for a pharmacy just outside the nearest 50 | Use one candidate query for list, detail, and shelf |
| GAP-CUSTOMER-004 | rule inconsistency | A cash checkout credits only the first pharmacy slice. A paid multi-pharmacy checkout credits only the original order id. The ledger unique key is per order id, so the other orders never receive 15 | `OrderService.java:113-116`, `OrderService.java:313-326`, `V33__customer_wallet.sql:30-31` | Medium | A multi-pharmacy checkout pays 15 once, not 15 per pharmacy order | Confirm the intended unit (checkout versus order) and call `onOrderPlaced` for each id if each order should earn 15 |
| GAP-CUSTOMER-005 | performance | Catalog list and product detail load every in-stock product id in the system. The shelf asks catalog for every product id that pharmacy stocks, then pages in memory | `CustomerCatalogService.java:67-69`, `CustomerCatalogService.java:87-88`, `PharmacyShelfService.java:71-77`, `StockStore.java:78-88` | Medium | Latency and memory grow with the whole inventory, not with the page | Filter stock by the nearby pharmacy ids and page in the database |
| GAP-CUSTOMER-006 | resilience | One advisory lock key covers every customer's referral link, order credit, and payment debit | `WalletStore.java:35-39` | Medium | Wallet writes queue behind each other across customers | Lock per customer, or rely on the unique indexes that already make the inserts idempotent |
| GAP-CUSTOMER-007 | resilience | App-section bytes are uploaded before the database commit, and old keys are deleted before the method returns. A later failure deletes new keys and rolls back the database, which can drop objects the rolled-back row still names | `AppSectionService.java:133-164`, `AppSectionService.java:300-305` | Medium | A failed save can remove images the section still references, or leave orphan objects | Upload after commit, or delete old keys only after commit |
| GAP-CUSTOMER-008 | missing functionality | Partner interest inserts a new row on every valid call. There is no deduplication, no rate limit, and no read or staff route | `ProfileService.java:65-80`, `ProfileStore.java:129-141` | Medium | The table can grow without a way for staff to list it in this server | Add a staff read, or stop accepting duplicates, once a consumer exists |
| GAP-CUSTOMER-009 | security | Six privacy flags are stored and returned. No code outside this module reads them. Nearby and catalog do not check `location`. Push checks `notifications` only, by reading the table | `PrivacyRules.java:8-16`, `PushSender.java:31-33`. Search for `findPrivacy` stays inside this module | Medium | Consents do not change product behavior except customer push | Enforce each flag where the feature runs, or stop collecting it |
| GAP-CUSTOMER-010 | error handling | Address and app-section `{id}` path variables are UUIDs. A bad segment is a Spring conversion exception. The shared handler maps exceptions that are not `ApiProblem`, `IllegalArgumentException`, or `ErrorResponse` to 500. A concurrent double-select can also miss the partial unique index and follow that same 500 path. The shelf parses pharmacy ids itself and returns 404 | `AddressController.java:37-40`, `AppSectionController.java:63-67`, `ApiExceptionHandler.java:34-43`, `PharmacyShelfService.java:258-266`, `V28__customer_delivery_addresses.sql:30-31` | Medium | Clients see `Unexpected error` for a bad id. Confidence Medium that the conversion exception is not an `ErrorResponse`, because this module does not map it and it was not executed here | Map bad UUIDs to 400 and unique-select conflicts to 409 |
| GAP-CUSTOMER-011 | validation | Customer catalog rejects a one-character `q`. The shelf passes `q` through with no minimum or maximum | `AvailableCatalogRules.java:14-16`, `PharmacyShelfService.java:76-77` | Medium | A one-character shelf search hits catalog `containsPattern` and can scan more broadly than the customer catalog allows | Use `AvailableCatalogRules.browse` on the shelf query |
| GAP-CUSTOMER-012 | rule inconsistency | Nearby rounds distance to 3 decimals and then applies the 3 km charge. Catalog offers apply the charge to the raw SQL distance | `NearbyService.java:50-51`, `CustomerCatalogService.java:393`, `DeliveryChargePolicy.java:12-14` | Medium | The same distance can be free on the nearby list and 20.00 on the product | Round in one place before `quote` |
| GAP-CUSTOMER-013 | validation | Rules allow 2 MB each for a section image, a banner, and up to 72 category images. The process rejects a multipart request over 40 MB | `AppSectionRules.java:13-15`, `application.yml:16-18` | Medium | A valid section by the module rules can fail in the servlet container before those rules run | Align the caps, or reject the combination in `AppSectionRules` |
| GAP-CUSTOMER-014 | missing functionality | There is no route to delete an address. The tenth create is 409. The customer can only patch | `AddressController.java:27-46`, `AddressService.java:39-41` | Medium | A full book cannot drop an old address | Add a delete that respects the selected-address index, if the product needs it |
| GAP-CUSTOMER-015 | dead code | `AddressRules.delivers` has no production caller. Create and patch use the pincode pattern directly | `AddressRules.java:58-60`. Repo search finds only `AddressRulesTest` | Low | Two copies of the same pattern can drift | Call `delivers` from `pincodeProblem`, or drop the method |
| GAP-CUSTOMER-016 | contract mismatch | `GET /wallet` and `GET /wallet/entries` insert a wallet row | `WalletService.java:41-51`, `WalletService.java:176-184` | Low | Caches and clients that treat GET as safe will create data | Create the wallet on an explicit action, or document the GET as a command |
| GAP-CUSTOMER-017 | performance | Nearby distance is computed for every approved pharmacy with coordinates, then filtered by 40 km. The SQL has no bounding box | `NearbyStore.java:66-86` | Low | The scan grows with every approved pharmacy | Prefilter on a latitude and longitude box, then haversine |
| GAP-CUSTOMER-018 | logging | This module does not log denied access, wallet balance changes, or profile delete. The shared 500 log is the only record | No logger in `src/main`. `ApiExceptionHandler.java:40` | Low | Account disable and credit grants are invisible in this module's logs | Audit profile delete and ledger inserts without logging phone numbers or the full address |
| GAP-CUSTOMER-019 | contract mismatch | Profile delete returns 200 and an empty body. App-section delete returns 204 | `ProfileController.java:33-36`, `AppSectionController.java:80-83` | Low | Clients cannot share one delete contract | Pick one status and return `ResponseEntity` |

No Critical gap was found. No authentication bypass of the customer gate was found on the profiles that register these controllers.

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-CUSTOMER-001 | Is profile delete meant to erase addresses, wallet history, and partner-interest phones, or is disabling the login enough? The code does the latter (GAP-CUSTOMER-001). |
| OQ-CUSTOMER-002 | Should wallet credits reduce what the customer pays? The quote endpoint and `applyToPayment` exist. Checkout does not call the debit (GAP-CUSTOMER-002). |
| OQ-CUSTOMER-003 | Is the delivery fee supposed to use straight-line kilometres, or road distance from `medmate.maps.api-key`? This module uses haversine. Orders has a separate road-matrix client that reads that key. |
| OQ-CUSTOMER-004 | Should each pharmacy order in one checkout earn 15 credits, or only one order per checkout? The code credits one id (GAP-CUSTOMER-004). |
| OQ-CUSTOMER-005 | Which privacy flags must block a feature? Only `notifications` changes push. Location, camera, health, usage, offers, and payments are stored and not read. |
| OQ-CUSTOMER-006 | Is a category name unique across every app section on purpose? The unique index is global, so two sections cannot both list the same category (`V38__app_section_categories.sql:31`). |
| OQ-CUSTOMER-007 | Who reads partner-interest rows? This server can insert them and cannot list them. |
| OQ-CUSTOMER-008 | Should a customer be able to delete an address, or is a 10-address book that can only be edited the intended cap? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Customer | `AccountType.CUSTOMER` and not disabled |
| Credit | An integer on `customer_wallet.balance`. 15 for an order, 100 for a referral. Not paise |
| Referral code | 8-character code on the wallet. Linking stores `referred_by`. The 100 credits move on the referred customer's first order credit |
| Selected address | The one `customer_delivery_address` row with `selected` true. Catalog offers, the shelf, cart, and checkout use it |
| Nearby | Approved pharmacies within 40 km by haversine. The HTTP list includes pharmacies that do not accept online orders |
| Shelf | One pharmacy's online-priced, in-stock products, grouped by primary category |
| App section | A staff-authored home block with a title, banner, image, and category images |
| Offer | The pharmacy whose online price is shown for a product: nearest in-stock online pharmacy |
| Pin | Latitude and longitude on an address. Required since V29 |

### Files reviewed

All of `pharmacy_server_customer/src/main`: the 37 Java files listed in section 3, `pom.xml`, and the seven Flyway scripts `V28`, `V29`, `V32`, `V33`, `V38`, `V43`, and `V44`.

Also read for behavior this module depends on: `pharmacy_server/pom.xml` (Java and Spring Boot versions), `IdentityConfiguration.java`, `JwtFilter.java`, `PharmacyGateFilter.java`, `OpenSecurityConfig.java`, `Current.java`, `Access.java`, `CatalogAccess.java`, `PhoneNumbers.java`, `MedmateIdentityProperties.java`, `S3StorageClients.java`, `ApiProblem.java`, `ApiExceptionHandler.java`, `ProblemResponses.java`, `PageQuery.java`, `RequestIds.java`, `application.yml`, `application-local.yml`, `application-prod.yml`, `application-identity-it.yml` (structure only; secret values are not copied), `StockStore.java` (`availableProductIds`, `pharmacyListings`), `CatalogStore.java` method list, `CatalogRules.java` search-length check, `PushTokenStore.java`, `PushSender.java`, `OrderService.java` wallet and address call sites, `CartService.java` and `StackRules.java` call sites, `CouponAccess.java`, `CareService.java` customer check, `MedicineRequestService.java` address load, `PrescriptionService.java` customer check, `RoadMatrixConfiguration.java` (maps key reader, not this module).

`DeliveryChargePolicyTest.java` was read in full. Other test files were not read end to end. Their test method names were searched and are summarized in section 9. Those files are `files_not_reviewed` in the completion payload.
