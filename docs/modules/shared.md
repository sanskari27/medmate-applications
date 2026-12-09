# Module: shared

## 1. Overview

The shared module is the common language of the pharmacy server. When a request fails, every feature uses the same error body. When a list is paged or limited to a calendar range, the same rules decide what is valid. When the server tells a customer or a rider that an order, prescription, medicine request, or rider review changed, the wording is chosen here. This module does not own a screen, a database table, or a background job.

It is a Java 21 library in the `pharmacy_server` reactor (Spring Boot 3.5.6). The artifact `in.medmate:pharmacy_server_shared` depends on `spring-boot-starter-web` and, for tests, `spring-boot-starter-test`. It does not depend on another `pharmacy_server_*` module. The patterns are a `@RestControllerAdvice` that builds `ProblemDetail`, a small writer used by servlet filters, records for page and date values, and static helpers for request ids and push wording. Jackson writes the filter error body. SLF4J logs two cases in the advice. There is no JDBC, JPA, or Flyway in this module.

Module owner or team: Not found in code. No `CODEOWNERS` file is in the repo. Git history for this path last changed on 2026-12-07 in `8e4c556` (author recorded as Sanskar, message "Add UPI payment collection functionality for orders"), which added `PushCopy.paymentCollected` and a matching test.

Maturity: 12 Java files, 571 lines, matching the inventory count. Three unit tests live in this module (`PageQuery`, `DayRange`, `PushCopy`). Request ids and the exception advice are tested from `pharmacy_server_app`. No `TODO`, `FIXME`, or `HACK` comments are in this module. Confidence: High.

## 2. Where It Is Used (Consumers and Dependencies)

There are no HTTP routes, events, or jobs in this module. Other modules call these types in-process. `ApiExceptionHandler` is also a Spring bean: `@SpringBootApplication` on `in.medmate.pharmacy_server` scans it, and the class has no profile, so it applies on every profile whenever a controller exception reaches it (`apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java:5-6`, `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java:12-13`).

Inbound, by type:

- **ApiProblem.** Thrown by services and rules, then mapped by the advice. Production imports are in identity, support, employees, distributors, catalog, stock, offers, billing, crm, expenses, reports, dashboard, leads, departments, wards, doctors, oversight, prep, customer, coupons, cart, orders, care, prescriptions, riders, and notifications. The app module's production code does not throw it. Representative sites: `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartService.java:100`, `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareService.java:10`, `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeService.java:12`. A full list of the 250-plus `new ApiProblem` sites was not compiled.
- **ApiExceptionHandler.** Not called by feature code. Controller slice tests import it so MockMvc applies it, for example `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/support/web/SupportControllerTest.java:31-33`.
- **ProblemResponses.write.** Identity filters and the security chain, only when that configuration is active (`@Profile({"local", "prod", "identity-it"})`): `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java:51-52` and `:101-103`, `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java:33`, `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java:34` and `:116-124`. On every other profile, `OpenSecurityConfig` permits all requests and does not call this writer (`apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java:12-19`).
- **ProblemResponses.requestId.** The advice, plus `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportExceptionHandler.java:23` and `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java:78-79`.
- **PageQuery.parse.** `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/SaleController.java:38`, `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogRules.java:130`, `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponController.java:40`, `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:36`, `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/CustomerCatalogService.java:65`, `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/PharmacyShelfService.java:85` and `:99`, `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorController.java:61`, `apps/pharmacy_server/pharmacy_server_expenses/src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseController.java:35`, `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/OwnerDirectoryController.java:29`, `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/ReviewController.java:30`, `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/web/LeadController.java:41`, `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:48`, `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/AdminRiderController.java:34`, `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:47` and `:74`, `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:71`.
- **PageQuery.like.** `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/SaleService.java:48`, `apps/pharmacy_server/pharmacy_server_expenses/src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseService.java:93`, `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/AdminOrderRules.java:74`, `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockService.java:61` and `:93`. Those stores apply `ESCAPE '\'` to the pattern, for example `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/store/BillStore.java:418-420` and `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/store/StockStore.java:846-848`.
- **PageQuery.needle.** `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockService.java:94`, passed as an exact product-id rank key at `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/store/StockStore.java:781-785`.
- **DayRange.parse.** Only three call sites: `SaleController.java:38`, `DistributorController.java:61`, `StockController.java:45` (paths above).
- **RequestIds.** `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java:24-27` resolves the header, stores it as a request attribute, echoes it on the response, and puts it on the SLF4J MDC. `ProblemResponses` reads that attribute back.
- **PushCopy.** `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderService.java:264` and `:958`, `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderService.java:511`, `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderService.java:411`, `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionService.java:213` and `:237`, `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestService.java:225` and `:230`, `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/AdminRiderService.java:132` and `:134`.
- **PushNotice and PushAudience.** Built by `PushCopy`, and also by `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/OfferCopy.java:13-15` and `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OfferDispatch.java:169-176`. Consumed by `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/PushDispatch.java:27-30` and `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/PushSender.java:27-47`.

`SupportExceptionHandler` is a second `@RestControllerAdvice`, ordered at highest precedence, and only handles `SupportProblem` (`SupportExceptionHandler.java:13-17`). `SupportProblem` does not extend `ApiProblem` (`apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/access/SupportProblem.java:3`). Catalog and stock catch their own runtime exceptions and throw `ApiProblem` instead (`CatalogService.java:97-98`, `StockService.java:408-409`).

Outbound: this module does not call another pharmacy module, a database, a cache, a queue, or a third-party HTTP API. It uses the JDK (`UUID`, `LocalDate`, `BigDecimal`, regex) and Spring Web (`ProblemDetail`, `HttpStatus`, servlet request and response). The push types are data. Sending them is the notifications module.

The route appendix has no shared section. This module has no mapping annotations, so there is no appendix row to contradict and no route the appendix missed. Confidence: High.

| Direction | Counterpart | Mechanism (HTTP/function/event/DB) | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | All feature modules listed above, via component scan | Spring `@RestControllerAdvice` | Turn `ApiProblem`, `IllegalArgumentException`, and other exceptions into `ProblemDetail` | `ApiExceptionHandler.java:12-44`, `MedmateServerApplication.java:5-6` |
| Inbound | identity | Function `ProblemResponses.write` | 401 and 403 bodies from `JwtFilter`, `PharmacyGateFilter`, and the security entry points, on `local`, `prod`, and `identity-it` | `JwtFilter.java:51-52`, `PharmacyGateFilter.java:33`, `IdentityConfiguration.java:34` and `:116-124` |
| Inbound | support, catalog | Function `ProblemResponses.requestId` | Attach the same request id to their own problem bodies | `SupportExceptionHandler.java:23`, `CatalogController.java:79` |
| Inbound | billing, catalog, coupons, crm, customer, distributors, expenses, identity, leads, orders, riders, stock, support | Function `PageQuery.parse` / `like` / `needle` | Page windows and search text | Call sites in the list above |
| Inbound | billing, distributors, stock | Function `DayRange.parse` | Inclusive calendar filter with open ends | `SaleController.java:38`, `DistributorController.java:61`, `StockController.java:45` |
| Inbound | app | Function `RequestIds.resolve` | Accept or replace `X-Request-Id` | `RequestIdFilter.java:24-27` |
| Inbound | orders, prescriptions, riders | Function `PushCopy.*` | Choose push title, body, audience, and type | Call sites in the list above |
| Inbound | orders, notifications | Record `PushNotice`, enum `PushAudience` | Carry a push across the process, then send it after commit | `OfferDispatch.java:169-176`, `PushDispatch.java:27-30`, `PushSender.java:27-47` |
| Outbound | None (no other pharmacy module) | — | This module does not call out | `apps/pharmacy_server/pharmacy_server_shared/pom.xml:16-26` |

```mermaid
flowchart LR
  subgraph callers [Other modules]
    features[Feature services and controllers]
    identity[Identity filters and security chain]
    appFilter[RequestIdFilter]
    notes[notifications PushDispatch]
  end
  subgraph sharedMod [shared]
    advice[ApiExceptionHandler]
    problem[ApiProblem]
    writer[ProblemResponses]
    ids[RequestIds]
    page[PageQuery and DayRange]
    copy[PushCopy]
    notice[PushNotice]
  end
  features -->|throw| problem
  problem --> advice
  advice --> writer
  features --> page
  features --> copy
  copy --> notice
  features --> notice
  notice -->|Spring event| notes
  identity --> writer
  writer --> ids
  appFilter --> ids
```

## 3. What It Contains

```text
pharmacy_server_shared/
  pom.xml
  src/main/java/.../shared/error/ApiExceptionHandler.java
  src/main/java/.../shared/error/ApiProblem.java
  src/main/java/.../shared/error/ProblemResponses.java
  src/main/java/.../shared/push/PushAudience.java
  src/main/java/.../shared/push/PushCopy.java
  src/main/java/.../shared/push/PushNotice.java
  src/main/java/.../shared/web/DayRange.java
  src/main/java/.../shared/web/PageQuery.java
  src/main/java/.../shared/web/RequestIds.java
  src/test/java/.../shared/push/PushCopyTest.java
  src/test/java/.../shared/web/DayRangeTest.java
  src/test/java/.../shared/web/PageQueryTest.java
```

| File | Purpose |
| --- | --- |
| `pom.xml` | Artifact `pharmacy_server_shared`. Parent `in.medmate:pharmacy_server:1.0.0`. Dependencies: `spring-boot-starter-web`, and `spring-boot-starter-test` at test scope. No sibling module. |
| `error/ApiExceptionHandler.java` | Global advice that maps three exception kinds to `ProblemDetail`. |
| `error/ApiProblem.java` | Runtime exception carrying an HTTP status, a title, and a detail message. |
| `error/ProblemResponses.java` | Writes a problem JSON body from a servlet filter, and resolves the request id for that body. |
| `push/PushAudience.java` | Enum `CUSTOMER`, `RIDER`, `ONLINE_RIDERS`. |
| `push/PushCopy.java` | Fixed titles and bodies for customer and rider notifications. |
| `push/PushNotice.java` | Immutable push payload, including an optional string map. |
| `web/DayRange.java` | Parses two optional ISO dates into an open or closed range. |
| `web/PageQuery.java` | Parses page and size, computes an offset, and prepares search text. |
| `web/RequestIds.java` | Accepts a safe `X-Request-Id` or replaces it with a UUID. |
| `push/PushCopyTest.java` | Asserts copy for prescriptions, medicine requests, order statuses, rider review, and payment. |
| `web/DayRangeTest.java` | Asserts open ends and rejection of a reversed or unreadable date. |
| `web/PageQueryTest.java` | Asserts defaults, offset, rejection, and LIKE escaping. |

| Class | Responsibility | Evidence |
| --- | --- | --- |
| `ApiExceptionHandler` | Maps `ApiProblem`, `IllegalArgumentException`, and other exceptions | `ApiExceptionHandler.java:17-44` |
| `ApiProblem` | Holds `status`, `title`, and the exception message as detail | `ApiProblem.java:5-21` |
| `ProblemResponses` | Writes `application/problem+json` and reads the request id | `ProblemResponses.java:17-38` |
| `PageQuery` | Page window and search helpers | `PageQuery.java:7-57` |
| `DayRange` | Optional `from` / `to` local dates | `DayRange.java:9-34` |
| `RequestIds` | Header name, attribute name, and the safe-id check | `RequestIds.java:7-19` |
| `PushCopy` | Notification wording | `PushCopy.java:13-141` |
| `PushNotice` | Payload other modules publish | `PushNotice.java:7-22` |
| `PushAudience` | Who should receive the push | `PushAudience.java:3-6` |

Configuration, environment variables, and feature flags: this module reads none. Rendering of `ProblemDetail` depends on the app setting `spring.mvc.problemdetails.enabled: true` (`apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:21-23`). The log line prefix is also owned by the app (`application.yml:25-27`). On `prod`, the console format switches to ECS JSON (`apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml:1-4`). Confidence: High.

Scheduled jobs, listeners, and consumers: N/A, because this module has no `@Scheduled` method, no `@EventListener`, and no messaging listener. `PushDispatch` lives in notifications.

## 4. Interfaces: Requests and Responses

This module exposes no HTTP route. The nine public types are the interfaces other code calls. None of them checks a role or a session. Auth on the surrounding route is enforced by identity, not here. There is no versioning, rate limit, or idempotency key in this module.

### ApiExceptionHandler

Global advice. Spring invokes it. It is not an HTTP route.

Request: the thrown exception and the current `HttpServletRequest`. No body schema of its own. It reads the request id through `ProblemResponses.requestId`.

Success: N/A, because this type only handles failures.

Errors:

| Trigger | HTTP status | Body |
| --- | --- | --- |
| `ApiProblem` | `exception.status()` | `ProblemDetail` title = `exception.title()`, detail = `exception.getMessage()`, property `requestId` |
| `IllegalArgumentException` | 400 | title `Bad request`, detail = the exception message, property `requestId`. A warning is logged with the request id only |
| `ErrorResponse` (any subclass that reaches the catch-all) | Not chosen here | The handler rethrows. The response body is not defined in this module |
| Any other `Exception` | 500 | title `Unexpected error`, detail `Unexpected error`, property `requestId`. The original message is not copied into the body. The exception is logged |

Evidence: `ApiExceptionHandler.java:17-44`. The rethrow is:

```java
if (exception instanceof ErrorResponse) {
    throw exception;
}
```

`spring.mvc.problemdetails.enabled: true` makes Spring write `ProblemDetail` as problem JSON. `ApiExceptionHandlerTest` asserts title, detail, status, and a top-level `requestId` for the 400 and 500 paths (`apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandlerTest.java:27-42`). That test does not assert `type` or the `status` JSON field. `SupportControllerTest` shows an `ApiProblem` of 400 and of 403 becomes that status with the same detail (`SupportControllerTest.java:85-102`).

Pagination: none.

Example (the app test's synthetic case, not a production route). A handler throws `IllegalArgumentException("phone is invalid")` and the request has `X-Request-Id: req-example-001`.

```json
{ "title": "Bad request", "detail": "phone is invalid", "requestId": "req-example-001" }
```

HTTP 400. Confidence: High for the fields the test asserts.

### ApiProblem

Constructors and accessors other modules call.

Request: `ApiProblem(HttpStatus status, String title, String detail)`. `detail` becomes the exception message (`ApiProblem.java:10-14`). No null checks. No field defaults.

Success: the object itself. `status()` and `title()` return the stored values. `getMessage()` returns `detail`.

Errors: constructing it does not write an HTTP response. The advice does, when the exception leaves a controller. Status values read in this pass, not a complete census: 400 (`CartService.java:732`), 401 (`apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/ProfileService.java:134`), 403 (`CartService.java:727`), 404 (`CartService.java:197`), 409 (`CartService.java:100`), 422 (`CartService.java:171`), 503 (`apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockService.java:850-851`).

Pagination: none.

Example: `new ApiProblem(HttpStatus.NOT_FOUND, "Not found", "Prescription was not found")` (`CartService.java:197`) becomes a 404 problem whose detail is that sentence, once the advice handles it.

### ProblemResponses

Two static methods. Private constructor. A single process-wide `ObjectMapper` (`ProblemResponses.java:12-16`).

`write(request, response, status, title, detail)`

Request: the servlet request (for the id only), the response, an `HttpStatus`, and two strings. No validation of title or detail.

Success body, field order fixed by a `LinkedHashMap` (`ProblemResponses.java:21-29`):

| Field | Type | Required | Rule |
| --- | --- | --- | --- |
| `type` | string | always | `about:blank` |
| `title` | string | always | caller argument |
| `status` | number | always | `status.value()` |
| `detail` | string | always | caller argument |
| `requestId` | string | always | `requestId(request)` |

The HTTP status is set to the same numeric value. Content type is `application/problem+json`. `IOException` from the writer is declared and not caught.

`requestId(request)`

If the attribute `medmate.requestId` is a non-blank `String`, that value is returned as-is. Otherwise `RequestIds.resolve` runs on the `X-Request-Id` header (`ProblemResponses.java:32-38`).

Errors this writer is actually given by production callers:

| Caller | Status | Title | Detail |
| --- | --- | --- | --- |
| `JwtFilter` stale or rejected session | 401 | `Unauthorized` | `Session was not accepted` or `This pharmacy is restricted.` |
| Authentication entry point | 401 | `Unauthorized` | `Sign in is required` |
| `PharmacyGateFilter` | 403 | `Forbidden` | `Pharmacy is not approved` |
| Access-denied handler | 403 | `Forbidden` | `This action is not allowed` |

Evidence: `JwtFilter.java:51-52` and `:101-103`, `PharmacyGateFilter.java:33`, `IdentityConfiguration.java:116-124`. These beans exist only on `local`, `prod`, and `identity-it`.

Pagination: none.

Example, the gate filter:

```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "Pharmacy is not approved",
  "requestId": "req-example-001"
}
```

`IdentityFlowIT` asserts the detail text for that filter and for `Session was not accepted` (`apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/identity/IdentityFlowIT.java:273` and `:835`). It does not assert the other JSON fields. Confidence: High for the map the writer builds.

### PageQuery

Record `(int page, int size)` plus `offset()`, `parse(String page, String size)`, `needle(String raw)`, and `like(String raw)`. Constants: `DEFAULT_SIZE = 25`, `MAX_SIZE = 100` (`PageQuery.java:7-10`).

`parse` request: two strings, both optional at the HTTP layer because callers pass `@RequestParam(required = false)`.

| Input | Required | Constraint | Default |
| --- | --- | --- | --- |
| `page` | optional | After trim, an integer `>= 1`. Blank is rejected. Null uses the default | `1` |
| `size` | optional | After trim, an integer from `1` to `100` inclusive. Blank is rejected. Null uses the default | `25` |

Success: `PageQuery` with `offset() = (page - 1) * size`.

Errors: `ApiProblem` 400, title `Bad request`, detail `Page is not valid` (`PageQuery.java:19-21` and `:55-57`). Catalog catches that and returns its own rejection string `Page is not valid` instead of letting it reach the advice (`CatalogRules.java:129-135`).

`needle`: null becomes `""`. Otherwise trim and lowercase with `Locale.ROOT` (`PageQuery.java:25-29`).

`like`: empty needle becomes `""` (no percent signs). Otherwise the needle is wrapped in `%` after `\\`, `%`, and `_` are escaped (`PageQuery.java:32-37`). The helper does not emit SQL. Callers add `ESCAPE '\'`.

The record constructor does not repeat these checks.

Pagination is this type. It does not sort or filter by itself. `needle` and `like` are the search helpers.

Example: `PageQuery.parse(null, null)` is page 1, size 25, offset 0. `PageQuery.parse("2", "10")` has offset 10. `PageQuery.parse("1", "101")` throws the 400 above (`PageQueryTest.java:14-34`). `PageQuery.like("50%_a\\b")` is `%50\\%\\_a\\\\b%` (`PageQueryTest.java:45`).

### DayRange

Record `(LocalDate from, LocalDate to)`. `ZONE` is `Asia/Kolkata` (`DayRange.java:9-11`). `parse` does not read `ZONE`.

`parse(String fromRaw, String toRaw)`:

| Input | Required | Constraint | Default |
| --- | --- | --- | --- |
| `fromRaw` | optional | Null or blank means open. Otherwise trim and `LocalDate.parse` (ISO-8601 calendar date) | `null` |
| `toRaw` | optional | Same | `null` |

If both dates exist and `from` is after `to`, parse throws. Equal dates are allowed because the check is `isAfter` (`DayRange.java:16-18`).

Errors: `ApiProblem` 400, title `Bad request`, detail `The date range is not valid.` (`DayRange.java:33-35`).

No pagination. Callers combine it with `PageQuery` on the sales list, the purchase list, and distributor payments.

Example: `DayRange.parse("2025-05-13", null)` has that start date and a null end. `DayRange.parse("2026-01-02", "2026-01-01")` and `DayRange.parse("13-05-2025", null)` throw the 400 (`DayRangeTest.java:20-31`).

### RequestIds

Constants: header `X-Request-Id`, attribute `medmate.requestId` (`RequestIds.java:8-9`).

`resolve(String incoming)`: if the value matches the safe pattern, it is returned. Otherwise a new `UUID` string is returned. Missing, blank, too long, and unsafe values are replaced. They are not errors (`RequestIds.java:15-19`).

The safe pattern is one line from `RequestIds.java:11`:

```text
^[A-Za-z0-9._-]{1,64}$
```

No pagination.

Example: `resolve("req-example-001")` returns that string. `resolve(null)`, `resolve("")`, `resolve("not safe")`, and a 65-character string each return a new UUID (`apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/shared/web/RequestIdsTest.java:10-27`). The filter then sets the attribute, the response header, and MDC key `requestId` (`RequestIdFilter.java:19-27`).

### PushCopy

Static factories. No I/O. The class comment says status names match `OrderRules` (`PushCopy.java:8`). The literals used here are the same strings as `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/OrderRules.java:15-24`. Confidence: High.

Each method returns `PushNotice` or `List<PushNotice>`. Customer notices use audience `CUSTOMER` and `subjectId` = the subject UUID's string. Rider notices use audience `RIDER`. `data` is empty. A null subject UUID would throw `NullPointerException` on `toString()`; the production call sites pass ids from stored rows.

| Method | Audience | Type | Title | Body |
| --- | --- | --- | --- | --- |
| `prescriptionVerified(accountId, prescriptionId)` | CUSTOMER | `prescription` | `Prescription verified` | `You can continue your order.` |
| `prescriptionRejected(accountId, prescriptionId, reason)` | CUSTOMER | `prescription` | `Prescription not verified` | trimmed reason, or `Your prescription needs attention.` |
| `medicineAvailable(accountId, requestId, productName)` | CUSTOMER | `medicine_request` | `Medicine is available` | `<name> can be added to your cart.` Name falls back to `The medicine` |
| `medicineRejected(accountId, requestId, reason)` | CUSTOMER | `medicine_request` | `Medicine request update` | trimmed reason, or `Your medicine request was not accepted.` |
| `riderApproved(accountId)` | RIDER | `rider_verification` | `You're approved` | `You can go on duty.` Subject id is the account id |
| `riderRejected(accountId, comment)` | RIDER | `rider_verification` | `Rider profile needs changes` | trimmed comment, or `Update your profile and submit it again.` |
| `paymentCollected(riderAccountId, orderId, amount)` | RIDER | `payment_collected` | `Payment received` | `₹<amount> collected for this order.` Subject id is the order id |

`orderStatus(previous, next, customerId, orderId, note)` returns a list of zero or one customer notice, type `order`. It does not notify riders. The comment says nearby riders are offered separately (`PushCopy.java:79-83`), and `OfferDispatch` builds those notices itself.

| `next` | `previous` | Result |
| --- | --- | --- |
| null, `PAYMENT_PENDING`, or `PRESCRIPTION_PENDING` | any | empty list |
| `CONFIRMATION_PENDING` | `PRESCRIPTION_PENDING` | title `Prescription verified`, body `You can continue your order.` |
| `CONFIRMATION_PENDING` | null or `PAYMENT_PENDING` | title `Order placed`, body `We're confirming your order.` |
| `CONFIRMATION_PENDING` | anything else | empty list |
| `ASSIGNING_RIDER` | any | `Pharmacy accepted` / `We're finding a rider.` |
| `RIDER_ASSIGNED` | any | `Rider assigned` / `Your order is being picked up.` |
| `RIDER_ARRIVED_PHARMACY` | any | `Rider at the pharmacy` / `Your rider has reached the pharmacy.` |
| `RIDER_ON_THE_WAY` | any | `On the way` / `Your order is out for delivery.` |
| `RIDER_ARRIVED_CUSTOMER` | any | `Rider has arrived` / `Your rider is at your door.` |
| `DELIVERED` | any | `Delivered` / `Your order has been delivered.` |
| `CANCELLED` | `PRESCRIPTION_PENDING` | `Prescription not verified`, body = note or `Your prescription needs attention.` |
| `CANCELLED` | anything else | `Order cancelled`, body = note or `Your order was cancelled.` |
| any other value | any | empty list |

Blank text is trimmed when present. Null or blank uses the fallback (`PushCopy.java:137-141`).

Amount formatting: null amount contributes no rupee prefix, so the body is `collected for this order.` A non-null amount uses `setScale(2, RoundingMode.HALF_UP)` and a `₹` prefix (`PushCopy.java:56-64`).

Errors: no `ApiProblem`. Unrecognized statuses return an empty list and are not logged.

Example from the unit test, synthetic ids: `paymentCollected` of `10` has body `₹10.00 collected for this order.` and type `payment_collected` (`PushCopyTest.java:84-89`). `orderStatus("PRESCRIPTION_PENDING", "CONFIRMATION_PENDING", ...)` is one notice titled `Prescription verified` with type `order`, not a second "order placed" notice (`PushCopyTest.java:40-46`).

### PushNotice

Record of `accountId` (UUID), `audience` (`PushAudience`), `title`, `body`, `type`, `subjectId` (string), and `data` (`Map<String, String>`).

The six-argument constructor sets `data` to an empty map (`PushNotice.java:20-22`). The compact constructor replaces null `data` with an empty map and copies a non-null map (`PushNotice.java:16-18`). Other fields are not validated. `accountId` may be null; `PushSender` skips a customer or rider send when it is null, and treats any other audience as a broadcast (`PushSender.java:31-47`).

No HTTP response. Notifications turns the record into an FCM send after the surrounding transaction commits, and also when there is no transaction (`PushDispatch.java:27-28`, `fallbackExecution = true`).

Example, the ride-offer notice `OfferDispatch` builds for one rider: audience `RIDER`, title `New delivery`, type `order_available`, subject id = the order id, and a data map from `RiderPay.pushData` (`OfferDispatch.java:169-176`).

### PushAudience

Enum constants: `CUSTOMER`, `RIDER`, `ONLINE_RIDERS` (`PushAudience.java:3-6`).

`PushCopy` and `OfferCopy` use `CUSTOMER`. `PushCopy.riderApproved`, `riderRejected`, `paymentCollected`, and `OfferDispatch` use `RIDER`. No production source constructs `ONLINE_RIDERS`. The only construction found is `apps/pharmacy_server/pharmacy_server_notifications/src/test/java/in/medmate/pharmacy_server/notifications/PushSenderTest.java:57`. `PushSender.send` treats an audience that is neither `CUSTOMER` nor `RIDER` as "every online rider" (`PushSender.java:45-47`).

No request or response body. No pagination.

## 5. Business Rules and Validations

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-SHARED-001 | A missing page defaults to 1 and a missing size defaults to 25 | default | `PageQuery.parse` / `whole`, `PageQuery.java:16-18` and `:40-43` | No failure |
| BR-SHARED-002 | Page must be an integer of at least 1. Size must be an integer from 1 to 100. A blank or non-numeric value is rejected. A null argument is the default, not a blank | validation | `PageQuery.java:19-21` and `:40-57` | `ApiProblem` 400, title `Bad request`, detail `Page is not valid` |
| BR-SHARED-003 | The SQL offset is `(page - 1) * size` | calculation | `PageQuery.java:12-14` | No failure in this method. See GAP-SHARED-006 |
| BR-SHARED-004 | Search text is trimmed and lowercased with `Locale.ROOT`. Null becomes an empty string | default | `PageQuery.java:25-29` | No failure |
| BR-SHARED-005 | An empty search becomes an empty LIKE pattern. Otherwise the text is wrapped in `%` and `\`, `%`, and `_` are escaped | constraint | `PageQuery.java:32-37` | No failure. Callers must use SQL `ESCAPE '\'` or the backslashes are ordinary characters |
| BR-SHARED-006 | A null or blank date is an open end of the range | default | `DayRange.java:22-25` | No failure |
| BR-SHARED-007 | A present date must be an ISO local date after trim. If both ends exist and the start is after the end, the range is rejected. The same start and end is accepted. `ZONE` is not applied | validation | `DayRange.java:13-34` | `ApiProblem` 400, title `Bad request`, detail `The date range is not valid.` |
| BR-SHARED-008 | A request id is kept only when it is 1 to 64 characters from `A-Z`, `a-z`, `0-9`, `.`, `_`, and `-`. Anything else, including null and blank, is replaced with a random UUID | validation | `RequestIds.java:11-19` | No HTTP error. A new id is used |
| BR-SHARED-009 | The problem body prefers the request attribute `medmate.requestId` when it is a non-blank string, and otherwise resolves the `X-Request-Id` header | default | `ProblemResponses.java:32-38` | No failure. The attribute value is not checked against BR-SHARED-008 |
| BR-SHARED-010 | An `ApiProblem` becomes a problem body with that status, that title, the exception message as detail, and `requestId` | constraint | `ApiExceptionHandler.java:17-22` | That HTTP status. The advice does not log it |
| BR-SHARED-011 | An `IllegalArgumentException` becomes HTTP 400, title `Bad request`, detail equal to the exception message | validation | `ApiExceptionHandler.java:25-31` | 400, and a warning that contains only the request id |
| BR-SHARED-012 | An exception that implements `ErrorResponse` is not rewritten by this advice | constraint | `ApiExceptionHandler.java:35-38` | Rethrown. Body not defined in this module |
| BR-SHARED-013 | Any other exception becomes HTTP 500 with title and detail `Unexpected error` | constraint | `ApiExceptionHandler.java:39-44` | 500. The original message stays out of the body and is logged with the stack |
| BR-SHARED-014 | Filter errors use a fixed problem map: `type`, `title`, `status`, `detail`, `requestId`, content type `application/problem+json` | constraint | `ProblemResponses.java:18-29` | The caller chooses the status. `IOException` propagates |
| BR-SHARED-015 | Push wording uses a trimmed caller string when it is non-blank, and a fixed fallback sentence otherwise | default | `PushCopy.java:137-141` | No failure |
| BR-SHARED-016 | No order push is sent when the new status is null, `PAYMENT_PENDING`, or `PRESCRIPTION_PENDING` | state transition | `PushCopy.java:86-88` | Empty list |
| BR-SHARED-017 | Entering `CONFIRMATION_PENDING` from `PRESCRIPTION_PENDING` says the prescription was verified. Entering it from null or `PAYMENT_PENDING` says the order was placed. Any other previous status sends nothing | state transition | `PushCopy.java:89-97` | One customer notice, or an empty list |
| BR-SHARED-018 | `ASSIGNING_RIDER`, `RIDER_ASSIGNED`, `RIDER_ARRIVED_PHARMACY`, `RIDER_ON_THE_WAY`, `RIDER_ARRIVED_CUSTOMER`, and `DELIVERED` each send one customer notice with the fixed title and body in section 4 | state transition | `PushCopy.java:99-117` | One notice. Audience is always `CUSTOMER` |
| BR-SHARED-019 | `CANCELLED` after `PRESCRIPTION_PENDING` uses the prescription-rejection wording. Any other cancellation says the order was cancelled. The note overrides the fallback body | state transition | `PushCopy.java:118-128` | One customer notice |
| BR-SHARED-020 | Any other next status sends no notice | default | `PushCopy.java:130` | Empty list, no log |
| BR-SHARED-021 | A collected amount is shown in rupees with two digits, half-up. A null amount omits the amount | calculation | `PushCopy.java:56-64` | No failure. Null amount still produces `collected for this order.` |
| BR-SHARED-022 | Prescription, medicine, and order notices go to `CUSTOMER`. Rider approval, rejection, and payment collected go to `RIDER`. `PushCopy` never selects `ONLINE_RIDERS` | constraint | `PushCopy.java:46-76` and `:133-135` | No failure |
| BR-SHARED-023 | A null push data map is stored as an empty immutable map. A provided map is copied | default | `PushNotice.java:16-18` | No failure |

The same page rule is enforced once, in `PageQuery.parse`. Catalog catches the resulting `ApiProblem` and substitutes the same detail string (`CatalogRules.java:132-135`), so the client still sees `Page is not valid`, but not through `ApiExceptionHandler`. The LIKE escape is enforced in this module and again by `ESCAPE '\'` in the billing, expenses, orders, and stock SQL that was opened. Those two layers agree on the escape character. Confidence: High.

`IllegalArgumentException` and `ApiProblem` both can surface a caller-written sentence. They are different paths: only the former is logged, and only as an id.

## 6. Data Used and Produced

Reads:

| Source | Fields used | Evidence |
| --- | --- | --- |
| Request attribute `medmate.requestId` | A string id, if a non-blank `String` | `ProblemResponses.java:32-35` |
| Header `X-Request-Id` | The raw header, then the safe-id check | `RequestIds.java:8` and `:15-19`, `ProblemResponses.java:37-38` |
| Caller arguments | Page and size strings, date strings, search text, exception message, push ids, status names, amount, reason text | The public methods in section 4 |
| App YAML | Not read by this module. `spring.mvc.problemdetails.enabled` changes how Spring serializes `ProblemDetail` | `application.yml:21-23` |

Writes:

| Target | What | Condition |
| --- | --- | --- |
| HTTP response | Problem JSON, status, and `application/problem+json` | `ProblemResponses.write` |
| HTTP response | `ProblemDetail` returned to Spring | `ApiExceptionHandler` |
| Database, files, cache | None | No store or client in this module |

`RequestIdFilter`, which is not in this module, writes the attribute, the response header, and the MDC (`RequestIdFilter.java:24-31`).

Data models: `PageQuery`, `DayRange`, and `PushNotice` are in-memory records. No tables, indexes, or Flyway scripts belong to this module. `PushNotice.data` is an immutable copy. `DayRange.ZONE` is a public `ZoneId` and is not stored.

Transactions and consistency: N/A, because this module opens no transaction and takes no lock. The comment on `PushNotice` says the push is sent after the surrounding transaction commits (`PushNotice.java:6`). The listener that does that is `PushDispatch`, with `fallbackExecution = true`, so a publish outside a transaction is also sent (`PushDispatch.java:27-28`).

Events: this module publishes and consumes none. Other modules publish `PushNotice` as a Spring application event. Notifications consumes it.

Sensitive data: the module stores nothing. `paymentCollected` puts a rupee amount into the push body (`PushCopy.java:56-64`). Rejection reasons and cancellation notes are copied into push bodies after trim (`PushCopy.java:137-141`). Problem details copy `ApiProblem` and `IllegalArgumentException` messages to the client (`ApiExceptionHandler.java:19` and `:28`). The 500 path replaces the message with `Unexpected error` (`ApiExceptionHandler.java:41`). Request ids are correlation values, not account identifiers. No secret, token, or phone number is hardcoded here.

Lineage:

- Header or generated UUID → `RequestIdFilter` attribute and MDC → `requestId` on the problem JSON.
- `page` and `size` strings → `PageQuery` → `offset` passed to a caller's query.
- `from` and `to` strings → `DayRange` → `LocalDate` bounds passed to a caller's query.
- Order status pair, or a review decision → `PushCopy` → `PushNotice` → notifications → FCM. This last hop is outside the module.

## 7. Logging, Monitoring and Error Handling

The only logger is SLF4J on `ApiExceptionHandler` (`ApiExceptionHandler.java:15`). No other class in the module logs. The process pattern is `%5p [requestId=%X{requestId:-}]` (`application.yml:25-27`). `prod` uses ECS JSON on the console (`application-prod.yml:1-4`). The advice messages do not themselves print the MDC key; the pattern does, when the filter has set it.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| warn | `Rejected request {}` | `ApiExceptionHandler.java:27` | Request id only. The exception message is not a log argument | `IllegalArgumentException` |
| error | `Unhandled error {}` | `ApiExceptionHandler.java:40` | Request id, plus the exception as the logging cause, so the message and stack are included | Catch-all, after `ErrorResponse` is excluded |

Audit logging: absent in this module.

Metrics and tracing: none in this module. The correlation id is `X-Request-Id` / attribute `medmate.requestId` / MDC `requestId`, created in the app filter and copied onto problem JSON here.

Error handling:

- `ApiProblem` is not logged and is returned to the client.
- `NumberFormatException` inside page parsing is replaced by `ApiProblem` and the original exception is not kept as the cause (`PageQuery.java:49-52`).
- `DateTimeException` inside date parsing is replaced the same way (`DayRange.java:26-29`).
- `ErrorResponse` is rethrown (`ApiExceptionHandler.java:36-38`).
- Any other exception is logged and replaced with a generic 500 (`ApiExceptionHandler.java:39-44`).
- `ProblemResponses.write` does not catch `IOException`.
- No retries and no fallbacks.

Sensitive data in logs: severity Medium for the error line. The 500 response hides the exception message, and the test asserts that a message containing the word password is absent from the JSON (`ApiExceptionHandlerTest.java:36-41`, fixture `TestErrorController.java:15-16`). The same exception is passed to `log.error`, so that text is still written to the log. The warning line for a bad request does not include the message. `ApiProblem` details, which can include a caller's sentence, are not logged.

## 8. Security Considerations

This module does not authenticate or authorize. It does not read secrets or environment variables.

On `local`, `prod`, and `identity-it`, identity registers `JwtFilter` and `PharmacyGateFilter` and uses `ProblemResponses.write` for unauthenticated and forbidden responses (`IdentityConfiguration.java:34` and `:116-126`). On every other profile, `OpenSecurityConfig` permits every request and those writers are not registered (`OpenSecurityConfig.java:12-19`). `ApiExceptionHandler` still runs, because it has no profile.

Request-id characters are restricted before they are echoed by the filter, which limits log injection through `X-Request-Id` (`RequestIds.java:11-19`). A value already stored on the request attribute is copied into the problem body without that check (`ProblemResponses.java:32-35`). The only production writer of that attribute found is `RequestIdFilter`, which stores the result of `resolve`, so the usual path is safe. A later component that overwrites the attribute can place an unchecked string into the problem JSON.

`PageQuery.like` escapes LIKE wildcards. It does not run SQL. The four production callers that were opened pair it with `ESCAPE '\'`.

`IllegalArgumentException` messages are returned to the client with no redaction (GAP-SHARED-002). `ApiProblem` details are client-visible by design. The 500 body is generic. JSON is written by Jackson, so the filter body is encoded. There is no HTML renderer here.

No access-control decision is made in this module. A missing or rejected session is described by identity and only serialized here.

## 9. Testing and Quality

| Test | What it covers | Evidence |
| --- | --- | --- |
| `PageQueryTest` | Default page and size, offset for page 2 size 10, blank, zero, 101, non-numeric, and negative page as 400 `ApiProblem`, LIKE escaping, needle lowercasing | `PageQueryTest.java:14-47` |
| `DayRangeTest` | Both ends open, one end open, reversed range, unreadable date | `DayRangeTest.java:13-31` |
| `PushCopyTest` | Prescription and medicine copy, skipped payment and prescription-pending statuses, prescription approval versus "order placed", assigning-rider audience, later statuses, cancellation notes, rider approval, payment amount, rider rejection | `PushCopyTest.java:14-92` |
| `RequestIdsTest` (app module) | Safe id kept; null, empty, unsafe, and 65-character ids replaced with a UUID | `RequestIdsTest.java:10-27` |
| `ApiExceptionHandlerTest` (app module) | `IllegalArgumentException` → 400 with title, detail, and `requestId`. `IllegalStateException` → 500 with a generic detail that does not contain the cause | `ApiExceptionHandlerTest.java:18-42` |
| `SupportControllerTest` (app module) | An `ApiProblem` thrown by a stub becomes 400 or 403 with that detail | `SupportControllerTest.java:31-33` and `:85-102` |
| `IdentityFlowIT` | Detail text produced by the filter writer: `Pharmacy is not approved`, `Session was not accepted` | `IdentityFlowIT.java:273` and `:835` |
| `PushSenderTest` | Builds `PushNotice`, including `ONLINE_RIDERS` | `PushSenderTest.java:57` |

Untested critical paths:

- No test in this module, and none found elsewhere, asserts the `ApiProblem` branch's title and `requestId` together. Slice tests check status and detail.
- `ProblemResponses.write` has no test that asserts `type`, `status`, content type, or `requestId`. The IT checks detail only.
- The `ErrorResponse` rethrow has no test.
- `PushNotice`'s null-data copy has no test.
- `paymentCollected` with a null amount, `orderStatus` with a null next status, and an unrecognized next status have no test.
- `DayRange.ZONE` has no test because nothing calls it.
- Equal start and end dates are allowed by `isAfter` and are not asserted.

Code smells: `PushCopy.orderStatus` is a long chain of status comparisons (`PushCopy.java:84-130`). The prescription-verified and prescription-rejected sentences are duplicated between the dedicated methods and `orderStatus` (`PushCopy.java:13-24` and `:89-124`). `ProblemResponses` rebuilds a problem JSON map because a filter cannot return `ProblemDetail` through the advice. No `TODO`, `FIXME`, or `HACK`. No dead method inside the module other than the unused public constant `DayRange.ZONE` and the enum constant `ONLINE_RIDERS`, which production code does not construct.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence (file:line) | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-SHARED-001 | contract mismatch | The catch-all rethrows `ErrorResponse` and does not set `requestId`. This module does not define the body Spring then writes. Validation and unreadable-JSON failures commonly implement `ErrorResponse` | `ApiExceptionHandler.java:34-38` | Med | Some errors carry `requestId` and some may not, so support cannot correlate them from the body | Handle those exceptions here, or add `requestId` in one place that covers them |
| GAP-SHARED-002 | security | `IllegalArgumentException.getMessage()` is copied into the client body. The 500 path hides the message. Any library or domain `IllegalArgumentException` on a request thread becomes public text | `ApiExceptionHandler.java:25-31` and `:41` | Med | Internal sentences can leak to the client | Map this exception to a fixed detail, and keep the raw message in the log |
| GAP-SHARED-003 | logging | `ApiProblem` responses are not logged. A 400 from bad paging and a 403 from a business rule leave no application log line in this advice | `ApiExceptionHandler.java:17-22` compared with `:27` and `:40` | Low | Failed business calls are invisible unless access logs are enough | Log status, title, and request id, not the detail, when an `ApiProblem` is mapped |
| GAP-SHARED-004 | dead code | `DayRange.ZONE` is `Asia/Kolkata` and `parse` does not use it. No other file references `DayRange.ZONE`. Other modules declare their own `Asia/Kolkata` constant | `DayRange.java:11-18` | Low | The shared zone can drift from the copies | Use this constant at the call sites, or remove it until a caller needs it |
| GAP-SHARED-005 | validation | `PageQuery` and `DayRange` are public records. `new PageQuery(0, 500)` and a reversed `DayRange` do not pass through `parse` | `PageQuery.java:7` and `:16-21`, `DayRange.java:9` and `:16-18` | Low | A caller that builds the record directly can page or filter outside the rules | Enforce the same checks in the compact constructor |
| GAP-SHARED-006 | validation | `parse` has no upper bound on page. `(page - 1) * size` is a Java `int` and wraps for a very large page | `PageQuery.java:12-20` | Low | A huge page can become a negative offset in the caller's SQL | Reject a page whose offset would overflow |
| GAP-SHARED-007 | dead code | `ONLINE_RIDERS` is part of the send contract in `PushSender`, and no production publisher constructs it. Dispatch sends one `RIDER` notice per rider | `PushAudience.java:6`, `OfferDispatch.java:169-171`, `PushSender.java:45-47`, `PushSenderTest.java:57` | Low | The broadcast branch is only proven by a unit test | Keep it only if a publisher is planned; otherwise remove the constant and the branch together |
| GAP-SHARED-008 | error-handling | A next status that `orderStatus` does not recognize returns an empty list and logs nothing | `PushCopy.java:130` | Low | A new `OrderRules` status sends no customer push until this chain is updated | Log the unrecognized pair, or fail the test when `OrderRules` gains a status |
| GAP-SHARED-009 | security | A request id taken from the attribute skips the safe-character check that the header goes through | `ProblemResponses.java:32-35`, `RequestIds.java:15-18` | Low | If anything other than `RequestIdFilter` sets the attribute, that string is embedded in the problem JSON | Run `RequestIds.resolve` on the attribute as well, or ignore an attribute that fails the pattern |
| GAP-SHARED-010 | error-handling | Page and date parsing drop `NumberFormatException` and `DateTimeException` instead of keeping them as the cause | `PageQuery.java:49-52`, `DayRange.java:26-29` | Low | The generic client message is intentional, and the cause is also unavailable to logs because `ApiProblem` is not logged | Keep the cause on the `ApiProblem` if GAP-SHARED-003 is fixed |
| GAP-SHARED-011 | logging | The generic 500 body hides the exception message, and `log.error` records the exception anyway | `ApiExceptionHandler.java:40-41`, `ApiExceptionHandlerTest.java:36-41` | Low | A secret placed in an exception message is still written to the log | Keep stacks, and do not put secrets in exception messages. The log will not redact them |
| GAP-SHARED-012 | naming drift | `PushNotice` says it is sent after the surrounding transaction commits. `PushDispatch` also runs when there is no transaction (`fallbackExecution = true`) | `PushNotice.java:6`, `PushDispatch.java:27-28` | Low | A push published outside a transaction is sent immediately, which the shared comment does not say | Point the comment at `PushDispatch`, including the no-transaction case |

The inventory's "no sibling dependencies" and "no routes" claims match this module (`pom.xml:16-26`, no mapping annotations). The `PushCopy` comment that status names match `OrderRules` matches the constants at `OrderRules.java:15-24`. Confidence: High.

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-SHARED-001 | Should `ONLINE_RIDERS` stay in the public enum when production dispatch notifies each rider with audience `RIDER`? |
| OQ-SHARED-002 | Clients see the title `Prescription verified` on two types, `prescription` and `order`. Are those one event or two? The same split exists for `Prescription not verified`. |
| OQ-SHARED-003 | Is an unbounded page number acceptable, or should `PageQuery.parse` reject a page whose offset does not fit in an integer? |
| OQ-SHARED-004 | Who owns this module? Git shows the last editor and there is no `CODEOWNERS` entry. |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Problem detail | The HTTP error body: title, status, detail, and `requestId`. Filter responses also set `type` to `about:blank`. |
| Request id | The correlation value from `X-Request-Id`, or a UUID when the header is missing or unsafe. Attribute name `medmate.requestId`. |
| Page | A 1-based page index and a size of 1 to 100. Offset is zero-based. |
| Day range | Two optional calendar dates. A missing end means no bound on that side. |
| Needle | Trimmed, lowercased search text, used for an exact rank comparison in stock. |
| LIKE pattern | The needle wrapped for a SQL `LIKE`, with wildcard characters escaped. |
| Push notice | One notification payload: who, audience, title, body, type, subject id, and optional data. |
| Audience | `CUSTOMER`, `RIDER`, or `ONLINE_RIDERS`. |

### Files reviewed

Module (every main and test Java file, and the POM):

- `apps/pharmacy_server/pharmacy_server_shared/pom.xml`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/push/PushAudience.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/push/PushCopy.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/push/PushNotice.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/DayRange.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/PageQuery.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/test/java/in/medmate/pharmacy_server/shared/push/PushCopyTest.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/test/java/in/medmate/pharmacy_server/shared/web/DayRangeTest.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/test/java/in/medmate/pharmacy_server/shared/web/PageQueryTest.java`

Process and caller files opened for inbound behavior (not a full review of those modules):

- `apps/pharmacy_server/pom.xml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml` (logging header)
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandlerTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/shared/web/RequestIdsTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_servertest/TestErrorController.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/support/web/SupportControllerTest.java` (imports and two assertions)
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java` (through the allow-list start)
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/access/SupportProblem.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java` (product method)
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogService.java` (conflict and missing catches, `problem`)
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogRules.java` (page parse)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/OrderRules.java` (status constants)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/OfferCopy.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/AdminOrderRules.java` (like parse)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OfferDispatch.java` (notice construction)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java` (list parameters)
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/PushSender.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/PushDispatch.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/SaleController.java`
- `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorController.java`
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java` (list method)
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockService.java` (page arguments and `unavailable`)
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/store/StockStore.java` (inventory page and LIKE escape samples)
- `apps/pharmacy_server/pharmacy_server_expenses/src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseController.java`
- `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/web/LeadService.java` (imports)
- `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeService.java` (imports)

No `target/` directory was present in the module file list. No generated sources were reviewed because none are in the module. Caller modules were not read beyond the call sites above. The complete set of `new ApiProblem(...)` messages was not enumerated.
