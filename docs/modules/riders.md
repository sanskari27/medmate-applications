# Module: Riders

Evidence date: 2026-12-08. Scope is `apps/pharmacy_server/pharmacy_server_riders` plus the call sites and the one app-module health class named below. Claims cite repo-relative paths. Confidence is High unless marked.

## 1. Overview

- A rider is a delivery account. This module stores their onboarding profile, identity documents, face photos with coordinates, online presence, live location, pay rates, and a rupee wallet. An admin or compliance staff member reviews the profile. The orders module uses the live location, the rates, and the wallet when it offers and pays for a delivery.
- Java 21 and Spring Boot 3.5.6 (`apps/pharmacy_server/pom.xml:10`, `apps/pharmacy_server/pom.xml:52`). The Maven artifact is `in.medmate:pharmacy_server_riders` and depends only on `pharmacy_server_shared` and `pharmacy_server_identity` (`apps/pharmacy_server/pharmacy_server_riders/pom.xml:16-26`). Persistence is JDBC (`JdbcClient`), not JPA. Flyway SQL lives in this module. Location state is an in-process map. Document bytes go through identity's `DocumentStore`. Controllers delegate to services. Rules that do not need Spring are plain types (`RiderRules`, `RiderWalletRules`, `RiderWorkRates`, `RiderLocationRules`).
- Module owner or team: Not found in code. There is no `CODEOWNERS` file. Git history for this path shows the latest commit `1beb311` on 2026-12-08 by Sanskar ("Add rider wallet functionality for managing earnings and cashouts"). That is a commit author, not a named team.
- Maturity: six unit-test classes under this module, no `TODO`/`FIXME`/`HACK` in `src/main` or `src/test`. No HTTP tests in this module for profile, admin review, location, or work rates. No JDBC store tests. The idle sweep has a pure test of who is idle, not of the scheduled method. Last commit on the path: 2026-12-08.

Every Spring bean in this module is annotated `@Profile({"local", "prod", "identity-it"})`. On any other profile the controllers, stores, live index, and sweep are not registered. The default profile also leaves Flyway and the main datasource off (`apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:8-14`).

## 2. Where It Is Used (Consumers and Dependencies)

### Inbound

HTTP clients call the 17 routes in section 4. They exist only on `local`, `prod`, and `identity-it`.

The orders module declares a Maven dependency on this artifact (`apps/pharmacy_server/pharmacy_server_orders/pom.xml:48-50`) and calls these types from production code:

| Caller | What it uses | Evidence |
| --- | --- | --- |
| `OfferDispatch.rank` | Nearby fixes, online and busy checks, haversine, work rates, then `RiderPay.earnRupees` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OfferDispatch.java:136-147`, `:193-196` |
| `RideOfferService` | Online, busy, fresh fix, haversine to open pins, work rates for the earn figure | `.../orders/web/RideOfferService.java:173-204`, `:225-228` |
| `RiderOrderService` | Fresh fix and haversine for the assignable list and the 100 m arrival checks; `RiderRules.media` for the parcel photo; `RiderWalletService.creditEarn` when a delivery completes | `.../orders/web/RiderOrderService.java:90-126`, `:206`, `:336-338`, `:347-370` |
| `OrderTrackingService` | Latest fix, 30-second freshness, haversine ETA, and the `dispatchExecutor` bean defined in this module | `.../orders/web/OrderTrackingService.java:54-57`, `:100-134` |
| `OrderTrackHub` | `LocationBus.add` / `remove`; the socket implements `TrackSubscription` | `.../orders/stream/OrderTrackHub.java:50-56`, `:101-131` |
| `AssignmentSync` | `RiderLive.sync` after an assignment commit | `.../orders/web/AssignmentSync.java:27-38` |
| `ActiveOrderStartup` | `RiderLive.loadActive` at startup, `@Order(1)` | `.../orders/web/ActiveOrderStartup.java:14-32` |
| `OfferScheduler` | `startReconcile` / `finishReconcile` about every 60 seconds, and `dispatchExecutor` | `.../orders/web/OfferScheduler.java:64-75`, `:86-91` |
| `OrderRules` / `TripMeasure` | `RiderLocationRules.haversineKm` for arrival (0.1 km) and trip length | `.../orders/OrderRules.java:30`, `:84-90`; `.../orders/TripMeasure.java:24` |

`RiderOrderService` credits the wallet only when the order advances to `DELIVERED`, and only when `customer_order.rider_earn_rupees` is present and greater than zero (`.../orders/store/OrderStore.java:592-597`). That amount was stored earlier by orders (`setRiderEarn`). This module does not compute it.

Admin review publishes `PushCopy.riderApproved` or `PushCopy.riderRejected`. Notifications `PushDispatch` listens after commit and queues a push (`apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/PushDispatch.java:27-33`). Notifications does not depend on this Maven module; it depends on the shared `PushNotice` type.

`RiderLiveHealth` implements a health indicator named `riderLive`. The class is in package `in.medmate.pharmacy_server.riders`, and the file is `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/riders/RiderLiveHealth.java`. The health contributor is outside this Maven module. The rest of the app module is not documented here.

### Outbound

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Outbound | `pharmacy_server_identity` | Maven, function | `Current.require`, `AccountPrincipal`, `Access.platform`, `Verification.Decision`, `PhoneNumbers.normalize`, `DocumentStore` | `pom.xml:22-25`; service constructors |
| Outbound | `pharmacy_server_shared` | Maven, function | `ApiProblem`, `PageQuery`, `PushCopy` | `pom.xml:17-20` |
| Outbound | Postgres `rider_profile`, `rider_document`, `rider_photo`, `rider_work_rates`, `rider_daily_bonus_stage`, `rider_wallet`, `rider_cashout`, `rider_wallet_entry` | JDBC | Profile, files metadata, rates, wallet | Flyway V53, V55, V56, V70, V73 and the three stores |
| Outbound | Postgres `account` | JDBC read and foreign keys | Phone and account type `rider` | `RiderStore.java:77-79`, `:354-370` |
| Outbound | Postgres `customer_order` | JDBC read, no Maven dependency on orders | Count of rows with status `DELIVERED` for the admin list | `RiderStore.java:391-397` |
| Outbound | `DocumentStore` (S3 when identity opens a bucket, otherwise the store identity registers) | function | Put, get, and delete document and photo bytes | `RiderProfileService.java:122-125`; `S3DocumentStore.java:28-36` |
| Outbound | notifications | Spring application event `PushNotice` | Tell the rider the review result after the review transaction commits | `AdminRiderService.java:131-135`; `PushDispatch.java:27-28` |
| Outbound | in-process `MemoryRiderLocationIndex`, `RiderLive`, `InProcessLocationBus` | function | Latest fix, online set, active order, live subscribers | `RiderLiveConfiguration.java:17-30` |
| Inbound | orders | function, as in the table above | Dispatch, tracking, arrival, wallet credit | orders paths above |
| Inbound | app module | function | `RiderLiveHealth` reads `RiderLive.ready()` | `RiderLiveHealth.java:20-24` |
| Inbound | rider and admin HTTP clients | HTTP | Section 4 | controllers |

No Redis location index and no JDBC location history were found. The only `RiderLocationIndex` bean is `new MemoryRiderLocationIndex()` (`RiderLiveConfiguration.java:17-19`). `LocationBus` says a later move could publish the same fixes on Redis (`LocationBus.java:5-7`). That implementation is not in the tree.

No Kafka, Rabbit, or JMS listener exists in this module. The only scheduler owned here is `RiderIdleSweep`.

```mermaid
flowchart LR
  riderClient[Rider client]
  adminClient[Admin or compliance client]
  orders[orders module]
  appHealth[RiderLiveHealth in app module]
  profile[Profile presence documents]
  location[Location ping]
  wallet[Wallet]
  rates[Work rates]
  live[RiderLive memory]
  index[MemoryRiderLocationIndex]
  bus[InProcessLocationBus]
  pg[(Postgres)]
  blobs[DocumentStore]
  notes[notifications PushDispatch]

  riderClient --> profile
  riderClient --> location
  riderClient --> wallet
  riderClient --> rates
  adminClient --> profile
  adminClient --> rates
  profile --> pg
  profile --> blobs
  profile --> live
  profile --> notes
  location --> live
  location --> index
  location --> bus
  wallet --> pg
  rates --> pg
  orders --> live
  orders --> index
  orders --> bus
  orders --> rates
  orders --> wallet
  appHealth --> live
```

## 3. What It Contains

Package root `in.medmate.pharmacy_server.riders`. One line per file.

| Path | Purpose |
| --- | --- |
| `pom.xml` | Artifact, depends on shared and identity, plus web, JDBC, and test starters |
| `RiderAccess.java` | Rider principal check: not null, not disabled, account type `RIDER` |
| `RiderDocumentSlot.java` | Five slots: `AADHAAR`, `PAN`, `DRIVING_LICENCE`, `REGISTRATION_CERTIFICATE`, `INSURANCE`. Wire form is the lower-case name |
| `RiderPartnerType.java` | `DELIVERY_PARTNER`, `MEDMATE_EMPLOYEE`. Wire form is the enum name |
| `RiderVerificationStatus.java` | `incomplete`, `pending`, `approved`, `rejected` |
| `RiderRules.java` | Profile patch, file checks, age, payout, locks, presence, review comment |
| `RiderWalletRules.java` | Cash-out amount and payout-destination checks. Whole rupees |
| `RiderWorkRates.java` | Rate and daily-bonus validation, and the unused bonus sum |
| `store/RiderStore.java` | JDBC for profile, documents, photos, admin list |
| `store/RiderWalletStore.java` | JDBC for wallet, ledger, cash-out |
| `store/RiderWorkRatesStore.java` | JDBC for the single rates row and bonus stages |
| `web/RiderProfileController.java` | Rider profile, presence, own document, own photo |
| `web/RiderProfileService.java` | Those use cases |
| `web/AdminRiderController.java` | Admin list, detail, review, document, photo |
| `web/AdminRiderService.java` | Those use cases, plus the review push |
| `web/RiderLocationController.java` | `POST /api/v1/rider/location` |
| `web/RiderLocationService.java` | Ping validation, index write, optional bus publish |
| `web/RiderWorkRatesController.java` | Rider read and admin read/write of rates |
| `web/RiderWorkRatesService.java` | Those use cases |
| `web/RiderWalletController.java` | Balance, ledger, cash-out |
| `web/RiderWalletService.java` | Those use cases, plus `creditEarn` for orders |
| `web/RiderViews.java` | JSON records for profile, admin, location, rates |
| `web/RiderWalletViews.java` | JSON records for the wallet |
| `live/RiderLive.java` | Online set and rider-to-order map, with a reconcile buffer |
| `live/RiderFix.java` | One rider's latest coordinates and motion |
| `live/RiderLocationIndex.java` | Put, get, remove, nearby |
| `live/MemoryRiderLocationIndex.java` | `ConcurrentHashMap` implementation |
| `live/RiderLocationRules.java` | Coordinate checks, 2 s gap, 30 s fresh, 180 s idle, haversine |
| `live/LocationBus.java` | In-process subscriber seam |
| `live/InProcessLocationBus.java` | Map of rider id to subscriptions |
| `live/TrackSubscription.java` | `orderId()` and `onFix` |
| `live/RiderLiveConfiguration.java` | Beans and `@EnableScheduling`. Also `dispatchExecutor` |
| `live/RiderLiveStartup.java` | Loads approved online riders at boot, `@Order(0)` |
| `live/RiderIdleSweep.java` | Every 60 s, drops silent riders |
| `db/migration/V53__rider_profile.sql` | Profile, document, and photo tables |
| `db/migration/V55__rider_onboarding.sql` | Date of birth, emergency phone, referral, consent, payout columns |
| `db/migration/V56__rider_work_rates.sql` | Single rates row. Originally had `daily_bonus_rupees` |
| `db/migration/V70__rider_daily_bonus_stages.sql` | Stage table. Drops `daily_bonus_rupees` |
| `db/migration/V73__rider_wallet.sql` | Wallet, cash-out, ledger |
| `src/test/.../RiderRulesTest.java` | Profile rules |
| `src/test/.../RiderWalletRulesTest.java` | Cash-out amounts and destination |
| `src/test/.../RiderWorkRatesTest.java` | Rate bounds and bonus sum |
| `src/test/.../live/RiderLocationRulesTest.java` | Coordinates, gap, nearby, index |
| `src/test/.../live/RiderLiveTest.java` | Idle skip, reconcile, bus filter |
| `src/test/.../web/RiderWalletControllerTest.java` | Standalone MockMvc for the wallet |

### Configuration and flags

This module reads no `@Value` and no `@ConfigurationProperties`. It does not read an environment variable. The profile annotation is the only switch.

Identity registers the `Clock` bean as `Clock.systemUTC()` on the same three profiles (`IdentityConfiguration.java:39-41`). Services take that clock.

Multipart limits are process settings, not module settings: max file 6MB, max request 40MB (`application.yml:16-18`). Document and photo rules are tighter (section 5).

`dispatchExecutor` is a daemon pool named `rider-dispatch`: core 2, max 4, keep-alive 30 seconds, queue 64, `AbortPolicy` (`RiderLiveConfiguration.java:32-46`). The comment says Google and FCM run there. This module does not call Google or FCM. Orders submits offer waves and ETA refreshes to that bean.

### Scheduled job and startup

`RiderIdleSweep.sweep` is `@Scheduled(fixedDelay = 60_000, initialDelay = 60_000)` (`RiderIdleSweep.java:25-32`). `@EnableScheduling` is on `RiderLiveConfiguration` (`RiderLiveConfiguration.java:14`). There is no other `@Scheduled` method in this module.

`RiderLiveStartup` (`@Order(0)`) loads account ids where `online = TRUE` and `verification_status = 'approved'` into `RiderLive` (`RiderLiveStartup.java:24-25`, `RiderStore.java:175-182`). Orders `ActiveOrderStartup` (`@Order(1)`) then loads active orders. `RiderLive.ready()` is true only after both loads (`RiderLive.java:35-37`).

## 4. Interfaces: Requests and Responses

Seventeen HTTP methods. All return HTTP 200 on success unless a file response says otherwise. None sets `@ResponseStatus`. There is no API version header. The path prefix is `/api/v1`. There is no idempotency-key header. CSRF is disabled on the identity chain, and the session policy is stateless (`IdentityConfiguration.java:92-96`).

### Shared session and error shape

On `local`, `prod`, and `identity-it`, `IdentityConfiguration.securityFilterChain` permits a fixed path list and requires authentication for every other path (`IdentityConfiguration.java:97-115`). None of the rider or admin rider paths are on that list.

`JwtFilter` (`JwtFilter.java:38-80`):

- No `Authorization: Bearer` header: the filter continues, and the chain's `authenticated()` rule writes 401.
- Bearer present but not a current access token, unknown account, or disabled account: 401, detail `Session was not accepted`. Disabled accounts do not reach the controller.
- A rider is not a pharmacy account, so `PharmacyGateFilter` does not block these routes (`PharmacyGateFilter.java:27-31`).

The authentication entry point writes `application/problem+json` with `type` `about:blank`, `title` `Unauthorized`, `status` 401, `detail` `Sign in is required`, and `requestId` (`IdentityConfiguration.java:116-122`, `ProblemResponses.java:18-28`).

`Current.require` throws the same 401 detail when the principal is not an `AccountPrincipal` (`Current.java:12-16`). Controllers call it before the service.

`ApiExceptionHandler` maps `ApiProblem` to a `ProblemDetail`: HTTP status from the problem, `title`, `detail`, and extra property `requestId` (`ApiExceptionHandler.java:17-22`). It does not log `ApiProblem`. An `IllegalArgumentException` becomes 400 `Bad request` and is logged at warn. Any other exception that is not an `ErrorResponse` becomes 500 `Unexpected error` with detail `Unexpected error`, logged at error with the stack (`ApiExceptionHandler.java:32-44`). `spring.mvc.problemdetails.enabled` is true (`application.yml:21-23`).

Malformed UUIDs, a missing required JSON body, and an unsupported content type are Spring MVC `ErrorResponse`s. This module does not catch them. Those bodies were not executed in this review. Confidence Medium that the client sees a problem-details 400 or 415.

Paging exists only on `GET /api/v1/admin/riders`. `PageQuery.parse`: default page 1, default size 25, maximum size 100. Page or size below 1, size above 100, or a non-integer value is 400 detail `Page is not valid` (`PageQuery.java:7-22`). A blank `page` or `size` is also 400. An omitted parameter uses the default.

### GET `/api/v1/rider/profile`

- Auth: shared session, then `RiderAccess.allowed`. Failure: 403 `Forbidden`, detail `Rider access is required` (`RiderProfileService.java:231-234`, `RiderAccess.java:10-12`).
- Request: no query and no body.
- Success: 200 `RiderViews.ProfileResponse`. Fields: `accountId` string, `phone` string from `account`, `partnerType` string or null (`DELIVERY_PARTNER` or `MEDMATE_EMPLOYEE`), `name`, `whatsappNumber` (stored as `+91` plus 10 digits), `email`, `aadhaarNumber` (12 digits), `panNumber`, `drivingLicenceNumber`, `registrationCertificateNumber`, `documents` object of five booleans (`aadhaar`, `pan`, `drivingLicence`, `registrationCertificate`, `insurance`), `photos` array of `{id, latitude, longitude, url}` where `url` is `/api/v1/rider/photos/{id}`, `verificationStatus` (`incomplete`, `pending`, `approved`, `rejected`), `online` boolean, `submittedAt` and `reviewedAt` as `Instant.toString()` or null, `reviewComment`, `dateOfBirth` as `YYYY-MM-DD` or null, `emergencyPhone`, `referralCode`, `policeConsent` boolean, `payoutKind` (`bank`, `upi`, or null), `accountHolder`, `accountNumber`, `ifsc`, `upiId`, `payoutAccepted` boolean (`RiderViews.java:15-42`, `RiderProfileService.java:175-215`).
- Side effect: `ensure` inserts an `incomplete` offline profile if none exists (`RiderProfileService.java:42-45`, `:222-224`). This GET writes.
- Errors: 401 shared; 403 above; 404 `Rider was not found` if the row disappears after `ensure` (the find after insert). No paging.
- Example: `GET /api/v1/rider/profile` with `Authorization: Bearer <token>`. A new rider gets `verificationStatus` `incomplete`, `online` false, document flags false, `photos` `[]`.

### PUT `/api/v1/rider/profile`

- Auth: same as GET profile.
- Content type: `multipart/form-data` only (`RiderProfileController.java:45`).
- Every part is optional. A missing text field is left unchanged. A present text field replaces that field. Presence is `parameter != null`, so an empty string is present (`RiderProfileController.java:91-131`).
- Text fields, all strings: `partnerType`, `name`, `whatsappNumber`, `email`, `aadhaarNumber`, `panNumber`, `drivingLicenceNumber`, `registrationCertificateNumber`, `dateOfBirth`, `emergencyPhone`, `referralCode`, `policeConsent`, `payoutKind`, `accountHolder`, `accountNumber`, `ifsc`, `upiId`, `payoutAccepted`. Boolean flags are the strings `true` or `false`, case-insensitive. Any other string is invalid.
- File parts: `aadhaarDocument`, `panDocument`, `drivingLicenceDocument`, `registrationCertificateDocument`, `insuranceDocument`, and repeated `photos`. Empty files are ignored (`RiderProfileController.java:181-185`).
- `photoLatitudes` and `photoLongitudes` are repeated strings parsed as doubles. A blank or non-numeric item becomes `NaN` and fails photo location validation (`RiderProfileService.java:327-347`).
- The three photo lists must be the same length. All empty is allowed and means no photo change. A mismatch is 400 detail `Photos must include matching latitudes and longitudes` (`RiderProfileController.java:85-89`, `RiderRules.java:806-814`).
- Success: 200, the same profile body as GET, after the write.
- Field rules and their 400 details are BR-RIDERS-006 through BR-RIDERS-020. The first failing check is the only detail (BR-RIDERS-035).
- 409 when the profile has left `incomplete` and the request tries to change a stored identity number, replace an existing document, or replace an existing photo set. Details: `Aadhaar number cannot be changed`, `PAN number cannot be changed`, `Driving licence number cannot be changed`, `Registration certificate number cannot be changed`, `Document cannot be changed`, `Photos cannot be changed` (`RiderRules.java:335-364`).
- A valid but incomplete save stays on the current status and returns 200. A save that makes an `incomplete` profile complete sets `pending`. A `rejected` profile becomes `pending` only when that save is complete and `payoutAccepted` was sent (`RiderProfileService.java:69-74`).
- No paging. Not idempotent: each call updates `updated_at` and may replace payout fields.
- Example: multipart with `name=Asha Rao`, `email=asha@example.com`, and no files. 200, `name` updated, `verificationStatus` still `incomplete` if the rest is missing.

### POST `/api/v1/rider/presence`

- Auth: same as GET profile.
- Body JSON: `online` boolean, required. Missing, null, or a non-boolean is 400 detail `Online is required` (`RiderProfileService.java:82-87`).
- Success: 200 `{online, verificationStatus}`.
- 409 `Rider is not approved` when `online` is true and status is not `approved`. 409 `Your ride is in progress` when `online` is false and `RiderLive.busy` is true (`RiderRules.java:259-266`). Going online during an active order is allowed. The database `online` flag and the memory set are both updated (`RiderProfileService.java:94-99`).
- No paging.
- Example request: `{"online": true}`. Example success: `{"online": true, "verificationStatus": "approved"}`.

### GET `/api/v1/rider/documents/{slot}`

- Auth: same as GET profile. The path account is the caller. There is no account id in the path.
- `slot`: `aadhaar`, `pan`, `driving_licence`, `registration_certificate`, or `insurance`. Parse is trim and case-insensitive (`RiderDocumentSlot.java:20-28`).
- Success: 200, body is the raw bytes, `Content-Type` is the stored type, `Cache-Control: no-store` (`RiderProfileController.java:141-146`).
- 400 `Document slot is not valid`. 404 `Document was not found` when the row is missing or the object store has no bytes (`RiderProfileService.java:105-113`, `:226-228`).
- Example: `GET /api/v1/rider/documents/pan`.

### GET `/api/v1/rider/photos/{photoId}`

- Auth: same as GET profile. The photo must belong to the caller (`RiderStore.java:304-314`).
- `photoId`: UUID.
- Success: 200 bytes, stored content type, `Cache-Control: no-store`.
- 404 `Photo was not found` when the row is missing. If the row exists and the object store does not, the detail is `Document was not found` (`RiderProfileService.java:116-119`, `:226-228`).
- Example: `GET /api/v1/rider/photos/00000000-0000-4000-8000-000000000001`.

### GET `/api/v1/admin/riders`

- Auth: shared session, then `Access.platform(..., "compliance")`. An `ADMIN` account passes. A `STAFF` account passes only with subtype `COMPLIANCE`. Anyone else, including a rider, gets 403 detail `Compliance review is not allowed` (`AdminRiderService.java:190-194`, `Access.java:10-27`).
- Query: `status` optional. Omitted, blank, or `all` (any case) means every status. Otherwise one of `incomplete`, `pending`, `approved`, `rejected`. Anything else is 400 `Status is not valid` (`AdminRiderService.java:165-175`). `page` and `size` as in the shared paging rules. `PageQuery.parse` runs before the compliance check, because it is an argument to `list` (`AdminRiderController.java:34`). A signed-in caller with a bad page gets 400 even when they would have been forbidden.
- Success: 200 `{riders, page, size, total}`. Each rider: `accountId`, `phone`, `name`, `partnerType`, `verificationStatus`, `submittedAt`, `completedOrders` (count of `customer_order` rows in status `DELIVERED`). Sort is `completed_orders DESC`, `submitted_at DESC NULLS LAST`, `account id` (`RiderStore.java:376-401`). Accounts of type `rider` with no profile row are included as `incomplete`.
- Errors: 401 shared; 400 page or status; 403 above. No other filters.
- Example: `GET /api/v1/admin/riders?status=pending&page=1&size=25`.

### GET `/api/v1/admin/riders/{accountId}`

- Auth: compliance, as above.
- `accountId`: UUID.
- Success: 200 `RiderDetail`. Same identity and payout fields as the rider profile, plus `documents` as a map of slot to `/api/v1/admin/riders/{accountId}/documents/{slot}`, and photo `url` values under `/api/v1/admin/riders/{accountId}/photos/{photoId}` (`AdminRiderService.java:56-103`). If there is no profile row but `account.account_type` is `rider`, the response is an empty `incomplete` profile with the account phone (`RiderStore.java:354-370`).
- 404 `Rider was not found` when the id is not a rider account.
- Example: `GET /api/v1/admin/riders/00000000-0000-4000-8000-0000000000bb`.

### POST `/api/v1/admin/riders/{accountId}/review`

- Auth: compliance.
- Body JSON: `decision` string, `comment` string. Record `DecisionRequest` (`AdminRiderController.java:72`).
- `decision` must parse to `APPROVE` or `REJECT`, trim and case-insensitive (`Verification.java:7-19`). Null or unknown is 400 `Decision is required`.
- The profile row must already exist and the status must be `pending` or `rejected`. Otherwise 409 `The rider is not waiting for this decision`. This check runs before the decision parse (`AdminRiderService.java:114-120`). An `incomplete` rider, including one that appears in the list with no profile row, is 404 `Rider was not found` on review.
- Reject with a blank comment is 400 `A comment is required`. A comment longer than 2000 characters is 400 `Comment is too long` (`RiderRules.java:269-277`). Approve may omit the comment. A stored comment is trimmed; a blank comment is stored as null.
- Success: 200 `{accountId, verificationStatus, reviewComment, online}`. Approve sets `approved`. Reject sets `rejected`, stores the comment and reviewer id, and sets the database `online` flag false. Approve does not change `online` (`RiderStore.java:217-229`). Then the service publishes the push event (`AdminRiderService.java:131-135`). Push copy: title `You're approved` / `You can go on duty.`, or title `Rider profile needs changes` with the comment, falling back to `Update your profile and submit it again.` (`PushCopy.java:46-76`).
- No paging. A second approve of an `approved` rider is 409. A second reject of a `rejected` rider is allowed and overwrites the comment.
- Example request: `{"decision": "REJECT", "comment": "Upload a clearer licence"}`. Example success: `verificationStatus` `rejected`, `online` false.

### GET `/api/v1/admin/riders/{accountId}/documents/{slot}`

- Auth: compliance. Profile row required.
- `slot` as on the rider document route.
- Success: 200 bytes, stored content type, `Cache-Control: no-store`.
- 400 invalid slot. 404 missing rider, missing row, or missing object bytes (`Document was not found`).

### GET `/api/v1/admin/riders/{accountId}/photos/{photoId}`

- Auth: compliance. The photo must belong to that account.
- Success: 200 bytes, `no-store`.
- 404 `Photo was not found`, or `Document was not found` when the object is missing. 404 `Rider was not found` when the profile row is missing.

### POST `/api/v1/rider/location`

- Auth: shared session, then account type `RIDER` and not disabled. 403 `Rider access is required` (`RiderLocationService.java:36-38`). This check matches `RiderAccess` but does not call it.
- Body JSON numbers: `latitude` and `longitude` required. `accuracy`, `speed`, and `heading` optional. A missing optional field is null. A present non-number becomes `NaN`.
- 400 `Latitude and longitude are required`, `Latitude or longitude is not valid` (lat outside -90..90 or lng outside -180..180, or not finite), `Accuracy is not valid` (outside 0..1000), `Speed is not valid` (outside 0..60), `Heading is not valid` (outside 0..360) (`RiderLocationRules.java:23-38`).
- 409 `Go online before sending a location` when the rider is not in the memory online set (`RiderLocationService.java:39-41`). Database `online` alone is not enough, and approval is not checked here.
- 429 `Too many requests`, detail `Location was sent too recently`, when the previous stored fix is less than 2 seconds older (`RiderLocationRules.java:13-16`, `:42-46`; `MemoryRiderLocationIndex.java:14-24`). The clock is the server clock on the fix, not a client timestamp. The client does not send a timestamp.
- Success: 200 `{nextPingSeconds: 10}` (`RiderLocationRules.java:13`). The fix is kept in memory only. If the rider has an active order and some subscription is watching that order, the fix is handed to those subscriptions (`RiderLocationService.java:56-59`).
- No paging.
- Example request: `{"latitude": 12.97, "longitude": 77.59, "accuracy": 15}`. Example success: `{"nextPingSeconds": 10}`.

### GET `/api/v1/rider/work-rates`

- Auth: `RiderAccess`. 403 detail `A rider account is required` (`RiderWorkRatesService.java:29-32`). Different detail text from the profile routes.
- Success: 200 `{perOrderRupees, perKmRupees, dailyBonuses}`. Amounts are integers or null. Each bonus is `{orderCount, bonusRupees}`. Stages are ordered by `orderCount` (`RiderWorkRatesStore.java:34-42`).
- No paging. A missing rates row yields null amounts and whatever stages exist (`RiderWorkRatesStore.java:24-33`). V56 inserts the row.

### GET `/api/v1/admin/rider-work-rates`

- Auth: compliance. Same 200 body as the rider read (`RiderWorkRatesService.java:36-38`).

### PUT `/api/v1/admin/rider-work-rates`

- Auth: compliance.
- Body: the same `WorkRates` shape. Null body is 400 `Rates are required`.
- `perOrderRupees` and `perKmRupees`: omit or null to store null. Otherwise an integer from 0 through 100000. Outside that range: 400 `A rate must be a whole number of rupees from 0 to 100000`.
- `dailyBonuses`: null is 400 `Daily bonus stages are required`. An empty array is valid and deletes every stage. At most 20 stages. Each `orderCount` is an integer from 1 through 10000, unique. Each `bonusRupees` is an integer from 0 through 100000. Details match those sentences (`RiderWorkRates.java:79-105`). A null element inside the list fails the order-count check. Stages are saved sorted by order count. The previous stage rows are deleted and replaced in the service transaction (`RiderWorkRatesStore.java:45-68`).
- Success: 200, the saved rates.
- Example request: `{"perOrderRupees": 20, "perKmRupees": 4, "dailyBonuses": [{"orderCount": 5, "bonusRupees": 50}]}`.

### GET `/api/v1/rider/wallet`

- Auth: `Current.require` (401) and then `RiderAccess` (403 `Rider access is required`). The service also returns 401 if the actor is null (`RiderWalletService.java:121-127`). The controller never passes null.
- Success: 200 `{balance}` integer rupees. `ensure` inserts a zero balance if needed (`RiderWalletService.java:35-38`, `:105-108`). This GET writes.
- If the row is still missing after insert, `IllegalStateException` `Wallet could not be opened` becomes 500 `Unexpected error`.
- No paging.

### GET `/api/v1/rider/wallet/entries`

- Auth: same as the wallet read. Also inserts the wallet row if missing.
- Success: 200 `{entries: [{id, amount, kind, orderId, cashoutId, createdAt}]}`. `kind` is `earn` or `cashout`. `createdAt` is ISO-8601 instant. Earn rows have a positive amount and an `orderId`. Cash-out rows have a negative amount and a `cashoutId`. Order is `created_at DESC, id DESC`. There is no page, size, or date filter (`RiderWalletStore.java:55-65`).
- Example entry shape: `amount` 20, `kind` `earn`, `cashoutId` null.

### POST `/api/v1/rider/wallet/cashout`

- Auth: same as the wallet read.
- Body optional. Omitted, null, empty object, or no `amount` means the whole balance (`RiderWalletRules.java:27-37`). `amount` may be a JSON integral number or a string of digits, from 1 through the balance and at most `Integer.MAX_VALUE`.
- 400 `Save a confirmed bank account or UPI id before cashing out` when payout is missing, not accepted, or the destination fields are blank (`RiderWalletRules.java:11`, `:20-24`).
- 400 `Wallet balance is zero` when balance is under 1. 400 `Enter an amount in rupees` when the sent amount is missing as a number, below 1, or not a whole-rupee token. 400 `Amount is more than the wallet balance` (`RiderWalletRules.java:12-14`, `:39-45`).
- Success: 200 `{id, amount, balance, status, payoutKind, accountHolder, accountNumber, ifsc, upiId}`. `status` is always `requested`. Bank responses include holder, account number, and IFSC, and `upiId` null. UPI responses include `upiId` and null bank fields (`RiderWalletService.java:80-102`). The balance returned is the locked balance minus the amount. The database balance is reduced in the same transaction.
- No paging. A repeat call with an amount still within the new balance creates another cash-out. There is no idempotency key.
- Example request: `{"amount": 20}` against a balance of 35, with a saved bank payout. Example success: `amount` 20, `balance` 15, `status` `requested`, `payoutKind` `bank`.

### Job: `RiderIdleSweep`

- Not HTTP. No auth. Runs only on `local`, `prod`, and `identity-it`.
- Every 60 seconds, measured from the end of the previous run, first run 60 seconds after scheduling starts (`RiderIdleSweep.java:25`).
- Selects memory-online riders who are not on an active order and whose latest fix is missing or older than 180 seconds (`RiderLive.java:128-140`, `RiderLocationRules.java:54-56`). Removes them from the online set and the location index, then sets `rider_profile.online` false (`RiderIdleSweep.java:26-32`, `RiderStore.java:185-201`).
- Busy riders are left online even if they have stopped pinging. Riders who keep pinging are not idle, including a rider whose verification status later changed (see GAP-RIDERS-001).
- No success body. A database error from `markOffline` is not caught in this class. The memory drop has already happened.

### In-process: `RiderWalletService.creditEarn`

- Called by orders, not by HTTP. No principal check. Null rider, null order, or amount at or below zero returns without writing (`RiderWalletService.java:51-54`).
- Otherwise ensures the wallet, locks the row, inserts one `earn` ledger row, and adds the balance only if the insert wrote a row (`RiderWalletService.java:55-60`).

## 5. Business Rules and Validations

The same profile rules run once, in `RiderRules.prepare`. The controller does not repeat them. Document and photo bytes are checked before the database write. The database then repeats partner type, status, slot, payout kind, photo coordinate range, wallet non-negativity, and ledger shape as constraints (section 6). Those constraints match the Java checks that were found. The database does not repeat age, email shape, Aadhaar length, or the lock on editing identity numbers.

A profile field that is omitted is not validated. A field that is sent empty is validated and usually rejected as required. Referral is the exception: a sent blank referral is stored as null and is not an error (`RiderRules.java:522-531`).

`prepare` returns the first problem in a fixed order: locks, partner type, name, WhatsApp, email, Aadhaar, PAN, driving licence number, registration number, date of birth, emergency phone, referral, police consent, payout kind, bank or UPI fields, payout confirmation, then each document, then the photo list (`RiderRules.java:164-235`, `:414-445`). Confidence High.

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-RIDERS-001 | Profile, admin, location, rates, wallet, stores, live index, and the idle sweep exist only on profiles `local`, `prod`, and `identity-it` | constraint | Every `@Profile` in this module, for example `RiderProfileController.java:31` | Routes are not registered on other profiles |
| BR-RIDERS-002 | Those routes require an authenticated account. They are not on the permit-all list | authorization | `IdentityConfiguration.java:97-115`, `JwtFilter.java:38-80` | 401 `Sign in is required` or `Session was not accepted` |
| BR-RIDERS-003 | Rider profile, presence, documents, photos, rates, and wallet require account type `RIDER` and a principal that is not disabled. The filter already rejects disabled sessions | authorization | `RiderAccess.java:10-12`; location repeats it at `RiderLocationService.java:36-38` | 403. Profile detail is `Rider access is required`. Rates detail is `A rider account is required` |
| BR-RIDERS-004 | Admin rider and admin rates routes allow an admin, or a staff account with subtype compliance | authorization | `AdminRiderService.java:190-194`, `RiderWorkRatesService.java:81-84`, `Access.java:14-22` | 403 `Compliance review is not allowed` |
| BR-RIDERS-005 | The first profile read, save, or presence inserts an incomplete offline row. The first wallet read, ledger read, or cash-out inserts balance 0 | default | `RiderStore.java:86-96`; `RiderWalletStore.java:29-38` | No error. The GET writes |
| BR-RIDERS-006 | A sent partner type must be `DELIVERY_PARTNER` or `MEDMATE_EMPLOYEE` | validation | `RiderPartnerType.java:13-21`, `RiderRules.java:647-654` | 400 `Partner type is required` for both blank and unknown values |
| BR-RIDERS-007 | A sent name must be non-blank and at most 120 characters | validation | `RiderRules.java:23`, `:657-667` | 400 `Name is required` or `Name is too long` |
| BR-RIDERS-008 | A sent WhatsApp number must be a 10-digit Indian mobile starting 6-9, or the same number as `+91`. It is stored as `+91` plus those digits | validation | `RiderRules.java:670-679`; `PhoneNumbers.java:6-23` | 400 `WhatsApp number is required` or `WhatsApp number is not valid` |
| BR-RIDERS-009 | A sent email must be non-blank, at most 254 characters, and match one non-space local part, `@`, a domain, a dot, and a suffix | validation | `RiderRules.java:30`, `:683-694` | 400 `Email is required` or `Email is not valid` |
| BR-RIDERS-010 | A sent Aadhaar value, with spaces removed, must be 12 digits. There is no checksum | validation | `RiderRules.java:31`, `:697-708`, `:790-792` | 400 `Aadhaar number is required` or `Aadhaar number is not valid` |
| BR-RIDERS-011 | A sent PAN must match five letters, four digits, one letter, after upper-casing | validation | `RiderRules.java:32`, `:711-722` | 400 `PAN number is required` or `PAN number is not valid` |
| BR-RIDERS-012 | A sent driving licence number or registration number must match 5 to 30 characters from letters, digits, `/`, and `-` | validation | `RiderRules.java:33`, `:725-736` | 400 `<label> number is required` or `not valid` |
| BR-RIDERS-013 | A sent date of birth must be `YYYY-MM-DD` or `dd/MM/uuuu`, not after today, and at least 18 years before today | validation | `RiderRules.java:476-506` | 400 `Date of birth is required`, `Date of birth is not valid`, or `You must be 18 or older` |
| BR-RIDERS-014 | A sent emergency phone uses the same Indian-mobile rule as WhatsApp | validation | `RiderRules.java:509-519` | 400 `Emergency contact is required` or `Emergency contact is not valid` |
| BR-RIDERS-015 | Referral is optional. A non-blank value must be 4 to 16 letters or digits and is stored in upper case | validation | `RiderRules.java:34`, `:522-531`, `:612-616` | 400 `Referral code is not valid`. Blank is stored as null |
| BR-RIDERS-016 | Sent police consent and payout confirmation must be `true` or `false`. Completeness requires both true | validation | `RiderRules.java:535-556`, `:374-383` | 400 `<label> is not valid`. False does not 400; the profile stays incomplete |
| BR-RIDERS-017 | A sent payout kind must be `bank` or `upi`. Bank requires a holder (letter, then letters, space, `.`, or `'`, length 2 through 80), an account of 9 to 18 digits, and an IFSC of four letters, `0`, six alphanumeric characters. UPI must match a local part, `@`, and a letter-only handle. Choosing one kind clears the other destination | validation | `RiderRules.java:35-38`, `:402-411`, `:559-644` | 400 `Payout method is not valid`, `Account holder is required` or `not valid`, `Account number is not valid`, `IFSC is not valid`, `UPI ID is not valid` |
| BR-RIDERS-018 | Documents allow `image/jpeg`, `image/png`, and `application/pdf`, at most 5 MB. Photos allow jpeg and png, at most 2 MB, between 1 and 5 files, latitude -90..90, longitude -180..180. `image/jpg` is stored as `image/jpeg` | validation | `RiderRules.java:19-29`, `:280-288`, `:739-772` | 400 `File type is not allowed`, `File is too large`, `Photos must be between 1 and 5`, `Photo is required`, or `Photo location is not valid` |
| BR-RIDERS-019 | Photo file parts, latitude strings, and longitude strings must be equal in count | validation | `RiderRules.java:806-814`, `RiderProfileController.java:85-89` | 400 `Photos must include matching latitudes and longitudes` |
| BR-RIDERS-020 | A profile is complete only with name, email, date of birth, emergency phone, Aadhaar, PAN, police consent, payout accepted, a ready payout destination, every document slot, and 1 to 5 photos. Partner type, WhatsApp, licence numbers, and referral are not required | constraint | `RiderRules.java:367-400` | No error. `complete` is false and status does not move to pending |
| BR-RIDERS-021 | Status moves to `pending` from `incomplete` when the save is complete, or from `rejected` when the save is complete and `payoutAccepted` was sent. `pending` and `approved` are not changed by a later save. Resubmit clears the stored review comment and review time | state transition | `RiderProfileService.java:69-74`; `RiderStore.java:154-172` | 200 with the resulting status. The `markPending` update also requires the row to still be `incomplete` or `rejected` |
| BR-RIDERS-022 | After the status leaves `incomplete`, a filled Aadhaar, PAN, licence number, or registration number cannot be sent again. An existing document slot cannot be uploaded again. An existing photo set cannot be replaced | state transition | `RiderRules.java:335-364`. Test uses status `pending` (`RiderRulesTest.java:275-276`) | 409 with the "cannot be changed" details. Applies to `rejected` as well, because the check is "not incomplete" |
| BR-RIDERS-023 | Going online requires `approved`. Going offline is refused while the memory set says the rider has an active order. Going online during that order is allowed | state transition | `RiderRules.java:255-266`; `RiderProfileService.java:90-99` | 409 `Rider is not approved` or `Your ride is in progress` |
| BR-RIDERS-024 | A location ping requires the memory online set, finite coordinates, and optional accuracy, speed, and heading inside the ranges in section 4. Two fixes for the same rider closer than 2 seconds keep the older fix | validation | `RiderLocationService.java:35-55`; `RiderLocationRules.java:12-46` | 409, 400, or 429 as in section 4 |
| BR-RIDERS-025 | The ping is published only when `RiderLive` has an active order for that rider and a subscriber's order id matches | constraint | `RiderLocationService.java:56-59`; `InProcessLocationBus.java:23-46` | Success still returns `nextPingSeconds` 10. No subscriber means no publish |
| BR-RIDERS-026 | A fix at most 30 seconds old is fresh. A missing fix, or one older than 180 seconds, is idle. The sweep drops idle, online, not-busy riders and sets the database flag false | state transition | `RiderLocationRules.java:13-15`, `:49-56`; `RiderIdleSweep.java:25-32` | No HTTP response. Busy riders are not swept |
| BR-RIDERS-027 | Review allows `pending` or `rejected` only. Decision is approve or reject. Reject needs a comment. Comment max 2000. Reject forces the database online flag false and does not change the memory online set | state transition | `AdminRiderService.java:114-135`; `RiderStore.java:217-229` | 409, 400, or 200 as in section 4 |
| BR-RIDERS-028 | The admin list defaults to all statuses, page 1, size 25, max size 100, ordered by delivered-order count, then submission time, then account id. Rider accounts without a profile count as incomplete | default | `PageQuery.java:9-22`; `AdminRiderService.java:165-175`; `RiderStore.java:376-421` | 400 `Page is not valid` or `Status is not valid` |
| BR-RIDERS-029 | Per-order and per-km rates may be null or a whole number of rupees from 0 through 100000. The stage list is required, may be empty, holds at most 20 unique order counts from 1 through 10000, and each bonus is 0 through 100000. Save replaces all stages | validation | `RiderWorkRates.java:11-13`, `:33-105`; `RiderWorkRatesStore.java:45-68` | 400 with the rate or stage sentence. 200 on success |
| BR-RIDERS-030 | The bonus helper adds every stage whose order count the rider has reached, capped at `Integer.MAX_VALUE`. No production caller in this module or in orders credits that sum | calculation | `RiderWorkRates.java:41-52`. Call search found tests and the helper only | No failure. The value is not written to the wallet |
| BR-RIDERS-031 | An earn credit ignores null ids and non-positive amounts. Otherwise one earn row per rider and order is inserted under a row lock, and the balance moves only when that insert writes a row | calculation | `RiderWalletService.java:51-60`; `RiderWalletStore.java:48-53`, `:68-82`; unique index `V73__rider_wallet.sql:52-53` | Silent skip, or the balance increases once |
| BR-RIDERS-032 | Cash-out needs an accepted bank or UPI destination. A missing amount takes the whole balance. A sent amount is a whole rupee from 1 through the balance. The balance drops immediately. The cash-out status stored is `requested` | state transition | `RiderWalletRules.java:20-46`; `RiderWalletService.java:64-102`; `V73__rider_wallet.sql:19-20` | 400 with the wallet sentences, or 200 `requested` |
| BR-RIDERS-033 | Startup marks the live set ready only after approved-online riders and active orders are loaded. Health reads that flag from the app module | state transition | `RiderLive.java:35-37`, `:55-66`; `RiderLiveStartup.java:24-25`; `ActiveOrderStartup.java:27-32`; `RiderLiveHealth.java:20-24` | Health is down with detail `riderLive` / `loading` until both loads. Actuator hides details (section 7) |
| BR-RIDERS-034 | Document and photo responses send `Cache-Control: no-store`. Object keys are `app-uploads/medmate-server/riders/{accountId}/documents/{slot}` and `.../photos/{photoId}` | constraint | `RiderProfileController.java:143-145`; `AdminRiderController.java:56-58`; `RiderProfileService.java:124`, `:142` | Browsers are told not to store the bytes. Keys are predictable. Access is still checked before read |
| BR-RIDERS-035 | Profile validation stops at the first problem. Later invalid fields are not reported in that response | validation | `RiderRules.java:180-235` | One 400 detail |

BR-RIDERS-018 and the servlet limit both apply. A file over 6MB fails in the servlet before `RiderRules`. A document over 5MB and at most 6MB, or a photo over 2MB and at most 6MB, reaches `File is too large`. Confidence High on the two thresholds; the servlet error body was not executed.

BR-RIDERS-022 and BR-RIDERS-027 both touch `online` and review state. They do not match. See GAP-RIDERS-001 and GAP-RIDERS-002.

Orders applies a further rule this module does not: arrival is within 0.1 km, and a fix older than 30 seconds is too stale to arrive (`OrderRules.java:30`, `:84-90`; `RiderOrderService.java:347-370`). The error text there says 100 metres. That text is orders, not this module.

## 6. Data Used and Produced

### Reads

| Source | Fields used | When |
| --- | --- | --- |
| `account` | `id`, `phone`, `account_type` | Profile join, admin list, detail fallback |
| `rider_profile` | All columns in V53 plus V55 | Every profile and admin read |
| `rider_document`, `rider_photo` | Slot or id, file name, content type, object key, photo coordinates | Flags, admin links, downloads |
| `customer_order` | `rider_account_id`, `status` | Admin list count where status is `DELIVERED` |
| `rider_work_rates` | `per_order_rupees`, `per_km_rupees` | Rate reads. Orders also reads this on dispatch |
| `rider_daily_bonus_stage` | `order_count`, `bonus_rupees` | Rate reads |
| `rider_wallet`, `rider_wallet_entry` | Balance, ledger columns | Wallet reads. `lock` is `SELECT balance ... FOR UPDATE` |
| `DocumentStore` | Bytes and content type by object key | Downloads |
| `RiderLive` / location index | Online ids, active order, latest fix | Presence, location, idle sweep. Orders reads the same objects |
| `Clock` | `instant()` and `LocalDate.now(clock)` | Writes and age |

No cache annotation and no feature flag were found in this module.

### Writes

| Write | Condition |
| --- | --- |
| Insert `rider_profile` incomplete, online false | `ensure` on read, save, or presence |
| Update profile columns and `updated_at` | Every successful save, including a no-field multipart that still rewrites the current values |
| Insert or replace `rider_document` on `(account_id, slot)` | A non-empty file for that slot. The object key is overwritten in the document store. The previous object is not deleted first because the key is the same |
| Delete previous photo objects and rows, insert the new set | Save whose photo list is non-empty (`RiderProfileService.java:129-135`) |
| `verification_status` to `pending`, set `submitted_at`, clear review fields when the previous status was `rejected` | BR-RIDERS-021 |
| `online` true or false | Presence. Reject review forces false in the database only |
| Review status, comment, reviewer id, `reviewed_at` | Review update |
| Idle riders `online` false | Sweep |
| Rates upsert and replace stages | Admin put |
| Wallet row, earn row, balance add | `creditEarn` when the insert writes |
| Cash-out row, negative ledger row, balance subtract | Cash-out |

Nothing in this module deletes a profile. `account` deletion cascades to the profile, documents, photos, and wallet (`V53__rider_profile.sql:2`, `V73__rider_wallet.sql:2`). Object-store bytes are not deleted by that cascade. Not found in code: a hook that deletes those keys on account deletion.

### Tables and constraints

`rider_profile` (`V53__rider_profile.sql:1-25`, `V55__rider_onboarding.sql:1-14`): primary key `account_id` references `account`. Partner type null or `DELIVERY_PARTNER` / `MEDMATE_EMPLOYEE`. Status one of the four wire values. Payout kind null or `bank` / `upi`. Index `(verification_status, submitted_at DESC, account_id)`. The admin list does not order by that index; it orders by the delivered-order count.

`rider_document`: primary key `(account_id, slot)`, slot check matches the five enum wires.

`rider_photo`: primary key `id`, unique `(account_id, sort_order)`, latitude -90..90, longitude -180..180. Index `(account_id, sort_order)`.

`rider_work_rates`: one row, primary key boolean `id` which must be true. V56 inserted it. V70 dropped `daily_bonus_rupees`.

`rider_daily_bonus_stage`: primary key `order_count` at least 1. `bonus_rupees` from 0 through 100000.

`rider_wallet`: primary key `rider_id` references `account`. `balance >= 0`.

`rider_cashout`: amount greater than 0. Status check allows only `requested`. Kind `bank` or `upi`. Bank requires holder, account number, and IFSC, and a null UPI. UPI requires `upi_id` and null bank columns (`V73__rider_wallet.sql:19-33`).

`rider_wallet_entry`: amount not zero. Kind `earn` or `cashout`. Earn must be positive, with an order id and no cash-out id. Cash-out must be negative, with a cash-out id and no order id. Partial unique indexes: one earn per `(rider_id, order_id)`, one ledger row per cash-out. Index `(rider_id, created_at DESC, id DESC)`.

### Transactions and consistency

`save`, `presence`, and `review` are `@Transactional`. `RiderWorkRatesService.save` is `@Transactional`. Wallet `read`, `entries`, `cashout`, and `creditEarn` are `@Transactional`. `ApiProblem` extends `RuntimeException` (`ApiProblem.java:5`), so a thrown problem rolls the transaction back.

Profile save does not `SELECT ... FOR UPDATE`. Two overlapping saves can each pass the lock check against the same snapshot. Review and save can commit in either order.

Wallet `lock` is `FOR UPDATE` (`RiderWalletStore.java:48-52`). `addBalance` updates only when the new balance is at least zero, and throws `IllegalStateException` if the update count is not 1 (`RiderWalletStore.java:131-143`). That exception rolls back the cash-out insert. Earn insert uses `ON CONFLICT DO NOTHING` and adds balance only when `updated == 1` (`RiderWalletStore.java:68-82`). The partial unique index is what makes a second earn for the same order a no-op. Confidence High that the Java checks the update count. Confidence High that the SQL is written that way.

Location ping, the idle sweep, and `DocumentStore` calls are not part of a JDBC transaction. Photo replacement deletes object-store bytes before the database delete (`RiderProfileService.java:129-135`). See GAP-RIDERS-005.

The location index is not shared across processes. A second server has its own map. See GAP-RIDERS-007.

`RiderLive.sync` and `finishReconcile` reapply assignments that land while orders reloads the active map (`RiderLive.java:86-125`). Orders calls that about every 60 seconds (`OfferScheduler.java:68-75`).

### Events

Published: `PushNotice` for approval and rejection, inside the review transaction, consumed after commit by notifications.

Consumed: none. `LocationBus.publish` is a direct method call to in-process subscribers, not a broker.

### Sensitive data

Location fixes, document bytes, Aadhaar, PAN, date of birth, phone, email, emergency phone, bank account number, IFSC, and UPI id are all readable by the rider who owns them, and by admin or compliance staff on the detail and file routes. Cash-out responses repeat the destination. They are stored as plain `TEXT` or as document-store bytes with a content type and no encryption parameters in `S3DocumentStore.put` (`S3DocumentStore.java:28-36`). Photo coordinates are a place the rider stood. Wallet amounts are whole rupees, not paise (`RiderWalletRules.java:4`).

### Lineage

Rider multipart and presence go through `RiderRules` into `rider_profile` and the document store, then back out as the profile JSON or file bytes. Admin review writes status and emits a push. Location JSON becomes a `RiderFix` in memory, and sometimes a tracking payload built by orders. Admin rate JSON replaces `rider_work_rates` and `rider_daily_bonus_stage`. Orders reads those rates, stores `rider_earn_rupees` on the order, and on delivery calls `creditEarn`, which appends an `earn` row and increases `balance`. Cash-out reads the profile destination, inserts `rider_cashout` and a negative ledger row, and decreases `balance`.

## 7. Logging, Monitoring and Error Handling

This module has no logger. A search for `Logger`, `log.`, and `System.out` under `pharmacy_server_riders` found no matches. There is no audit log line for review, cash-out, presence, or document download. The reviewer's account id is stored on `rider_profile.reviewer_account_id` and is not returned on the detail or review JSON.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| none | no module log | this module | none | profile, location, wallet, review, sweep |
| warn | `Rejected request {requestId}` | `ApiExceptionHandler.java:27` | request id. The exception message is not in that warn string | an `IllegalArgumentException` escaping a rider route. This module does not throw that type itself |
| error | `Unhandled error {requestId}` plus stack | `ApiExceptionHandler.java:40` | request id and the exception | `IllegalStateException` from the wallet, or any other non-`ErrorResponse` |
| warn | `Push was not queued type={type}` | `PushDispatch.java:32`, notifications | push type, exception | the push executor rejects the review notice |
| warn | `Dispatch queue is full order={orderId}` | `OfferScheduler.java:90`, orders | order id | `dispatchExecutor` abort policy |

`ApiProblem` responses, including 400, 403, 404, 409, and 429 from this module, are not logged.

The process log pattern includes `requestId` from the MDC (`application.yml:25-26`). This module does not read or write that id. The problem body copies it from the request attribute (`ProblemResponses.java:32-38`).

Metrics: this module registers none. No Micrometer calls were found here. Orders records its own offer metrics when a wave notifies nobody; that is not a rider metric.

Health: `RiderLiveHealth` is outside this Maven module. It returns up when `live.ready()` and down with detail `riderLive` = `loading` otherwise (`RiderLiveHealth.java:20-24`). Actuator health `show-details` is `never` (`application.yml:35-38`), so that detail is not on the HTTP health body. Exposed management endpoints are `health` and `info` only (`application.yml:29-33`).

Error handling in this module is thrown `ApiProblem`, plus two `IllegalStateException` messages: `Wallet could not be opened` and `Wallet balance was not updated`. There is no retry. The idle sweep has no try/catch. `creditEarn` swallows a non-positive amount by returning. `InProcessLocationBus.publish` skips a rider with no subscribers. Photo and document store failures propagate and, when they are runtime exceptions inside `@Transactional`, roll back the JDBC work. Bytes already put or deleted in the object store stay as they are.

Sensitive data in logs: this module does not log field values. The 500 handler logs the exception stack. The wallet exception messages do not include amounts or account numbers. Whether a JDBC exception's stack includes bound parameter values was not verified. Confidence Low on driver behavior. Location coordinates are not logged by this module. They are sent to tracking subscribers by orders.

## 8. Security Considerations

Authentication is the identity bearer filter plus `authenticated()` on these paths. Authorization is the account-type and compliance checks in section 5. There is no method-level `@PreAuthorize`. An authenticated customer who calls a rider route gets 403 from the service, after the filter has accepted the token.

Admin access is broader than the word compliance. `Access.platform` returns true for every non-disabled `ADMIN`, for any module string (`Access.java:14-16`). A staff account needs the compliance subtype.

Downloads are limited to the caller's own files, or to a compliance caller naming the account. The SQL includes both account id and photo id or slot (`RiderStore.java:251-257`, `:304-314`). Object keys are predictable (BR-RIDERS-034). Knowing a key is not enough through these routes, because the handler loads the row first. Not found in code: a public URL or a presigned redirect on these routes. `S3DocumentStore` has a presigner (`S3DocumentStore.java:15`). These handlers call `documents.get` and return bytes, not a presigned URL.

`Cache-Control: no-store` is set on file responses. Profile and cash-out JSON, which contain Aadhaar, PAN, and payout destination, do not set that header.

Aadhaar, PAN, bank account, IFSC, and UPI are stored and returned in plaintext (GAP-RIDERS-004). Cash-out copies them onto `rider_cashout` as well.

SQL uses bound parameters, including the status list. `markOffline` concatenates `UUID.toString()` values and casts `string_to_array` to `uuid[]` (`RiderStore.java:189-199`). Those ids come from the memory set, not from the request body. UUID text is hex and hyphens, so this is not a request injection path. Confidence High.

File names are stripped of a path and stored. They are not written into `Content-Disposition` (`RiderProfileService.java:237-246`). Content type stored for a new upload is the normalized allow-list value. The download then parses the stored type (`RiderProfileController.java:144`). A row changed in the database to another type would be parsed as that type. Confidence High on the code path.

There is no rate limit on profile upload, review, or cash-out. Location allows one stored fix per rider per 2 seconds. Multipart size is capped at 6MB per file and 40MB per request by the process.

CSRF protection is off. The chain is stateless bearer, not a browser cookie session (`IdentityConfiguration.java:93-96`).

Rejecting a rider does not remove them from `RiderLive` (GAP-RIDERS-001). The location route does not re-check `approved`.

This module reads no secret. JWT verification and the document bucket are identity configuration. Values are not copied here.

`OpenSecurityConfig` permits every request, and it is active only when the profile is not `local`, `prod`, or `identity-it` (`OpenSecurityConfig.java:12-19`). Rider controllers are not registered on those other profiles (BR-RIDERS-001). The permit-all chain and these routes are not on together.

## 9. Testing and Quality

| Test | What it covers |
| --- | --- |
| `RiderRulesTest` | Partial save, a complete profile, missing insurance stays incomplete, locks on a `pending` profile, edits while `incomplete`, photo count 6 rejected, one photo allowed, presence and review-comment sentences, mismatched coordinate lists, age, UPI versus bank fields, bad IFSC, bad date, emergency phone as the first of several bad onboarding fields |
| `RiderWalletRulesTest` | Missing amount takes the balance, string digits, zero balance, over-balance, fractional text, destination required |
| `RiderWorkRatesTest` | Null amounts allowed, bounds, duplicate stages, and the bonus sum (5 orders pays the first stage, 10 pays both) |
| `RiderLocationRulesTest` | Bad coordinates and motion, the 2 second gap, nearby drops a fix 31 seconds old, the memory index keeps the previous fix |
| `RiderLiveTest` | Idle selection skips a busy rider, reconcile replays a sync, the bus does not deliver a fix for a different order |
| `RiderWalletControllerTest` | Standalone MockMvc, not `@WebMvcTest`. Guest 401, customer 403, balance and ledger JSON, `creditEarn` adds balance once, cash-out of a bank destination, missing payout and overdraw |

The wallet HTTP test builds `MockMvc` without the security filter (`RiderWalletControllerTest.java:45-47`). It proves the controller and service, not `JwtFilter`.

Not covered in this module: profile and admin HTTP, location HTTP, work-rate HTTP, `RiderStore` SQL, `RiderWalletStore` SQL against a database, `DocumentStore` failure during photo replace, the scheduled sweep method, review push publication, and a rejected rider who is still in `RiderLive`.

App-module tests `RiderIT` and `RiderLocationControllerTest` exist and were not read. They are listed under files not reviewed. They are not evidence in this document.

Code smells found in the source, not only the name: `RiderDocumentSlot.required()` always returns true and has no callers. `RiderLive.markOnlineReady` and `markOrdersReady` have no callers; startup uses `loadOnline` and `loadActive`, which set the same flags. `RiderRules.prepare(Current, Patch)` ignores the clock and uses `LocalDate.of(2026, 12, 4)` (`RiderRules.java:151-162`). Production save calls the three-argument method with `LocalDate.now(clock)` (`RiderProfileService.java:53`). The two-argument method is what `RiderRulesTest` calls, so the age test is against that fixed day. `RiderProfileService.view` and `AdminRiderService.detail` both assemble the same payout fields. No `TODO` or `FIXME` text was found.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-RIDERS-001 | security | Reject sets `rider_profile.online` false and does not call `RiderLive.goOffline` or remove the fix. The location route checks the memory online set and not the verification status. A rider who keeps pinging never becomes idle, so the sweep will not drop them. Orders dispatch skips riders who are not `live.online`, and it does not read verification status | `RiderStore.java:221-227`; `AdminRiderService.java:127-135`; `RiderLocationService.java:36-41`; `OfferDispatch.java:141-147` | High | A rider who was online can stay eligible for offers after rejection until the process restarts or they stop pinging for 180 seconds | Clear the memory online set and the fix in the same review that rejects, and reject location pings unless the profile is approved |
| GAP-RIDERS-002 | missing functionality | Once status is not `incomplete`, stored identity numbers, documents, and photos cannot be replaced. That includes `rejected`. The rejection push tells the rider to update the profile and submit again | `RiderRules.java:335-364`; `PushCopy.java:69-76` | High | A rejected rider cannot replace the file a reviewer refused. They can resubmit only the same documents, and only if the save is still complete and `payoutAccepted` is sent | Allow replacement while `rejected`, or stop asking the rider to update documents the lock forbids |
| GAP-RIDERS-003 | missing functionality | Cash-out decreases the balance and inserts status `requested`. The table check allows no other status. No class in this module, and no listener found on `rider_cashout`, pays the rider or puts the money back | `RiderWalletService.java:81-102`; `V73__rider_wallet.sql:19-20` | High | The rider's balance falls when they ask to cash out, even if nobody sends the money | Record a payout result, or do not debit until a payout exists. The product owner has to say which |
| GAP-RIDERS-004 | security | Aadhaar, PAN, date of birth, phone, email, bank account, IFSC, and UPI are plain columns and are returned on the profile, the admin detail, and the cash-out response. Document and photo bytes are stored with content type only | `V53__rider_profile.sql:7-10`; `V55__rider_onboarding.sql:1-10`; `RiderProfileService.java:183-215`; `RiderWalletService.java:93-102`; `S3DocumentStore.java:28-36` | High | A database read or a compliance token exposes identity and payout data. Cash-out repeats the account number to the client | Encrypt or tokenize identity and payout fields, and avoid returning the full account number on cash-out |
| GAP-RIDERS-005 | data integrity | Replacing photos deletes object-store bytes, then deletes rows, then puts new bytes. `DocumentStore` is not in the JDBC transaction. A failure after the delete leaves the database pointing at deleted keys if the transaction rolls back, or leaves new objects behind if the put succeeded and a later statement fails | `RiderProfileService.java:129-154` | High | A failed save can destroy the only copy of the rider's photos | Delete old objects only after the new rows commit, or write new keys first and delete the old ones after commit |
| GAP-RIDERS-006 | missing functionality | `RiderWorkRates.bonusRupees` sums reached stages. Nothing in production calls it. Orders credits `RiderPay.earnRupees` from per-order and per-km only, and ignores null rates as zero | `RiderWorkRates.java:41-52`; `RiderPay.java:10-16`; `OfferDispatch.java:193-196` | Medium | Daily bonus stages are stored and shown on the rates API, and they do not increase the wallet | Either credit the bonus from a defined day boundary, or stop presenting it as pay |
| GAP-RIDERS-007 | resilience | The only location index is the process-local map. No Redis or JDBC implementation exists. After a restart the fixes are gone. The next sweep treats a missing fix as idle and marks non-busy online riders offline. Busy riders stay online with no fix | `RiderLiveConfiguration.java:17-19`; `RiderLocationRules.java:54-56`; `LocationBus.java:5-7` | Medium | One restart drops live tracking and then flips idle riders offline about a minute later. Two servers do not see each other's fixes | Put the latest fix in a store all servers read, if more than one process runs |
| GAP-RIDERS-008 | data integrity | Cash-out has no idempotency key. A retried request with an amount still within the balance inserts another cash-out and debits again. Earn credits are once per order | `RiderWalletService.java:79-92`; contrast `RiderWalletStore.java:68-76` | Medium | A client retry withdraws twice | Require a client key unique per rider, or treat an identical open request as the same cash-out |
| GAP-RIDERS-009 | rule inconsistency | Review may approve a `rejected` profile without a new save and without `RiderRules` completeness. A `pending` rider can change unlocked fields, including setting payout confirmation to false, and remain `pending`, because save does not move that status. Review can then approve that row | `AdminRiderService.java:114-130`; `RiderProfileService.java:69-74`; `RiderRules.java:367-383` | Medium | An approved rider may be missing a payout acceptance that completeness required at submit time | Re-check completeness on approve, and do not approve `rejected` until the rider submits again |
| GAP-RIDERS-010 | logging | No log in this module. Review, cash-out, presence changes, and denied location pings produce no log line. `ApiProblem` is not logged by the shared handler. The reviewer id is a column, not a log | section 7; `ApiExceptionHandler.java:17-22` | Medium | A disputed cash-out or review cannot be reconstructed from logs | Log review decisions, cash-out ids, and presence changes without the identity numbers or coordinates |
| GAP-RIDERS-011 | performance | Ledger read has no limit. The admin list runs a full grouped count of delivered `customer_order` rows on every page | `RiderWalletStore.java:55-65`; `RiderStore.java:391-397` | Medium | A long-lived rider or a large order table makes these reads heavier than the page size suggests | Page the ledger. Count delivered orders in a stored total if the list stays sorted by it |
| GAP-RIDERS-012 | resilience | `dispatchExecutor` aborts when 64 tasks are queued. Orders logs and skips that wave. Location publish calls `onFix` on the request thread, and the tracking hub does JSON work there | `RiderLiveConfiguration.java:32-46`; `OfferScheduler.java:86-91`; `RiderLocationService.java:56-59`; `OrderTrackHub.java:125-131` | Medium | A full queue skips an offer wave until the next schedule. A slow subscriber holds the location request | Keep the abort log, and publish fixes off the request thread if subscribers can block |
| GAP-RIDERS-013 | data integrity | Profile save and review do not lock `rider_profile`. Wallet cash-out does lock its row | `RiderProfileService.java:48-74`; `AdminRiderService.java:110-130`; contrast `RiderWalletStore.java:48-52` | Medium | Overlapping save and review can commit in either order. Two saves can both pass the identity lock against one snapshot | `SELECT ... FOR UPDATE` the profile row at the start of save and review |
| GAP-RIDERS-014 | dead code | `RiderDocumentSlot.required()` always returns true and has no callers. `markOnlineReady` and `markOrdersReady` have no callers | `RiderDocumentSlot.java:16-18`; `RiderLive.java:68-74` | Low | Readers may think a slot can be optional, or that readiness is set by those methods | Delete them, or use them |
| GAP-RIDERS-015 | hardcoded | The two-argument `prepare` and a null `today` use 4 December 2026 as the age clock. Production save passes the injected clock's date | `RiderRules.java:151-162`; `RiderProfileService.java:53` | Low | Tests and any caller of the two-argument method age-check against that day | Pass the clock date from every caller and delete the fixed date |
| GAP-RIDERS-016 | naming | Partner type wire is `DELIVERY_PARTNER`. Status wire is lower case. An unknown partner type returns `Partner type is required`, not "not valid" | `RiderPartnerType.java:9-11`; `RiderVerificationStatus.java:11-13`; `RiderRules.java:647-654` | Low | Clients that lower-case every enum, or that branch on "not valid", mishandle partner type | One wire style, and a distinct message for an unknown value |
| GAP-RIDERS-017 | contract mismatch | The rates API returns null per-order and per-km when they were never set. Orders `RiderPay.earnRupees` treats null as zero | `RiderWorkRates.java:24-26`; `RiderPay.java:10-12` | Low | A rider can see null rates while an offer pays zero | Return zeros from the API, or keep null and show "not set" in the client. The pay path should match that choice |
| GAP-RIDERS-018 | naming | A missing photo row is `Photo was not found`. A photo row whose object is missing is `Document was not found` | `RiderProfileService.java:116-119`, `:226-228` | Low | Clients cannot tell a missing photo from a missing document | Use one detail for a missing object and keep the row message |
| GAP-RIDERS-019 | contract mismatch | The health contributor lives in `pharmacy_server_app`, package `riders`, not in this Maven module. Health details are hidden, so `loading` is not on the public health JSON | `RiderLiveHealth.java:1-24`; `application.yml:35-38` | Low | Operators see an aggregate down health without the rider reason unless they already know the indicator name | Move the class into this module, or document the indicator next to the app health config. Showing details is a separate product choice |
| GAP-RIDERS-020 | contract mismatch | The admin list and detail treat a rider account with no profile as `incomplete`. Review and the admin file routes require a profile row and return 404 | `AdminRiderService.java:56-60`, `:114`; `RiderStore.java:354-401` | Low | A row on the list cannot be reviewed until something has created the profile | Create the row on detail, or omit accounts with no profile from the list |

No critical gap was found. Routes are authenticated on the profiles where they exist, earn credits do not double-apply, and the wallet update refuses a negative balance.

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-RIDERS-001 | Who pays a cash-out that stays `requested`, and what should the balance do if that payment never happens? The code only records the request and debits the wallet. |
| OQ-RIDERS-002 | Should a rejected rider replace documents and photos? The lock forbids it. The push tells them to update the profile. |
| OQ-RIDERS-003 | Are daily bonus stages meant to be paid into the wallet, and for which calendar day? The sum exists and is not credited. |
| OQ-RIDERS-004 | Is one process-local location map enough in production? The bus comment mentions Redis. No Redis index is in the repo. |
| OQ-RIDERS-005 | Is it intentional that partner type, WhatsApp, the licence number, and the registration number are not required to reach `pending`, while the licence and registration files are required? |
| OQ-RIDERS-006 | Which team owns this module? No `CODEOWNERS` entry exists. |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Rider | An `account` whose type is `RIDER` |
| Profile | The `rider_profile` row: identity, payout, verification, online flag |
| Slot | One of the five document kinds |
| Partner type | `DELIVERY_PARTNER` or `MEDMATE_EMPLOYEE` |
| Verification status | `incomplete`, then `pending` after a complete save, then `approved` or `rejected` |
| Presence | The online flag, in the database and in `RiderLive` |
| Fix | The latest coordinates for one rider. Not a history |
| Fresh | Recorded no more than 30 seconds ago |
| Idle | No fix, or a fix older than 180 seconds, and not on an active order |
| Work rates | One global per-order amount, per-kilometre amount, and daily bonus stages |
| Earn | A positive ledger row tied to one order. One per rider and order |
| Cash-out | A request that debits the wallet and stores a payout destination. Status `requested` only |
| Compliance | The admin check: account type admin, or staff subtype compliance |
| Document store | Identity's blob store. S3 when a bucket is configured |

### Files reviewed

Module sources and tests, in full:

- `apps/pharmacy_server/pharmacy_server_riders/pom.xml`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/RiderAccess.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/RiderDocumentSlot.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/RiderPartnerType.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/RiderRules.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/RiderVerificationStatus.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/RiderWalletRules.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/RiderWorkRates.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/InProcessLocationBus.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/LocationBus.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/MemoryRiderLocationIndex.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/RiderFix.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/RiderIdleSweep.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/RiderLive.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/RiderLiveConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/RiderLiveStartup.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/RiderLocationIndex.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/RiderLocationRules.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/TrackSubscription.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/store/RiderStore.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/store/RiderWalletStore.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/store/RiderWorkRatesStore.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/AdminRiderController.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/AdminRiderService.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderLocationController.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderLocationService.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderProfileController.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderProfileService.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderViews.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderWalletController.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderWalletService.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderWalletViews.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderWorkRatesController.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderWorkRatesService.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/resources/db/migration/V53__rider_profile.sql`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/resources/db/migration/V55__rider_onboarding.sql`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/resources/db/migration/V56__rider_work_rates.sql`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/resources/db/migration/V70__rider_daily_bonus_stages.sql`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/resources/db/migration/V73__rider_wallet.sql`
- `apps/pharmacy_server/pharmacy_server_riders/src/test/java/in/medmate/pharmacy_server/riders/RiderRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/test/java/in/medmate/pharmacy_server/riders/RiderWalletRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/test/java/in/medmate/pharmacy_server/riders/RiderWorkRatesTest.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/test/java/in/medmate/pharmacy_server/riders/live/RiderLiveTest.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/test/java/in/medmate/pharmacy_server/riders/live/RiderLocationRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/test/java/in/medmate/pharmacy_server/riders/web/RiderWalletControllerTest.java`

Other files read for a cited behavior, not as a full module document:

- `apps/pharmacy_server/pom.xml` (version lines)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/riders/RiderLiveHealth.java` (full)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java` (full)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml` (datasource, multipart, problem details, logging, actuator, dispatch and tracking keys)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Verification.java` (decision parse and the following pharmacy methods through line 40)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/phone/PhoneNumbers.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/documents/DocumentStore.java` (method list)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/documents/S3DocumentStore.java` (put and the fields above it)
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/PageQuery.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/push/PushCopy.java` (rider approval and rejection)
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/PushDispatch.java`
- `apps/pharmacy_server/pharmacy_server_orders/pom.xml` (riders dependency)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/RiderPay.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/OrderRules.java` (arrival radius and haversine)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/TripMeasure.java` (haversine call)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OfferDispatch.java` (rank and earn)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RideOfferService.java` (candidate, ready, earn)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderService.java` (list visibility, parcel media, credit, arrival)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderTrackingService.java` (fresh fix and ETA)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/AssignmentSync.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/ActiveOrderStartup.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OfferScheduler.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/stream/OrderTrackHub.java` (watch and `onFix`)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/store/OrderStore.java` (`riderEarn` and `setRiderEarn`)

The reject update forces the database flag off. `AdminRiderService.review` does not update `RiderLive` after this statement (`AdminRiderService.java:127-135`).

```221:228:apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/store/RiderStore.java
UPDATE rider_profile
SET verification_status = :status,
    review_comment = :comment,
    reviewer_account_id = :reviewer,
    reviewed_at = :now,
    online = CASE WHEN :status = 'rejected' THEN FALSE ELSE online END,
    updated_at = :now
WHERE account_id = :account
```
