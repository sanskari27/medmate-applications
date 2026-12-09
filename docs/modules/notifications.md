# Module: Notifications

Evidence date: 2026-12-08. Behavior below is what the code does. Confidence is marked where the conclusion is not a direct read of one statement.

## 1. Overview

Customers and riders register the push token of a phone so Medmate can reach that device. Other parts of the server then ask for a message after an order change, a prescription or medicine-request decision, a rider review, a delivery offer, or a collected payment. A customer receives nothing unless that account has notifications turned on. A rider message goes to the tokens stored for that rider. If Firebase credentials are not configured, the process still runs and records that the push was not sent.

This is the Maven module `in.medmate:pharmacy_server_notifications` at `apps/pharmacy_server/pharmacy_server_notifications`. It runs inside the only server process, `pharmacy_server_app`. Java 21 and Spring Boot 3.5.6 (`apps/pharmacy_server/pom.xml:9-10`, `apps/pharmacy_server/pom.xml:52`). HTTP controllers are component-scanned. Persistence is JDBC through `JdbcClient`, not JPA. Schema is Flyway `V59__device_push_token.sql` in this module. Delivery uses `firebase-admin` 9.4.3 and an in-process Spring event, not a queue broker. Token checks live in the plain type `PushTokenRules`. The controller and the send beans exist only on profiles `local`, `prod`, and `identity-it`.

No `CODEOWNERS` file exists in the repo. `git log` for this module path shows author Sanskar, commits `1665821` and `2210e23`, both dated 2026-12-05. The latest subject is "Enhance pharmacy server functionality with new features and configurations". There is no team name in the repo.

Maturity: 12 main Java types (551 lines) and 3 test classes (185 lines), 736 Java lines in total, plus 13 lines of SQL. No `TODO`, `FIXME`, or `HACK`. No class named `*IT`. The route appendix in `docs/modules/_module-inventory.md` lists the same four handlers that `PushTokenController` declares; this read found no extra route and no missing appendix row.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound HTTP is the four push-token routes. Inbound send is not a direct call. A repo search for `PushSender` and `PushDispatch` under `apps/pharmacy_server` finds production use only inside this module: `PushDispatch.on` calls `PushSender.send` (`PushDispatch.java:27-30`). No other module names `PushSender`. Callers publish `PushNotice` with `ApplicationEventPublisher.publishEvent`. Confidence: High.

| Publisher | What it publishes | Evidence |
| --- | --- | --- |
| `OrderService.place` | Customer order notice when checkout status is `CONFIRMATION_PENDING`. `PRESCRIPTION_PENDING` produces an empty list in `PushCopy`, so no event is published. | `OrderService.java:77`, `OrderService.java:112`, `OrderRules.java:60-61`, `PushCopy.java:86-88` |
| `OrderService.settlePaid` | Customer notice after a successful online payment moves the order off `PAYMENT_PENDING`. | `OrderService.java:275-324` |
| `OrderService.cancel` | Customer notice for `CANCELLED`. | `OrderService.java:365-376` |
| `OrderService.settleCollection` | Rider notice `payment_collected` when a COD collection is marked paid and the order has a rider. Called from `acceptCashfree` and from `RiderOrderService.collect`. | `OrderService.java:249-264`, `OrderService.java:167`, `RiderOrderService.java:243-252` |
| `StaffOrderService.onlineOrderDecide` | Customer notice for pharmacy accept (`ASSIGNING_RIDER`) or reject (`CANCELLED`). If the pharmacy has no map pin, also `OfferCopy.stillLooking`. | `StaffOrderService.java:160-205` |
| `StaffOrderService.adminDecide` | Customer notice when an admin moves `PRESCRIPTION_PENDING` to `CONFIRMATION_PENDING` or cancels. | `StaffOrderService.java:135-139`, `StaffOrderService.java:276-299` |
| `RiderOrderService.claim`, `arrived`, `onTheWay`, `arrivedCustomer`, `deliver` | Customer notices for `RIDER_ASSIGNED`, `RIDER_ARRIVED_PHARMACY`, `RIDER_ON_THE_WAY`, `RIDER_ARRIVED_CUSTOMER`, and `DELIVERED`. Photograph, delivery-OTP confirm, and the collect method itself do not call `notifyOrder`. | `RiderOrderService.java:141-163`, `RiderOrderService.java:166-191`, `RiderOrderService.java:227-240`, `RiderOrderService.java:328-339` |
| `OfferDispatch.advance` | One rider notice per chosen rider, type `order_available`, with pay and distance data. Published after the offer `TransactionTemplate` returns. | `OfferDispatch.java:83-120`, `OfferDispatch.java:169-176` |
| `PrescriptionService.decide` | Customer `prescription` notice on approve or reject. | `PrescriptionService.java:196-237` |
| `MedicineRequestService.decide` | Customer `medicine_request` notice when the row update count is 1. | `MedicineRequestService.java:201-231` |
| `AdminRiderService.review` | Rider `rider_verification` notice on approve or reject. | `AdminRiderService.java:110-135` |

Those publisher methods that are annotated `@Transactional` publish inside the transaction. `PushDispatch` listens at `AFTER_COMMIT`. `OfferDispatch.advance` is not annotated `@Transactional`; it publishes after `TransactionTemplate.execute` returns. `settleCollection` has no annotation of its own; its callers `acceptCashfree` and `collect` are `@Transactional`.

Outbound, this module writes `device_push_token`, reads `customer_privacy` (owned by the customer module's `V44`) and `rider_profile` (owned by the riders module's `V53`), and calls Firebase Cloud Messaging when credentials are present. Maven dependencies are `pharmacy_server_shared` and `pharmacy_server_identity` only (`pom.xml:16-26`). There is no Maven dependency on customer, riders, or orders. The `account` row is referenced by foreign key. There is no cache, no Kafka, Rabbit, or JMS listener, and no scheduled job in this module.

Shared owns the notice value and the reusable wording. `PushNotice` is the event payload (`PushNotice.java:7-22`). `PushAudience` is `CUSTOMER`, `RIDER`, or `ONLINE_RIDERS` (`PushAudience.java:3-6`). `PushCopy` builds customer and rider wording and decides which order-status changes produce a notice (`PushCopy.java:8-131`). This module does not choose that wording. It decides whether a notice is delivered, to which stored tokens, and through which Firebase client. Orders builds two notices itself, outside `PushCopy`: `OfferCopy.stillLooking` (`OfferCopy.java:13-16`) and the `order_available` notice in `OfferDispatch` (`OfferDispatch.java:169-176`), whose extra map comes from `RiderPay.pushData` (`RiderPay.java:25-30`).

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Customer and rider apps | HTTP PUT and DELETE | Register or remove a device token | `PushTokenController.java:25-46` |
| Inbound | orders, prescriptions, riders | In-process `PushNotice` event | Ask for a push after their own transaction | call sites in the table above; `PushDispatch.java:27-30` |
| Outbound | shared | Java types | Notice, audience, and copy | `pom.xml:17-20`; `shared/push/` |
| Outbound | identity | Java types and servlet filters | Current account, account type, JWT and pharmacy gate, `Clock` | `pom.xml:22-25`; `Current.java:12-16`; `IdentityConfiguration.java:33-34` |
| Outbound | Postgres `device_push_token` | JDBC | Store tokens | `PushTokenStore.java:24-71`; `V59__device_push_token.sql:1-13` |
| Outbound | Postgres `customer_privacy` | JDBC read | Customer opt-in | `PushTokenStore.java:74-82`; `V44__customer_privacy.sql:1-4` |
| Outbound | Postgres `rider_profile` | JDBC read | Online approved riders for the fan-out audience | `PushTokenStore.java:85-92`; `V53__rider_profile.sql:11-12` |
| Outbound | Firebase Cloud Messaging | `firebase-admin` 9.4.3 | Deliver the push | `pom.xml:35-38`; `FirebaseFcmClient.java:73-74` |
| Host | `pharmacy_server_app` | Maven dependency and component scan | Runs the beans | `pharmacy_server_app/pom.xml:149` |

```mermaid
flowchart TD
  apps[Customer or rider app]
  apps -->|PUT or DELETE push-token| controller[PushTokenController]
  controller --> rules[PushTokenRules]
  controller --> service[PushTokenService]
  service --> store[PushTokenStore]
  store --> tokenTable[(device_push_token)]
  orders[orders]
  prescriptions[prescriptions]
  riders[riders]
  orders -->|publish PushNotice| dispatch[PushDispatch]
  prescriptions -->|publish PushNotice| dispatch
  riders -->|publish PushNotice| dispatch
  dispatch -->|after commit on push executor| sender[PushSender]
  sender --> store
  store --> privacy[(customer_privacy)]
  store --> riderTable[(rider_profile)]
  sender --> client[FcmClient]
  client -->|credentials JSON present| firebase[Firebase Cloud Messaging]
  client -->|credentials blank| logging[LoggingFcmClient]
```

## 3. What It Contains

```text
pharmacy_server_notifications/
  pom.xml
  src/main/java/in/medmate/pharmacy_server/notifications/
    FcmClient.java                 two send signatures
    FcmClients.java                blank credentials -> logging client, else Firebase
    FirebaseFcmClient.java         Firebase Admin send and stale-token errors
    LoggingFcmClient.java          log-only client when credentials are blank
    PushConfiguration.java         worker pool and FcmClient bean
    PushDispatch.java              after-commit listener
    PushSender.java                audience rules and per-token send
    PushTokenRules.java            token and platform checks
    StalePushToken.java            signals a token Firebase rejected
    store/PushTokenStore.java      JDBC for tokens, privacy, and online riders
    web/PushTokenController.java   four HTTP handlers
    web/PushTokenService.java      auth check, rules, store
  src/main/resources/db/migration/V59__device_push_token.sql
  src/test/java/.../PushSenderTest.java
  src/test/java/.../PushTokenRulesTest.java
  src/test/java/.../web/PushTokenControllerTest.java
```

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `PushTokenController` | Maps the four routes to save or delete. Profile `local`, `prod`, `identity-it`. | `PushTokenController.java:15-46` |
| `PushTokenService` | Requires a live account of the route's type, prepares the body, writes the store. | `PushTokenService.java:14-47` |
| `PushTokenRules` | Accepts or rejects token and platform without Spring. | `PushTokenRules.java:16-35` |
| `PushTokenStore` | Upsert, scoped delete, global delete, token list, privacy flag, online approved riders. | `PushTokenStore.java:16-93` |
| `PushDispatch` | After commit, queues `PushSender.send`. | `PushDispatch.java:13-33` |
| `PushSender` | Applies audience rules and calls `FcmClient` per token. | `PushSender.java:13-71` |
| `FcmClient` | Send with or without a data map and a high-priority flag. | `FcmClient.java:5-17` |
| `FcmClients` | Picks the implementation from the credentials string. | `FcmClients.java:7-11` |
| `FirebaseFcmClient` | Builds the Firebase message and maps two error codes to `StalePushToken`. | `FirebaseFcmClient.java:24-81` |
| `LoggingFcmClient` | Logs type, subject id, and title. Does not send. | `LoggingFcmClient.java:7-27` |
| `PushConfiguration` | Pool `push-`, core 1, max 2, queue 200, and the `FcmClient` bean. | `PushConfiguration.java:12-33` |
| `StalePushToken` | Runtime exception whose message is "Push token is no longer registered". | `StalePushToken.java:3-7` |

Configuration key: `medmate.fcm.credentials-json`, defaulting to empty, bound from environment variable `MEDMATE_FCM_CREDENTIALS_JSON`.

- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:53-54`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml:36-37`

`PushConfiguration` injects `${medmate.fcm.credentials-json:}` (`PushConfiguration.java:31-32`). `application-local.yml` and `application-identity-it.yml` do not set `medmate.fcm`, so they keep the `application.yml` binding. The value is not copied into this document. No feature-flag property was found in this module.

Scheduled jobs, broker consumers, and cache managers owned here: none. The only listener is `PushDispatch`.

Beans annotated `@Profile({"local", "prod", "identity-it"})`: controller, service, store, sender, dispatch, and configuration. On any other profile those beans are not created. The default profile also disables Flyway and excludes datasource auto-configuration (`application.yml:8-14`). `OpenSecurityConfig` permits every request only on profiles other than `local`, `prod`, and `identity-it` (`OpenSecurityConfig.java:12-20`), which is the opposite set from this controller.

## 4. Interfaces: Requests and Responses

Four HTTP routes. No fifth mapping was found. They share one body, one success status, and one error mapping. The route chooses the required account type.

Auth on `local`, `prod`, and `identity-it` (the only profiles where the routes exist):

- The identity filter chain requires authentication for these paths. They are not in the `permitAll` list (`IdentityConfiguration.java:97-115`).
- `Authorization: Bearer <access-token>` is how `JwtFilter` loads an account (`JwtFilter.java:38-80`).
- No bearer header: the filter does not set a principal (`JwtFilter.java:38-42`). The chain's entry point responds 401, title "Unauthorized", detail "Sign in is required" (`IdentityConfiguration.java:116-122`).
- Bearer that does not parse, on these paths: 401, detail "Session was not accepted" (`JwtFilter.java:44-53`).
- Disabled account with a bearer: 401, detail "Session was not accepted" (`JwtFilter.java:65-72`). The service would answer 403, and that line is not reached while this filter runs first.
- `PharmacyGateFilter` blocks an unapproved `PHARMACY` account with 403 "Pharmacy is not approved" (`PharmacyGateFilter.java:27-33`). `CUSTOMER` and `RIDER` are not that type, so the gate lets them through. These paths are not in the gate's allow list (`PharmacyGateFilter.java:36-63`).
- `Current.require` returns 401 "Sign in is required" when the principal is not an `AccountPrincipal` (`Current.java:12-16`).
- `PushTokenService.require` returns 403 "This action is not allowed." when the account is missing, disabled, or not the route's `AccountType` (`PushTokenService.java:44-47`).

No `PharmacyPermissions` key is checked in this module. No rate limit, idempotency header, pagination, sort, or filter was found. The version is the `/api/v1` path prefix. Optional header `X-Request-Id` is accepted by shared `RequestIds` (`RequestIds.java:8-18`) and copied onto error bodies.

### Shared request body

`Content-Type: application/json`. `@RequestBody JsonNode` is required (`PushTokenController.java:27`). A missing or unreadable body is an `ErrorResponse`; `ApiExceptionHandler` rethrows those (`ApiExceptionHandler.java:35-37`). This module does not define that response text.

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `token` | JSON string | required | After trim, length 20 through 4096 and no whitespace character. Non-text, missing, or a non-object body fails earlier with "Token is required". | none |
| `platform` | JSON string | required | Trimmed and upper-cased. Only `IOS` or `ANDROID`. | none |

Any other JSON field is ignored. `prepare` reads only `token` and `platform` (`PushTokenRules.java:16-34`).

Failure details from `PushTokenRules`, thrown as `ApiProblem` 400, title "Bad request" (`PushTokenService.java:50-51`):

| Detail | Condition |
| --- | --- |
| `Token is required` | Body is null or not a JSON object, or `token` is not a JSON string. |
| `Token is not valid` | Trimmed token is shorter than 20, longer than 4096, or contains whitespace. |
| `Platform is required` | `platform` is not a JSON string. |
| `Platform is not recognised` | Value is not `IOS` or `ANDROID` after trim and upper case. |

`ApiExceptionHandler` writes `ProblemDetail`: status, title, detail (the exception message), and property `requestId` (`ApiExceptionHandler.java:17-22`). `ProblemDetail.forStatusAndDetail` sets type `about:blank`. Filter failures use `ProblemResponses`, which writes JSON fields `type` (`about:blank`), `title`, `status`, `detail`, and `requestId` (`ProblemResponses.java:18-28`).

### PUT `/api/v1/customer/push-token`

- Method: `PushTokenController.saveCustomer` (`PushTokenController.java:25-28`).
- Auth: signed-in `AccountType.CUSTOMER`, not disabled. Any other account type that gets past the filters receives 403 from the service.
- Success: 204 No Content, empty body (`@ResponseStatus(HttpStatus.NO_CONTENT)`).
- Effect: insert, or on an existing token reassign `account_id`, `audience` (`CUSTOMER`), `platform`, and `updated_at` (`PushTokenStore.java:24-41`).
- Errors: 401 and 403 as above; 400 as in the shared table. No 404. A database failure is not caught here; the shared handler maps an unexpected exception to 500 "Unexpected error" and logs the request id (`ApiExceptionHandler.java:34-44`).

Example (token redacted):

```http
PUT /api/v1/customer/push-token
Authorization: Bearer <access-token>
Content-Type: application/json
X-Request-Id: 4f0c0c0a-0000-4000-8000-000000000001

{"token":"<device-registration-token>","platform":"android"}
```

Success is HTTP 204 and an empty body. `platform` is stored as `ANDROID`.

Example error body after a short token, as the handler builds it:

```json
{"type":"about:blank","title":"Bad request","status":400,"detail":"Token is not valid","requestId":"4f0c0c0a-0000-4000-8000-000000000001"}
```

### DELETE `/api/v1/customer/push-token`

- Method: `PushTokenController.deleteCustomer` (`PushTokenController.java:31-34`).
- Same auth, body, 204, and 400 rules as PUT.
- Effect: `DELETE` where `token`, `account_id`, and `audience` all match (`PushTokenStore.java:44-53`). `platform` is validated and then not used in the SQL. Zero deleted rows still return 204 because the update count is ignored (`PushTokenService.java:35-41`).

### PUT `/api/v1/rider/push-token`

- Method: `PushTokenController.saveRider` (`PushTokenController.java:37-40`).
- Auth: signed-in `AccountType.RIDER`, not disabled. A customer principal is 403 from `require` when the service runs. The controller test only sees that 403 because the mock service throws it (`PushTokenControllerTest.java:50-58`).
- Success and errors match customer PUT. Stored audience is `RIDER`.

### DELETE `/api/v1/rider/push-token`

- Method: `PushTokenController.deleteRider` (`PushTokenController.java:43-46`).
- Same as customer DELETE, with audience `RIDER`.

Bruno files for these four routes exist at `bruno/pharmacy-server/customer/register-push-token.bru`, `delete-push-token.bru`, `bruno/pharmacy-server/riders/register-push-token.bru`, and `delete-push-token.bru`. Each file sets `auth: none` and expects 401 detail "Sign in is required" when `accessToken` is absent, 403 detail "This action is not allowed." when the status is 403, and otherwise 204. The Bruno prose says delete is called on sign-out. No sign-out code in `pharmacy_server_identity` references a push token (search for `push-token`, `device_push_token`, and `PushNotice` in that module found no matches).

### In-process send

Public entry used by other modules: publish a `PushNotice`. Public method that performs the send: `PushSender.send(PushNotice)`. Production caller of `send`: `PushDispatch.on` only.

`PushNotice` fields (`PushNotice.java:7-22`):

| Field | Type | Notes |
| --- | --- | --- |
| `accountId` | `UUID`, nullable | Ignored for the fan-out audience. Required in practice for `CUSTOMER` and `RIDER`; null causes a return. |
| `audience` | `PushAudience` | `CUSTOMER`, `RIDER`, or anything else including `ONLINE_RIDERS` and null. |
| `title` | `String` | Notification title. |
| `body` | `String` | Notification body. |
| `type` | `String` | Copied into Firebase data key `type`. |
| `subjectId` | `String` | Copied into Firebase data key `id`. |
| `data` | `Map<String, String>` | Null becomes an empty immutable map. `Map.copyOf` rejects null keys and values at construction. |

`PushSender.send` return type is `void`. It does not throw for a null notice, a privacy opt-out, a missing account id, an empty token list, a stale token, or a per-token `RuntimeException`. Callers cannot observe success. There is no HTTP status for this path.

`FcmClient` (`FcmClient.java:7-17`):

- `send(token, title, body, type, subjectId)` delegates to the seven-argument form with an empty map and high priority false (`FirebaseFcmClient.java:44-46`, `LoggingFcmClient.java:13-15`).
- `send(..., data, highPriority)` is what `PushSender` uses when `type` is `order_available` or `data` is not empty. `highPriority` is true only when `type` is `order_available` (`PushSender.java:54-65`).

`FcmClients.create(String credentialsJson)` returns `LoggingFcmClient` when the string is null or blank, otherwise `new FirebaseFcmClient(credentialsJson)` (`FcmClients.java:7-11`).

Firebase message, when the real client runs (`FirebaseFcmClient.java:57-74`): notification title and body; data `type` and `id`; then every entry of `data` (a later `type` or `id` in that map would overwrite the first pair; `RiderPay.pushData` uses `distanceMeters`, `durationSeconds`, `earnRupees`, and `tripMeters`, which do not collide). High priority sets Android priority `HIGH` and APNS header `apns-priority` to `10`. No collapse key, sound, channel, image, or TTL is set in this module. No timeout is set in this module. No retry loop was found.

Notices this module will actually deliver if tokens and, for customers, the privacy flag allow it:

| `type` | Audience | Title the publisher sets | When |
| --- | --- | --- | --- |
| `order` | `CUSTOMER` | Order placed | `PushCopy.orderStatus` to `CONFIRMATION_PENDING` from null or `PAYMENT_PENDING` |
| `order` | `CUSTOMER` | Prescription verified | `orderStatus` to `CONFIRMATION_PENDING` from `PRESCRIPTION_PENDING` |
| `order` | `CUSTOMER` | Pharmacy accepted | next status `ASSIGNING_RIDER` |
| `order` | `CUSTOMER` | Rider assigned | `RIDER_ASSIGNED` |
| `order` | `CUSTOMER` | Rider at the pharmacy | `RIDER_ARRIVED_PHARMACY` |
| `order` | `CUSTOMER` | On the way | `RIDER_ON_THE_WAY` |
| `order` | `CUSTOMER` | Rider has arrived | `RIDER_ARRIVED_CUSTOMER` |
| `order` | `CUSTOMER` | Delivered | `DELIVERED` |
| `order` | `CUSTOMER` | Order cancelled | `CANCELLED`, except the prescription case below |
| `order` | `CUSTOMER` | Prescription not verified | `CANCELLED` from `PRESCRIPTION_PENDING` |
| `order` | `CUSTOMER` | Still finding a rider | `OfferCopy.stillLooking` when the pharmacy has no pin |
| `prescription` | `CUSTOMER` | Prescription verified / Prescription not verified | `PrescriptionService.decide` |
| `medicine_request` | `CUSTOMER` | Medicine is available / Medicine request update | `MedicineRequestService.decide` |
| `order_available` | `RIDER` | New delivery | `OfferDispatch`, high priority, with the four data keys above |
| `rider_verification` | `RIDER` | You're approved / Rider profile needs changes | `AdminRiderService.review`. Subject id is the rider account id. |
| `payment_collected` | `RIDER` | Payment received | `settleCollection` after a matching paid amount. Body includes the amount formatted with a rupee prefix when the amount is non-null. |

`PushCopy.orderStatus` returns an empty list when `next` is null, `PAYMENT_PENDING`, or `PRESCRIPTION_PENDING`, and when `CONFIRMATION_PENDING` is reached from any previous status other than null, `PAYMENT_PENDING`, or `PRESCRIPTION_PENDING` (`PushCopy.java:86-97`). No event is published in those cases. Wording of a non-blank reason or comment is trimmed and placed in the body; a null or blank reason uses the fallback sentence in `PushCopy.text` (`PushCopy.java:137-141`).

`ONLINE_RIDERS` is handled in `PushSender` and covered by `PushSenderTest`. No production `publishEvent` of `PushAudience.ONLINE_RIDERS` was found. Offer waves publish one `RIDER` notice per rider instead.

## 5. Business Rules and Validations

The same account-type rule is enforced only in `PushTokenService`, not in the JWT filter. The disabled-account rule is enforced in both `JwtFilter` (401) and `PushTokenService` (403). On the profiles where the controller exists, the filter runs first, so a disabled bearer gets 401. Customer opt-in is enforced only at send time, not when the token is saved.

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-NOTIFICATIONS-001 | A push-token request must carry an `AccountPrincipal`. These paths are not public. | authorization | `IdentityConfiguration.java:97-122`; `JwtFilter.java:38-53`; `Current.java:12-16` | 401 "Sign in is required", or 401 "Session was not accepted" for a bearer that does not parse. |
| BR-NOTIFICATIONS-002 | The account type must be `CUSTOMER` on the customer routes and `RIDER` on the rider routes, and the account must not be disabled. | authorization | `PushTokenService.java:44-47` | 403 title "Forbidden", detail "This action is not allowed." |
| BR-NOTIFICATIONS-003 | `token` must be a JSON string. After trim, length is 20 through 4096 and no character is whitespace. | validation | `PushTokenRules.java:16-25`, `PushTokenRules.java:37-43` | 400 "Token is required" or "Token is not valid". |
| BR-NOTIFICATIONS-004 | `platform` must be a JSON string. After trim and upper case it must be `IOS` or `ANDROID`. | validation | `PushTokenRules.java:27-33` | 400 "Platform is required" or "Platform is not recognised". |
| BR-NOTIFICATIONS-005 | A token is unique. Saving it again updates the account, audience, platform, and `updated_at`, and leaves the original row id in place. The previous account no longer owns that token. | constraint | `V59__device_push_token.sql:10`; `PushTokenStore.java:24-41` | HTTP 204. The previous owner's later delete does not match. |
| BR-NOTIFICATIONS-006 | Delete removes a row only when token, account id, and audience all match. The body must still pass platform validation. Platform is not part of the delete predicate. A valid body that matches nothing is still success. | constraint | `PushTokenService.java:35-41`; `PushTokenStore.java:44-53` | HTTP 204. |
| BR-NOTIFICATIONS-007 | A `CUSTOMER` notice is sent only when `customer_privacy.notifications` is true for that account. No row is treated as false. The column default is false. | authorization | `PushSender.java:31-36`; `PushTokenStore.java:74-82`; `V44__customer_privacy.sql:4` | Silent return. Token stays stored. No log. |
| BR-NOTIFICATIONS-008 | A `RIDER` notice is sent to every token stored for that account and audience. Online status, verification, and privacy are not checked. A null account id returns. | authorization | `PushSender.java:38-43` | Silent return, or one send per stored token. |
| BR-NOTIFICATIONS-009 | An audience that is neither `CUSTOMER` nor `RIDER` (including `ONLINE_RIDERS` and null) selects `rider_profile` rows with `online` true and `verification_status` `approved`, then sends each a `RIDER`-audience token list. | state transition | `PushSender.java:45-47`; `PushTokenStore.java:85-92` | One send per token, or nothing when the query is empty. |
| BR-NOTIFICATIONS-010 | A null notice is ignored. | default | `PushSender.java:27-30` | Silent return. |
| BR-NOTIFICATIONS-011 | `order_available`, or any notice whose data map is not empty, is sent with the data map. High priority is applied only when the type equals `order_available`. | calculation | `PushSender.java:54-65`; `FirebaseFcmClient.java:66-72` | Message shape changes. No error by itself. |
| BR-NOTIFICATIONS-012 | Firebase error `UNREGISTERED` or `INVALID_ARGUMENT` deletes that token with no account predicate. | state transition | `FirebaseFcmClient.java:75-78`; `PushSender.java:66-67`; `PushTokenStore.java:56-59` | Row removed. The HTTP caller already finished. Remaining tokens are still attempted only if `deleteToken` itself does not throw. |
| BR-NOTIFICATIONS-013 | Any other runtime failure for one token is logged and the loop moves to the next token. | error handling | `PushSender.java:68-70` | Warn log `Push failed type={} id={}`. No retry. |
| BR-NOTIFICATIONS-014 | A null or blank credentials string uses the logging client. A non-blank string constructs the Firebase client. Unreadable JSON throws `IllegalStateException` with message "FCM credentials could not be read" during bean creation. If a Firebase app named `medmate-fcm` already exists in the JVM, that app is reused and the new JSON is not applied. | default | `FcmClients.java:7-11`; `FirebaseFcmClient.java:24-40`, `FirebaseFcmClient.java:84-89` | Pushes are not delivered, or the `local` / `prod` / `identity-it` process fails to start. |
| BR-NOTIFICATIONS-015 | Send runs after the publisher transaction commits. If no transaction is active, `fallbackExecution = true` still runs the listener. Work is queued on a pool with core 1, max 2, queue 200, thread prefix `push-`. A rejected task is dropped. | constraint | `PushDispatch.java:27-33`; `PushConfiguration.java:18-27` | Warn "Push was not queued type={}" if `execute` throws. Warn "Push queue is full; the notice was dropped" if the pool rejects. The rejection handler does not throw, so the dispatch catch does not see a full queue. |
| BR-NOTIFICATIONS-016 | A disabled account with a bearer token is rejected in the filter before the service. An unapproved pharmacy account is rejected by the pharmacy gate. Customer and rider accounts are not blocked for pharmacy approval. | authorization | `JwtFilter.java:65-72`; `PharmacyGateFilter.java:27-33` | 401 "Session was not accepted", or 403 "Pharmacy is not approved". |
| BR-NOTIFICATIONS-017 | Order transitions whose next status is null, `PAYMENT_PENDING`, or `PRESCRIPTION_PENDING` produce no notice, so this module is not invoked. Moving to `CONFIRMATION_PENDING` from `PRESCRIPTION_PENDING` sends the prescription copy only. | state transition | `PushCopy.java:79-97` | No `publishEvent` from the `notifyOrder` loops. |
| BR-NOTIFICATIONS-018 | Each token is attempted once. This module sets no Firebase timeout and no retry. | default | `PushSender.java:52-70`; `FirebaseFcmClient.java:73-81` | One attempt per token. |

Registration does not read `customer_privacy`. A customer can store a token and still receive nothing until `notifications` is true. Confidence: High.

## 6. Data Used and Produced

Reads:

| Source | Fields used | When |
| --- | --- | --- |
| `device_push_token` | `token` where `account_id` and `audience` match | Every targeted send (`PushTokenStore.java:62-71`) |
| `customer_privacy` | `notifications` where `account_id` matches | Customer send only (`PushTokenStore.java:74-82`) |
| `rider_profile` | `account_id` where `online` is true and `verification_status` is `approved` | Fan-out audience only (`PushTokenStore.java:85-92`) |
| Env `MEDMATE_FCM_CREDENTIALS_JSON` | Whole string passed to Google credentials. Not stored in a table by this module. | Bean creation (`PushConfiguration.java:31-32`) |

Writes to `device_push_token`:

| Action | Condition | Columns |
| --- | --- | --- |
| Insert | New token | New UUID `id`, account id, audience, platform, token, `updated_at` from `Clock` |
| Update | Same token already stored (`ON CONFLICT (token)`) | `account_id`, `audience`, `platform`, `updated_at`. `id` is not changed. |
| Delete | Caller delete | Row whose token, account, and audience match |
| Delete | Stale Firebase token | Every row with that token |

`updated_at` is `clock.instant()` from the identity `Clock` bean, which is `Clock.systemUTC()` (`IdentityConfiguration.java:39-41`). No database trigger was found in `V59`.

Table `device_push_token` (`V59__device_push_token.sql:1-13`):

| Column | Type | Constraints |
| --- | --- | --- |
| `id` | `UUID` | Primary key |
| `account_id` | `UUID` | Not null, references `account(id)` on delete cascade |
| `audience` | `TEXT` | Not null, check `CUSTOMER` or `RIDER` |
| `platform` | `TEXT` | Not null, check `IOS` or `ANDROID` |
| `token` | `TEXT` | Not null, unique |
| `updated_at` | `TIMESTAMPTZ` | Not null |

Index `device_push_token_account` on `(account_id, audience)`. The unique constraint indexes `token`. There is no unique constraint on `(account_id, audience)` or `(account_id, platform)`, so one account can store many device tokens. Send loads all of them and does not order them (`PushTokenStore.java:62-71`).

`V59` is the only Flyway file in this module. A search for `device_push_token` under `apps/pharmacy_server` found this script and `PushTokenStore` only. No later migration alters the table. Not found in code: any other notifications migration.

`customer_privacy` (`V44__customer_privacy.sql:1-10`): primary key `account_id` referencing `account` on delete cascade; `notifications BOOLEAN NOT NULL DEFAULT FALSE`. This module reads that column and does not write the table.

`rider_profile` (`V53__rider_profile.sql:1-25`): this module reads `account_id`, `online`, and `verification_status`. It does not write the table. Allowed status values in that script include `approved`.

Transactions: `PushTokenService` and `PushTokenStore` have no `@Transactional`. Each JDBC call is its own statement. Save and the privacy check are not one transaction. Send does not lock the token row. A stale-token delete is a second statement after Firebase returns. Publisher transactions are described in section 2: the listener phase is `AFTER_COMMIT`, so a rollback of that publisher transaction does not run the listener. Confidence: High for the annotation; the Spring phase does not run the listener on rollback.

Events published by this module: none. Events consumed: `PushNotice`. No outbox table was found.

Sensitive data: the device token is a secret capability. It is stored in `device_push_token.token` and sent to Firebase as the registration target. The credentials JSON is held in memory for `GoogleCredentials.fromStream` (`FirebaseFcmClient.java:26-28`) and is not written to a column by this module. Customer account ids and rider account ids are stored and used as send targets. `payment_collected` body text includes the paid amount. Order-offer data includes distance, duration, and earn figures. No card number, national id, or password is read by this module.

Lineage: JSON `token` and `platform` → `PushTokenRules.prepare` → `device_push_token` → `PushSender` loads tokens → `FcmClient` sends title, body, type, subject id, and optional data. Customer send adds a read of `customer_privacy.notifications` before that load. Fan-out adds a read of `rider_profile` before that load.

## 7. Logging, Monitoring and Error Handling

Loggers are SLF4J `LoggerFactory.getLogger` on `PushSender`, `PushDispatch`, `LoggingFcmClient`, and `PushConfiguration`. The process pattern is level plus MDC `requestId` (`application.yml:25-27`). Profile `prod` switches the console to ECS JSON (`application-prod.yml:1-4`). This module does not set a logger name or level.

The push pool does not set a `TaskDecorator` (`PushConfiguration.java:18-27`). The async thread therefore does not copy the HTTP `requestId` MDC. Confidence: High that no decorator is configured. Medium that the worker MDC is empty, inferred from that absence.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| info | `Push not sent (FCM is off) type={} id={} title={}` | `LoggingFcmClient.java:26` | type, subject id, title | Credentials were blank and a send was attempted |
| warn | `Push failed type={} id={}` | `PushSender.java:69` | type, subject id, and the exception object | `RuntimeException` from `FcmClient` other than `StalePushToken` |
| warn | `Push was not queued type={}` | `PushDispatch.java:32` | type, and the exception object | `pushExecutor.execute` threw |
| warn | `Push queue is full; the notice was dropped` | `PushConfiguration.java:25` | none | Pool rejected the task |

Token check: none of those format strings include the device token, the credentials JSON, or the notification body. `LoggingFcmClient` logs the title. `PushSender` and `PushDispatch` pass the exception as the last logger argument, so whatever text the thrown exception carries is logged with the stack. This repo does not contain the Firebase client source, so this document does not claim whether that exception text contains a token. The application messages themselves do not.

Silent paths with no log: null notice, null account id, customer privacy false or missing, empty token list, successful send, stale-token delete, and a delete or save of a token on HTTP (HTTP uses the access log only if the process has one; this module does not log the request).

Audit log: not found in this module. No table of sent, skipped, or failed pushes.

Metrics and tracing: not found in this module. No Micrometer counter, no span, no actuator health for Firebase. `OfferDispatch` has its own offer metrics; those are in orders, not here. Correlation id exists on HTTP error bodies (`requestId`) and in the HTTP log pattern. It is not attached to the async push logs by this module.

Error handling:

- HTTP `ApiProblem` from this module becomes `ProblemDetail` (section 4).
- `StalePushToken` is caught and turned into `deleteToken`. It is not logged.
- Other per-token runtime failures are logged and skipped (BR-NOTIFICATIONS-013).
- `tokens()`, `customerNotifications()`, `onlineRiderIds()`, and `deleteToken()` sit outside that per-token catch (`PushSender.java:32-67`). A failure there leaves `send` and aborts the rest of the tokens for that notice. The executor runs the task with `execute`, not a method that returns the error to `PushDispatch`. No catch around `sender.send` was found inside the lambda (`PushDispatch.java:30`).
- A full queue is logged and dropped. No retry.
- Unreadable credentials fail startup with the cause chained (`FirebaseFcmClient.java:38-39`). The message does not include the JSON.
- Blank credentials do not fail startup and do not log at bean creation. The info line appears only when a notice is sent.

## 8. Security Considerations

Authentication is the identity JWT filter plus `anyRequest().authenticated()` on `local`, `prod`, and `identity-it`. CSRF is disabled and the session policy is stateless (`IdentityConfiguration.java:92-96`), which matches bearer tokens rather than a browser session cookie. `OpenSecurityConfig` does not apply on those profiles.

Authorization is the account type and the disabled flag (BR-NOTIFICATIONS-002, BR-NOTIFICATIONS-016). There is no pharmacy permission key and no check that a customer route's account owns anything beyond the principal's id. The store writes `actor.id()` from that principal, not an id in the body (`PushTokenService.java:32`, `PushTokenService.java:41`).

Customer delivery is gated by the privacy flag (BR-NOTIFICATIONS-007). Rider delivery is not (BR-NOTIFICATIONS-008). Saving a token does not require the privacy flag.

The token string is the only proof of the device. `ON CONFLICT (token)` moves it to the caller (BR-NOTIFICATIONS-005). Anyone who can call the route with a stolen token attaches that device to their account and detaches the previous account. No rate limit was found on the four routes.

SQL uses bound parameters (`:token`, `:account`, `:audience`, `:platform`, `:id`, `:now`). The token is not concatenated into SQL. Audience and platform values that reach the store have already been restricted to the check-constraint sets, except that send queries pass the literal strings `CUSTOMER` and `RIDER`.

Secrets: the credentials env var is the only secret this module reads. It is not logged by the format strings in section 7. Invalid JSON aborts startup. An empty value disables delivery without aborting startup (BR-NOTIFICATIONS-014). The named Firebase app is process-wide; a second construction in the same JVM keeps the first credentials.

Server sign-out does not delete tokens. A device keeps receiving pushes until a successful DELETE, a stale-token error, or account deletion (the foreign key cascades). The Bruno text that says delete is called on sign-out is client guidance, not a server action found in identity.

Filter error bodies from `ProblemResponses` do not include the bearer token. `ApiExceptionHandler` 500 detail is the fixed string "Unexpected error", not the exception message (`ApiExceptionHandler.java:41`).

## 9. Testing and Quality

| Test | What it covers | What it does not cover |
| --- | --- | --- |
| `PushTokenRulesTest` | `ios` and `android` become `IOS` and `ANDROID`. Short token, internal spaces, missing token, and platform `web`. | Length 20 and 4096 exactly, trim of surrounding spaces, missing platform, null body, non-object JSON, non-text token. |
| `PushSenderTest` | Blank and null credentials return `LoggingFcmClient`. Customer send is skipped when the privacy flag is false and calls the five-argument send when it is true. `StalePushToken` calls `deleteToken`. `ONLINE_RIDERS` uses the data send with high priority true and an empty map. | The `RIDER` branch, null notice, null account id, a non-stale exception, a data map from `RiderPay`, `FirebaseFcmClient`, and `PushDispatch`. |
| `PushTokenControllerTest` | Standalone `MockMvc` (not `@WebMvcTest`): customer PUT and DELETE return 204 and call the mock service; a mocked 403 on the rider PUT becomes HTTP 403 through `ApiExceptionHandler`. | Real `PushTokenService`, real rules, the security filters, and rider success. The test builds a principal with a synthetic phone and a first name; those values are not production data and are not repeated here. |

No JDBC test, no `*IT`, and no test that a Firebase `INVALID_ARGUMENT` deletes a token. `PushTokenService.require` has no direct test. The controller 403 test stubs the exception, so it does not show that a customer principal is rejected on the rider route by production code. Confidence: High.

Untested critical paths: the upsert and the scoped delete, the privacy SQL and the default when the row is missing, the online-rider query, startup with unreadable credentials versus blank credentials, queue rejection, after-commit dispatch, and the security chain on the four routes.

Code smells: `save` and `delete` repeat the same `require` and `prepare` block (`PushTokenService.java:26-41`). Both Firebase and logging clients duplicate the short `send` into the long one. No dead type was found; `ONLINE_RIDERS` is implemented and tested and has no production publisher (section 10). No `TODO` or `FIXME`. Functions are small. `PushTokenStore` is the only class that reaches into other modules' tables.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-NOTIFICATIONS-001 | data integrity | `INVALID_ARGUMENT` is treated like `UNREGISTERED`. The token is deleted for every account. The code does not separate a dead token from a message Firebase rejected as invalid. | `FirebaseFcmClient.java:75-78`; `PushSender.java:66-67`; `PushTokenStore.java:56-59` | High | One bad payload can remove a working device until the app registers again. Later notices to that device are not sent. | Delete on `UNREGISTERED` only, or inspect the Firebase error before deleting. |
| GAP-NOTIFICATIONS-002 | security | The registration token is a bearer secret. PUT reassigns it to the caller. No rate limit was found. | `PushTokenStore.java:29-33`; `PushTokenController.java:25-40` | Medium | A caller who has another device's token steals its pushes and the previous account stops receiving them. | Confirm this reassignment is the product rule. Limit repeated registration if the business wants that. |
| GAP-NOTIFICATIONS-003 | security | Sign-out in identity does not remove tokens. Delivery continues until DELETE, a stale error, or account cascade. | Identity search returned no push-token use; `V59__device_push_token.sql:3`; `PushTokenService.java:35-41` | Medium | A signed-out phone can still get order, prescription, and rider pushes. | Decide whether sign-out must delete that account's tokens on the server. |
| GAP-NOTIFICATIONS-004 | resilience | Empty credentials select the logging client and the process starts. There is no log at startup. Invalid JSON fails startup. | `FcmClients.java:7-11`; `FirebaseFcmClient.java:38-39`; `application.yml:53-54` | Medium | Production can run with pushes off and show that only when a notice is attempted. A malformed value takes down `local`, `prod`, and `identity-it`. | Fail `prod` startup when the variable is blank, or log once at bean creation which client was chosen. |
| GAP-NOTIFICATIONS-005 | resilience | One or two worker threads, queue 200, no timeout in this module, no retry. A full queue drops the notice without its type. A rejected task is not raised to `PushDispatch`. | `PushConfiguration.java:19-26`; `PushDispatch.java:27-33`; `FirebaseFcmClient.java:73-74` | Medium | A hung Firebase call holds the only core thread. Notices past 200 waiting tasks are discarded. The publisher still returns success. | Bound the Firebase call, log the dropped type, and define whether a drop should be visible. |
| GAP-NOTIFICATIONS-006 | error handling | Lookup and `deleteToken` are outside the per-token catch. One failure skips the remaining tokens. The async lambda does not catch that failure. | `PushSender.java:32-70`; `PushDispatch.java:30` | Medium | One database error, or a failed stale delete, drops the rest of that notice with no `Push failed` log from the catch that only wraps `fcm.send`. | Catch around each token, including the delete, and continue. |
| GAP-NOTIFICATIONS-007 | logging | Privacy skips, empty token lists, and successful sends are not logged. The worker does not copy `requestId`. No metric or audit of send outcomes. | `PushSender.java:27-47`; `PushConfiguration.java:18-27` | Medium | An opted-out customer and a missing token look the same as a delivered push. Async lines cannot be tied to the HTTP request that caused the business action. | Log a skip reason without the token, and copy the request id onto the worker. |
| GAP-NOTIFICATIONS-008 | performance | Sends are sequential on a pool whose core size is 1 and max size is 2. Every token of every notice waits on that pool. | `PushConfiguration.java:19-24`; `PushSender.java:52-65` | Medium | A burst of order notices and ride offers shares two threads and one queue of 200. | Keep the cap explicit and size it from the offer volume the business expects. |
| GAP-NOTIFICATIONS-009 | contract mismatch | DELETE requires a recognised platform and then ignores it. A missing platform returns 400 and leaves the token in place. | `PushTokenRules.java:27-33`; `PushTokenStore.java:44-53` | Low | Clients that send only the token cannot unregister. Clients that send a wrong but recognised platform still delete. | Match the SQL to the body, or stop requiring `platform` on DELETE. |
| GAP-NOTIFICATIONS-010 | dead code | `ONLINE_RIDERS` is implemented and unit-tested. No production publisher uses it. `platform` is stored and checked and is never read when sending. | `PushSender.java:45-47`; `PushAudience.java:6`; `PushSenderTest.java:53-58`; `PushTokenStore.java:62-66` | Low | The fan-out path can surprise a future caller. Platform cannot be used to pick an APNS-only or Android-only message. | Remove the unused audience or publish it from one place. Read platform only if a message must differ. |
| GAP-NOTIFICATIONS-011 | error handling | A null audience is not rejected. It uses the online-rider fan-out. | `PushSender.java:31-47` | Low | A publisher bug notifies every online approved rider. | Return when audience is null. |
| GAP-NOTIFICATIONS-012 | data integrity | This module reads `customer_privacy` and `rider_profile` by SQL. Those tables belong to other modules, and this pom does not depend on them. A column rename does not fail compilation. | `PushTokenStore.java:74-92`; `pom.xml:16-26` | Low | A customer or riders migration can break send only at runtime. | Call a method those modules own, or accept the SQL coupling in an ADR. |
| GAP-NOTIFICATIONS-013 | rule inconsistency | A disabled account is 401 in `JwtFilter` and 403 in `PushTokenService`. The filter wins on the profiles that register the controller. | `JwtFilter.java:65-72`; `PushTokenService.java:44-47` | Low | Tests that call the service without the filter see a different status from production. | Use one status if both checks stay. |
| GAP-NOTIFICATIONS-014 | rule inconsistency | `.cursor/rules/medmate-server-java.mdc` says not to add Flyway. This module ships `V59` and uses JDBC. The skill text has the same claim. The code is the behavior. | `V59__device_push_token.sql:1`; module `pom.xml:31-34` | Low | Readers of the rule will contradict the tree. | Update the rule so it matches the server that already runs Flyway. |

Validation is covered by BR-NOTIFICATIONS-003 and BR-NOTIFICATIONS-004 and by GAP-NOTIFICATIONS-009. Hardcoded limits (token length 20 and 4096, pool 1 / 2 / 200, Firebase app name `medmate-fcm`, APNS priority `10`) are the constants behind BR-NOTIFICATIONS-003, BR-NOTIFICATIONS-014, and BR-NOTIFICATIONS-015; they are not a separate defect beyond GAP-NOTIFICATIONS-005 and GAP-NOTIFICATIONS-008. Missing server-side unregister is GAP-NOTIFICATIONS-003. The route appendix matches the controller. No category above was empty of a look; where the look found no defect, the section states that.

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-NOTIFICATIONS-001 | Is customer push opt-in on purpose? `notifications` defaults to false, and a missing privacy row blocks every customer send even when a token is saved. Do the customer apps set that flag before they expect order and prescription pushes? |
| OQ-NOTIFICATIONS-002 | Must the server delete tokens on sign-out, or is a client DELETE the only supported unregister? |
| OQ-NOTIFICATIONS-003 | Should `INVALID_ARGUMENT` remove the device token, or only `UNREGISTERED`? |
| OQ-NOTIFICATIONS-004 | Is a blank `MEDMATE_FCM_CREDENTIALS_JSON` acceptable in any deployed environment, or should `prod` refuse to start? |
| OQ-NOTIFICATIONS-005 | May the same token move between accounts (shared phone, reinstall), and is there a cap on devices per account? The schema allows many tokens and one current owner. |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Device token | The FCM registration string stored in `device_push_token.token`. Not an access token. |
| Audience | `CUSTOMER` or `RIDER` on the row. `PushAudience.ONLINE_RIDERS` is a send mode, not a stored value. |
| Platform | `IOS` or `ANDROID`, stored and not used at send time. |
| Push notice | `PushNotice` event. Shared defines it. This module delivers it. |
| Push copy | `PushCopy` wording in shared. Orders also builds `stillLooking` and `order_available`. |
| Stale token | Firebase `UNREGISTERED` or `INVALID_ARGUMENT`, after which the row is deleted. |
| Privacy flag | `customer_privacy.notifications`. Customer send requires true. |
| Credentials JSON | Service-account JSON from `MEDMATE_FCM_CREDENTIALS_JSON`. Not reproduced here. |

### Files reviewed

Notifications module, all of `src/main` and `src/test`:

- `apps/pharmacy_server/pharmacy_server_notifications/pom.xml`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/FcmClient.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/FcmClients.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/FirebaseFcmClient.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/LoggingFcmClient.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/PushConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/PushDispatch.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/PushSender.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/PushTokenRules.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/StalePushToken.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/store/PushTokenStore.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/web/PushTokenController.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/web/PushTokenService.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/resources/db/migration/V59__device_push_token.sql`
- `apps/pharmacy_server/pharmacy_server_notifications/src/test/java/in/medmate/pharmacy_server/notifications/PushSenderTest.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/test/java/in/medmate/pharmacy_server/notifications/PushTokenRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/test/java/in/medmate/pharmacy_server/notifications/web/PushTokenControllerTest.java`

Related files read for callers, auth, copy, config, and schema:

- `apps/pharmacy_server/pom.xml` (parent version and Java level)
- `apps/pharmacy_server/pharmacy_server_app/pom.xml` (dependency on this module, line 149)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/push/PushNotice.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/push/PushAudience.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/push/PushCopy.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/AccountType.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_customer/src/main/resources/db/migration/V44__customer_privacy.sql`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/resources/db/migration/V53__rider_profile.sql`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/OfferCopy.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/RiderPay.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/OrderRules.java` (status constants and `initialStatus` only)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OfferDispatch.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderService.java` (publish sites and the methods that contain them)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderService.java` (publish sites and the methods that contain them)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderService.java` (publish sites and the methods that contain them)
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionService.java` (`decide`)
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestService.java` (`decide`)
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/AdminRiderService.java` (`review`)
- `bruno/pharmacy-server/customer/register-push-token.bru`
- `bruno/pharmacy-server/customer/delete-push-token.bru`
- `bruno/pharmacy-server/riders/register-push-token.bru`
- `bruno/pharmacy-server/riders/delete-push-token.bru`
- `docs/modules/_module-inventory.md` (notifications rows only, as the route checklist)
- `docs/modules/_analyst-brief.md` (document shape)

Quoted code in this document is the Firebase stale-token branch below (3 lines). Log messages in section 7 are single-line quotations of the format strings.

```java
if (code == MessagingErrorCode.UNREGISTERED || code == MessagingErrorCode.INVALID_ARGUMENT) {
    throw new StalePushToken();
}
```

`FirebaseFcmClient.java:77-79`.
