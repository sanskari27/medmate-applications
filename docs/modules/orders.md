# Module: Orders

Evidence date: 2026-12-08. Scope is `apps/pharmacy_server/pharmacy_server_orders` (Maven `in.medmate:pharmacy_server_orders`) plus the call sites that change its behavior. Persistence is JDBC (`JdbcClient`), not JPA. Confidence is High unless a row says otherwise.

## 1. Overview

A customer checks out a cart into one or more pharmacy orders. A prescription order waits for a platform reviewer. The pharmacy then accepts or rejects it. Acceptance writes an online bill, decrements stock, and starts a search for a delivery rider. The rider claims the order, photographs the parcel, collects cash if it is still due, and marks it delivered with a four-digit code. Card and UPI are taken by Cashfree. Cash on delivery is collected at the door, also through Cashfree, and does not change the order status.

The module is Spring Boot 3.5.6 on Java 21. Controllers delegate to services. Status, split, refund, OTP, handover, and offer-wave rules are plain types. Stores use `JdbcClient`. Rider search is an in-process scheduler, not Kafka. Live rider location and push sending stay in the riders and notifications modules. Google Routes is optional and falls back to straight-line distance. There is no in-memory order store in this module.

Module owner: Not found in code. No `CODEOWNERS` file.

Maturity: 46 main Java files, 17 Flyway scripts (`V46` through `V72`, with gaps where other modules own those version numbers), and 20 unit-test files in this module. No `TODO`, `FIXME`, or `HACK` in `src`. Full-process tests live in `pharmacy_server_app` (`OrderIT`, `OfferTrackingIT`, `OrderTrackExpiryIT`) and were not read line by line. Last commit touching this path: `1beb311` on 2026-12-08, "Add rider wallet functionality for managing earnings and cashouts". Confidence: High.

Beans in this module are registered only when the process profile is `local`, `prod`, or `identity-it` and `medmate.catalog.url` is set. On any other profile the order routes are absent. Confidence: High (`OrderController.java:14-15` and the same pair on the other controllers and services).

## 2. Where It Is Used (Consumers and Dependencies)

No other feature module imports `in.medmate.pharmacy_server.orders`. Callers are HTTP and WebSocket clients, Cashfree, and the scheduler inside this module. Notifications does not import this package. It listens for `PushNotice` events this module publishes.

Inbound:

- Customer, rider, pharmacy, and admin HTTP under the paths in section 4. Component scan is `MedmateServerApplication` (`apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`).
- `POST /webhooks/cashfree` and `GET /payments/cashfree/return` from Cashfree.
- WebSocket `/orders/track`.
- `OfferScheduler.poke` every 2 seconds, and `OfferDue` after a pharmacy accept commits.
- `ActiveOrderStartup` loads riders who are already carrying an order when the process starts.

Outbound:

- Cart checkout view and cart clear; Cashfree order, QR, read, and refund (`pharmacy_server_cart`).
- Customer address and wallet credit (`pharmacy_server_customer`).
- Pharmacy invoice settings and account rows (`pharmacy_server_identity`). Document bytes for the prescription file and the parcel photo use identity `DocumentStore`.
- Online invoice, which decrements stock (`pharmacy_server_billing` → stock).
- Rider location, presence, work rates, and wallet credit (`pharmacy_server_riders`).
- `PushNotice` after commit (`pharmacy_server_notifications` `PushDispatch`).
- Google Routes `computeRouteMatrix` when `medmate.maps.api-key` is non-blank.
- Postgres tables this module owns, plus direct SQL into `account`, `pharmacy`, `customer_delivery_address`, `prescription_upload`, and `bill`.

`pharmacy_server_catalog` is a Maven dependency (`pom.xml:33-37`). No type under `in.medmate.pharmacy_server.catalog` is referenced. The catalog JDBC URL is only the bean gate above. Confidence: High.

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Customer, rider, pharmacy, admin apps | HTTP | Checkout, desks, delivery steps | Controllers in `orders/web` |
| Inbound | Customer app | WebSocket `/orders/track` | Live rider fix | `OrderTrackConfiguration.java:14-16` |
| Inbound | Cashfree | HTTP webhook and browser return | Settle or fail a payment | `CashfreeWebhookController.java:21-27`, `CashfreeReturnController.java:29-41` |
| Inbound | This process | `@Scheduled` fixed delay 2000 ms, initial delay 2000 ms | Rider dispatch, not the offers module | `OfferScheduler.java:64-83` |
| Outbound | cart | Function `CartService.checkoutView`, `CartStore.clear`, `CashfreePayments` | Price the cart, clear it, open and refund Cashfree | `OrderService.java:79-158`, `OrderService.java:386-402` |
| Outbound | customer | Function `AddressStore`, `WalletService` | Selected address; 15 order credits and a referral credit | `OrderService.java:86-116`, `WalletService.java:97-125`, `WalletRules.java:12-13` |
| Outbound | billing | Function `OnlineInvoiceService.create` | Bill and stock decrement when the pharmacy accepts | `StaffOrderService.java:212-259` |
| Outbound | riders | Function `RiderLive`, `RiderLocationIndex`, `RiderWorkRatesStore`, `RiderWalletService`, `LocationBus` | Who is free, how far, what they earn, map stream | `OfferDispatch.java:123-178`, `RideOfferService.java:79-87`, `OrderTrackHub.java:50-57` |
| Outbound | notifications | Spring event `PushNotice` after commit | Customer status copy and rider offer copy | `OrderService.java:957-960`, `PushDispatch.java:27-28` |
| Outbound | identity | `DocumentStore`, `PharmacyStore`, `AccessTokens` | Files, pharmacy name, WebSocket token | `RiderOrderService.java:213-215`, `OrderTrackHandler.java:117-135` |
| Outbound | Google Routes | HTTPS, 1 second timeout | Driving distance; empty result falls back to haversine | `HttpRoadMatrix.java:18-57`, `TripMeasure.java:15-25` |
| Outbound | Postgres | JDBC | Orders, offers, photos, handover | `OrderStore.java:24-29` |
| Outbound | `prescription_upload`, `bill`, `account`, `pharmacy`, `customer_delivery_address` | JDBC into other modules' tables | File key, linked bills, phone, pin | `OrderStore.java:529-544`, `775-789`, `858-864` |

```mermaid
flowchart LR
  apps[Customer rider pharmacy admin apps] -->|HTTP| orders[orders module]
  apps -->|WebSocket /orders/track| orders
  cashfree[Cashfree] -->|webhook and return URL| orders
  orders -->|order session QR refund| cashfree
  orders --> cart[cart]
  orders --> customer[customer wallet and address]
  orders --> billing[billing online invoice]
  billing --> stock[stock decrement]
  orders --> riders[riders live location and wallet]
  orders -->|PushNotice| notifications[notifications]
  orders --> docs[identity document store]
  orders --> pg[(Postgres)]
  orders -->|optional| maps[Google Routes]
```

## 3. What It Contains

Package `in.medmate.pharmacy_server.orders`. No `package-info.java`.

| Path | Purpose |
| --- | --- |
| `OrderRules.java` | Status names, one-step flow, cancel set, arrival radius, decision JSON, ETA minutes |
| `AdminOrderRules.java` | Admin list filters and sorts |
| `OrderSplitRules.java` | Split one checkout across pharmacies |
| `OrderRefundRules.java` | Prepaid refund minus platform fee; stable refund id |
| `RideOfferRules.java` | Nearest offer inside a radius; 300 second denial hold |
| `OfferWaveRules.java` | Next search wave after a notify pass |
| `OfferCopy.java` | "Still looking" customer push |
| `OfferDue.java` | Event so dispatch runs after commit |
| `OrderAssignmentChanged.java` | Event so rider-live state updates after commit |
| `RiderPay.java` | Rupees from per-order and per-km rates |
| `TripMeasure.java` | Road leg, else haversine |
| `CodCollection.java` | Doorstep cash still due |
| `DeliveryOtp.java` | Four-digit code |
| `DeliveryHandover.java` | Who received the parcel |
| `ClaimFailure.java` | Maps the one-active-rider unique index to a conflict |
| `cashfree/CashfreeNotices.java` | Verify webhook signature and classify paid or failed |
| `maps/RoadMatrix.java`, `HttpRoadMatrix.java`, `RoadMatrixConfiguration.java` | Google matrix client |
| `store/OrderStore.java` | `customer_order` and children |
| `store/OrderOfferStore.java` | Dispatch waves |
| `store/RiderRideOfferStore.java` | One open offer per rider |
| `stream/OrderTrackConfiguration.java`, `OrderTrackHandler.java`, `OrderTrackHub.java`, `FixQueue.java` | WebSocket tracking |
| `web/OrderController.java`, `OrderService.java`, `OrderViews.java` | Customer checkout and orders |
| `web/RiderOrderController.java`, `RiderOrderService.java` | Rider delivery steps |
| `web/RideOfferController.java`, `RideOfferService.java`, `RideOfferViews.java` | Poll, approve, deny |
| `web/StaffOrderController.java`, `StaffOrderService.java`, `AdminOrderViews.java` | Admin and pharmacy desks |
| `web/CashfreeWebhookController.java`, `CashfreeReturnController.java` | Cashfree HTTP |
| `web/OfferScheduler.java`, `OfferDispatch.java`, `DispatchSettings.java`, `OfferMetrics.java` | Rider search |
| `web/OrderTrackingService.java` | Tracking snapshot and ETA cache |
| `web/AssignmentSync.java`, `ActiveOrderStartup.java` | Keep rider-live state aligned with the database |
| `src/main/resources/db/migration/V46`–`V72` | Schema. Version numbers missing from this folder belong to other modules |

No memory store class exists next to `OrderStore`, `OrderOfferStore`, or `RiderRideOfferStore`. All three are `@Profile({"local", "prod", "identity-it"})` JDBC repositories.

### Configuration

Read from the environment. Secret values are not copied here.

| Key | Default in code or YAML | Used for |
| --- | --- | --- |
| `medmate.catalog.url` | Set in `application-local.yml`, `application-prod.yml`, and `application-identity-it.yml`. Absent from the default `application.yml` | Bean gate. Not a catalog API call |
| `medmate.dispatch.radius-km` | YAML `8`; code fallback `8.0` | Near wave and rider list |
| `medmate.dispatch.offer-limit` | `8` | Riders notified per wave |
| `medmate.dispatch.offer-window-seconds` | `45` | Offer expiry and gap before a wide retry |
| `medmate.dispatch.widen-radius-km` | `15` | Wide and retry waves |
| `medmate.dispatch.poll-seconds` | `10` | `pollAfterSeconds` and the retry wait |
| `medmate.tracking.heartbeat-seconds` | `25` | WebSocket heartbeat |
| `medmate.maps.api-key` | `${MEDMATE_MAPS_API_KEY:}` empty | Google Routes. Blank skips the call |
| `medmate.cashfree.app-id` | `${CASHFREE_APP_ID:}` | Cashfree app id. A value that starts with `TEST` selects the sandbox host. The value is not copied |
| `medmate.cashfree.secret` | `${CASHFREE_SECRET:}` | Webhook HMAC and Cashfree API. Not copied |
| `medmate.cashfree.notify-url` | `${CASHFREE_NOTIFY_URL:https://pharmacy-server.medmate.in/webhooks/cashfree}` | Sent to Cashfree as `notify_url` |
| `medmate.cashfree.return-url` | `${CASHFREE_RETURN_URL:https://pharmacy-server.medmate.in/payments/cashfree/return?order_id={order_id}}` | Browser return. `{order_id}` is Cashfree's placeholder |

`DispatchSettings.java:17-22`. `OrderTrackHub.java:42`. `RoadMatrixConfiguration.java:14`. `application.yml:55-69`. `CashfreeOptions.java:5-32`.

Cart fee amounts (`medmate.cart.fees.*`) are applied in the cart module. This module stores the totals the cart returns.

`identity-it` sets `medmate.cashfree.app-id` and `medmate.cashfree.secret` to empty strings (`application-identity-it.yml:26-28`), which leaves Cashfree unconfigured (`CashfreeOptions.configured`).

### Jobs and listeners

| Name | Trigger | What it does |
| --- | --- | --- |
| `OfferScheduler.poke` | `fixedDelay = 2000`, `initialDelay = 2000` | Drops denials older than 300 seconds. Every 60 seconds reloads active rider assignments into `RiderLive`. Reopens exhausted searches. Submits up to 50 due offers |
| `OfferScheduler.on` | `OfferDue` after commit (`fallbackExecution = true`) | Submits that order to `OfferDispatch` |
| `AssignmentSync.on` | `OrderAssignmentChanged` after commit. No fallback | Updates `RiderLive` and the WebSocket hub |
| `ActiveOrderStartup` | `ApplicationRunner`, `@Order(1)` | Loads active rider-to-order rows at startup |
| `OrderTrackHandler` | WebSocket `/orders/track`, allowed origins `*` | Auth message, then subscribe |

`@EnableScheduling` is on riders `RiderLiveConfiguration`, not in this module (`RiderLiveConfiguration.java:14`). The dispatch pool is `dispatchExecutor`: 2–4 threads, queue 64, abort when full (`RiderLiveConfiguration.java:33-46`).

## 4. Interfaces

Shared facts for every HTTP handler below.

**When the beans exist.** Profile `local`, `prod`, or `identity-it`, and `medmate.catalog.url` set. Otherwise these routes are not registered.

**Security chain on those profiles.** `IdentityConfiguration.securityFilterChain` (`IdentityConfiguration.java:33-34` and `90-127`). CSRF is off. Sessions are stateless. `permitAll` includes `/webhooks/cashfree`, `/payments/cashfree/return`, `/orders/track`, actuator, auth, and a few public catalog paths. Every other request must be authenticated. Missing authentication is HTTP 401 ProblemDetail title `Unauthorized`, detail `Sign in is required`. `JwtFilter` (`JwtFilter.java:38-42`) does not require a bearer header: a request with no `Authorization` continues as anonymous, and the controller then calls `Current.require`, which throws the same 401 (`Current.java:12-16`). A bearer that does not parse is 401 `Session was not accepted`, except on a few `/auth/*` posts. `PharmacyGateFilter` blocks an unapproved pharmacy account except on an allow-list that does not include order routes (`PharmacyGateFilter.java:27-33`).

**Other profiles.** `OpenSecurityConfig` permits every request and the order beans are not created. Those profiles are not a way to call this module.

**Error body.** `ApiExceptionHandler` returns `ProblemDetail`: `title`, `status`, `detail`, and `requestId` (`ApiExceptionHandler.java:17-22`). Handlers in this module throw `ApiProblem`. There is no second error JSON shape. Uncaught exceptions become 500 `Unexpected error` (`ApiExceptionHandler.java:35-41`).

**Money strings** in JSON are decimal strings with two fraction digits (`OrderService.java:932-936`).

**Order JSON** (`OrderViews.Order`, `OrderViews.java:58-94`): `id`, `status`, `statusNote`, `riderAccountId`, `paymentMethod`, `deliveryType`, `couponCode`, `prescriptionUploadId`, `prescriptionFileName`, `prescriptionContentType`, `lines[]` (`pharmacyId`, `productId`, `name`, `image`, `qty`, `unitPrice`, `lineTotal`, `requiresPrescription`), `pharmacies[]` (`pharmacyId`, `name`, `distanceKm`, `drugLicenceNo`, `pharmacistName`, merchandise, delivery, discount, payable, `phone`, `address`, `city`, `latitude`, `longitude`), `address` (label, lines, landmark, city, pincode, coordinates, receiver name and phone), `deliveryInstructions`, `eta` (`distanceKm`, `minutesLow`, `minutesHigh`), `reward` (`earned`, `walletBalance`), `customer` (`accountId`, `phone`, `displayName`), currency and fee fields through `payable`, `createdAt`, `updatedAt`, `events[]` (`status`, `occurredAt`), `payment` (`provider`, `status`, `environment`, `orderId`, `sessionId`) or null, `checkoutOrderIds` omitted when empty, `deliveryOtp` omitted when null, `handedTo`, `handedToName`, `rider` (`phone`, `displayName`).

Rider and pharmacy responses call `withoutDeliveryOtp`, so `deliveryOtp` is absent. The customer response includes it. Admin order detail strips `payment.sessionId` and still includes `deliveryOtp`. Admin prescription detail includes both.

`payment.sessionId` is set only while status is `PAYMENT_PENDING` (`OrderService.java:830-839`). `payment` is null when there is no Cashfree id (typical COD checkout).

No rate limit and no `Idempotency-Key` header were found on these routes. Versioning is the `/api/v1` prefix, except the Cashfree and WebSocket paths.

### 4.1 `POST /api/v1/customer/cart/checkout`

Auth: signed-in customer (`CustomerAccess`: account type `CUSTOMER`, not disabled). Other types get 403 `This action is not allowed.`

Request: no body, no query. The priced cart is loaded for the caller.

Success: 200 `OrderViews.Order`. COD returns the first pharmacy slice. Card or UPI returns the single `PAYMENT_PENDING` order, with `payment.provider` `cashfree` and `payment.sessionId` set.

Errors:

| Status | Title | Detail | When |
| --- | --- | --- | --- |
| 401 | Unauthorized | Sign in is required | No principal |
| 403 | Forbidden | This action is not allowed. | Not a customer |
| 409 | Checkout blocked | Comma-joined cart blockers | `checkoutAllowed` is false (`CartService.java:97-101`) |
| 422 | Payment method disabled | `PAYMENT_METHOD_DISABLED` | Selected method missing or disabled, or Cashfree is not configured when opening a session |
| 400 | Bad request | Online payment needs at least 1.00 | Card or UPI payable below 1.00 |
| 400 | Bad request | Cart cannot be fulfilled | A line has no pharmacy, is unavailable, or the selected stack has no matching pharmacy |
| 400 | Bad request | A 10-digit mobile number is required for online payment | Cashfree phone check (`CashfreePayments.java:94-97`) |
| 502 | Payment failed | Cashfree did not open the order | Thrown by `CashfreePayments.openOrder` on transport or gateway failure. The exact detail is in that class; this method does not catch it |

Paging: none. Idempotency: none. A second call after success sees an empty cart and fails checkout. Two overlapping calls can both read the cart before either clears it. Confidence: Medium for the race (no lock around cart read and order insert was found).

COD creates one order per pharmacy immediately, payment status `NOT_REQUIRED`, status `PRESCRIPTION_PENDING` or `CONFIRMATION_PENDING`. Card and UPI create one `PAYMENT_PENDING` order for the whole cart, payment status `PENDING`, then clear the cart before the customer pays (`OrderService.java:77-159`).

Example success (shape only):

```json
{ "id": "11111111-1111-1111-1111-111111111111", "status": "CONFIRMATION_PENDING", "paymentMethod": "COD", "payment": null, "payable": "120.00", "currency": "INR" }
```

### 4.2 `GET /api/v1/customer/orders`

Auth: customer, as in 4.1.

Request: no query. The store returns at most 100 rows, newest first (`OrderStore.java:464-468`). There is no page parameter and no `total`.

Success: 200 `{ "orders": [Order], "stats": { "orders", "active", "spentOnDelivered" } }`. `orders` is the list length (max 100). `active` counts rows that are not `DELIVERED` and not `CANCELLED`. `spentOnDelivered` sums `payable` of `DELIVERED` rows in this page only (`OrderService.java:347-357`).

Errors: 401 and 403 as in 4.1.

Each row runs further queries (lines, pharmacies, events, address, wallet, prescription, handover). Confidence: High.

Example: `{ "orders": [], "stats": { "orders": 0, "active": 0, "spentOnDelivered": "0.00" } }`

### 4.3 `GET /api/v1/customer/orders/{orderId}`

Auth: customer. The order must belong to that account. Another customer's id is 404 `Order was not found`, same as a missing id (`OrderService.java:868-872`).

Path: `orderId` UUID. A non-UUID path is a framework 400, not an `ApiProblem` from this module.

Success: 200 `Order`, including `deliveryOtp`.

Errors: 401, 403, 404 `Not found` / `Order was not found`.

### 4.4 `GET /api/v1/orders/{orderId}/tracking`

Auth: customer who owns the order. Not limited to orders that currently have a rider. A non-customer is 403. Another customer's order is 404.

Success: 200 snapshot: `status`, `riderId` (string or null), `latitude`, `longitude`, `accuracy`, `speed`, `heading`, `recordedAt`, `distanceMeters`, `durationSeconds`. Location fields are null when the rider has no fix newer than 30 seconds (`RiderLocationRules.STALE_SECONDS`). Distance is haversine on this request. A road ETA is computed on the dispatch pool and reused for 60 seconds on a later read (`OrderTrackingService.java:54-135`).

Errors: 401, 403, 404 as above. The async road refresh swallows executor rejection (`OrderTrackingService.java:149-151`).

Example: `{ "status": "RIDER_ON_THE_WAY", "riderId": "22222222-2222-2222-2222-222222222222", "latitude": 12.97, "longitude": 77.59, "distanceMeters": 1400, "durationSeconds": 900 }`

### 4.5 `POST /api/v1/customer/orders/{orderId}/cancel`

Auth: owning customer.

Request: no body.

Success: 200 `Order` with status `CANCELLED`. Allowed only from `PAYMENT_PENDING`, `PRESCRIPTION_PENDING`, or `CONFIRMATION_PENDING` (`OrderRules.java:42-108`). A prepaid capture is refunded for `payable - platformFee` when that difference is positive (`OrderRefundRules.java:16-23`). COD returns immediately from `refundPrepaid`. The Cashfree refund id is the order UUID without hyphens. A 409 from Cashfree is treated as success when that refund id is already open (`CashfreePayments.java:207-233`).

Errors:

| Status | Detail | When |
| --- | --- | --- |
| 409 | Order cannot be cancelled now | Status not in the cancel set |
| 409 | Order status has changed | Lost the compare-and-swap |
| 400 | Order has no Cashfree payment | Online refund needs an id and neither this row nor the checkout has one |
| 422 | `PAYMENT_METHOD_DISABLED` | Cashfree not configured during refund |
| 502 | Cashfree did not refund the payment | Gateway or transport failure. The cancel rolls back with the refund because both run in one transaction |

Example request: `POST /api/v1/customer/orders/11111111-1111-1111-1111-111111111111/cancel` with an empty body. Response status `CANCELLED`.

### 4.6 `POST /api/v1/customer/orders/{orderId}/payment/confirm`

Auth: owning customer. No body.

Success: 200 `Order`. If status is not `PAYMENT_PENDING`, the current row is returned and Cashfree is not read. If Cashfree order status is `PAID`, the order is settled. If it is `EXPIRED`, `TERMINATED`, or `CANCELLED`, payment status becomes `FAILED` and the order stays `PAYMENT_PENDING`. Any other gateway status returns the order unchanged (`OrderService.java:185-201`, `CashfreePayments.java:262-271`).

Errors: 400 `Order has no Cashfree payment`. 400 `Payment amount does not match the order` when the gateway amount, scaled to 2 places, is not the payable. 422 if Cashfree is not configured. 502 `Cashfree did not return the order`. 401, 403, 404 as elsewhere.

Idempotency: a second confirm after a successful settle returns the moved order without paying again (`markPaid` requires `PAYMENT_PENDING`, `OrderStore.java:341-347`).

### 4.7 `POST /api/v1/customer/orders/{orderId}/payment`

Auth: owning customer. No body. Opens a new Cashfree session after a failed or dropped payment.

Success: 200 `Order` still `PAYMENT_PENDING`, with a new `payment.sessionId`. The Cashfree order id is `{orderId}-r{epochSecond}` (`OrderService.java:204-222`).

Errors: 409 `Order is not payable online` when status is not `PAYMENT_PENDING` or the method is not `CARD` or `UPI`. 400 phone rule, 422 unconfigured, 502 from Cashfree, plus 401, 403, 404.

Idempotency: two calls in the same second build the same Cashfree id. The unique index `customer_order_cashfree` (`V54__cashfree_payment.sql:26-28`) can then fail the second update. That failure is not mapped to `ApiProblem`. Confidence: High for the id formula; Medium for the resulting HTTP status (likely 500).

### 4.8 `GET /api/v1/rider/orders`

Auth: account type `RIDER`, not disabled. Others 403.

Request: none. Two lists are concatenated. Assignable orders (`ASSIGNING_RIDER`, no rider, limit 100, oldest first) are included only when the caller is online in `RiderLive` and has a fix newer than 30 seconds. A pharmacy pin inside `medmate.dispatch.radius-km` includes the order. An order whose pharmacies have no coordinates is included for every such rider (`RiderOrderService.java:90-126`). Then the rider's own carrying orders (limit 100). `deliveryOtp` is removed.

Success: 200 `OrderList` with empty stats (`orders: 0`, `active: 0`, `spentOnDelivered: "0.00"`), not the customer stats (`OrderViews.java:151-157`).

Errors: 401, 403.

No paging fields. The two limits are independent, so the payload can hold up to 200 orders.

### 4.9 `GET /api/v1/rider/orders/{orderId}`

Auth: rider. Success 200 `Order` without OTP when the order is `ASSIGNING_RIDER` with no rider (any rider, no distance check) or the caller is the assigned rider. Otherwise 404 `Order was not found`.

### 4.10 `POST /api/v1/rider/orders/{orderId}/claim`

Auth: rider. No body.

Success: 200 `Order` status `RIDER_ASSIGNED`. The update requires `ASSIGNING_RIDER`, `rider_account_id` null, and no other carrying order for this rider (`OrderStore.java:922-946`). Carrying statuses are `RIDER_ASSIGNED`, `RIDER_ARRIVED_PHARMACY`, `RIDER_ON_THE_WAY`, `RIDER_ARRIVED_CUSTOMER`. The offer row is closed `CLAIMED`. A poll row in `OFFERED` for this rider is set `APPROVED`. This path does not write `rider_earn_rupees`.

Errors: 409 `Order cannot be claimed now` (wrong status). 409 `Order was already claimed` (lost update, or unique index `customer_order_one_active_rider`). 404 if the id does not exist. Other integrity errors are rethrown. No check that the rider is online, inside the radius, or verified beyond the account type. Confidence: High (`RiderOrderService.java:141-163`).

### 4.11 `POST /api/v1/rider/orders/{orderId}/arrived`

Auth: assigned rider. Status must be `RIDER_ASSIGNED`. The latest fix must be under 30 seconds old and within 0.1 km of a pharmacy pin on the order (`OrderRules.ARRIVAL_RADIUS_KM`). Success: 200 status `RIDER_ARRIVED_PHARMACY`.

Errors: 409 `Order cannot move from {status}` when the caller is not the assigned rider or the status is not `RIDER_ASSIGNED`. 409 `Send your current location within 100 metres of the pharmacy`. 409 `You must be within 100 metres of the pharmacy` (also when every pin is null). 409 `Order status has changed`.

### 4.12 `POST /api/v1/rider/orders/{orderId}/on-the-way`

Auth: assigned rider. From `RIDER_ARRIVED_PHARMACY` to `RIDER_ON_THE_WAY`. No location check and no parcel-photo check (`RiderOrderService.java:177-181`).

Errors: 409 `Order cannot move from {status}` or `Order status has changed`.

### 4.13 `POST /api/v1/rider/orders/{orderId}/arrived-customer`

Auth: assigned rider. From `RIDER_ON_THE_WAY` to `RIDER_ARRIVED_CUSTOMER`. Fix must be fresh and within 0.1 km of the delivery address. Missing coordinates fail the check.

Errors: 409 with `Order cannot move from {status}`, `Send your current location within 100 metres of the customer`, `You must be within 100 metres of the customer`, or `Order status has changed`.

### 4.14 `POST /api/v1/rider/orders/{orderId}/parcel-photo`

Auth: assigned rider. Status must be `RIDER_ARRIVED_PHARMACY`. Consumes `multipart/form-data`, part name `photo`.

Success: 200 `Order`. Status does not change. The object key is `app-uploads/medmate-server/orders/{orderId}/parcel-photo`. A second upload replaces the row (`OrderStore.java:1152-1163`). File name: basename, max 120 characters, default `parcel.jpg`.

Errors: 409 `Photograph the sealed parcel at the pharmacy` (wrong status or rider). 400 `Photo is required`, `File type is not allowed` (only `image/jpeg` and `image/png` after `RiderRules.media`), `File is too large` (over 5 MiB). `photo.getBytes()` can throw `IOException`, which this method does not map to `ApiProblem`. Servlet multipart limits are 6 MB file and 40 MB request (`application.yml:16-18`).

### 4.15 `POST /api/v1/rider/orders/{orderId}/delivery-otp`

Auth: assigned rider. Status must be `RIDER_ARRIVED_CUSTOMER`. Body JSON, optional. Field `otp` string. Missing or non-text `otp` becomes `""`.

Success: 200 the same order. Status does not change. A correct code does not clear the attempt counter.

Errors: 400 `Enter the 4-digit delivery OTP` (not exactly four digits). 400 `Delivery OTP is incorrect`. 400 `Delivery OTP is locked` at 5 failures, including a later correct code (`DeliveryOtp.MAX_ATTEMPTS`, `RiderOrderService.java:314-325`). A wrong guess increments `delivery_otp_attempts` in a new transaction, so the count survives the 400 (`OrderStore.java:1101-1111`). 409 `Order cannot move from {status}`.

Example body: `{ "otp": "0000" }`. Do not use a real customer code.

### 4.16 `POST /api/v1/rider/orders/{orderId}/payment`

Auth: assigned rider at `RIDER_ARRIVED_CUSTOMER`. No body.

Success: 200 `{ "status": "PAID", "qrcode": null }` when cash is not due or Cashfree already reports the collection paid. 200 `{ "status": "PENDING", "qrcode": "<png data uri>" }` when a session is open. Due means method `COD`, payment status not `PAID`, and payable at least `1.00` (`CodCollection.java:10-25`). Below one rupee is treated as not due. The order status does not change.

The first Cashfree id is `{orderId}-cod`. A later attempt is `{orderId}-cod-{epochSecond}`. Method sent to Cashfree is `UPI`. If the first id fails, one retry with a timestamp suffix is attempted (`RiderOrderService.java:244-289`).

Errors: 409 wrong status or rider. 400 `A 10-digit mobile number is required for online payment` when the customer row is missing or the phone fails Cashfree's check. 422 and 502 from Cashfree (`Cashfree did not return a UPI QR` on the QR call).

### 4.17 `POST /api/v1/rider/orders/{orderId}/deliver`

Auth: assigned rider at `RIDER_ARRIVED_CUSTOMER`. Body JSON, optional.

Fields:

| Field | Required | Constraint |
| --- | --- | --- |
| `otp` | yes | Exactly four digits. Same lock as 4.15 |
| `receiver` | yes | `customer` or `family` |
| `receiverName` | required for `family`, forbidden for `customer` | Trimmed, collapsed whitespace, 1–80 characters |

Success: 200 status `DELIVERED`. Handover is inserted, then status advances. The rider wallet is credited only when `riderEarn` returns a value above zero (`RiderOrderService.java:336-338`, `OrderStore.java:592-598`, `RiderWalletService.java:51-53`). A null column is mapped to 0 and then filtered out, so claim-without-approve does not credit.

Errors: 400 OTP errors; `Say who received the parcel`; `Name is required`; `Name is too long`; `Name is only for a family member`; `Collect the payment before completing the order`. 409 status errors. A second deliver after success fails the status check. The handover insert has no `ON CONFLICT`; a retry that passed the status check and inserted twice would hit the primary key. Both statements share the request transaction.

Example: `{ "otp": "0000", "receiver": "customer" }`

### 4.18 `POST /api/v1/rider/ride-offer/poll`

Auth: rider. No body.

Success: 200 `{ "pollAfterSeconds": 10, "offer": null }` when the rider is offline, busy, or has no fresh fix, or when nothing is in range. Otherwise `offer` is one card: `orderId`, `earnRupees`, `distanceMeters`, `durationSeconds`, `tripMeters`, `tripDurationSeconds`, `pickupCount`, `pharmacyName`, `pharmacyArea`, `dropArea`, `requiresPrescription`, `expiresAt`, pharmacy and drop coordinates, `cashOnDelivery`.

The server keeps at most one `OFFERED` row per rider (unique index). An unexpired offer for an order still `ASSIGNING_RIDER` is returned again. Otherwise the nearest open pin inside that order's `radius_km` is attached for `offer-window-seconds` (default 45). Denied orders stay hidden for 300 seconds (`RideOfferRules.java:12-18`). Earn is locked on this row from current work rates (`RideOfferService.java:119-171`).

Errors: 401, 403. Poll does not 404.

Example: `{ "pollAfterSeconds": 10, "offer": null }`

### 4.19 `POST /api/v1/rider/ride-offer/{orderId}/approve`

Auth: rider. No body.

Success: 200 `Order` status `RIDER_ASSIGNED` (the claim response). Requires an `OFFERED` row for this rider and order, `expiresAt` still in the future. Writes `rider_earn_rupees` from that row, then calls claim (`RideOfferService.java:89-102`).

Errors: 404 `Ride offer was not found` when there is no row or the status is not `OFFERED`. 409 `Ride offer has expired`. Claim conflicts from 4.10 also apply. Approve does not re-check that the rider is still online. Confidence: High.

### 4.20 `POST /api/v1/rider/ride-offer/{orderId}/deny`

Auth: rider. No body.

Success: 200 a poll payload. The offered row becomes `DENIED`. If the rider is still ready, the next nearest order is attached. Deny of an already `DENIED` row returns success (`RiderRideOfferStore.java:187-212`).

Errors: 404 `Ride offer was not found` when no row exists or the status is not `OFFERED` or `DENIED`.

### 4.21 `GET /api/v1/admin/orders`

Auth: account type `ADMIN` and not disabled, or platform staff subtype `pharmacist` or `support` (`StaffOrderService.java:382-395`). `Access.platform` treats every non-disabled `ADMIN` as allowed for those subtype names (`Access.java:14-16`). Compliance and other staff get 403. The test name `adminOrdersForbiddenForCompliance` matches that.

Query (all optional strings):

| Param | Rule | Default |
| --- | --- | --- |
| `page` | Integer ≥ 1. Blank is invalid | 1 |
| `size` | Integer 1–100 | 25 |
| `q` | Case-insensitive contains on order id text, customer phone, customer name, receiver phone, coupon, pharmacy name. `%`, `_`, and `\` are escaped | none |
| `status` | One of the ten order statuses, case-insensitive | all |
| `paymentStatus` | `NOT_REQUIRED`, `PENDING`, `PAID`, `FAILED`, `REFUNDED` | all |
| `paymentMethod` | `COD`, `CARD`, `UPI` | all |
| `deliveryType` | `INSTANT`, `STANDARD` | all |
| `prescription` | `any`, `required`, `none` | `any` |
| `from`, `to` | ISO-8601 instants. `from` must not be after `to` | none |
| `sort` | `newest`, `oldest`, `payable` | `newest` |

Success: 200 `{ "orders": [Summary], "page", "size", "total", "counts" }`. Summary fields are id, status, statusNote, createdAt, updatedAt, customerPhone, customerName, city, pincode, pharmacyNames, lineCount, requiresPrescription, deliveryType, paymentMethod, paymentStatus, couponCode, riderAssigned, merchandise, discount, payable, currency (`AdminOrderViews.java:12-34`). `counts` is status → count for the same filter with the status predicate cleared (`OrderStore.java:751-761`). `total` respects the status filter.

Errors: 400 `Page is not valid`. 400 `Status filter is not recognised`, `Payment status filter is not recognised`, `Payment method filter is not recognised`, `Delivery type filter is not recognised`, `Prescription filter is not recognised`, `Sort is not recognised`, `Date filter is not valid`, `From must be before to`. 401, 403.

Example: `GET /api/v1/admin/orders?page=1&size=25&sort=newest` → `{ "orders": [], "page": 1, "size": 25, "total": 0, "counts": {} }`

### 4.22 `GET /api/v1/admin/orders/{orderId}`

Auth: same as 4.21. Any order id, including orders with no prescription.

Success: 200 `{ "order": Order, "rider": { "accountId", "phone", "displayName" } or null, "bills": [{ "pharmacyId", "number", "payable", "soldAt" }], "parcelPhoto": { "fileName", "contentType" } or null }`. Bills are `bill` rows with `channel = 'online'` and this `order_id`. `payment.sessionId` is null. `deliveryOtp` is still present.

Errors: 404 `Order was not found`. 401, 403.

### 4.23 `GET /api/v1/admin/orders/{orderId}/parcel-photo`

Auth: same as 4.21.

Success: 200 raw bytes, `Content-Type` from the stored type (`image/jpeg` or `image/png`), `Cache-Control: no-store`.

Errors: 404 `Sealed parcel photo was not found` when the row or the object is missing. 401, 403.

### 4.24 `GET /api/v1/admin/order-prescriptions`

Auth: non-disabled `ADMIN`, or staff subtype `pharmacist`. Support is not enough (`requireAdminReviewer`, `StaffOrderService.java:369-379`).

Query `status` optional:

| Value | Statuses returned |
| --- | --- |
| omitted, blank, or `pending` | `PRESCRIPTION_PENDING` |
| `forwarded` | `CONFIRMATION_PENDING` through `DELIVERED` (not `PAYMENT_PENDING`, not `CANCELLED`) |
| `rejected` | `CANCELLED` |
| `all` | Those plus `CANCELLED` and `PRESCRIPTION_PENDING`. Still not `PAYMENT_PENDING` |
| anything else | 400 `Status filter is not recognised` |

Every query also requires a line with `requires_prescription` (`OrderStore.java:471-481`). Limit 100, no page, no total. Response is `OrderList.of` (empty stats), and these orders include `deliveryOtp`.

### 4.25 `GET /api/v1/admin/order-prescriptions/{orderId}`

Auth: prescription reviewer. 404 when the order is missing or no line requires a prescription, including for a real non-Rx order (`StaffOrderService.java:314-324`).

Success: 200 full `Order`, including `deliveryOtp` and `payment.sessionId` when pending.

### 4.26 `GET /api/v1/admin/order-prescriptions/{orderId}/file`

Auth: prescription reviewer.

Success: 200 bytes of the prescription object, content type from `prescription_upload`, `Cache-Control: no-store`.

Errors: 404 `Order was not found` when the order, the upload id, the upload row, or the object is missing. The detail does not say which. 401, 403.

### 4.27 `POST /api/v1/admin/order-prescriptions/{orderId}/decision`

Auth: prescription reviewer. Body JSON required by Spring (`@RequestBody` without `required = false`). A missing body is a framework 400.

Fields: `decision` text, required. `approve`, `verify`, and `accept` (trimmed, lower-cased) are approval. `reject` requires `reason` text, trimmed length 1–240. Other values: `Decision is not recognised`. Missing decision: `Decision is required`. Bad reason: `A rejection reason is required` (`OrderRules.java:111-129`).

Success: 200 `Order`. Approve moves `PRESCRIPTION_PENDING` → `CONFIRMATION_PENDING`. Reject moves to `CANCELLED`, stores the reason as `status_note`, and runs the prepaid refund. No invoice and no rider search.

Errors: 400 decision problems. 409 `Order cannot move from {status}` or `Order status has changed`. 404 when the order is missing or has no Rx line. Refund failures are the same as 4.5.

Example: `{ "decision": "reject", "reason": "Image is unreadable" }`

### 4.28 `GET /api/v1/pharmacy/online-orders`

Auth: approved pharmacy account. Owner always. Staff needs permission `online-orders:read` (`OrderRules.java:26-27`, `Access.java:30-48`, `PharmacyPermissions.java:41-42`). The pharmacy id is the principal's pharmacy, not a query parameter.

Success: 200 orders in `CONFIRMATION_PENDING` that have a `customer_order_pharmacy` row for that pharmacy. Limit 100. `deliveryOtp` removed. Empty stats.

Errors: 401, 403 `This action is not allowed.` Unapproved pharmacies are stopped by `PharmacyGateFilter` before this check when they have a session.

### 4.29 `GET /api/v1/pharmacy/online-orders/{orderId}`

Auth: `online-orders:read`. 404 when the order is not linked to this pharmacy. Status is not filtered on read, so a later status is returned if the caller knows the id. OTP removed.

### 4.30 `POST /api/v1/pharmacy/online-orders/{orderId}/decision`

Auth: `online-orders:decide`, and the order must belong to the pharmacy. Same decision JSON as 4.27.

Success: 200 `Order` without OTP. Approve is allowed only from `CONFIRMATION_PENDING`. It creates an online invoice (stock decrement), advances to `ASSIGNING_RIDER`, and opens a rider search. Reject cancels, stores the reason, and refunds a prepaid capture.

Invoice inputs: lines for this pharmacy only, patient name and phone from the account, replaced by the address receiver when blank. Phone must be 10 digits after stripping non-digits or the accept fails (`OnlineInvoiceService.java:56-58`). Empty line list: 400 `A line is required`. Stock problems: 409 `Not enough stock` or other quote problems from `OnlineInvoiceRules`. The status update runs after the invoice in the same transaction, so a failed advance rolls the bill back. Confidence: High (`StaffOrderService.java:160-196`).

If the pharmacy has no latitude or longitude, the offer row is inserted already closed with reason `NO_PIN`, the order note becomes `We're still looking for a nearby rider.` when the note was null, and the customer gets that push (`StaffOrderService.java:199-209`, `OfferCopy.java:9-16`). A pin opens wave `NEAR` and publishes `OfferDue`.

Errors: decision 400s, 409 status conflicts, 404 when the order or the pharmacy share is missing, invoice 400 `Phone is not valid`, stock 409, refund errors from 4.5.

Example: `{ "decision": "accept" }`

### 4.31 `POST /webhooks/cashfree`

Auth: no user session. Listed `permitAll`. The body is authenticated by HMAC-SHA256 over `timestamp + raw body`, Base64, compared in constant time (`CashfreeSignature.java:15-22`). Headers `x-webhook-timestamp` and `x-webhook-signature` are optional at the MVC layer. A missing or blank secret, timestamp, or signature fails the check.

Request: raw bytes. JSON is parsed after the signature check.

Success: 200 empty body when the signature matches. A blank `data.order.order_id` returns without settlement. Types or payment statuses containing `SUCCESS`, or payment status `SUCCESS`, settle paid. `FAILED`, `USER_DROPPED`, or `CANCELLED` settle failed. Other types are ignored (`CashfreeNotices.java:23-66`).

Paid checkout: amount must equal `payable` at scale 2. One pharmacy moves to `PRESCRIPTION_PENDING` or `CONFIRMATION_PENDING` and credits the wallet. Several pharmacies rewrite the paid row down to the first pharmacy (sorted by pharmacy id text) and insert the other slices as their own paid orders (`OrderService.java:275-326`). Wallet credit runs once, on the original order id.

Paid COD collection (method `COD` and status not `PAYMENT_PENDING`): sets payment status `PAID`, clears `upi_qr`, does not change order status, and pushes the rider when this call is the one that flips the row (`OrderService.java:249-266`). A collection that is already `DELIVERED` or `CANCELLED` returns without an error. A failed webhook for a collection is ignored (`OrderService.java:173-176`).

Failed checkout payment: `payment_status = FAILED`, order stays `PAYMENT_PENDING`.

Errors: 401 `Webhook signature is not valid`. 400 `Webhook body is not valid`. 400 `Payment amount is missing` on a success event. 400 `Payment amount does not match the order`. There is no timestamp freshness check. A repeated success after settle is a no-op because `markPaid` and `markCollectionPaid` are conditional. Confidence: High.

The timestamp header is not checked for age. Confidence: High (`CashfreeNotices.accept` uses it only inside the HMAC).

### 4.32 `GET /payments/cashfree/return`

Auth: `permitAll`. No signature.

Query `order_id` optional. When non-blank, `confirmByCashfreeOrderId` runs and any `RuntimeException` is discarded (`CashfreeReturnController.java:29-37`). The response is always 302 `Location: medmate-pharmacycustomer://payment/return?order_id=` plus the raw query value (empty when the parameter is null).

`confirmByCashfreeOrderId` 404s when the Cashfree id is unknown, and otherwise follows the same paid or failed rules as 4.6 (`OrderService.java:225-242`). The client does not see that error.

Example: `GET /payments/cashfree/return?order_id=11111111-1111-1111-1111-111111111111` → 302 to the app scheme above.

### 4.33 WebSocket `/orders/track`

Not an MVC mapping. Registered in `OrderTrackConfiguration.java:14-16`. Security matcher is `permitAll`, so the upgrade is anonymous. The first text frame must be `{ "type": "auth", "accessToken": "<access token>" }` within 5 seconds (`OrderTrackHandler.java:65-89`). The token must parse, be unexpired, and load a non-disabled customer whose owner is not disabled. Success frame: `{"type":"ready"}`. Failure closes with policy violation (1008) or bad data.

Second frame `{ "type": "subscribe", "orderId": "<uuid>" }`. The order must exist, belong to that customer, have a rider, and be in a carrying status (`OrderTrackingService.trackable`, `OrderTrackingService.java:77-84`). Success: `{"type":"subscribed","orderId":"..."}`. Then fixes are JSON `type: fix` with coordinates, accuracy, speed, heading, `recordedAt`, `distanceMeters`, `durationSeconds`. Heartbeat is `{"type":"heartbeat"}` every `medmate.tracking.heartbeat-seconds` (default 25). Status pushes are `{"type":"status","status":"..."}`. Terminal frames are `{"type":"delivered"}` or `{"type":"cancelled"}`. Token expiry sends `{"type":"expired"}` and closes.

Unknown types after auth are ignored. A second subscribe replaces the watch on that session.

### 4.34 `OfferScheduler` and `OfferDispatch`

Not HTTP. Every 2 seconds, plus immediately after `OfferDue`.

`OfferDispatch.advance` leases the offer row (`FOR UPDATE SKIP LOCKED`) and pushes `next_wave_at` 30 seconds ahead (`OrderOfferStore.java:117-143`). It notifies up to `offer-limit` online, not-busy riders inside the wave radius who are not in the denial hold and not already in `offered_rider_ids`. Near radius is `radius-km` (8). Later waves use `widen-radius-km` (15). Push title `New delivery`, body `You earn ₹{n}`, type `order_available` (`OfferDispatch.java:123-176`). That push does not insert `rider_ride_offers`. The rider still needs `poll` before `approve`.

`OfferWaveRules.afterNotify` (`OfferWaveRules.java:16-38`): `NEAR` with nobody goes to `WIDE` immediately. `NEAR` with riders goes to `WIDE` after the window. `WIDE` with riders goes to `GRACE` after the window. `WIDE` with nobody waits until `createdAt + window` or `poll-seconds`, then `WIDE_RETRY`. Later passes stay on `WIDE_RETRY`. `close` is always false. `OrderOfferStore.closeExhausted` has no caller in `src/main`.

Orders still `ASSIGNING_RIDER` with `closed_reason = EXHAUSTED` are reopened. Assigning orders that have a pharmacy pin and no offer row get a `WIDE_RETRY` row (`OrderOfferStore.java:63-101`). `NO_PIN` rows are not reopened.

Metric `rider.offer.zero` with tag `wave` is incremented when a pass notifies nobody (`OfferMetrics.java:19-21`). Actuator exposes only `health` and `info` (`application.yml:29-33`), so this counter is not on the public actuator list.

A full dispatch queue logs a warning and leaves the order for a later poke (`OfferScheduler.java:86-91`).

## 5. Business Rules and Validations

The status machine, from code rather than from the class comment alone:

```text
PAYMENT_PENDING
  -> PRESCRIPTION_PENDING or CONFIRMATION_PENDING   (Cashfree paid)
PRESCRIPTION_PENDING
  -> CONFIRMATION_PENDING                            (admin approve)
  -> CANCELLED                                      (admin reject or customer cancel)
CONFIRMATION_PENDING
  -> ASSIGNING_RIDER                                 (pharmacy accept)
  -> CANCELLED                                      (pharmacy reject or customer cancel)
ASSIGNING_RIDER
  -> RIDER_ASSIGNED                                  (rider claim or offer approve)
RIDER_ASSIGNED -> RIDER_ARRIVED_PHARMACY -> RIDER_ON_THE_WAY
  -> RIDER_ARRIVED_CUSTOMER -> DELIVERED
```

`OrderRules.canReach` describes the one-step list and is not called from production code. `PAYMENT_PENDING` is outside that list. Cancel jumps to `CANCELLED` only from the three early statuses. Nobody in this module moves an order backward.

| ID | Rule | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-ORDERS-001 | Only a non-disabled customer can check out, list, read, track, cancel, or pay | authorization | `OrderService.java:939-942`, `OrderTrackingService.java:199-206` | 403, or 404 when the order is not theirs |
| BR-ORDERS-002 | Checkout uses the cart only when `checkoutAllowed` is true | validation | `CartService.java:97-101` | 409 `Checkout blocked` |
| BR-ORDERS-003 | The selected payment method must be enabled on the cart | validation | `OrderService.java:80-82` and `847-856` | 422 `PAYMENT_METHOD_DISABLED` |
| BR-ORDERS-004 | Card and UPI require payable ≥ 1.00. COD does not | validation | `OrderService.java:89-91`, `CodCollection.java:11-24` | 400 on checkout. Doorstep collection is skipped below 1.00 |
| BR-ORDERS-005 | COD inserts one order per pharmacy now. Card and UPI insert one `PAYMENT_PENDING` order and split only after a matching payment | state transition | `OrderService.java:83-159` and `275-326` | — |
| BR-ORDERS-006 | A slice with any prescription line starts at `PRESCRIPTION_PENDING`. Otherwise `CONFIRMATION_PENDING` | state transition | `OrderRules.java:60-62`, used at insert and at `markPaid` | — |
| BR-ORDERS-007 | COD payment status is `NOT_REQUIRED`. Online checkout is `PENDING` until paid, failed, or refunded | default | `OrderService.java:111` and `146` | — |
| BR-ORDERS-008 | The cart is cleared in the checkout transaction, including when payment is still pending | state transition | `OrderService.java:118` and `158` | A failed Cashfree `openOrder` rolls the clear back. A later abandoned payment does not restore the cart |
| BR-ORDERS-009 | Wallet credits 15 points once per order id, and 100 to the referrer once, on the first COD slice or after online payment settles | calculation | `WalletService.java:97-125`, `WalletRules.java:12-13` | Insert is idempotent per order id inside the wallet store |
| BR-ORDERS-010 | Fees are split by merchandise weight. The last pharmacy, sorted by id text, absorbs rounding. Pharmacy-row `payable` is merchandise − discount + delivery, not the fee-inclusive total | calculation | `OrderSplitRules.java:41-84`, `OrderService.java:698-706` | Empty parts throw `IllegalArgumentException` → 400 `Bad request` |
| BR-ORDERS-011 | A paid or failed webhook is applied only while status is `PAYMENT_PENDING`, and the amount must match `payable` at scale 2 | constraint | `OrderService.java:275-284`, `OrderStore.java:341-347` | Mismatch 400. Repeat success is a no-op |
| BR-ORDERS-012 | Doorstep COD settlement sets `payment_status` to `PAID` and does not change order status | state transition | `OrderStore.java:317-328`, `CodCollection.java:27-30` | Amount mismatch 400. Already delivered or cancelled collection is ignored |
| BR-ORDERS-013 | Customer cancel is only from `PAYMENT_PENDING`, `PRESCRIPTION_PENDING`, or `CONFIRMATION_PENDING`, by compare-and-swap | state transition | `OrderRules.java:42` and `107-108`, `OrderService.java:366-374` | 409 |
| BR-ORDERS-014 | A prepaid cancel refunds `payable − platformFee` when that is positive. COD is not refunded. A still-`PENDING` order is refunded only if Cashfree already shows it paid, using the smaller of the two amounts | calculation | `OrderRefundRules.java:16-23`, `OrderService.java:386-420` | No Cashfree id → 502 "Order has no Cashfree payment". Gateway failure → 502 and the cancel rolls back. A capture that arrives after the row is already `CANCELLED` is ignored (`OrderService.java:275-279`). See GAP-ORDERS-022 |
| BR-ORDERS-015 | Refund id is the order UUID with hyphens removed, also sent as `x-idempotency-key` | constraint | `OrderRefundRules.java:27-28`, `CashfreePayments.java:218-220` | Cashfree 409 plus an already-open refund is treated as success |
| BR-ORDERS-016 | Decision `approve`, `verify`, and `accept` mean approve. `reject` needs a reason of 1–240 characters | validation | `OrderRules.java:111-129`. Column check `customer_order_status_note_len` in `V50` | 400 |
| BR-ORDERS-017 | Prescription decisions require admin or pharmacist staff, and at least one Rx line | authorization | `StaffOrderService.java:314-324` and `369-379` | 403 or 404 |
| BR-ORDERS-018 | Admin order list and parcel photo also allow support staff | authorization | `StaffOrderService.java:382-395` | 403 |
| BR-ORDERS-019 | Pharmacy list and read need `online-orders:read`. Decide needs `online-orders:decide`. Owner bypasses the key. Staff must hold it. Pharmacy must be approved | authorization | `StaffOrderService.java:475-486`, `Access.java:30-48` | 403. Wrong pharmacy → 404 |
| BR-ORDERS-020 | Pharmacy accept invoices that pharmacy's lines, decrements stock, then moves to `ASSIGNING_RIDER` | state transition | `StaffOrderService.java:172-181` and `212-259` | 400 phone or lines. 409 stock. Transaction rolls back |
| BR-ORDERS-021 | Pharmacy reject and admin Rx reject cancel and refund. Admin approve only moves to `CONFIRMATION_PENDING` | state transition | `StaffOrderService.java:136-139` and `182-194` | 409 if the status moved |
| BR-ORDERS-022 | Invoice phone is the last 10 digits of the account phone, else the address phone, and must match `[0-9]{10}` | validation | `OnlineInvoiceService.java:52-58` | 400 `Phone is not valid`. Checkout does not apply this rule to COD |
| BR-ORDERS-023 | Rider HTTP requires account type `RIDER` and not disabled. No further verification check was found in this module | authorization | `RiderOrderService.java:373-376`, `RideOfferService.java:285-288` | 403 |
| BR-ORDERS-024 | Claim requires `ASSIGNING_RIDER`, no rider yet, and no other carrying order for that rider | constraint | `OrderStore.java:922-946`, unique index in `V68__rider_arrived_customer.sql:18-26` | 409 |
| BR-ORDERS-025 | Arrived-at-pharmacy and arrived-at-customer require a fix ≤ 30 seconds old and ≤ 0.1 km from the pin | validation | `OrderRules.java:29-90`, `RiderLocationRules.java:14` and `50-51` | 409 |
| BR-ORDERS-026 | On the way does not require a photo or a location fix | state transition | `RiderOrderService.java:177-181` | — |
| BR-ORDERS-027 | Parcel photo is jpeg or png, at most 5 MiB, and does not change status | validation | `RiderOrderService.java:47-48` and `194-216` | 400 or 409 |
| BR-ORDERS-028 | Delivery OTP is four digits, stored on the order, compared with `MessageDigest.isEqual`, and locks after 5 wrong tries | validation | `DeliveryOtp.java:11-44`, `RiderOrderService.java:314-325` | 400. Lock has no reset in this module |
| BR-ORDERS-029 | Deliver requires a valid OTP, a handover of `customer` or `family`, and no COD balance still due | validation | `RiderOrderService.java:227-240`, `DeliveryHandover.java:29-45` | 400 |
| BR-ORDERS-030 | On deliver, earn above zero is credited once to the rider wallet | calculation | `RiderOrderService.java:336-338`, `RiderWalletService.java:51-59` | Zero or missing earn credits nothing |
| BR-ORDERS-031 | Earn is `perOrder + round(perKm * meters/1000)`, clamped to 0..Integer.MAX_VALUE. Null rates count as zero | calculation | `RiderPay.java:10-16` | — |
| BR-ORDERS-032 | Poll attaches the nearest order inside its offer radius. Equal distance keeps the smaller order id. A denial blocks that pair for 300 seconds | calculation | `RideOfferRules.java:12-51` | No offer: `offer: null` |
| BR-ORDERS-033 | Approve expires at `now + offer-window-seconds` and refuses a non-`OFFERED` row | state transition | `RideOfferService.java:94-99` | 404 or 409 |
| BR-ORDERS-034 | ETA minutes are 15 for the first kilometre and 5 for each further kilometre, rounded up. The high estimate adds 15 | calculation | `OrderRules.java:136-143` | Null distance yields a null ETA |
| BR-ORDERS-035 | Currency stored at checkout must be `INR` | constraint | `V46__customer_order.sql:25` | Database rejection, not mapped here |
| BR-ORDERS-036 | Line quantity is 1–99 and the name length is 1–120 | constraint | `V46__customer_order.sql:52-53` | Database rejection |
| BR-ORDERS-037 | One Cashfree order id maps to one row | constraint | `V54__cashfree_payment.sql:26-28` | Unique violation on a colliding reopen or collection id |
| BR-ORDERS-038 | Webhook signature is HMAC-SHA256 of timestamp plus raw body. Blank secret fails closed | authorization | `CashfreeNotices.java:23-27`, `CashfreeSignature.java:15-22` | 401 |
| BR-ORDERS-039 | Tracking socket subscribe requires the customer, a rider, and a carrying status. The HTTP tracking read does not require a rider | authorization | `OrderTrackingService.java:77-84` and `199-206` | Socket close 1008. HTTP 403 or 404 |
| BR-ORDERS-040 | Admin prescription queue is only orders that have an Rx line, at most 100, and `all` still excludes `PAYMENT_PENDING` | constraint | `StaffOrderService.java:337-366`, `OrderStore.java:471-481` | 400 on an unknown filter |
| BR-ORDERS-041 | Pharmacy online list is only `CONFIRMATION_PENDING` for that pharmacy, at most 100 | constraint | `StaffOrderService.java:147-152`, `OrderStore.java:487-500` | — |
| BR-ORDERS-042 | Customer order list is at most 100, newest first. Stats describe that list only | constraint | `OrderStore.java:464-468`, `OrderService.java:347-357` | — |
| BR-ORDERS-043 | A rider who rejected an offer can be offered it again after 300 seconds, and the scheduler deletes those denial rows | state transition | `RideOfferRules.java:12-18`, `RiderRideOfferStore.java:144-184` | — |
| BR-ORDERS-044 | Search waves do not close the order. `close` on `OfferWaveRules.Decision` is always false | state transition | `OfferWaveRules.java:16-38` | The order stays `ASSIGNING_RIDER` |
| BR-ORDERS-045 | Platform fee is kept on refund. The comment and the subtraction agree | calculation | `OrderRefundRules.java:7-23` | A payable that is only the fee refunds nothing |

`canReach` and the service-layer status checks agree on the rider steps that were read. The service does not call `canReach`, so a future caller of `advance` could skip a step if it passed the matching `from` status. Today each rider method hard-codes its own `from`. Confidence: High.

Invoice payable adds a merchandise share of order-level fees onto the pharmacy goods payable (`OnlineInvoiceRules.java:67-72`). That is a second split of the same fees `OrderSplitRules` already allocated onto each order after a multi-pharmacy payment. For a single-pharmacy order the goods payable plus the full fee total equals the customer payable. Confidence: High for the formulas; Medium for whether a split checkout's two invoices sum to the customer total in every rounding case (last-pharmacy remainder is in `OrderSplitRules`, while `invoicePayable` rounds each pharmacy independently).

## 6. Data Used and Produced

### Tables this module owns

`customer_order` (`V46`, then `V48`, `V50`, `V54`, `V57`, `V58`, `V62`, `V63`, `V67`, `V68`, `V71`, `V72`).

| Column | Type and constraint |
| --- | --- |
| `id` | UUID primary key |
| `account_id` | UUID not null → `account` |
| `address_id` | UUID → `customer_delivery_address`, nullable |
| `payment_method` | `COD`, `CARD`, `UPI` |
| `delivery_type` | `INSTANT` or `STANDARD` (`V48`) |
| `coupon_code` | text, nullable |
| `prescription_upload_id` | UUID, no foreign key in these scripts |
| `status` | `PAYMENT_PENDING`, `PRESCRIPTION_PENDING`, `CONFIRMATION_PENDING`, `ASSIGNING_RIDER`, `RIDER_ASSIGNED`, `RIDER_ARRIVED_PHARMACY`, `RIDER_ON_THE_WAY`, `RIDER_ARRIVED_CUSTOMER`, `DELIVERED`, `CANCELLED` (`V68`) |
| `status_note` | null or length 1–240 (`V50`) |
| `rider_account_id` | UUID → `account`. Unique while status is a carrying status (`V68`) |
| `currency` | must be `INR` |
| money columns | `NUMERIC(12,2)` not null: merchandise, delivery, discount, tax_total, platform_fee, handling_fee, cod_fee, instant_fee, payable |
| `payment_status` | `NOT_REQUIRED`, `PENDING`, `PAID`, `FAILED`, `REFUNDED` (`V72`) |
| `cashfree_order_id`, `payment_session_id` | text. Unique on non-null Cashfree id (`V54`) |
| `checkout_id` | UUID. Indexed with `created_at`, `id` (`V58`). Not a foreign key |
| `delivery_otp` | four digits, not null (`V67`) |
| `delivery_otp_attempts` | integer ≥ 0 |
| `rider_earn_rupees` | integer, nullable (`V62`) |
| `upi_qr` | text, nullable (`V71`) |
| `created_at`, `updated_at` | `timestamptz` not null |

Indexes: account + created, status + created, rider (partial), checkout, cashfree (partial unique), one active rider (partial unique).

`customer_order_pharmacy`: id, order_id cascade, pharmacy_id, name, distance_km, merchandise, delivery, discount, payable, unique `(order_id, pharmacy_id)`. The `payable` column is the goods share, not the customer total (BR-ORDERS-010).

`customer_order_line`: id, order_id cascade, product_id, name (1–120), image, qty 1–99, pharmacy_id, unit_price, line_total, requires_prescription.

`customer_order_event`: id, order_id, status, occurred_at. Append-only in the Java that was read. No actor column.

`order_offers` (`V60`): order_id primary key. `wave`, `next_action` in `NEAR`, `WIDE`, `WIDE_RETRY`, `GRACE` or null, `radius_km`, `offered_rider_ids` uuid array, `next_wave_at`, `closed_at`, `closed_reason` in `CLAIMED`, `EXHAUSTED`, `NO_PIN` or null. Closed rows must have a reason. Due index where `closed_at` is null.

`rider_ride_offers` (`V61`, pay columns in `V62`): primary key `(rider_id, order_id)`. Status `OFFERED`, `APPROVED`, `DENIED`, `EXPIRED`. One `OFFERED` row per rider. Distance, duration, trip meters, trip seconds, `earn_rupees`, `expires_at`.

`order_parcel_photo` (`V64`): order_id primary key, object key, content type jpeg or png, file name 1–120, `created_at`.

`order_handover` (`V69`): order_id primary key, `receiver` `customer` or `family`, name null for customer and 1–80 for family.

`V50` rewrote historical `ORDER_CONFIRMED` to `ASSIGNING_RIDER`. `V57` rewrote `PHARMACIST_RX_PENDING` to `CONFIRMATION_PENDING` and deleted pharmacy permission keys `order-prescriptions:read` and `order-prescriptions:review`. Those statuses are not in the current check constraint.

### Reads this module does not own

`account` (phone, display name), `pharmacy` (name, address, city, pin, owner phone), `customer_delivery_address` (pin and the address shown on the order), `prescription_upload` (object key, content type, file name), `bill` where `channel = 'online'`.

### Writes

Insert order, lines, pharmacies, and the first event at checkout. Update payment session, paid status, failed status, refunded status, shares after a split (delete and reinsert lines and pharmacies on the first slice). Advance status and append an event. Claim sets rider and clears the looking note when it matches `OfferCopy.LOOKING`. Parcel photo upsert. Handover insert. OTP attempt increment. Offer insert, lease, wave update, claim close. Ride-offer insert, deny, expire, approve.

No delete of `customer_order` was found. Child deletes are cascade, or explicit line and pharmacy replacement during a paid split.

### Transactions

Checkout, cancel, payment confirm, reopen, webhook handling, rider steps, pharmacy and admin decisions, and ride-offer poll or answer are `@Transactional`. A wrong OTP increment is `REQUIRES_NEW`, so it commits even though the request returns 400. Offer dispatch leases in one transaction, calls Google outside it, then writes the wave in a second transaction. Push events use `AFTER_COMMIT`. `AssignmentSync` also uses `AFTER_COMMIT` and does not set `fallbackExecution`.

### Sensitive data

Phone, name, address, delivery OTP, payment session id, and UPI QR data URI. The OTP is stored in clear text (`V67`, `DeliveryOtp.issue`). It is returned to the owning customer and to admin readers. Rider and pharmacy JSON remove it. The UPI QR is not a field on `Order`; it is returned from the rider payment call and cleared when collection is marked paid. Cashfree secret and the maps key are not written to these tables. Session id is omitted from admin order detail and cleared from the JSON when payment is no longer pending. `markRefunded` nulls `payment_session_id`.

### Lineage

Cart totals and lines → `OrderSplitRules` → `customer_order` and children → order JSON. Cashfree webhook or confirm → payment status and, when paid, the next business status. Pharmacy accept → `bill` plus stock decrement → `ASSIGNING_RIDER` → `order_offers` → rider push and `rider_ride_offers` → claim → carrying statuses → handover and `DELIVERED` → rider wallet earn. Cancel of a captured online payment → Cashfree refund → `payment_status = REFUNDED`.

## 7. Logging, Monitoring and Error Handling

Loggers are SLF4J. The process pattern is level plus `requestId` (`application.yml:25-26`). This module does not add an audit table. `customer_order_event` records status and time only.

| Level | Message | Location | Context logged | Trigger |
| --- | --- | --- | --- | --- |
| info | Offered ride rider={} order={} meters={} earn={} | `RideOfferService.java:154-159` | Rider UUID, order UUID, meters, earn | A poll inserts an offer |
| info | Released {} denied ride offers… | `RiderRideOfferStore.java:182` | Count only | Denial rows older than the hold are deleted |
| info | Offer wave notified nobody order={} wave={} | `OfferDispatch.java:100` | Order UUID, wave tag | A wave selected zero riders |
| info | Resumed rider search for {} assigning orders | `OfferScheduler.java:79` | Count | `resumeAssigning` reopened or inserted rows |
| warn | Dispatch queue is full order={} | `OfferScheduler.java:90` | Order UUID | `RejectedExecutionException` |
| warn | Routes matrix status {} | `HttpRoadMatrix.java:51` | HTTP status only | Google response is not 200 |
| warn | Routes matrix failed | `HttpRoadMatrix.java:56` | Exception | Timeout, network, or parse failure |

No `error` or `debug` calls were found under this module's `src/main`. Checkout, cancel, refund, claim, OTP failure, and webhook rejection are not logged here. The API handler logs unexpected exceptions and illegal-argument rejections with the request id (`ApiExceptionHandler.java:27`).

Metric: `rider.offer.zero` tagged by wave. Not in the actuator exposure list (`application.yml:29-33`).

Swallowed errors:

- Cashfree return discards any `RuntimeException` and still redirects (`CashfreeReturnController.java:32-36`).
- WebSocket JSON write failure on a fix returns without a log (`OrderTrackHub.java:128-129`). Send failures drop the session (`OrderTrackHub.java:157-158`).
- Tracking ETA refresh removes the in-flight flag on executor rejection and does not log (`OrderTrackingService.java:149-151`).
- Google failure becomes an empty optional, then haversine (`TripMeasure.java:15-25`).

Webhook signature failure is not swallowed. It is 401.

Sensitive data in logs: rider and order UUIDs and an earn amount. Phone numbers are not interpolated in this module's log lines. The Google failure log includes the exception object. The maps key is a header, not part of the URL (`HttpRoadMatrix.java:42-47`). Confidence: Medium that a TLS error message will not contain the key.

## 8. Security Considerations

Authentication on `local`, `prod`, and `identity-it` is the identity filter chain. Order routes are not `permitAll`, except the webhook, the return URL, and the WebSocket upgrade. Authorization is then in the service: customer, rider, admin or pharmacist, support for the admin list, pharmacy permission keys. A missing bearer does not fail in `JwtFilter`. It fails in `Current.require` with 401. A bad bearer fails in the filter with 401.

Webhook. Signature is required and fails closed when the secret is blank. Comparison uses `MessageDigest.isEqual` on the Base64 strings (`CashfreeSignature.java:21-22`). The raw body is what was signed, because the controller takes `byte[]` rather than a rebound JSON tree (`CashfreeWebhookController.java:22-26`). The timestamp is not checked for skew, so a captured valid body can be replayed. Settlement updates are conditional, so a replay after success does not pay twice. A replay of a failure before a success can mark `FAILED` while the order is still `PAYMENT_PENDING`. Confidence: High.

Return URL. Anyone who knows a Cashfree order id can trigger a read against Cashfree. Money moves only when Cashfree reports `PAID` or a closed status. The handler hides failures from the browser. The redirect target is a fixed app scheme plus the query string, so a crafted `order_id` is reflected into the `Location` header. Confidence: High for the code path.

Delivery OTP. Issued with `SecureRandom`, stored in clear text, and included on the customer order payload from checkout onward, not only at the door (`OrderService.java:529`, `DeliveryOtp.java:20-21`). Admin order detail and the prescription desk also return it. Rider JSON strips it. Five wrong tries lock delivery with no admin unlock in this module. The attempt counter commits in its own transaction, which is what stops a rollback from erasing guesses.

Claim. Any rider account that knows an assigning order id can claim it. The list is filtered by radius. The claim method is not (`RiderOrderService.java:141-147` versus `113-126`). The read method also returns any unassigned `ASSIGNING_RIDER` order to any rider.

Payment session. `sessionId` is on the customer order while payment is pending. Admin order detail removes it. The prescription detail does not (`StaffOrderService.java:72-77` versus `423-427`).

SQL. The store methods that were read bind parameters. Admin search uses `ESCAPE '\\'` and `PageQuery.like` strips `%` and `_` (`PageQuery.java:32-37`, `OrderStore.java:167-176`). The admin query still searches customer phone and name. That is intentional for the desk and it returns those fields.

WebSocket. Origin patterns are `*` (`OrderTrackConfiguration.java:16`). The token travels in the first frame, not in the upgrade. Frames must arrive within 5 seconds. Status frames are built by string concatenation of the status value (`OrderTrackHub.java:80-81`). Status values written by this module are the constants in `OrderRules`, which are constrained again by the check constraint. User-supplied `status_note` is not placed in that frame.

Documents. Parcel and prescription reads go through `DocumentStore.get` after an auth check. Object keys are not taken from the client on read. The parcel key is built from the order UUID.

Secrets. `medmate.cashfree.secret` and `medmate.maps.api-key` stay in configuration. They were not copied into this document.

## 9. Testing and Quality

Module tests are JUnit. None of the 20 files declare `@WebMvcTest` or `@SpringBootTest`. They construct rules and services with mocks. Names below are the test methods that were listed, not a line-by-line reading. The files themselves are listed under `files_not_reviewed`.

| Test file | What the method names cover |
| --- | --- |
| `OrderRulesTest` | One-step flow, 100 m arrival, Rx initial status, decision parsing, cancel set, ETA formula |
| `AdminOrderRulesTest` | Filter defaults and rejected filters |
| `OrderSplitRulesTest` | One pharmacy, and rounding onto the last pharmacy |
| `OrderRefundRulesTest` | Fee kept, refund id format |
| `RideOfferRulesTest` | Nearest inside radius, tie on order id, 300 second denial |
| `OfferWaveRulesTest` | Empty near wave, 45 second wait, grace, retry. Also a unique-index helper assertion |
| `RiderPayTest` | Per-order plus per-km, drop area, push map, haversine fallback |
| `CodCollectionTest` | One-rupee minimum, collection versus checkout |
| `DeliveryOtpTest` | Four-digit issue and exact match |
| `DeliveryHandoverTest` | Family name required, customer name rejected |
| `CashfreeNoticesTest` | Signed success and bad signature |
| `FixQueueTest` | Latest fix wins |
| `OrderCancelRefundTest` | COD not refunded, unpaid not refunded, paid refund minus fee, split slice uses checkout payment |
| `OrderCollectionTest` | COD webhook does not move status, failed COD leaves the QR, short payment |
| `RiderCollectionTest` | Unpaid COD cannot be delivered, QR reuse, closed QR opens a new Cashfree id |
| `RiderDeliveryWalletTest` | Deliver credits locked earn; empty earn does not credit 35 |
| `RiderParcelPhotoTest` | Jpeg save, rejected photo, file name trimming |
| `RideOfferControllerTest` | Customer cannot poll, offline poll, attach, radius, deny hold, approve claims, expired offer, unknown deny |
| `StaffOrderControllerTest` | Admin list filters, bad page, unknown status, detail without session, parcel bytes, compliance forbidden |
| `AssignmentSyncTest` | A rolled-back assignment is not applied |

Not covered by a test whose name was found in this module: checkout HTTP, customer payment confirm and reopen, webhook controller, return URL redirect, pharmacy decision, admin prescription decision, OTP lock at 5, claim without an offer earning zero, and the scheduler lease. `OrderIT` in the app module walks an Rx order through admin, pharmacy, and rider, plus cancel and a multi-pharmacy checkout. `OfferTrackingIT` covers near-rider offer and customer tracking. `OrderTrackExpiryIT` covers an expired socket token. Those three files were not read line by line.

Code comments that describe behavior match the branches that were read (`OrderRules` header, `OrderRefundRules`, `CashfreeReturnController`). `canReach` and `closeExhausted` are unused from production (section 10). `OrderTrackingService.fresh` returns the same fix on both branches (`OrderTrackingService.java:100-111`).

No `TODO` or `FIXME` in this module's `src`.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-ORDERS-022 | data integrity | Cancelling a `PAYMENT_PENDING` order refunds only when Cashfree already reports `PAID`. A later success webhook sees the order is no longer `PAYMENT_PENDING` and returns without settling and without refunding | `OrderService.java:366-375`, `406-415`, `275-279` | Critical | The customer can pay a cancelled checkout and the money stays with Cashfree | On a paid webhook for a `CANCELLED` order, refund the capture. Until then, do not cancel while a session can still succeed |
| GAP-ORDERS-001 | rule inconsistency | `POST .../claim` never writes `rider_earn_rupees`. Only ride-offer approve does. `riderEarn` drops a null or zero value, so deliver does not credit the wallet | `RiderOrderService.java:141-163`, `RideOfferService.java:101-102`, `OrderStore.java:592-598` and `1089-1091` | High | A rider who claims from the open list can finish the delivery and earn nothing | Write the same earn figure on every successful claim |
| GAP-ORDERS-002 | missing functionality | Five wrong OTPs lock delivery forever. No staff route resets `delivery_otp_attempts` or issues a new code | `DeliveryOtp.java:11`, `RiderOrderService.java:319-324` | High | The order cannot be marked delivered | Add a reset that support or the customer can trigger, and name who may do it |
| GAP-ORDERS-003 | data integrity | Stock is decremented only when the pharmacy accepts. Checkout does not reserve quantity | `OnlineInvoiceService.java:81-84`, checkout path has no stock call | High | Two customers can check out the last unit. The second accept fails with 409 after the customer has already paid or waited | Reserve at checkout or tell the customer the accept can still fail for stock |
| GAP-ORDERS-004 | missing functionality | Rider search never closes. `OfferWaveRules` always returns `close = false`. `closeExhausted` has no production caller. The customer cannot cancel after `ASSIGNING_RIDER`, and nothing reassigns a rider who stops | `OfferWaveRules.java:16-38`, `OrderOfferStore.java:182-207`, `OrderRules.java:42` | High | An accepted order can sit with no rider, or with a rider who never advances, until someone changes the database | Define a timeout, a pharmacy cancel, and a reassignment |
| GAP-ORDERS-005 | security | Claim and rider read of an unassigned order do not check radius, a fresh fix, or that the rider is online. The list does | `RiderOrderService.java:129-138` and `141-147` versus `113-126` | High | Any rider account that learns an order id can take it | Enforce the same gates on read and claim |
| GAP-ORDERS-006 | missing functionality | The sealed-parcel photo is stored and shown to admin, and it is not required before `on-the-way` | `RiderOrderService.java:177-216` | Medium | A rider can leave the pharmacy with no photo | Make the photo a condition of `on-the-way` if the operation requires it |
| GAP-ORDERS-007 | missing functionality | The pharmacy list is only `CONFIRMATION_PENDING`. After accept, the order disappears from that list. Read-by-id still works | `StaffOrderService.java:147-152` and `270-273` | Medium | The pharmacy cannot see in-progress or completed online orders from the list | Add a status filter if the desk needs history |
| GAP-ORDERS-008 | security | Webhook HMAC does not reject an old timestamp | `CashfreeNotices.java:23-27` | Medium | A captured body can be replayed. Repeat paid is a no-op. A failure replay can mark `FAILED` before settle | Reject timestamps outside a few minutes, then keep the conditional updates |
| GAP-ORDERS-009 | contract mismatch | The dispatch push computes earn and does not insert `rider_ride_offers`. Poll computes earn again and is what approve locks. The two figures can differ, and approve 404s if the rider never polled | `OfferDispatch.java:164-176`, `RideOfferService.java:140-149` and `94-96` | Medium | The notification amount can disagree with the amount paid, and the approve button fails without a poll | Persist one offer row in the wave that sends the push |
| GAP-ORDERS-010 | naming | `customer_order_pharmacy.payable` and `OrderViews.Pharmacy.payable` are goods only (merchandise − discount + delivery). The order `payable` includes fees | `OrderSplitRules.java:82-84`, `OrderService.java:698-706` | Medium | A client that sums pharmacy payables under-counts the customer total | Rename the field or store the fee-inclusive share |
| GAP-ORDERS-011 | resilience | Checkout has no idempotency key. Online checkout clears the cart before the customer pays. Reopen builds `{orderId}-r{epochSecond}`, so two calls in one second share a Cashfree id | `OrderService.java:118-158` and `212-221`, `V54__cashfree_payment.sql:26-28` | Medium | Double-submit can create two COD checkouts. An abandoned card payment leaves an empty cart. A same-second reopen can hit a unique violation that is not an `ApiProblem` | Accept an idempotency key, and make reopen ids unique per attempt |
| GAP-ORDERS-012 | security | Prescription detail returns `deliveryOtp` and a live `payment.sessionId`. Admin order detail strips the session and still returns the OTP, including to support | `StaffOrderService.java:72-77` and `423-427` | Medium | Support and pharmacists can read the door code and, on the prescription route, a payable session | Strip both unless a named role must see them |
| GAP-ORDERS-013 | validation | COD checkout does not require a 10-digit phone. Pharmacy accept does | `OnlineInvoiceService.java:56-58` versus checkout | Medium | A COD order can be placed and then cannot be accepted | Reject that phone at checkout |
| GAP-ORDERS-014 | performance | Customer, rider, pharmacy, and prescription lists stop at 100 with no `total`. Each customer row loads lines, pharmacies, events, address, wallet, and files | `OrderStore.java:464-468`, `471-481`, `487-500`, `658-680`, `OrderService.java:433-494` | Medium | Older orders vanish from the lists. A full page is many queries | Return a page and total, and load children in batches |
| GAP-ORDERS-015 | data integrity | This module reads and writes `prescription_upload`, `bill`, `account`, and `pharmacy` with its own SQL | `OrderStore.java:529-544`, `697-707`, `775-789`, `858-864` | Medium | A schema change in those modules can break orders without a compile error | Call the owning module's store or a named read model |
| GAP-ORDERS-016 | dead code | `OrderRules.canReach` is used only from tests. `OrderOfferStore.closeExhausted` has no production caller. `OfferWaveRules.Decision.close` is always false, and `OfferDispatch` returns early when it is true | `OrderRules.java:94-101`, `OrderOfferStore.java:182`, `OfferWaveRules.java:21-37`, `OfferDispatch.java:103-105` | Low | The exhaust path cannot run. A later editor can think the search gives up | Delete the unused path or call it from the scheduler |
| GAP-ORDERS-017 | error handling | The Cashfree return URL swallows every runtime exception, including amount mismatch and gateway failure | `CashfreeReturnController.java:32-36` | Low | The app opens as if nothing failed. The webhook or confirm call has to finish the job | Log the failure with the request id and the Cashfree order id, still redirect |
| GAP-ORDERS-018 | resilience | Maps calls time out at 1 second and fall back to haversine. A full dispatch queue drops that poke | `HttpRoadMatrix.java:32-33` and `55-57`, `OfferScheduler.java:86-91` | Low | ETA and offer ranking can be straight-line under load. The next poke retries | Keep the fallback, and alert on `rider.offer.zero` and queue warnings |
| GAP-ORDERS-019 | logging | Status changes, refunds, claims, OTP failures, and webhook rejections are not logged in this module. There is no actor on `customer_order_event`. The zero-offer metric is not exposed | Section 7, `application.yml:29-33` | Low | A disputed cancel or claim has status history and no user id | Log the action, the order id, and the actor id. Leave out OTP, phone, and session id |
| GAP-ORDERS-020 | rule inconsistency | An assigning order with no pharmacy coordinates is shown to every online rider with a fresh fix | `RiderOrderService.java:113-126` | Low | Riders far from the pharmacy see an order the pin-based search cannot rank | Hide orders that have no pin, which already matches the `NO_PIN` offer row |
| GAP-ORDERS-021 | hardcoded | The return redirect is fixed to `medmate-pharmacycustomer://payment/return?order_id=`. Dispatch defaults are duplicated in YAML and in `DispatchSettings` | `CashfreeReturnController.java:21`, `DispatchSettings.java:17-22`, `application.yml:57-62` | Low | A second app scheme needs a code change. Drift between YAML and fallback is easy | Read the app return scheme from configuration |

GAP-ORDERS-022 is Critical: a capture that lands after cancel is dropped. Other payment updates are conditional, and the webhook rejects a bad signature.

`medmate-server-java.mdc` says not to add Flyway. This module owns Flyway scripts `V46` through `V72`. That is a standing project exception already called out in the inventory, not a behavior bug. Confidence: High that the scripts exist.

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-ORDERS-001 | Should a rider who claims from the open list earn the same amount as a rider who approves a ride offer? |
| OQ-ORDERS-002 | Who may reset a locked delivery OTP, and is the customer told a new code? |
| OQ-ORDERS-003 | How long may an order stay in `ASSIGNING_RIDER` before it is cancelled and refunded? |
| OQ-ORDERS-004 | Is the sealed-parcel photo mandatory before the rider leaves the pharmacy? |
| OQ-ORDERS-005 | Should the pharmacy desk list orders after acceptance, or only the confirmation queue? |
| OQ-ORDERS-006 | Is keeping the platform fee on every prepaid cancellation the commercial rule for both customer cancel and pharmacy or admin reject? The code does that. |
| OQ-ORDERS-007 | Should support staff see the delivery OTP on the admin order detail? |
| OQ-ORDERS-008 | For a card checkout that the customer never finishes, should the cart stay until payment settles? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Checkout | One customer submit. `checkout_id` groups the pharmacy slices that came from it |
| Slice | One pharmacy's share. COD creates the slice rows at checkout. Card and UPI create them after payment |
| Carrying | `RIDER_ASSIGNED`, `RIDER_ARRIVED_PHARMACY`, `RIDER_ON_THE_WAY`, `RIDER_ARRIVED_CUSTOMER` |
| Ride offer | A row in `rider_ride_offers` for one rider. Not a row in the offers module, which is in-store promotions |
| Wave | `NEAR`, `WIDE`, `GRACE`, or `WIDE_RETRY` on `order_offers` |
| Collection | A Cashfree UPI session opened at the door for COD. It does not move `status` |
| Goods payable | Merchandise − discount + delivery. Stored on `customer_order_pharmacy.payable` |

### Files reviewed

All 46 `src/main/java` files listed in section 3, all 17 Flyway scripts in this module, and `pharmacy_server_orders/pom.xml`.

Also read for behavior this module calls: `IdentityConfiguration.java` (security chain), `JwtFilter.java`, `PharmacyGateFilter.java`, `Current.java`, `Access.java`, `CustomerAccess.java`, `PharmacyPermissions.java` (the two online-order keys), `CashfreeSignature.java`, `CashfreePayments.java` (open, read, refund, QR), `CashfreeOptions.java`, `CartService.checkoutView`, `OnlineInvoiceService.java`, `OnlineInvoiceRules.invoicePayable`, `WalletService.onOrderPlaced`, `WalletRules` credit constants, `PushCopy.orderStatus` and `paymentCollected`, `PushDispatch.java`, `RiderLocationRules` fresh window, `RiderLiveConfiguration` dispatch pool, `RiderWalletService.creditEarn`, `ApiExceptionHandler.java`, `ApiProblem.java`, `PageQuery.java`, `application.yml` dispatch, tracking, and Cashfree keys, `application-local.yml` catalog URL, `application-identity-it.yml` empty Cashfree ids, `OpenSecurityConfig.java`.

### Test method names scanned, files not read line by line

The 20 files under `pharmacy_server_orders/src/test`, plus `pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/orders/OrderIT.java`, `OfferTrackingIT.java`, and `pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/riders/OrderTrackExpiryIT.java`.

`target/` and generated sources were ignored.
