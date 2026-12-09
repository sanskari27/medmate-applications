# Module: Cart

Evidence date: 2026-12-08. Scope is `apps/pharmacy_server/pharmacy_server_cart` (artifact `in.medmate:pharmacy_server_cart`) plus the call sites and config that change cart behavior. Behavior below is what the code does. Confidence is High unless a sentence says otherwise.

`POST /api/v1/customer/cart/checkout` is not a cart route. It is `OrderController` in the orders module (`apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderController.java:26`). This document names that route only as a caller of `CartService.checkoutView` and `CartStore.clear`.

## 1. Overview

A customer keeps one shopping cart: products and quantities, an optional set of pharmacies, a coupon code, a payment method, a delivery type, and one prescription upload. Each time the cart is read, the server prices it from current pharmacy online prices and stock, groups the lines into a small set of pharmacy combinations that can fill the whole cart, and says whether checkout is allowed.

The module is a Spring Boot library inside the single `pharmacy_server_app` process. Java 21 and Spring Boot 3.5.6 (`apps/pharmacy_server/pom.xml:9-10`, `apps/pharmacy_server/pom.xml:52`). HTTP controllers delegate to `CartService`. Quantity, pharmacy, payment, and delivery checks live in `CartRules`. Pharmacy combinations live in `StackRules`. Persistence is JDBC through `JdbcClient` on Postgres, not JPA. Schema changes are Flyway scripts in this module, plus one column added by the prescriptions module. Card and UPI availability, and the payment calls other modules make, go through `CashfreePayments` to Cashfree's HTTPS Payment Gateway API. There is no message broker and no scheduled job in this module.

Module owner: not found in code. No `CODEOWNERS` file. Git history for `apps/pharmacy_server/pharmacy_server_cart` attributes the commits on this path to Sanskar. The latest is `4a4690a` on 2026-12-08, message "Add refund functionality for prepaid orders".

Maturity: unit tests and one full-process `CartIT` are present. A search for `TODO`, `FIXME`, and `HACK` under this module returned no matches. Main Java is 2,136 lines across the module sources; tests are 606 lines (counts from `wc` on `src/main/**/*.java` and `src/test/**/*.java`).

## 2. Where It Is Used (Consumers and Dependencies)

The cart controller exposes nine routes under `/api/v1/customer/cart`. They match the route appendix in `docs/modules/_module-inventory.md` (cart section). No extra cart route was found, and no appendix cart row is missing. The controller is registered only when the Spring profile is `local`, `prod`, or `identity-it` and `medmate.catalog.url` is set (`CartController.java:15-18`). On any other profile the cart routes are not registered.

Inbound callers:

| Caller | What it invokes | Evidence |
| --- | --- | --- |
| Customer HTTP client | The nine cart routes | `CartController.java:26-68` |
| `orders` `OrderService.place` | `CartService.checkoutView`, then `CartStore.clear` after the order rows are inserted. On the card/UPI path, `clear` runs after `CashfreePayments.openOrder` returns and before the transaction commits | `OrderService.java:79`, `OrderService.java:118`, `OrderService.java:155-158` |
| `orders` `OrderService` | `CashfreePayments.openOrder`, `readOrder`, `refund`, `secret`, `environment` | `OrderService.java:155`, `164`, `195`, `213`, `236`, `402`, `413`, `838` |
| `orders` `RiderOrderService` | `CashfreePayments.readOrder`, `upiQr`, `openOrder` | `RiderOrderService.java:250`, `259`, `285`, `294` |
| `orders` `CashfreeNotices` | `CashfreeSignature.matches` (webhook signature). The webhook route itself is orders | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/cashfree/CashfreeNotices.java:25` |
| `prescriptions` `PrescriptionService.addToCart` | `CartStore.ensure`, `lines`, `saveLine`, `attachPrescription`, then `CartService.get`. HTTP route is `POST /api/v1/customer/prescription-uploads/{id}/cart` | `PrescriptionService.java:133-155`, `PrescriptionController.java:57-58` |
| `prescriptions` `MedicineRequestService.addToCart` | `CartStore.ensure`, `lines`, `saveLine`, then `CartService.get`. Does not attach a prescription. HTTP route is `POST /api/v1/customer/medicine-requests/{id}/cart` | `MedicineRequestService.java:152-165`, `MedicineRequestController.java:51-52` |
| `prescriptions` `PrescriptionStatusReader` | Implements `CartPrescriptionReader` | `PrescriptionStatusReader.java:15-28` |

`CartService.get` does not insert a cart row. A first `GET` for a customer with no row returns an empty cart (`CartService.java:204-207`). Rows are created by `CartStore.ensure`, which the mutating cart methods and the two "add to cart" callers run (`CartStore.java:41-50`).

Outbound:

| Dependency | What cart uses it for | Evidence |
| --- | --- | --- |
| `shared` | `ApiProblem` thrown as `ProblemDetail` | `CartService.java:731-732`, `ApiExceptionHandler.java:17-22` |
| `identity` | `Current.require` reads the JWT principal. `JwtFilter` and `PharmacyGateFilter` run in front of the routes on `local`, `prod`, and `identity-it` | `CartController.java:28`, `IdentityConfiguration.java:90-126` |
| `customer` | Customer-only check, selected delivery address, nearby pharmacies, delivery charge | `CartService.java:725-728`, `212`, `527-528`, `299` |
| `coupons` | `CouponService.quoteFor` | `CartService.java:147`, `280-282`, `308-309` |
| `stock` | `StockStore.onlineListings` for online MRP, online price, and available quantity | `CartService.java:542` |
| `catalog` | `CatalogStore.findMany` for name, image, prescription flag, and "product exists" | `CartService.java:625`, `644`, `681`, `693` |
| Postgres | Tables `customer_cart`, `customer_cart_line`, `customer_cart_pharmacy` | `CartStore.java:30-38` |
| Cashfree PG | HTTPS `POST /eligibility/payment_methods`, and order, session, and refund calls used by orders and riders | `CashfreePayments.java:306-314`, `123-128`, `160`, `190`, `218-220` |

No cache product, queue, or scheduler was found in this module. Cashfree eligibility is remembered in memory on the `CashfreePayments` singleton (`CashfreePayments.java:32-34`, `293-322`).

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Customer app | HTTP `/api/v1/customer/cart/**` | Read and update the cart | `CartController.java:26-68` |
| Inbound | `orders` | In-process `checkoutView`, `CartStore.clear`, `CashfreePayments`, `CashfreeSignature` | Price a checkout, empty the cart, take or refund a Cashfree payment, verify a webhook | `OrderService.java:79`, `118`, `155-158`; `CashfreeNotices.java:25` |
| Inbound | `prescriptions` (uploads and medicine requests) | In-process `CartStore` writes and `CartService.get` | Copy approved lines into the cart | `PrescriptionService.java:133-155`, `MedicineRequestService.java:152-165` |
| Outbound | `customer` | Function calls | Address, nearby pharmacies, delivery rupees, customer role | `CartService.java:212`, `527-528`, `299`, `726` |
| Outbound | `coupons` | Function `quoteFor` | Discount for one pharmacy group | `CartService.java:308-309` |
| Outbound | `stock` | Function `onlineListings` | Sellable online price and quantity | `CartService.java:542` |
| Outbound | `catalog` | Function `findMany` | Name, image, Rx flag, existence | `CartService.java:625-694` |
| Outbound | Postgres | JDBC | Cart row, lines, chosen pharmacies | `CartStore.java:30-186` |
| Outbound | Cashfree | HTTPS JSON | Which card/UPI rails are on; payments are called by orders and riders | `CashfreePayments.java:123-128`, `306-314` |

```mermaid
flowchart LR
  App[Customer app] --> Controller[CartController]
  Controller --> Service[CartService]
  Orders[orders.OrderService] --> Service
  Orders --> Store[CartStore]
  Orders --> Cashfree[CashfreePayments]
  Rider[orders.RiderOrderService] --> Cashfree
  Notices[orders.CashfreeNotices] --> Signature[CashfreeSignature]
  Rx[prescriptions.PrescriptionService] --> Store
  Rx --> Service
  Req[prescriptions.MedicineRequestService] --> Store
  Req --> Service
  Service --> Store
  Service --> Address[customer.AddressStore]
  Service --> Nearby[customer.NearbyStore]
  Service --> Stock[stock.StockStore]
  Service --> Catalog[catalog.CatalogStore]
  Service --> Coupons[coupons.CouponService]
  Service --> Reader[CartPrescriptionReader]
  Reader --> RxStore[prescriptions.PrescriptionStore]
  Service --> Cashfree
  Store --> Db[(Postgres customer_cart)]
  Cashfree --> Pg[Cashfree PG HTTPS]
```

## 3. What It Contains

Maven module `pharmacy_server_cart`. Package `in.medmate.pharmacy_server.cart`. Dependencies: `shared`, `identity`, `customer`, `coupons`, `stock`, `catalog`, plus `spring-boot-starter-web` and `spring-boot-starter-jdbc` (`pom.xml:16-54`).

| File | Purpose |
| --- | --- |
| `web/CartController.java` | Nine customer routes. Delegates. No branching. |
| `web/CartService.java` | Auth check, writes, pricing, stacks, blockers, payment and delivery lists. |
| `web/CartViews.java` | JSON response records. |
| `web/CartOptions.java` | `medmate.cart` payment flags and fee amounts. |
| `web/CartConfiguration.java` | Enables `CartOptions` and `CashfreeOptions` on `local`, `prod`, `identity-it`. |
| `web/CartPrescriptionReader.java` | Interface. Cart stores an upload id; status is read from prescriptions. |
| `CartRules.java` | Input checks, payment and delivery constants, group payable. |
| `StackRules.java` | Minimal pharmacy stacks, cap, assignment. |
| `store/CartStore.java` | JDBC for the three cart tables. Profile `local`, `prod`, `identity-it`. No in-memory store. |
| `cashfree/CashfreePayments.java` | Cashfree HTTP client, eligibility cache, order, UPI QR, refund. |
| `cashfree/CashfreeOptions.java` | `medmate.cashfree` credentials and URLs. |
| `cashfree/CashfreeModes.java` | Parses eligibility JSON into card and UPI flags. |
| `cashfree/CashfreeSignature.java` | HMAC-SHA256 of `timestamp + raw body`, Base64. |
| `db/migration/V35__customer_cart.sql` | Creates the three tables. |
| `db/migration/V45__cart_payment_method.sql` | Adds `payment_method`. |
| `db/migration/V47__cart_delivery_type.sql` | Adds `delivery_type`. |
| `src/test/java/.../CartRulesTest.java` | Line, pharmacy, payment, delivery, prescription parsing; flat coupon quoted twice. |
| `src/test/java/.../StackRulesTest.java` | Stack ranking, caps, assignment, delivery. |
| `src/test/java/.../web/CartControllerTest.java` | Standalone MockMvc for role, empty cart, payment and delivery rejection. |
| `src/test/java/.../cashfree/*Test.java` | QR parse, refund status, phone digits, option binding, gateway status. |
| `pharmacy_server_app/.../cart/CartIT.java` | Full-process cart against Postgres. Not inside this module. |

`prescription_upload_id` is added by prescriptions, not by a cart script: `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/resources/db/migration/V40__prescription_upload.sql:44-45`.

Scheduled jobs, listeners, and message consumers owned by this module: none. Not found in code.

Configuration the module binds:

| Key | Value in repo config | If the key is absent |
| --- | --- | --- |
| `medmate.cart.fees.handling-fee` | `5.00` | `0.00` |
| `medmate.cart.fees.platform-fee` | `10.00` | `0.00` |
| `medmate.cart.fees.tax-total` | `0.00` | `0.00` |
| `medmate.cart.fees.cod-fee` | `0.00` | `0.00` |
| `medmate.cart.fees.instant-fee` | `25.00` | `0.00` |
| `medmate.cart.payment.cod` | Not set in YAML | Enabled (`null` means on) |
| `medmate.cart.payment.card` | Not set in YAML | Disabled (`null` means off) |
| `medmate.cart.payment.upi` | Not set in YAML | Disabled (`null` means off) |
| `medmate.cashfree.app-id` | `${CASHFREE_APP_ID:}` | Blank, so Cashfree is not configured |
| `medmate.cashfree.secret` | `${CASHFREE_SECRET:}` | Blank. Value not copied here |
| `medmate.cashfree.notify-url` | `${CASHFREE_NOTIFY_URL:https://pharmacy-server.medmate.in/webhooks/cashfree}` | That HTTPS default |
| `medmate.cashfree.return-url` | `${CASHFREE_RETURN_URL:https://pharmacy-server.medmate.in/payments/cashfree/return?order_id={order_id}}` | That HTTPS default |
| `medmate.catalog.url` | Set on `local` and `prod` profiles | Cart controller, `CartService`, and `CashfreePayments` beans are not created |

Fee numbers: `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:46-52`. Null-to-zero: `CartOptions.java:36-58`. Payment defaults: `CartOptions.java:12-20`. Cashfree keys: `application.yml:65-69`. Catalog gate: `CartController.java:17`, `application-local.yml:27-28`, `application-prod.yml:38-39`. `identity-it` does not put a catalog URL in its YAML; `CartIT` registers one through `CatalogDatabase.register` (`CartIT.java:37-39`).

`CartIT` overrides the fees so its payable assertions do not follow production defaults: tax, platform, and handling `0.00`, cod `20.00`, instant `25.00` (`CartIT.java:40-45`).

## 4. Interfaces: Requests and Responses

### 4.1 Shared HTTP rules

All nine methods return `CartViews.Cart` with HTTP 200. There is no `@ResponseStatus`, so PUT and DELETE are 200 with a body, not 204 (`CartController.java:26-68`). Success content type is JSON from Jackson record names. There is no API version header. The path prefix is `/api/v1`.

Auth, on profiles `local`, `prod`, and `identity-it`:

1. `JwtFilter` runs first (`IdentityConfiguration.java:125`). No `Authorization` header: the filter does not reject; it continues (`JwtFilter.java:38-41`). A `Bearer` token that does not parse, or a disabled account, is 401 `Session was not accepted` (`JwtFilter.java:44-52`, `65-72`). Detail for a missing account is the same string (`JwtFilter.java:56-57`).
2. Spring Security then requires an authenticated user. Cart paths are not in the `permitAll` list (`IdentityConfiguration.java:97-115`). Missing authentication is 401 title `Unauthorized`, detail `Sign in is required` (`IdentityConfiguration.java:116-122`).
3. `PharmacyGateFilter` blocks only `PHARMACY` accounts that are not approved, and cart paths are not on its allow list (`PharmacyGateFilter.java:27-33`). A customer is not blocked here. An unapproved pharmacy account that somehow called cart receives 403 `Pharmacy is not approved` before the controller.
4. `Current.require` returns 401 `Sign in is required` when the principal is not an `AccountPrincipal` (`Current.java:12-16`).
5. `CartService.requireCustomer` returns 403 title `Forbidden`, detail `This action is not allowed.` unless the account type is `CUSTOMER` and the account is not disabled (`CartService.java:725-728`, `CustomerAccess.java:10-12`). Disabled customers are already rejected by the JWT filter, so this disabled check is a second gate. Confidence High that both gates exist.

`OpenSecurityConfig` permits every request and is active only when the profile is not `local`, not `prod`, and not `identity-it` (`OpenSecurityConfig.java:12-19`). The cart controller is not loaded on those profiles, so that chain does not serve cart.

There is no role finer than `AccountType.CUSTOMER`. No pharmacy permission key is checked. The cart is always the caller's account. There is no cart id in the path, so one customer cannot address another customer's cart through these routes.

Error body for `ApiProblem` and for the security filters is a problem document with `type` `about:blank`, `title`, `status`, `detail`, and `requestId` (`ApiExceptionHandler.java:17-22`, `ProblemResponses.java:21-28`). `requestId` comes from the `X-Request-Id` header or a generated id (`RequestIds.java:8-9`, `RequestIdFilter.java:24-26`).

Malformed JSON and a missing body on a route that requires `@RequestBody` are not mapped by cart code. `spring.mvc.problemdetails.enabled` is true (`application.yml:21-23`). `ApiExceptionHandler` rethrows `ErrorResponse` (`ApiExceptionHandler.java:35-37`). Those responses are Spring MVC problem details. The detail text is not chosen by this module.

An uncaught exception, including a database foreign-key failure, becomes 500 title `Unexpected error`, detail `Unexpected error` (`ApiExceptionHandler.java:40-44`).

Pagination, sorting query params, filtering query params, idempotency keys, and rate limits: not found on these nine routes. Ordering that does exist is fixed in code: lines by `product_id` (`CartStore.java:59`), chosen pharmacy ids by `pharmacy_id` (`CartStore.java:113`), response pharmacies by distance then id (`CartService.java:380-382`), stacks by the rank in section 5. PUT of a line is an upsert (`CartStore.java:91`). Repeating the same PUT replaces quantity. It is not an idempotency-key protocol.

Headers on every route: `Authorization: Bearer <access token>` as above. `X-Request-Id` is optional and is echoed by `RequestIdFilter`. It is not required by the controller.

### 4.2 Cart response body

Returned by every successful cart route. Money fields are decimal strings with scale 2 (`CartService.java:718-722`). Types below are the JSON types.

| Field | Type | Required in the body | Notes |
| --- | --- | --- | --- |
| `lines` | array of Line | Always present, may be empty | Stored lines, ordered by product id |
| `lines[].productId` | string | Yes | |
| `lines[].name` | string | Yes | Display name, else product name, else the product id |
| `lines[].image` | string or null | Always the key | First non-blank catalog image, else null |
| `lines[].qty` | number | Yes | Integer 1–99 |
| `lines[].assignedPharmacyId` | string (UUID) or null | Always the key | Null when the line is not filled by the selected stack |
| `lines[].onlineMrp` | string or null | Always the key | Null when not filled |
| `lines[].onlinePrice` | string or null | Always the key | Null when not filled |
| `lines[].lineTotal` | string or null | Always the key | `onlinePrice * qty`, half up, scale 2 |
| `lines[].available` | boolean | Yes | True only when the assigned offer still has `availableQty >= qty` |
| `lines[].requiresPrescription` | boolean | Yes | Drug catalog flag. FMCG is false. Unknown product is false |
| `lines[].alternatives` | array | Yes | Offers with enough quantity, nearest first |
| `lines[].alternatives[].pharmacyId` | string (UUID) | Yes | |
| `lines[].alternatives[].pharmacyName` | string | Yes | |
| `lines[].alternatives[].distanceKm` | number | Yes | |
| `lines[].alternatives[].onlineMrp` | string | Yes | |
| `lines[].alternatives[].onlinePrice` | string | Yes | |
| `lines[].alternatives[].qtyAvailable` | number | Yes | JSON name is `qtyAvailable` (`CartViews.java:18`) |
| `lines[].alternatives[].deliveryCharge.amount` | string | Yes | |
| `lines[].alternatives[].deliveryCharge.distanceKm` | number | Yes | |
| `stacks` | array | Yes | At most 5. Empty when any line is unfulfillable or the cart is empty |
| `stacks[].rank` | number | Yes | 1-based position after ranking |
| `stacks[].pharmacyCount` | number | Yes | |
| `stacks[].pharmacies` | array of StackPharmacy | Yes | |
| `stacks[].estimatedTotal` | string | Yes | Sum of that stack's group payables. Coupon discount is included only for the selected stack |
| `stacks[].selected` | boolean | Yes | |
| `stacks[].pharmacies[].pharmacyId` | string (UUID) | Yes | |
| `stacks[].pharmacies[].name` | string or null | Always the key | |
| `stacks[].pharmacies[].distanceKm` | number or null | Always the key | |
| `stacks[].pharmacies[].assignedProductIds` | array of string | Yes | |
| `stacks[].pharmacies[].merchandise` | string | Yes | |
| `stacks[].pharmacies[].deliveryCharge` | object or null | Always the key | Null when distance is null. Shape is `amount`, `distanceKm` |
| `stacks[].pharmacies[].discount` | string | Yes | `0.00` unless this stack is selected and the coupon quotes |
| `stacks[].pharmacies[].problem` | string or null | Always the key | Coupon problem for this group, or null |
| `stacks[].pharmacies[].payable` | string | Yes | Group payable. `0.00` scale when the group has no assigned lines |
| `unfulfillableItems` | array of string | Yes | Product ids no pharmacy in the pool can cover. When this is non-empty, `stacks` is empty |
| `pharmacies` | array | Yes | Every pharmacy that had an offer, nearest first. This list is not the priced stack |
| `pharmacies[].pharmacyId` | string (UUID) | Yes | |
| `pharmacies[].name` | string or null | Always the key | Null when the pharmacy cannot cover any line at the requested quantity |
| `pharmacies[].distanceKm` | number or null | Always the key | Null when not eligible |
| `pharmacies[].recommended` | boolean | Yes | Same value as `selected` on this object |
| `pharmacies[].selected` | boolean | Yes | True when the pharmacy is in the selected stack |
| `pharmacies[].eligible` | boolean | Yes | True when it can fill at least one line |
| `pharmacies[].productIds` | array of string | Yes | Product ids it can fill |
| `pharmacies[].assignedProductIds` | array of string | Yes | From the selected stack only |
| `pharmacies[].merchandise` | string | Yes | `0.00` when the pharmacy is not in the selected stack |
| `pharmacies[].deliveryCharge` | object or null | Always the key | |
| `pharmacies[].discount` | string | Yes | Always `0.00` in this list |
| `pharmacies[].problem` | null | Always the key | Always null in this list |
| `pharmacies[].payable` | string | Yes | Always `0.00` in this list |
| `coupon` | object or null | Always the key | Null when no code is stored |
| `coupon.code` | string | Yes when `coupon` is present | Stored uppercase code |
| `coupon.problem` | string or null | Always the key when present | `Coupon is not recognised` when a later quote cannot find the code. Other coupon problems are on the stack pharmacy, not here |
| `prescription.required` | boolean | Yes | True when any line is a prescription drug |
| `prescription.items` | array | Yes | One entry per prescription line |
| `prescription.items[].itemId` | string | Yes | Product id |
| `prescription.items[].status` | string | Yes | `NOT_UPLOADED`, `PENDING_VERIFICATION`, `VERIFIED`, or `REJECTED` |
| `totals.currency` | string | Yes | Always `INR` |
| `totals.merchandise` | string | Yes | Sum of selected groups |
| `totals.delivery` | string | Yes | Sum of selected groups that have assigned lines |
| `totals.discount` | string | Yes | Sum of selected group discounts |
| `totals.taxTotal` | string | Yes | Configured flat amount |
| `totals.platformFee` | string | Yes | Configured flat amount |
| `totals.handlingFee` | string | Yes | Configured flat amount |
| `totals.codFee` | string | Yes | Configured cod fee when method is `COD`, else `0.00` |
| `totals.instantFee` | string | Yes | Configured instant fee when type is `INSTANT`, else `0.00` |
| `totals.payable` | string | Yes | Merchandise − discount + delivery + the five fee fields |
| `paymentMethods` | array of 3 | Yes | Order: `COD`, `CARD`, `UPI` |
| `paymentMethods[].type` | string | Yes | |
| `paymentMethods[].enabled` | boolean | Yes | |
| `paymentMethods[].reason` | string or null | Always the key | Null when enabled. Null for `COD` even when COD is disabled. Otherwise `COMING_SOON`, `UNAVAILABLE`, or `NOT_ENABLED` |
| `deliveryTypes` | array of 2 | Yes | `STANDARD` then `INSTANT`. Both `enabled: true` |
| `deliveryTypes[].type` | string | Yes | |
| `deliveryTypes[].enabled` | boolean | Yes | Always true |
| `deliveryTypes[].fee` | string | Yes | `0.00` for standard. Instant fee amount even when instant is not selected |
| `deliveryTypes[].reason` | null | Always the key | Always null |
| `selectionSource` | string | Yes | `chosen` or `recommended` |
| `notice` | string or null | Always the key | `Select a delivery address` when no address is selected, else null |
| `checkoutAllowed` | boolean | Yes | True only when `checkoutBlockers` is empty |
| `checkoutBlockers` | array of string | Yes | See BR-CART-034 |
| `paymentMethod` | string or null | Always the key | `COD`, `CARD`, `UPI`, or null |
| `deliveryType` | string or null | Always the key | `STANDARD`, `INSTANT`, or null |
| `prescriptionUploadId` | string (UUID) or null | Always the key | |

`CartViews.Coupon` (`code`, `discount`, `problem`) is not used by `CartService`. The response uses `CouponAttachment` (`code`, `problem`) (`CartViews.java:34`, `CartViews.java:65`).

Example below is calculated from the pricing rules and the production fee values in `application.yml:48-52`, using the online price `90.00` that `CartIT` inserts (`CartIT.java:297`). It was not captured from a server running the production fee values. `CartIT` pins platform and handling to `0.00` and then observes coupon payable `220.00`, COD payable `290.00`, and instant payable `315.00` (`CartIT.java:148-151`, `266-280`). With production fees, the same merchandise `270.00` and discount `50.00` and zero delivery produce payable `235.00` before COD and instant (`270 - 50 + 0 + 0 + 10 + 5`). Confidence High on the formula. Confidence High that production YAML holds those fee numbers. The combined example itself was not executed.

```json
{
  "lines": [
    {
      "productId": "CART1",
      "name": "Crocin",
      "image": null,
      "qty": 2,
      "assignedPharmacyId": "00000000-0000-4000-8000-000000000001",
      "onlineMrp": "100.00",
      "onlinePrice": "90.00",
      "lineTotal": "180.00",
      "available": true,
      "requiresPrescription": true,
      "alternatives": []
    }
  ],
  "totals": {
    "currency": "INR",
    "merchandise": "180.00",
    "delivery": "0.00",
    "discount": "0.00",
    "taxTotal": "0.00",
    "platformFee": "10.00",
    "handlingFee": "5.00",
    "codFee": "0.00",
    "instantFee": "0.00",
    "payable": "195.00"
  },
  "checkoutAllowed": false,
  "checkoutBlockers": ["PRESCRIPTION_REQUIRED", "SELECT_PAYMENT_METHOD", "SELECT_DELIVERY_TYPE"]
}
```

Blocker order in code is empty cart, address, stack, payment, delivery, prescription (`CartService.java:404-421`). The example above lists three of those codes, not their array order.

### 4.3 `GET /api/v1/customer/cart`

Read the caller's cart. Does not create a row.

| Input | Value |
| --- | --- |
| Method and path | `GET /api/v1/customer/cart` |
| Auth | Section 4.1. Customer account |
| Headers | `Authorization`. Optional `X-Request-Id` |
| Path, query, body | None |

Success: 200 and the Cart body in section 4.2.

Errors from this method after authentication: 403 when the account is not a customer (`CartControllerTest.java:59-63`). No 400 from the cart service on GET. Database and catalog failures fall through to 500.

An empty cart with production fees still adds handling `5.00` and platform `10.00`, so `totals.payable` is `15.00` while `checkoutAllowed` is false (`EMPTY_CART`, and `SELECT_ADDRESS` when no address is selected). `CartControllerTest` uses null fees, which become `0.00`, and checks the address notice (`CartControllerTest.java:51-54`, `67-79`). It does not assert the production payable.

Paging and idempotency: not applicable. One resource, no write.

### 4.4 `PUT /api/v1/customer/cart/lines`

Insert or replace one line, then return the cart.

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `productId` | string | Required | Trimmed. Empty or longer than 80 characters is rejected. Missing or non-object body is the same error | None |
| `qty` | number | Required | JSON integral number, 1 through 99 inclusive. `1.5` and a string fail the integral check | None |

Other JSON fields are ignored. The body is a `JsonNode`, not a validated bean (`CartController.java:32`, `CartRules.java:46-64`).

Success: 200 Cart. The line quantity is the request quantity. Existing quantity is replaced (`CartStore.java:89-92`).

| Status | Title | Detail | When |
| --- | --- | --- | --- |
| 400 | Bad request | `Product is required` | Body missing as an object, or product id blank or longer than 80 |
| 400 | Bad request | `Quantity must be a whole number` | `qty` absent or not an integral number |
| 400 | Bad request | `Quantity must be from 1 to 99` | `qty` < 1 or > 99 |
| 400 | Bad request | `Product was not found` | Catalog `findMany` reports the id missing |
| 400 | Bad request | `Cart is full` | This product is not already a line and the cart already has 50 lines |
| 403 | Forbidden | `This action is not allowed.` | Not a customer |
| 401 | Unauthorized | Section 4.1 | Not signed in, or session rejected |

Replacing the quantity of a product that is already in the cart does not check the 50-line cap (`CartService.java:116-118`). Delete-and-readd of the same request is safe. A product that is not in the catalog is rejected even when a pharmacy stocks that id. Stock is not checked at save time. A line for a product with no nearby stock is stored and shows up as unavailable on the next read.

Example request: `{"productId":"CART1","qty":2}`. Example response: section 4.2.

### 4.5 `DELETE /api/v1/customer/cart/lines/{productId}`

Remove one line if it exists, then return the cart.

| Input | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `productId` path | string | Required by the path | Trimmed. No length check. No catalog check. A missing line still returns 200 | None |
| Body | none | | | |

Success: 200 Cart. The row is deleted when the pair matches (`CartStore.java:100-105`). `ensure` runs first, so a customer with no cart row gets an empty cart row as a side effect (`CartService.java:124-128`).

Errors: 401 and 403 as in section 4.1. No 404 for an unknown product. Confidence High.

Example: `DELETE /api/v1/customer/cart/lines/CART1`.

### 4.6 `PUT /api/v1/customer/cart/pharmacies`

Replace the stored pharmacy id list, then return the cart.

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `pharmacyIds` | array of strings | Required | Each entry must be textual and parse as a UUID. Duplicates are dropped, first wins. More than 20 ids is rejected. An empty array is valid and clears the choice | None |

| Status | Title | Detail | When |
| --- | --- | --- | --- |
| 400 | Bad request | `Choose pharmacies` | Body is not an object, or `pharmacyIds` is missing or not an array |
| 400 | Bad request | `Pharmacy is not valid` | An entry is not text or not a UUID |
| 400 | Bad request | `Choose fewer pharmacies` | More than 20 distinct ids |
| 500 | Unexpected error | `Unexpected error` | An id is a UUID and is not `pharmacy.id`. The insert has a foreign key and cart code does not catch it (`V35__customer_cart.sql:17`, `CartService.java:132-140`, `ApiExceptionHandler.java:40-44`). This path was not executed in a test read for this document. Confidence High that no cart handler maps it |
| 401, 403 | Section 4.1 | | |

The stored ids select a stack only when they are exactly the pharmacy set of one returned stack. Any other set, including a single pharmacy that cannot fill the cart, is kept in the database and the response falls back to the first ranked stack with `selectionSource` `recommended` (`CartService.java:257-266`, `248`). `CartIT` observes that fallback (`CartIT.java:157-159`).

Example request: `{"pharmacyIds":["00000000-0000-4000-8000-000000000001"]}`.

### 4.7 `PUT /api/v1/customer/cart/coupon`

Store a coupon code. This does not redeem it.

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `code` | string | Required | Trimmed, uppercased. Must match `[A-Z0-9-]{4,20}` | None |

| Status | Title | Detail | When |
| --- | --- | --- | --- |
| 400 | Bad request | `Coupon code is required` | Body not an object, or `code` missing or not text |
| 400 | Bad request | `Coupon code is not valid` | Pattern mismatch |
| 400 | Bad request | `Coupon is not recognised` | `quoteFor(customer, code, 1.00, null)` is empty, which is how `CouponService` reports an unknown code |
| 401, 403 | Section 4.1 | | |

A code that exists is stored even when the quote's `problem` is set (`CartService.java:147-151`). Expired, inactive, minimum-order, and pharmacy-scoped coupons therefore attach. The discount is applied later, per pharmacy group, on read. See BR-CART-025 and BR-CART-026.

Example request: `{"code":"SAVE50"}`. `save50` is stored as `SAVE50`.

### 4.8 `DELETE /api/v1/customer/cart/coupon`

Set `coupon_code` to null (`CartStore.java:145-146`, which calls `coupon` with a null code). Success: 200 Cart with `coupon: null`. No 404 when no coupon was stored. Errors: 401 and 403 only, from this method's own checks.

### 4.9 `PUT /api/v1/customer/cart/payment-method`

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `type` | string | Required | Trimmed, uppercased. Must be `COD`, `CARD`, or `UPI` | None |

| Status | Title | Detail | When |
| --- | --- | --- | --- |
| 400 | Bad request | `Payment method is required` | Missing or not text |
| 400 | Bad request | `Payment method is not recognised` | Any other type, including `WALLET` (`CartControllerTest.java:96-105`) |
| 422 | Payment method disabled | `PAYMENT_METHOD_DISABLED` | The type is known and `paymentOpen` is false (`CartService.java:170-171`) |
| 401, 403 | Section 4.1 | | |

`COD` is open when `medmate.cart.payment.cod` is null or true (`CartOptions.java:15`). With the current YAML, COD is open. `CARD` and `UPI` are closed when Cashfree app id or secret is blank, and the response reason is `COMING_SOON` (`CartService.java:478-489`, `CartControllerTest.java:109-121`). When both Cashfree credentials are non-blank, card and UPI follow the eligibility cache and the YAML payment flags are not consulted for those two types (`CartService.java:478-482`). A failed eligibility fetch closes both for 15 seconds and the reason is `UNAVAILABLE`. A rail Cashfree marks ineligible uses reason `NOT_ENABLED` (`CashfreePayments.java:63-71`).

Example request: `{"type":"cod"}` stores `COD`. With production `cod-fee` `0.00`, `totals.codFee` becomes `0.00`. `CartIT` overrides cod fee to `20.00` and observes payable `290.00` on a `270.00` merchandise cart (`CartIT.java:266-268`).

### 4.10 `PUT /api/v1/customer/cart/delivery-type`

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `type` | string | Required | Trimmed, uppercased. Must be `STANDARD` or `INSTANT` | None |

| Status | Title | Detail | When |
| --- | --- | --- | --- |
| 400 | Bad request | `Delivery type is required` | Missing or not text |
| 400 | Bad request | `Delivery type is not recognised` | Any other type, including `EXPRESS` |
| 401, 403 | Section 4.1 | | |

Both types are always enabled. There is no config flag to turn instant off (`CartService.java:492-496`). `STANDARD` adds instant fee `0.00`. `INSTANT` adds `medmate.cart.fees.instant-fee`, which is `25.00` in `application.yml:52`. The distance delivery charge is separate and is not replaced by this fee.

Example request: `{"type":"INSTANT"}`.

### 4.11 `PUT /api/v1/customer/cart/prescription`

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `prescriptionUploadId` | string | Required to succeed | Must be textual and a UUID. The upload must exist and its `account_id` must be the caller (`PrescriptionStatusReader.java:24-27`) | Invalid or missing values become null and then 404 |

| Status | Title | Detail | When |
| --- | --- | --- | --- |
| 404 | Not found | `Prescription was not found` | Field missing, not text, not a UUID, or not this customer's upload (`CartService.java:193-198`) |
| 401, 403 | Section 4.1 | | |

The upload status is not checked here. `pending`, `approved`, and `rejected` all attach. Checkout still blocks `rejected` and a missing file. A `pending` upload is enough for `checkoutAllowed` (`CartIT.java:218-241`). There is no route in this module to clear the prescription. `CartStore.clear` sets it to null, and that method is called from orders.

Example request: `{"prescriptionUploadId":"00000000-0000-4000-8000-000000000093"}`.

### 4.12 In-process: `CartService.checkoutView`

Not an HTTP route. `OrderService.place` calls it (`OrderService.java:79`).

Auth: the caller passes an `AccountPrincipal`. `checkoutView` does not call `requireCustomer`. `OrderService.place` does its own customer check before the call (`OrderService.java:78`). Confidence High that the cart method itself does not repeat that check (`CartService.java:97-102`).

No request body. It builds the same Cart as `GET`. When `checkoutAllowed` is false it throws 409 title `Checkout blocked`, detail the blocker codes joined by `", "` (`CartService.java:99-101`). It does not write the cart. Orders then reads lines, the selected stack's per-pharmacy merchandise, delivery, and discount, the fee fields, currency, payment method, delivery type, coupon code, and prescription upload id (`OrderService.java:88-158`, `722-772`).

### 4.13 In-process: `CartStore` methods other modules call

These are not HTTP. They assume the caller already decided the account is allowed to write. They do not validate quantity, catalog, or coupon rules.

| Method | Who calls it | What it writes or returns | Failure |
| --- | --- | --- | --- |
| `ensure(accountId, now)` | Cart writes, prescription add, medicine-request add | Inserts `customer_cart` if missing. Does not change an existing row | Foreign key if the account does not exist |
| `lines(accountId)` | Both add-to-cart flows | Lines ordered by product id | Empty list when none |
| `saveLine(accountId, productId, qty, now)` | Both add-to-cart flows | Upsert quantity. Callers cap quantity at 99 themselves (`PrescriptionRules.java:101-106`, `MedicineRequestRules.java:142-147`) and cap line count at 50 before insert | Database check `qty` 1–99 (`V35__customer_cart.sql:12`) |
| `attachPrescription(accountId, uploadId, now)` | Prescription add-to-cart only | Sets `prescription_upload_id` | Foreign key to `prescription_upload` |
| `clear(accountId, now)` | `OrderService.place` only, twice | Deletes lines, replaces pharmacies with an empty list, nulls coupon, prescription, payment method, and delivery type. The `customer_cart` row remains | Not annotated `@Transactional`. The orders caller is `@Transactional`, so a later failure in `place` rolls the clear back with the order insert (`OrderService.java:76`, `118`, `158`) |

`clear` has no matching restore method in this module.

### 4.14 In-process: Cashfree methods orders and riders call

These live in this module and are not cart HTTP routes. Credentials are `medmate.cashfree.app-id` and `secret`. Blank means not configured (`CashfreeOptions.java:16-18`). The secret value is not recorded here. Base URL is `https://sandbox.cashfree.com/pg` when the app id starts with `TEST`, otherwise `https://api.cashfree.com/pg` (`CashfreeOptions.java:20-26`). API version header `x-api-version` is `2025-01-01` (`CashfreeOptions.java:14`).

| Method | Caller | Success | Errors thrown as `ApiProblem` |
| --- | --- | --- | --- |
| `openOrder(orderId, amount, method, accountId, phone, name)` and the string-id overload | `OrderService`, `RiderOrderService` | `Session` of Cashfree order id, `payment_session_id`, and `sandbox` or `production` | 422 `PAYMENT_METHOD_DISABLED` when not configured. 400 `A 10-digit mobile number is required for online payment` when the phone does not reduce to 10 digits. 502 `Cashfree did not return a payment session` or `Cashfree did not start the payment` |
| `upiQr(paymentSessionId)` | `RiderOrderService` | PNG data URI string from `data.payload.qrcode` | 422 when not configured. 400 `Order has no Cashfree payment` when the session id is blank. 502 `Cashfree did not return a UPI QR` |
| `readOrder(cashfreeOrderId)` | `OrderService`, `RiderOrderService` | `GatewayOrder`. `paid()` is status `PAID`. `closed()` is `EXPIRED`, `TERMINATED`, or `CANCELLED` | 422 when not configured. 502 `Cashfree did not return the order` |
| `refund(cashfreeOrderId, refundId, amount)` | `OrderService` | Returns when refund status is `SUCCESS`, `PENDING`, or `ONHOLD`. HTTP 409 from Cashfree is ignored when a follow-up read shows the same refund already accepted | 422 when not configured. 502 `Cashfree did not refund the payment` |
| `secret()` | `OrderService.acceptCashfree` via `CashfreeNotices` | The configured secret, or `""` | None |
| `environment()` | `OrderService` payment view | `sandbox` or `production` | None |
| `configured()`, `enabled(type)`, `unavailableReason(type)` | Cart payment list, and available to other callers | Booleans and reason codes in section 4.9 | `enabled` triggers a Cashfree eligibility POST when the cache is stale |

`openOrder` sends `order_currency` `INR`. Card instruments are `cc,dc,ccc,ppc`. UPI instruments are `upi` (`CashfreePayments.java:99-121`). The idempotency header `x-idempotency-key` is the Cashfree order id for create, and the refund id for refund (`CashfreePayments.java:125`, `220`). Phone handling keeps a 10-digit number after stripping a leading `91` or `0` (`CashfreePayments.java:274-285`). Customer name falls back to `Customer` and is cut at 100 characters (`CashfreePayments.java:325-330`). UPI QR expiry sent to Cashfree is 10 minutes (`CashfreePayments.java:157`).

`CashfreeSignature.matches` returns false when secret, timestamp, or signature is blank. It compares HMAC-SHA256 of the timestamp bytes followed by the raw body, Base64 encoded, in constant time (`CashfreeSignature.java:15-22`). `sign` throws `IllegalStateException` if HmacSHA256 is missing (`CashfreeSignature.java:34-36`).

Eligibility cache: success kept 60 seconds, failure kept 15 seconds (`CashfreePayments.java:27-28`). A failure sets modes to none and does not log (`CashfreePayments.java:317-320`).

## 5. Business Rules and Validations

The same quantity bound is in `CartRules` and in the database check. They match (1–99). Payment and delivery values match the database checks. The 50-line cap and the 20-pharmacy cap are only in Java.

| ID | Rule | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-CART-001 | Only an enabled `CUSTOMER` account may use the cart service methods that call `requireCustomer`. | authorization | `CartService.java:725-728`, `CustomerAccess.java:10-12`. Also JWT and security chain, section 4.1 | 403 from the service. 401 from the filter or security chain |
| BR-CART-002 | Cart HTTP beans exist only on profiles `local`, `prod`, and `identity-it`, and only when `medmate.catalog.url` is set. | constraint | `CartController.java:15-18`, `CartService.java:40-42`, `CartStore.java:15-16` | Routes are absent on other profiles |
| BR-CART-003 | One cart row per account. Primary key is `account_id`. | constraint | `V35__customer_cart.sql:1-2`, `CartStore.java:44-46` | Insert is ignored when the row exists |
| BR-CART-004 | A line needs `productId` text, trimmed, length 1–80. | validation | `CartRules.java:50-54` | 400 `Product is required` |
| BR-CART-005 | `qty` must be a JSON integral from 1 to 99. Constant `MAX_QTY` is 99. | validation | `CartRules.java:13`, `56-63`. Database `V35__customer_cart.sql:12` | 400 `Quantity must be a whole number` or `Quantity must be from 1 to 99`. A direct store write outside the range fails the check constraint |
| BR-CART-006 | `PUT` lines rejects a product catalog does not return. | validation | `CartService.java:112-114`, `692-694` | 400 `Product was not found` |
| BR-CART-007 | A new product is rejected when the cart already has 50 lines. `MAX_LINES` is 50. Updating an existing product is allowed at the cap. | validation | `CartRules.java:14`, `CartService.java:116-118`. Prescription and medicine-request callers repeat the cap before `saveLine` (`PrescriptionService.java:144-146`, `MedicineRequestService.java:157-158`) | 400 `Cart is full` |
| BR-CART-008 | Saving a line upserts quantity for `(account_id, product_id)`. | state transition | `CartStore.java:89-92` | Last write wins |
| BR-CART-009 | Deleting a line trims the id and deletes zero or one row. Unknown ids succeed. | state transition | `CartService.java:127`, `CartStore.java:100-105` | 200 with the cart |
| BR-CART-010 | `pharmacyIds` must be an array of UUID strings, de-duplicated, length at most 20. Empty is allowed. | validation | `CartRules.java:67-91` | 400 as in section 4.6 |
| BR-CART-011 | Chosen pharmacies are stored as a full replace. They select pricing only when the set equals one stack's pharmacy set. Otherwise the first ranked stack is used and `selectionSource` is `recommended`. A match sets `selectionSource` to `chosen`. | state transition | `CartStore.java:120-134`, `CartService.java:248`, `257-266` | Mismatched choice is stored and ignored for assignment |
| BR-CART-012 | Coupon `code` is trimmed, uppercased, and must match `[A-Z0-9-]{4,20}`. The coupons module uses the same pattern. | validation | `CartService.java:47`, `697-707`. `CouponRules.java:21` | 400 `Coupon code is required` or `Coupon code is not valid` |
| BR-CART-013 | Attach stores the code when `quoteFor` with amount `1.00` and a null pharmacy id returns a quote object. An unknown code returns empty and is rejected. A quote that carries a problem is still stored. | validation | `CartService.java:147-151`. Empty means unknown code (`CouponService.java:165-168`) | 400 `Coupon is not recognised` only when the code is unknown |
| BR-CART-014 | Payment type is `COD`, `CARD`, or `UPI` after trim and upper case. | validation | `CartRules.java:17-20`, `94-105`. Database `V45__cart_payment_method.sql:3-4` | 400. A value outside the set cannot be stored if it passed the Java check, because of the check constraint |
| BR-CART-015 | A known payment type is saved only when it is open. COD follows `medmate.cart.payment.cod` (default on). When Cashfree is not configured, card and UPI follow `medmate.cart.payment.card` and `.upi` (default off) and the reason is `COMING_SOON`. When Cashfree is configured, card and UPI follow eligibility only. | authorization | `CartService.java:170-171`, `478-489`, `CartOptions.java:12-20` | 422 `PAYMENT_METHOD_DISABLED` |
| BR-CART-016 | Delivery type is `STANDARD` or `INSTANT`. Both are offered as enabled. | validation / default | `CartRules.java:21-23`, `108-119`, `CartService.java:492-496`. Database `V47__cart_delivery_type.sql:3-4` | 400 when the type is unknown |
| BR-CART-017 | A prescription attach requires a UUID of an upload owned by the caller. Status is not a condition of attach. | validation | `CartRules.java:122-133`, `CartService.java:193-200`, `PrescriptionStatusReader.java:24-27` | 404 `Prescription was not found` |
| BR-CART-018 | Sell price is the pharmacy `online_price` times quantity, half up, scale 2. The client does not send a price. MRP is display-only. | calculation | `CartService.java:601-611`, `789-803` | Line money fields are null when the assigned offer is missing or short on quantity |
| BR-CART-019 | Delivery rupees per pharmacy shipment: `0.00` when distance is not greater than 3 km, otherwise `20.00`. | calculation | `DeliveryChargePolicy.java:12-15`. Applied in `CartService.java:299-301` and `StackRules.java:160-164` | Charged once per pharmacy that has assigned lines in the cart total. Stack ranking adds it for every pharmacy in the stack |
| BR-CART-020 | Offers come from pharmacies within 40 km of the selected address. The stack search keeps the 30 nearest. A stack has at most 4 pharmacies. At most 5 stacks are returned. | constraint | `NearbyRules.java:18`, `CartService.java:527-528`, `StackRules.java:23-25`, `180-186`, `70-86` | Pharmacies outside 40 km are invisible. Pharmacies past the 30 nearest are invisible to stacking |
| BR-CART-021 | Listings need a non-null online MRP and online price, batch quantity above zero, and expiry blank or greater than or equal to the current `YYYY-MM` in Asia/Kolkata. The clock bean is UTC; the month uses that zone. | constraint | `StockStore.java:527-537`, `CartService.java:45`, `540`, `IdentityConfiguration.java:40-41` | Batches that fail this are not offers |
| BR-CART-022 | One line is filled by one pharmacy. Available quantity must be at least the line quantity. If any line cannot be covered by the pool, there are no stacks and `unfulfillableItems` lists those product ids. | constraint | `StackRules.java:34-37`, `60-62`, `212-228`, `CartService.java:568-570` | `NO_STACK` blocker when the cart is non-empty and no stack is selected |
| BR-CART-023 | Inside a stack, each line is assigned to the pharmacy with the lowest online price, then the shorter distance, then the smaller pharmacy UUID. | calculation | `StackRules.java:149-153`, `239-244` | |
| BR-CART-024 | Stacks are ordered by fewest pharmacies, then lowest merchandise plus per-pharmacy delivery (no coupon, no platform fees), then the concatenation of pharmacy UUID strings. The list is cut at 5. Rank in the response is that order, starting at 1. | calculation | `StackRules.java:16-19`, `81-86`, `CartService.java:289-346` | |
| BR-CART-025 | Coupon discount is calculated separately for each pharmacy group on the selected stack that has assigned products. Other stacks show discount `0.00`. | calculation | `CartService.java:304-317` | A flat coupon is subtracted once per such group. `CartRulesTest` expects `50.00` off a `180.00` group and `50.00` off a `90.00` group (`CartRulesTest.java:22-42`) |
| BR-CART-026 | Percent discount is group merchandise times `discountValue / 100`, half up, scale 2, then capped by `maxDiscount` when set, then capped by the group merchandise. Any other discount type is the flat `discountValue`, also capped by the group merchandise. The quote also rejects inactive, not-yet-started, expired, over-limit, already-used, below-minimum, and wrong-pharmacy coupons. | calculation | `CouponRules.java:137-184`. Cart copies `discount` only when `problem` is null (`CartService.java:312-316`) | Group `problem` is the quote text. Discount stays `0.00`. `coupon.problem` on the cart is set only when the code cannot be found |
| BR-CART-027 | Group payable is merchandise minus discount plus delivery, half up, scale 2. | calculation | `CartRules.java:136-138` | No extra floor. The coupon cap in BR-CART-026 keeps discount at or under that group's merchandise, so this payable is at least the delivery |
| BR-CART-028 | Cart `totals.payable` is the sum of selected group payables, plus tax, platform fee, handling fee, COD fee, and instant fee. Those five fees are flat configured amounts, not percents, and they are not split inside this module. | calculation | `CartService.java:498-520` | Quoted below |
| BR-CART-029 | Production fee amounts are handling `5.00`, platform `10.00`, tax `0.00`, COD `0.00`, instant `25.00`. Null config becomes `0.00`. | default | `application.yml:48-52`, `CartOptions.java:36-58` | |
| BR-CART-030 | COD fee is the configured cod fee when `paymentMethod` is `COD`, otherwise `0.00`. Instant fee is the configured instant fee when `deliveryType` is `INSTANT`, otherwise `0.00`. The standard delivery-type row always shows fee `0.00`. | calculation | `CartService.java:499-504`, `492-495` | Fees apply even when merchandise is zero |
| BR-CART-031 | Currency is `INR`. | default | `CartService.java:46`, `511` | |
| BR-CART-032 | Drug lines use `prescriptionRequired` from the catalog. FMCG lines are never prescription lines. A product missing from the catalog on a later read is not marked as a prescription. | calculation | `CartService.java:673-688`, `438-441` | |
| BR-CART-033 | Upload status `pending` maps to `PENDING_VERIFICATION`, `approved` to `VERIFIED`, `rejected` to `REJECTED`. Null, unknown, or a missing upload maps to `NOT_UPLOADED`. | state transition | `CartService.java:457-466` | |
| BR-CART-034 | `checkoutAllowed` is false when any blocker is present. Blockers, in this order: `EMPTY_CART` when there are no lines; `SELECT_ADDRESS` when no address is selected; `NO_STACK` when there are lines and no selected stack; `SELECT_PAYMENT_METHOD` when there are lines and payment is null; `SELECT_DELIVERY_TYPE` when there are lines and delivery is null; `PRESCRIPTION_REQUIRED` when a prescription is required and any Rx line is not `PENDING_VERIFICATION` or `VERIFIED`. | state transition | `CartService.java:396-422`, `452-455` | `checkoutView` throws 409 with the codes joined by comma space. `GET` returns the codes and does not throw |
| BR-CART-035 | Alternatives for a line are offers with `availableQty >= qty`, sorted by distance then pharmacy id. The assigned pharmacy is included. | calculation | `CartService.java:566-573` | |
| BR-CART-036 | The displayed name is the catalog display name when it is non-blank, otherwise the product name, otherwise the product id. The image is the first non-blank URL in the catalog image list. | default | `CartService.java:617-618`, `711-715`, `661-670` | |
| BR-CART-037 | `CartStore.clear` removes lines and pharmacy choices and nulls coupon, prescription, payment, and delivery. It does not delete the cart row. The only production caller is orders checkout, after the order insert, and on the online path after Cashfree accepts the create-order call. | state transition | `CartStore.java:188-196`, `OrderService.java:118`, `155-158` | A committed online checkout leaves the cart empty before the customer finishes payment |
| BR-CART-038 | Duplicate product ids in an in-memory line list keep the first. The database primary key already prevents duplicate stored lines. | constraint | `StackRules.java:172-177`, `V35__customer_cart.sql:11` | |

Pricing formula, as executed for the selected stack:

```505:510:apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartService.java
        BigDecimal fees = options.taxTotal()
                .add(options.platformFee())
                .add(options.handlingFee())
                .add(codFee)
                .add(instantFee);
```

The returned `payable` is `priced.payable().add(fees)` (`CartService.java:520`). `codFee` is the configured COD fee only when the method is `COD`, and `instantFee` is the configured instant fee only when the type is `INSTANT` (`CartService.java:499-504`).

`priced.payable` is the sum of `CartRules.payable(merchandise, discount, delivery)` for selected groups that have assigned products (`CartService.java:319-324`). That helper is `merchandise - discount + delivery` at scale 2, half up (`CartRules.java:136-138`).

Worked numbers from `CartIT`, which uses online price `90.00` and overrides platform and handling to `0.00`: two units plus one unit is merchandise `270.00`; a `SAVE50` flat coupon on that one pharmacy makes discount `50.00` and group payable `220.00` (`CartIT.java:146-151`). Distance delivery on the near pharmacy is `0.00`. The second test's two-pharmacy stack shows delivery `0.00` and `20.00` and estimated total `200.00` (`CartIT.java:184-192`), which is `90 + 90 + 0 + 20`. Adding the IT cod fee `20.00` makes payable `290.00`. Adding the IT instant fee `25.00` makes payable `315.00` (`CartIT.java:266-280`).

The same merchandise and discount with the YAML fees in `application.yml:48-52` add `15.00` (`10.00 + 5.00`) on top of the goods payable, and add `0.00` for COD. That combined figure is arithmetic from the formula. `CartIT` does not run it, because it replaces those three fees.

## 6. Data Used and Produced

Reads:

| Source | Fields used | When |
| --- | --- | --- |
| `customer_cart` | `account_id`, `coupon_code`, `prescription_upload_id`, `payment_method`, `delivery_type` | Every view. `updated_at` is written, not read back |
| `customer_cart_line` | `product_id`, `qty` | Every view and the line-count check |
| `customer_cart_pharmacy` | `pharmacy_id` | Every view |
| `customer` address store | Selected address latitude and longitude. The notice uses only whether a row exists | When building offers (`CartService.java:212`, `527-528`) |
| `stock` `onlineListings` | Pharmacy id, product id, online MRP, online price, summed batch qty | When the customer has an address and at least one line |
| `catalog` `findMany` | Drug and FMCG display name, product name, images, drug `prescriptionRequired`, and the missing-id list | Every non-empty view, three separate calls, plus one call on line save |
| `coupons` | Quote discount and problem for the code | On attach, and again per selected group on read |
| `prescription_upload` via `CartPrescriptionReader` | Id, account id, status `pending`, `approved`, or `rejected` | When an upload id is stored |
| `medmate.cart` and `medmate.cashfree` | Fees, payment flags, Cashfree credentials | Payment list, totals, and Cashfree calls |
| Cashfree eligibility | `eligibility`, `entity_value` for `upi`, `debit_card`, `credit_card`, `prepaid_card` | When credentials are set and the cache is stale (`CashfreeModes.java:13-28`) |

Writes:

| Write | Condition |
| --- | --- |
| Insert `customer_cart` | First mutating call for that account, or `clear`'s callers after `ensure` |
| Upsert `customer_cart_line` | `PUT` lines, prescription add-to-cart, medicine-request add-to-cart |
| Delete one line | `DELETE` lines |
| Delete all lines | `clear` |
| Replace `customer_cart_pharmacy` | `PUT` pharmacies, and `clear` (empty list) |
| Update `coupon_code` | `PUT` or `DELETE` coupon, and `clear` |
| Update `prescription_upload_id` | `PUT` prescription, prescription add-to-cart, and `clear` (null) |
| Update `payment_method` | `PUT` payment-method, and `clear` |
| Update `delivery_type` | `PUT` delivery-type, and `clear` |
| No write to stock, catalog, coupons, or wallet | Cart never decrements quantity and never redeems a coupon |

`GET` and `checkoutView` do not write. Prices are not stored on the cart. The next read uses whatever online price and stock exist then.

Tables, from the migrations:

`customer_cart` (`V35__customer_cart.sql:1-5`, `V40__prescription_upload.sql:44-45`, `V45__cart_payment_method.sql:1-4`, `V47__cart_delivery_type.sql:1-4`):

| Column | Type | Constraints |
| --- | --- | --- |
| `account_id` | UUID | Primary key. References `account(id)` on delete cascade |
| `coupon_code` | text | Nullable. No length check in the database |
| `updated_at` | timestamptz | Not null |
| `prescription_upload_id` | UUID | Nullable. References `prescription_upload(id)` on delete set null |
| `payment_method` | text | Nullable. Check: `COD`, `CARD`, `UPI` |
| `delivery_type` | text | Nullable. Check: `INSTANT`, `STANDARD` |

`customer_cart_line` (`V35__customer_cart.sql:7-13`): `account_id` and `product_id` primary key, `account_id` references `customer_cart` on delete cascade, `qty` integer not null, check `qty` between 1 and 99. No secondary index.

`customer_cart_pharmacy` (`V35__customer_cart.sql:15-19`): primary key `(account_id, pharmacy_id)`, `account_id` references `customer_cart` on delete cascade, `pharmacy_id` references `pharmacy(id)` with no `ON DELETE` clause. Deleting a pharmacy that is still chosen is left to the database foreign key. No secondary index.

Transactions: each public mutating method on `CartService` is `@Transactional` (`CartService.java:105`, `123`, `131`, `143`, `155`, `163`, `178`, `190`). `get`, `view`, and `checkoutView` are not. `checkoutView` joins the transaction of `OrderService.place`. `CartStore` methods are not annotated. A failure after `ensure` inside a service method rolls the insert back with the rest of that transaction. There is no row lock around the 50-line count (`CartService.java:116-119`). Confidence High.

Events published or consumed by this module: none.

Sensitive data: the cart stores an account id, a coupon code, a prescription upload id, and product ids. It does not store the prescription file, a card number, or a payment session. `CashfreePayments.openOrder` sends the account id, a 10-digit phone, and a display name to Cashfree (`CashfreePayments.java:104-112`). That method is called by orders and riders, not by the cart controller. The Cashfree secret is an environment value (`application.yml:67`) and is returned by `secret()` to the orders webhook checker. It is not written to the cart tables.

Lineage: client product id and quantity, plus the signed-in account → catalog existence check and row upsert → on read, address plus nearby pharmacies plus stock listings plus catalog names → stack selection and coupon quote → Cart JSON. Checkout copies that JSON into order tables in the orders module and then calls `clear`.

## 7. Logging, Monitoring and Error Handling

The cart service, rules, store, and controller do not create a logger. The only logger in the module is `CashfreePayments` (`CashfreePayments.java:26`). The process log line includes `requestId` from MDC (`application.yml:25-27`, `RequestIdFilter.java:27`). Production console JSON is an app-profile concern, not cart code. Not found in this module.

| Level | Message | Location | Context logged | Trigger |
| --- | --- | --- | --- | --- |
| warn | `Cashfree rejected the order: {}` | `CashfreePayments.java:139` | The response body string | Cashfree returns an HTTP error on create order |
| warn | `Cashfree did not accept the order` | `CashfreePayments.java:142` | The exception | Network or client failure on create order |
| warn | `Cashfree rejected the UPI QR: {}` | `CashfreePayments.java:165` | The response body string | HTTP error on the UPI QR call |
| warn | `Cashfree did not return a UPI QR` | `CashfreePayments.java:168` | The exception | Network or client failure on the QR call |
| warn | `Cashfree rejected the refund: {}` | `CashfreePayments.java:233` | The response body string | HTTP error on refund, other than a 409 that is then confirmed |
| warn | `Cashfree did not refund the payment` | `CashfreePayments.java:236` | The exception | Network or client failure on refund |

`readOrder` failures are not logged (`CashfreePayments.java:201-203`). Eligibility failures are not logged (`CashfreePayments.java:317-320`). Cart pricing, blocker lists, and row writes are not logged.

Audit log: not found in this module.

Metrics and traces: not found in this module. No Micrometer annotations. The correlation id is the request id on the log pattern and on problem JSON. Success responses do not include `requestId`.

Error handling:

- Expected cart failures throw `ApiProblem`. The shared handler maps them to problem JSON and does not log them (`ApiExceptionHandler.java:17-22`).
- `IllegalArgumentException` anywhere becomes 400 `Bad request` and a warn that contains the request id and not the exception message (`ApiExceptionHandler.java:25-30`). Cart rules return problem strings instead of throwing `IllegalArgumentException`, except UUID parsing, which is caught (`CartRules.java:84-85`, `131-132`).
- Any other exception becomes 500 `Unexpected error` and an error log with the request id and the stack (`ApiExceptionHandler.java:39-44`).
- Cashfree eligibility swallows `RuntimeException`, remembers failure for 15 seconds, and returns closed card and UPI rails.
- Refund HTTP 409 is treated as success when a second read shows the refund already accepted (`CashfreePayments.java:229-232`). Other Cashfree errors become 502. There is no retry loop.
- No fallback price. If stock or catalog calls throw, the request fails.

Sensitive data in logs: the three `getResponseBodyAsString()` warns can contain whatever Cashfree returned, including provider error text. Severity Medium. The cart does not log phone numbers, coupon codes, or the secret on its own paths. `openOrder` does not log the body it sends. Confidence High for the log statements that exist.

## 8. Security Considerations

Authentication is the process JWT filter and the security chain in section 4.1, on the profiles where the cart exists. Authorization inside the module is "account type is customer and the account is not disabled." There is no staff override and no permission catalog entry for cart.

The resource id is the authenticated account id. Line, coupon, pharmacy, and prescription operations do not take an account id from the client. Prescription lookup keeps the upload only when `upload.accountId` equals the caller (`PrescriptionStatusReader.java:26`). A customer cannot attach another customer's upload through this path.

Prices, discounts, and fees are computed on the server. The client sends product id, quantity, pharmacy ids, coupon code, payment type, delivery type, and prescription id. Unknown JSON fields are ignored because the code reads named fields off a `JsonNode`.

SQL uses named parameters (`CartStore.java` throughout). Product ids are bound, not concatenated, in this module. The foreign key on `pharmacy_id` is the check that a pharmacy exists, and a miss becomes a 500 rather than a 400 (GAP-CART-001).

`medmate.cashfree.secret` is an environment placeholder with an empty default (`application.yml:67`). This document does not copy secret values. `CashfreePayments.secret()` returns that secret to orders for webhook verification. The HTTP client sends it as header `x-client-secret` (`CashfreePayments.java:340`). It is not stored in `customer_cart`.

CSRF protection is disabled on the identity security chain (`IdentityConfiguration.java:93`). The API uses a bearer token and stateless sessions (`IdentityConfiguration.java:96`). Cart adds no cookies.

Rate limiting: not found in this module. Coupon guessing is limited by the code pattern (4–20 of `A-Z`, digits, and hyphen) and by a full quote lookup, and is not throttled here.

`PharmacyGateFilter` does not treat a customer cart call as a pharmacy operation. An approved pharmacy account that calls cart is rejected by `requireCustomer` with 403. `CartIT` and `CartControllerTest` both cover that (`CartIT.java:99-102`, `CartControllerTest.java:59-63`).

The add-to-cart paths in prescriptions write lines through `CartStore.saveLine` and do not call `CartService.saveLine`, so they do not repeat the catalog existence check (GAP-CART-006).

## 9. Testing and Quality

| Test | What it covers |
| --- | --- |
| `CartRulesTest` | Valid and invalid line, pharmacy, payment, delivery, and prescription JSON. A flat coupon quoted twice, once per group, and a selected-pharmacy coupon rejected for the other pharmacy. |
| `StackRulesTest` | A six-pharmacy example and its four stacks in order. Unfulfillable product. Short quantity. Cap of five. Empty cart. Cheapest assignment. Delivery `20.00` past 3 km added once per pharmacy. |
| `CartControllerTest` | Pharmacy principal gets 403. Empty cart notice and `selectionSource` `recommended`. `CARD` is 422 when Cashfree is offline and card is disabled. `WALLET` is 400. Payment list is COD on, card and UPI `COMING_SOON`. Standard fee `0.00`, instant fee `25.00` from the test options. `EXPRESS` is 400. |
| `CashfreeModesTest` | Card is on if any of debit, credit, or prepaid is eligible. UPI flag. Phone digit rules. Default return URL. `PAID` and `EXPIRED`. |
| `CashfreePaymentsTest` | QR path parse. Refund statuses `SUCCESS`, `PENDING`, `ONHOLD` accepted, `FAILED` and null rejected. Missing QR throws. |
| `CashfreeOptionsBindingTest` | Binds app id, secret, notify URL, and return URL from properties. The test values are synthetic placeholders. |
| `CartIT` (app module, profile `identity-it`) | Forbidden for a pharmacy. Two lines priced from online price `90.00`, nearest stack, Rx flag, far pharmacy excluded from alternatives, coupon `50.00`, chosen pharmacies versus fallback, split stack with `20.00` delivery, unfulfillable line and `NO_STACK`, pending prescription allows checkout, COD fee and instant fee under the IT fee overrides. |

`CartControllerTest` does not boot the security filters. It passes a principal straight in. Filter behavior is covered by the identity chain code and by `CartIT`'s bearer calls. Confidence High for the IT status codes that are asserted. The filter unit tests live in the identity module and were not re-read for this document.

Untested in the cart tests that were read:

- Production fee total `handling 5.00 + platform 10.00` added to payable. `CartIT` sets both to `0.00`.
- 400 for a full cart, a missing product, a bad coupon pattern, and an unknown coupon code, through HTTP.
- 404 for a bad prescription id, and `REJECTED` still blocking checkout.
- Foreign key 500 for an unknown pharmacy id.
- Two concurrent saves crossing 50 lines.
- Cashfree configured so that card or UPI becomes enabled on the cart payload.
- `checkoutView` 409. That is exercised, if at all, from orders tests, which were not fully read.
- Empty-cart payable of `15.00` under production fees.

Code smells found while reading: `catalog.findMany` is called three times per view (`CartService.java:617`, `636`, `673`). `CartViews.Coupon` has no callers. `pharmacies[].recommended` and `selected` are assigned the same boolean (`CartService.java:369-370`). `pharmacies[].discount`, `problem`, and `payable` are constants (`CartService.java:376-378`). No `TODO` or `FIXME` comments.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-CART-001 | error handling | A pharmacy UUID that is not in `pharmacy` is inserted and the foreign key fails. Cart code does not translate that into a 400. The shared handler returns 500 `Unexpected error`. | `CartService.java:132-140`, `V35__customer_cart.sql:17`, `ApiExceptionHandler.java:40-44` | High | The client cannot tell a bad id from an outage. The transaction rolls back, so the previous choice is kept. | Reject unknown pharmacy ids in `savePharmacies` before insert. |
| GAP-CART-002 | validation | Attaching a coupon only checks that the code exists. `quoteFor` with amount `1.00` and a null pharmacy still returns a quote object when the coupon is expired, inactive, below a minimum above `1.00`, or limited to selected pharmacies. The code is stored. | `CartService.java:147-151`, `CouponService.java:165-177`, `CouponRules.java:139-164` | Medium | The cart shows a coupon that then discounts nothing, with the reason on the stack pharmacy and `coupon.problem` still null. | Reject attach when `quote.problem` is set, or quote against the current cart total and selected pharmacies. |
| GAP-CART-003 | contract mismatch | The top-level `pharmacies` array always sends discount `0.00`, problem null, and payable `0.00`. `recommended` and `selected` are the same flag. Priced amounts are on `stacks`. | `CartService.java:365-378` | Medium | A client that reads `pharmacies[].payable` shows zero for a pharmacy that does have a price on the stack. | Stop emitting those fields, or fill them from the selected stack. |
| GAP-CART-004 | rule inconsistency | Coupon discount is included in `estimatedTotal` only for the selected stack. Other stacks are ranked and displayed without it. A flat coupon is also applied once per pharmacy group, which `CartRulesTest` locks in. | `CartService.java:304-327`, `CartRulesTest.java:22-42`, `StackRules.java:160-168` | Medium | Comparing stack totals while a coupon is attached does not show what each stack would cost. A two-pharmacy stack subtracts a flat coupon twice. | Quote the coupon the same way on every stack, and decide whether a flat coupon is once per order or once per pharmacy. |
| GAP-CART-005 | data integrity | The 50-line check is a count, then a later insert, with no lock and no database cap. | `CartService.java:116-119`, `V35__customer_cart.sql:7-13` | Medium | Two overlapping requests can both pass the count and leave more than 50 lines. | Lock the cart row in `ensure` or enforce the cap in the database. |
| GAP-CART-006 | validation | Prescription add-to-cart and medicine-request add-to-cart write lines with `CartStore.saveLine` and do not call the catalog check in `CartService.saveLine`. On a later read, a product missing from the catalog is not marked `requiresPrescription`. | `PrescriptionService.java:147-153`, `MedicineRequestService.java:160-164`, `CartService.java:683-688`, `438-441` | Medium | An Rx product that the catalog no longer returns does not raise `PRESCRIPTION_REQUIRED`. | Run the same catalog read the cart uses, and keep the Rx flag when the product was already known to need one. |
| GAP-CART-007 | rule inconsistency | Stack search keeps 30 nearest pharmacies inside the 40 km radius. Stock only at pharmacy 31 is treated as unfulfillable. | `NearbyRules.java:18`, `StackRules.java:23-25`, `180-186` | Medium | A line can be blocked while a pharmacy inside the stated radius has stock. | Raise the pool or search the full nearby set before declaring a line unfulfillable. |
| GAP-CART-008 | calculation | Tax, platform, and handling are added when merchandise is zero. With production YAML that is `15.00` on an empty cart and on a cart whose lines have no stack. Checkout stays blocked. | `CartService.java:505-520`, `application.yml:48-50`, `CartService.java:404-411` | Medium | The payable on screen is not the goods total. `CartIT` hides this by setting those fees to `0.00`. | Add the flat fees only when `checkoutAllowed` is true, or when merchandise is positive. |
| GAP-CART-009 | logging | Cashfree HTTP errors log the full response body. Eligibility failures are swallowed with no log. Cart writes and pricing are not logged. | `CashfreePayments.java:139`, `165`, `233`, `317-320` | Medium | Provider payloads may land in logs. A Cashfree outage looks like card and UPI quietly switching off. | Log status and request id. Leave the body out. Log eligibility failure once per cache window. |
| GAP-CART-010 | resilience | Eligibility failure closes card and UPI for 15 seconds and success is trusted for 60 seconds, in memory on one JVM, with no metric. | `CashfreePayments.java:27-28`, `293-322` | Medium | One failed call disables online payment methods on that instance until the TTL passes. A second instance can disagree. | Expose a counter and a last-success time. Keep the last good mode across a short failure if the business wants that. |
| GAP-CART-011 | missing functionality | The cart does not reserve or decrement stock. Every read reprices from current online price and quantity. | `CartService.java:542`, `CartStore.java` has no stock write | Medium | Two customers can be shown the same units. The total can change between GET and checkout. | State the live-price rule in the client, or reserve at checkout in the orders flow. |
| GAP-CART-012 | data integrity | `clear` has no undo. Orders calls it after Cashfree create-order returns, inside the same transaction. Once that transaction commits, the cart is empty whether or not the customer pays. | `CartStore.java:188-196`, `OrderService.java:155-158` | Medium | Abandoning the payment leaves an empty cart. Rebuilding it is a new set of client calls. | Clear on captured payment, or snapshot the cart onto the order and restore it if the session expires. This change belongs with the orders caller. |
| GAP-CART-013 | dead code | `CartViews.Coupon` is never constructed. | `CartViews.java:34`. Search for `CartViews.Coupon` found no use | Low | Readers think the response includes a discount on the coupon object. The field is not in the JSON. | Delete the record. |
| GAP-CART-014 | error handling | A missing prescription id, a non-UUID, and another customer's upload all return the same 404. | `CartRules.java:122-133`, `CartService.java:196-198` | Low | Clients cannot distinguish a bad id from a wrong account. | Return 400 for a malformed id. |
| GAP-CART-015 | contract mismatch | Bruno text says COD is always available and omits the `EMPTY_CART` blocker. The code defaults COD to on and can turn it off with `medmate.cart.payment.cod`. `EMPTY_CART` is a real blocker. Bruno's instant fee `25.00` matches today's YAML and is not a separate constant. | `bruno/pharmacy-server/cart/get-cart.bru` docs, `select-cart-payment.bru` docs, `select-cart-delivery.bru` docs, `CartOptions.java:15`, `CartService.java:404-405` | Low | A client author following Bruno misses the empty-cart blocker and the COD flag. | Update the Bruno docs to the blocker list and the config flag. |
| GAP-CART-016 | naming | `taxTotal` is a configured flat amount. Nothing in cart computes a tax rate. The configured amount is `0.00`. | `CartOptions.java:36-37`, `application.yml:50`, `CartService.java:515` | Low | The field reads as calculated tax. | Name it as a flat fee in the API docs the client uses, or calculate it. |
| GAP-CART-017 | performance | Each view calls `catalog.findMany` three times. Stack search enumerates combinations up to 4 pharmacies out of 30 and stops early only after a size has produced 5 stacks. | `CartService.java:617-694`, `StackRules.java:71-75` | Low | Extra catalog reads on every cart GET. The combination bound is finite. | Pass one catalog result into name, image, and Rx. |
| GAP-CART-018 | security | Cart writes have no rate limit and no idempotency key. Repeating PUT line is safe because it upserts. Repeating other puts is last-write-wins. | `CartController.java:31-68`. No limiter was found in this module | Low | A script can hammer coupon checks and catalog lookups. | Add a limit at the edge if abuse shows up. |

Skill text at `.cursor/skills/medmate-server/SKILL.md:21` says the server does not use Spring Security or Flyway. This module has Flyway scripts and is behind the identity security chain. The inventory already records that disagreement. It is not given a new gap id.

## 11. Open Questions for Business or Engineering

| ID | Question | Why the code cannot answer it |
| --- | --- | --- |
| OQ-CART-001 | Should a flat coupon apply once per order, or once per pharmacy in the selected stack? | `CartService` quotes each group, and `CartRulesTest` expects both groups to receive the full flat amount. There is no separate product statement in this module. |
| OQ-CART-002 | Should handling `5.00` and platform `10.00` appear on an empty cart and on a cart that cannot be fulfilled? | The formula always adds them. Checkout is blocked, so they are not charged by `checkoutView` unless some other caller ignores the blockers. Orders calls `checkoutView`, which throws first. |
| OQ-CART-003 | Is the live price, with no hold on stock, the rule customers should see? | The cart never stores a price and never writes stock. |
| OQ-CART-004 | Should the cart stay filled until an online payment is captured? | `clear` runs when the Cashfree order is created. The cart module has no later hook. |
| OQ-CART-005 | Is COD fee `0.00` in production YAML the intended cash-on-delivery charge? | The code will charge whatever is configured. `CartIT` uses `20.00` so its assertion does not follow this YAML. |
| OQ-CART-006 | Should instant delivery be turn-off-able, the way card and UPI are? | Both delivery types are hard-coded as enabled. Only the fee is configured. |
| OQ-CART-007 | Who owns this module? | No `CODEOWNERS` file. Git history shows the author name Sanskar and does not name a team. |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Line | One product id and a quantity on `customer_cart_line`. |
| Offer | A pharmacy's online MRP, online price, distance, and available quantity for one product. |
| Stack | A set of at most four pharmacies that together cover every line, plus an assignment of each line to one pharmacy. |
| Selected stack | The stack whose pharmacy set equals the stored choice, or else the first ranked stack. |
| Group | The lines assigned to one pharmacy inside a stack. Coupon and delivery are computed per group. |
| Blocker | A string code that makes `checkoutAllowed` false. |
| Goods payable | Merchandise minus discount plus distance delivery, before the flat fees. |
| Payable | Goods payable plus tax, platform, handling, COD, and instant fees. |
| Standard / instant | How the order is delivered. Instant adds `instant-fee`. It does not change the per-kilometre delivery charge. |

### Files reviewed

Cart module, all of `src/main` and `src/test`:

- `apps/pharmacy_server/pharmacy_server_cart/pom.xml`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/CartRules.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/StackRules.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/store/CartStore.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartController.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartService.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartViews.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartOptions.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartPrescriptionReader.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/cashfree/CashfreePayments.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/cashfree/CashfreeOptions.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/cashfree/CashfreeModes.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/cashfree/CashfreeSignature.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/resources/db/migration/V35__customer_cart.sql`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/resources/db/migration/V45__cart_payment_method.sql`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/resources/db/migration/V47__cart_delivery_type.sql`
- `apps/pharmacy_server/pharmacy_server_cart/src/test/java/in/medmate/pharmacy_server/cart/CartRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/test/java/in/medmate/pharmacy_server/cart/StackRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/test/java/in/medmate/pharmacy_server/cart/web/CartControllerTest.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/test/java/in/medmate/pharmacy_server/cart/cashfree/CashfreePaymentsTest.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/test/java/in/medmate/pharmacy_server/cart/cashfree/CashfreeModesTest.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/test/java/in/medmate/pharmacy_server/cart/cashfree/CashfreeOptionsBindingTest.java`

Related files read for behavior this module calls or that calls this module:

- `apps/pharmacy_server/pom.xml` (version and Java level)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml` (catalog URL presence only; credentials not copied)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (catalog URL key and Cashfree-related app config lines that were opened)
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml` (Cashfree blank credentials and the absence of a catalog URL in the first section)
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/cart/CartIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderService.java` lines 60–180 and 680–866
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderController.java` line 26 (checkout path only)
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionService.java` lines 121–156
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionStatusReader.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/PrescriptionRules.java` lines 101–106
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestService.java` lines 144–165
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/MedicineRequestRules.java` lines 142–147
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/resources/db/migration/V40__prescription_upload.sql`
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/CustomerAccess.java`
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/DeliveryChargePolicy.java`
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/NearbyRules.java` lines 14–19
- `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponService.java` lines 165–178
- `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/CouponRules.java` lines 137–185 and the code pattern at line 21
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/store/StockStore.java` lines 520–538
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogStore.java` lines 21–32
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java` lines 33–129
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java` lines 8–9
- `bruno/pharmacy-server/cart/*.bru`
- `docs/modules/_analyst-brief.md` and the cart rows of `docs/modules/_module-inventory.md`

`RiderOrderService.java` and `CashfreeNotices.java` were not read end to end. The Cashfree call lines cited above were read. `OrderService.java` outside the cited ranges was not read. `application-identity-it.yml` was read through the Cashfree block. `target/` build output was not read.
