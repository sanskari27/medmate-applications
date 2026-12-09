# Module: App

## 1. Overview

This module is the pharmacy server process. It does not own a business screen. It boots Spring, loads every feature module that is on the classpath, and decides which profile is running: an open process with no pharmacy database, or the `local`, `prod`, or `identity-it` process that opens Postgres, runs Flyway, and requires a signed-in user for routes that are not on the public list.

The Maven artifact is `in.medmate:pharmacy_server_app` (`apps/pharmacy_server/pharmacy_server_app/pom.xml:13-14`). The parent reactor is Spring Boot 3.5.6 and Java 21 (`apps/pharmacy_server/pom.xml:9-10`, `apps/pharmacy_server/pom.xml:52`). The entry class is `MedmateServerApplication` (`apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java:6-11`). `@SpringBootApplication` sits on package `in.medmate.pharmacy_server`, so component scan picks up feature packages from the other jars. Persistence in this module is a Hikari `DataSource`. A search of `apps/pharmacy_server` found no `jakarta.persistence` import, no `@Entity`, and no `spring-boot-starter-data-jpa`.

Module owner or team: Not found in code. No `CODEOWNERS` file exists in the repo. The last commit that touched this module path is `8e4c556` on 2026-12-07, message "Add UPI payment collection functionality for orders". That date is the path history, not a claim that the commit only changed this module.

Maturity: 6 production Java files and 49 test Java files (55 total under `src`). A search of this module's Java and YAML found no `TODO`, `FIXME`, or `HACK`. The production types covered here have tests for request ids, CORS, actuator exposure, and problem JSON. `RiderLiveHealth` and the `prod` profile have no test in this module. Tests were read, not executed.

## 2. Where It Is Used (Consumers and Dependencies)

No other Maven module depends on `pharmacy_server_app`. The parent reactor lists it last (`apps/pharmacy_server/pom.xml:48`). Inbound callers are HTTP and WebSocket clients of the running process, the Docker health check, and the `*IT` suite that boots this process.

Outbound, the process is the composition root. Its `pom.xml` depends on every other reactor module (`apps/pharmacy_server/pharmacy_server_app/pom.xml:17-151`). Spring Security arrives transitively from `pharmacy_server_identity` (`apps/pharmacy_server/pharmacy_server_identity/pom.xml:32`). Flyway arrives from the same module (`apps/pharmacy_server/pharmacy_server_identity/pom.xml:35-40`). This module declares `spring-boot-starter-web`, `spring-boot-starter-actuator`, `spring-boot-starter-jdbc`, the Postgres driver, and, for tests, `spring-boot-starter-test` plus Testcontainers JUnit and Postgres 1.21.4 (`apps/pharmacy_server/pharmacy_server_app/pom.xml:152-185`).

```mermaid
flowchart LR
  clients[HTTP and WebSocket clients]
  docker[Docker HEALTHCHECK]
  app[pharmacy_server_app]
  features[27 feature modules]
  pg[(Postgres pharmacy DB)]
  catalog[(Postgres catalog DB)]
  clients --> app
  docker --> app
  app --> features
  app --> pg
  features --> catalog
```

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Browsers and apps | HTTP on port 8080 | All feature routes scanned into this process | `application.yml:1-2`; scan `MedmateServerApplication.java:6` |
| Inbound | Docker `HEALTHCHECK` | `GET /actuator/health` | Container health | `apps/pharmacy_server/Dockerfile:96-99` |
| Inbound | `*IT` classes in this module | Full Spring context, profile `identity-it` except `ActuatorHealthIT` | Exercise feature routes through this process | Section 9 |
| Outbound | All 27 sibling modules | Maven, then component scan | Feature controllers, stores, filters | `pom.xml:17-151` |
| Outbound | Postgres pharmacy database | JDBC `DataSource` | Primary pool on `local`, `prod`, `identity-it` | `LocalDataSourceConfig.java:11-24` |
| Outbound | Postgres catalog database | Second Hikari pool in the catalog module | Opened only when `medmate.catalog.url` is set | `CatalogConfiguration.java:16-30` |
| Outbound | Identity security chain | `SecurityFilterChain` bean | Auth on `local`, `prod`, `identity-it` | `IdentityConfiguration.java:34` and `:90-127` |
| Outbound | S3 or memory documents | `DocumentStore` chosen from `medmate.uploads` | Uploads | `S3StorageClients.java:19-23` |
| Outbound | Resend or recording mail | `MailSender` bean | Mail | `IdentityConfiguration.java:66-71` |
| Outbound | Telinfy or recording SMS | `SmsSender` bean | SMS when the API key is non-blank | `IdentityConfiguration.java:56-61` |
| Outbound | Google Routes | HTTP, 1 second timeout | Road matrix when `medmate.maps.api-key` is set | `RoadMatrixConfiguration.java:9-14`, `HttpRoadMatrix.java:32-39` |
| Outbound | Firebase or a logging stand-in | `FcmClient` | Push when credentials JSON is set | `PushConfiguration.java:31`, `FcmClients.java:8-11` |
| Outbound | Cashfree | HTTP from the cart module | Pay-in when app id and secret are both set | `CashfreeOptions.java:16-18` |
| Outbound | Cache, Kafka, Rabbit, JMS | None in this module | No listener or cache annotation under `pharmacy_server_app` | Search of this module |

Feature business rules stay in the feature documents. The routes below are inbound evidence: path strings that appear in this module's tests. HTTP methods were not re-read on every call. Suffix fragments such as `/returns`, `/decision`, `/claim`, `/file`, and `/cart` are appended to a resource path in that test; they are not separate roots.

| Test | What it drives | Feature routes hit |
| --- | --- | --- |
| `ActuatorHealthIT` | This process, default profile | `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/info`, `/actuator/env`, `/actuator/heapdump` |
| `IdentityFlowIT` | OTP, PIN, staff, pharmacy application, review, owners, invoice settings | `/auth/otp/send`, `/auth/otp/verify`, `/auth/pin`, `/auth/pin/set`, `/auth/refresh`, `/auth/sign-out`, `/auth/admin-bootstrap`, `/staff`, `/pharmacy/staff`, `/pharmacy/application`, `/pharmacy/profile`, `/pharmacy/verification`, `/pharmacy/invoice-settings`, `/pharmacy-applications`, `/pharmacy-owners`, `/pharmacies/{id}/documents/{slot}`, plus test-only `/probe/business` and `/probe/permission/{key}` |
| `SupportFlowIT` | Case claim, reply, resolve, FAQ | `/support/cases`, `/support/faqs` |
| `SupportStreamIT` | Support WebSocket | `/support/stream`, `/support/cases` |
| `SupportControllerTest` | Support MVC slice, filters off | `/support/faqs`, `/support/cases` |
| `EmployeeFlowIT` | Employees | `/pharmacy/employees` |
| `DistributorIT` | Distributors and payments | `/pharmacy/distributors` |
| `CatalogIT` | Catalog search and drug/FMCG writes | `/api/search`, `/api/products`, `/api/v1/catalog`, `/api/v1/catalog/drugs`, `/api/v1/catalog/fmcg` |
| `PurchaseIT` | Purchases, stock read, distributor payments | `/pharmacy/purchases`, `/pharmacy/inventory`, `/pharmacy/distributors` |
| `OfferIT` | In-store offers | `/pharmacy/offers` |
| `BillIT` | Counter bills | `/pharmacy/bills` |
| `SaleIT` | Sales list and a return | `/pharmacy/sales` |
| `PatientIT` | Patients, a repayment, export, a return | `/pharmacy/patients`, `/pharmacy/patients/export`, `/pharmacy/bills`, `/pharmacy/sales` |
| `ExpenseIT` | Expenses list, filter, export | `/pharmacy/expenses`, `/pharmacy/expenses/export` |
| `ReportIT` | Two named reports and an export | `/pharmacy/reports/gstr1`, `/pharmacy/reports/gstr1/export`, `/pharmacy/reports/party-outstanding` |
| `DashboardIT` | Dashboard | `/pharmacy/dashboard` |
| `LeadIT` | Public leads | `/api/v1/leads` |
| `DepartmentsFlowIT` | Departments | `/pharmacy/departments` |
| `WardsFlowIT` | Wards and admissions | `/pharmacy/wards`, `/pharmacy/admissions` |
| `DoctorsFlowIT` | Doctors and departments | `/pharmacy/doctors`, `/pharmacy/departments` |
| `InsightIT` | Pharmacy insights | `/pharmacy-insights`, `/pharmacy-owners` |
| `PrepExportIT` | Inventory prep and export | `/api/v1/inventory-prep`, `/api/v1/catalog/drugs` |
| `AvailableCatalogIT` | Customer catalog | `/api/v1/customer/catalog`, `/api/v1/catalog/categories` |
| `CartIT` | Cart lines, coupon, pharmacy, payment, delivery, prescription | `/api/v1/customer/cart` and the `/lines`, `/coupon`, `/pharmacies`, `/payment-method`, `/delivery-type`, `/prescription` children |
| `OrderIT` | Checkout through admin, pharmacy, and rider | `/api/v1/customer/cart/checkout`, `/api/v1/customer/orders`, `/api/v1/admin/order-prescriptions`, `/api/v1/pharmacy/online-orders`, `/api/v1/rider/orders`, `/api/v1/rider/profile`, `/api/v1/rider/presence`, `/api/v1/rider/location`, `/pharmacy/sales` |
| `OfferTrackingIT` | Ride offer acceptance and live tracking | `/api/v1/customer/cart/checkout`, `/api/v1/pharmacy/online-orders`, `/api/v1/rider/orders`, `/api/v1/orders/{orderId}/tracking`, WebSocket `/orders/track` |
| `OrderTrackExpiryIT` | Expired tracking socket | WebSocket `/orders/track` |
| `CareIT` | Family, medicines, dosage, prescriptions | `/api/v1/customer/family`, `/api/v1/customer/medicines`, `/api/v1/customer/dosage`, `/api/v1/customer/prescriptions` |
| `PrescriptionUploadIT` | Prescription upload review | `/api/v1/customer/prescription-uploads`, `/api/v1/prescription-uploads` |
| `MedicineRequestIT` | Medicine request review | `/api/v1/customer/medicine-requests`, `/api/v1/medicine-requests` |
| `RiderIT` | Rider profile, presence, work rates, admin review | `/api/v1/rider/profile`, `/api/v1/rider/presence`, `/api/v1/rider/work-rates`, `/api/v1/admin/riders`, `/api/v1/admin/rider-work-rates` |
| `RiderLocationControllerTest` | Location slice, filters off | `/api/v1/rider/location` |
| `ApiCorsTest` | CORS preflight on the open chain | `OPTIONS /auth/otp/send`, `OPTIONS /api/v1/leads` |
| `ApiExceptionHandlerTest` | Problem JSON, filters off | `/test/bad-request`, `/test/boom` |

A search of this module's tests found no path for `/api/v1/coupons`, `/pharmacy/coupons`, `/api/v1/customer/coupons/preview`, `/api/v1/customer/pharmacies/{pharmacyId}/coupons`, `/api/v1/customer/push-token`, `/api/v1/rider/push-token`, `/webhooks/cashfree`, `/payments/cashfree/return`, or `/api/v1/rider/ride-offer`. There is no `CouponIT` and no notifications `*IT`. Many customer, stock, rider-wallet, and report routes from the inventory appendix also do not appear. That is a coverage fact about this suite, not a claim that those production routes are missing. Production mappings were not re-counted in feature controllers for this document.

`/orders/track` and `/support/stream` are WebSocket handlers, not MVC mappings (`apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/stream/OrderTrackConfiguration.java:16`, `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/config/SupportConfiguration.java:39`). The inventory route appendix lists both. The secured chain permits them (`IdentityConfiguration.java:100-101`).

The inventory module row for app lists test routes `GET /test/bad-request` and `GET /test/boom` (`docs/modules/_module-inventory.md:66`). It does not list `GET /probe/business` or `GET /probe/permission/{key}`, which exist only inside `IdentityFlowIT` (`IdentityFlowIT.java:1506-1531`). None of those four routes are under `src/main`.

## 3. What It Contains

```
apps/pharmacy_server/pharmacy_server_app/
  pom.xml
  src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java
  src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java
  src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java
  src/main/java/in/medmate/pharmacy_server/config/LocalDataSourceConfig.java
  src/main/java/in/medmate/pharmacy_server/config/ApiCorsConfiguration.java
  src/main/java/in/medmate/pharmacy_server/riders/RiderLiveHealth.java
  src/main/resources/application.yml
  src/main/resources/application-local.yml
  src/main/resources/application-prod.yml
  src/main/resources/application-identity-it.yml
  src/test/java/.../*IT.java, *Test.java, *Database.java
  src/test/java/in/medmate/pharmacy_servertest/TestErrorController.java
  src/test/resources/docker-java.properties
```

The runnable jar name is `pharmacy_server.jar` (`pom.xml:189`, `Dockerfile:93`). The Maven artifact id remains `pharmacy_server_app`. The `build-info` goal is enabled (`pom.xml:198-204`), which is what `/actuator/info` reads.

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `MedmateServerApplication` | `main` calls `SpringApplication.run` | `MedmateServerApplication.java:8-10` |
| `RequestIdFilter` | One filter per request, highest precedence. Resolves `X-Request-Id`, stores it, echoes it, puts it on the MDC, and removes it | `RequestIdFilter.java:15-32` |
| `OpenSecurityConfig` | The only application `SecurityFilterChain` when the profile is not `local`, `prod`, or `identity-it`. CSRF off, CORS on, every request permitted | `OpenSecurityConfig.java:11-20` |
| `LocalDataSourceConfig` | Primary Hikari pool on `local`, `prod`, and `identity-it` | `LocalDataSourceConfig.java:11-24` |
| `ApiCorsConfiguration` | CORS allow-list for `/**`, no profile guard | `ApiCorsConfiguration.java:10-31` |
| `RiderLiveHealth` | Actuator indicator named `riderLive` on `local`, `prod`, and `identity-it` | `RiderLiveHealth.java:9-24` |

Scheduled jobs, listeners, and consumers owned by this module: N/A, because no `@Scheduled`, `@EventListener`, `@KafkaListener`, `@RabbitListener`, or `@JmsListener` exists under `pharmacy_server_app`. The running process still schedules work when `local`, `prod`, or `identity-it` is active, because `RiderLiveConfiguration` is `@EnableScheduling` on those profiles (`apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/RiderLiveConfiguration.java:13-14`). The job classes themselves are in the orders and riders modules, not here.

`RiderLiveStartup` (`@Order(0)`) loads online riders, then `ActiveOrderStartup` (`@Order(1)`) loads active orders (`RiderLiveStartup.java:12-25`, `ActiveOrderStartup.java:14-32`). Both are `ApplicationRunner`s on the same three profiles. `RiderLive.ready()` is true only after both loads (`RiderLive.java:28-36` and `:55-65`).

### Configuration

Base `application.yml` applies to every profile. Profile files override it.

| Key | Base value | Who reads it |
| --- | --- | --- |
| `server.port` | `8080` | Boot |
| `server.shutdown` | `graceful` | Boot |
| `spring.lifecycle.timeout-per-shutdown-phase` | `20s` | Boot |
| `spring.application.name` | `medmate-server` | Boot |
| `spring.autoconfigure.exclude` | datasource auto-config, user-details auto-config, management security auto-config | `application.yml:8-12` |
| `spring.flyway.enabled` | `false` | Overridden to `true` on `local`, `prod`, and `identity-it` |
| `spring.servlet.multipart.max-file-size` | `6MB` | Boot |
| `spring.servlet.multipart.max-request-size` | `40MB` | Boot |
| `spring.mvc.problemdetails.enabled` | `true` | Boot |
| `logging.pattern.level` | `%5p [requestId=%X{requestId:-}]` | Boot. `prod` also sets console format to ECS (`application-prod.yml:1-4`) |
| `management.endpoints.web.exposure.include` | `health,info` | Actuator |
| `management.endpoint.health.probes.enabled` | `true` | Adds `/actuator/health/liveness` and `/actuator/health/readiness` |
| `management.endpoint.health.show-details` | `never` | Hides indicator details, including `riderLive=loading` |
| `management.info.build.enabled` / `java.enabled` | both `true` | `/actuator/info` |
| `medmate.cart.fees.handling-fee` | `5.00` | `CartOptions` via `CartConfiguration` on the three profiles (`CartConfiguration.java:6-10`) |
| `medmate.cart.fees.platform-fee` | `10.00` | same |
| `medmate.cart.fees.tax-total` | `0.00` | same |
| `medmate.cart.fees.cod-fee` | `0.00` | same |
| `medmate.cart.fees.instant-fee` | `25.00` | same |
| `medmate.fcm.credentials-json` | env `MEDMATE_FCM_CREDENTIALS_JSON`, default empty | `PushConfiguration.java:31` |
| `medmate.maps.api-key` | env `MEDMATE_MAPS_API_KEY`, default empty | `RoadMatrixConfiguration.java:14` |
| `medmate.dispatch.radius-km` | `8` | `DispatchSettings.java:18` |
| `medmate.dispatch.offer-limit` | `8` | `DispatchSettings.java:19` |
| `medmate.dispatch.offer-window-seconds` | `45` | `DispatchSettings.java:20` |
| `medmate.dispatch.widen-radius-km` | `15` | `DispatchSettings.java:21` |
| `medmate.dispatch.poll-seconds` | `10` | `DispatchSettings.java:22` |
| `medmate.tracking.heartbeat-seconds` | `25` | `OrderTrackHub.java:42` |
| `medmate.cashfree.app-id` | env `CASHFREE_APP_ID`, default empty | `CashfreeOptions` |
| `medmate.cashfree.secret` | env `CASHFREE_SECRET`, default empty | `CashfreeOptions` |
| `medmate.cashfree.notify-url` | env `CASHFREE_NOTIFY_URL`, default `https://pharmacy-server.medmate.in/webhooks/cashfree` | `application.yml:68` |
| `medmate.cashfree.return-url` | env `CASHFREE_RETURN_URL`, default `https://pharmacy-server.medmate.in/payments/cashfree/return?order_id={order_id}` | `application.yml:69` |

`CartIT`, `OrderIT`, and `OfferTrackingIT` override the cart fees through `@DynamicPropertySource`. `OfferTrackingIT` also sets the tracking heartbeat to 1 second. Those overrides are test-only.

Profile `local` (`application-local.yml`):

- Optional import `optional:file:../../../.secrets/pharmacy_server.env[.properties]` (`application-local.yml:2-3`). File contents were not read.
- `spring.datasource.url` is `jdbc:postgresql://127.0.0.1:5432/medmate_server`. Username and password are literals on the next two lines. The password is redacted.
- Flyway enabled.
- `medmate.jwt.secret` is a literal (redacted). `access-seconds` `900`. `refresh-seconds` `2592000`.
- `medmate.admin-bootstrap-token` is a literal (redacted).
- `medmate.sms.api-key` is env `MEDMATE_SMS_API_KEY`, default empty.
- `medmate.mail.mode` is `recording`. From address is `Medmate <noreply@nammamedmate.com>`. `resend-api-key` is an empty literal.
- `medmate.uploads.bucket` is empty, `prefix` is `app-uploads/medmate-server`, `region` is `ap-south-1`.
- `medmate.catalog.url` is `jdbc:postgresql://127.0.0.1:5432/medicine_data`. Username and password are literals. The password is redacted.

`make run` starts this profile (`apps/pharmacy_server/Makefile:18-20`) and sources `../../.secrets/pharmacy_server.env` relative to `apps/pharmacy_server`, which is the repo file `.secrets/pharmacy_server.env`. That file exists. Its values were not read. The YAML import path is a different relative path (section 10).

Profile `prod` (`application-prod.yml`):

- Console logs are ECS JSON (`application-prod.yml:1-4`).
- Datasource URL, username, and password are `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`. No defaults.
- Flyway enabled.
- `medmate.jwt.secret` is `MEDMATE_JWT_SECRET`. Access `900`. Refresh `2592000`.
- `medmate.admin-bootstrap-token` is `MEDMATE_ADMIN_BOOTSTRAP_TOKEN`.
- SMS base URL `MEDMATE_SMS_BASE_URL` (default empty) and API key `MEDMATE_SMS_API_KEY` (default empty).
- Mail mode `resend`. From address as on `local`. API key `RESEND_API_KEY` (default empty).
- Uploads: bucket `S3_BUCKET` falling back to `APP_UPLOADS_BUCKET` (default empty); prefix `APP_UPLOADS_PREFIX` default `app-uploads/medmate-server`; region `S3_REGION` falling back to `AWS_REGION` default `us-east-1`; endpoint `S3_ENDPOINT` (default empty); public endpoint `S3_PUBLIC_ENDPOINT` (default empty); access key `S3_ACCESS_KEY` (default empty); secret key `S3_SECRET_KEY` (default empty); path style `S3_FORCE_PATH_STYLE` default `false`.
- FCM JSON again from `MEDMATE_FCM_CREDENTIALS_JSON` (default empty). The base file already sets that key.
- Catalog URL, username, and password are `MEDICINE_DATASOURCE_URL`, `MEDICINE_DATASOURCE_USERNAME`, `MEDICINE_DATASOURCE_PASSWORD`. No defaults.

Profile `identity-it` (`application-identity-it.yml`):

- Flyway enabled. No datasource URL in this file. Each `*IT` injects one.
- `medmate.datasource.maximum-pool-size` `2`. `medmate.catalog.maximum-pool-size` `2`. Catalog URL is not set here.
- JWT secret is a literal (redacted). Access `900`. Refresh `2592000`.
- Admin bootstrap token is a literal (redacted).
- SMS base URL and API key are empty literals.
- Mail mode `recording`, same from address, empty Resend key.
- Uploads bucket empty, prefix `app-uploads/medmate-server`, region `ap-south-1`.
- Cashfree app id and secret are empty literals.

The Docker image sets `SPRING_PROFILES_ACTIVE=prod`, heap `-Xms2g -Xmx4g`, user `app`, port 8080, and a health check against `http://127.0.0.1:8080/actuator/health` every 30 seconds with a 40 second start period (`Dockerfile:91-100`).

## 4. Interfaces: Requests and Responses

This module declares no production `@RestController`. Feature request and response schemas belong in the feature documents. The HTTP surface this module configures is actuator. Test routes are listed after that and are not in the production jar.

Auth for actuator:

- On `local`, `prod`, and `identity-it`, `/actuator/**` is `permitAll` (`IdentityConfiguration.java:97-98`). The JWT filter still runs unless the path returns early inside the filter. `/actuator/**` is not an early return in `JwtFilter`. A missing `Authorization` header continues the chain (`JwtFilter.java:38-41`). Spring Security then permits the request. A bad bearer token on a non-auth path is rejected by the filter with 401 before the permit rule matters (`JwtFilter.java:44-52`).
- On any other profile, `OpenSecurityConfig` permits every request (`OpenSecurityConfig.java:19`), and `IdentityConfiguration` is not loaded, so `JwtFilter` is not a bean.

`UserDetailsServiceAutoConfiguration` and `ManagementWebSecurityAutoConfiguration` are excluded (`application.yml:11-12`), so Boot does not add a generated user or a second management chain.

### GET `/actuator/health`

- Auth: permit, as above. No role check in this module.
- Request: optional header `X-Request-Id`. No body, path, or query contract in this module.
- Success: `ActuatorHealthIT` asserts 200, a JSON content type, and body field `status` equal to `UP`, on the default profile (`ActuatorHealthIT.java:25-34`). That profile does not register `RiderLiveHealth`.
- On `local`, `prod`, and `identity-it`, `riderLive` is part of the aggregate. `ready()` false produces `Health.down()` with detail `riderLive` = `loading` (`RiderLiveHealth.java:20-24`). `show-details` is `never` (`application.yml:38`), so clients do not receive that detail. The HTTP status Boot uses for `DOWN` is not asserted in this module.
- Errors: no module-specific error body. A failed indicator changes `status`. This module does not map health failures onto `ProblemDetail`.
- Pagination, sorting, filtering, idempotency, rate limiting, versioning: none.

Example that the default-profile test actually checks:

```
GET /actuator/health
X-Request-Id: req-example-001

200
X-Request-Id: req-example-001
{"status":"UP"}
```

### GET `/actuator/health/liveness` and GET `/actuator/health/readiness`

- Present because probes are enabled (`application.yml:36-37`).
- Same auth and request-id behavior as `/actuator/health`.
- `ActuatorHealthIT` asserts 200 and `status` `UP` for both (`ActuatorHealthIT.java:38-40`).
- This module does not add `riderLive` to either probe group. Group membership beyond "no group is configured here" was not read from framework source.

### GET `/actuator/info`

- Same auth.
- Success: 200 JSON. The test asserts `build.artifact` is `pharmacy_server_app` and `build.version` is `1.0.0` (`ActuatorHealthIT.java:44-50`). Java info is enabled (`application.yml:42-43`). The test does not assert Java fields.
- No error branch is asserted beyond a normal 200.

### GET `/actuator/env` and GET `/actuator/heapdump`

Not exposed. `ActuatorHealthIT` asserts 404 for both on the default profile (`ActuatorHealthIT.java:54-57`).

### Request id on these responses

`RequestIdFilter` runs at `Ordered.HIGHEST_PRECEDENCE` (`RequestIdFilter.java:15-16`). It calls `RequestIds.resolve` on header `X-Request-Id` (`RequestIds.java:8`, `RequestIdFilter.java:24`). A value that matches `^[A-Za-z0-9._-]{1,64}$` is kept. Anything else, including a missing header, becomes a random UUID (`RequestIds.java:11-19`). The filter sets request attribute `medmate.requestId`, sets the response header, and puts MDC key `requestId` (`RequestIdFilter.java:19-27`). `ActuatorHealthIT` asserts the safe id `req-example-001` is echoed and that `not safe` is replaced with a UUID (`ActuatorHealthIT.java:25-34` and `:61-67`).

### Test-only routes

These classes are under `src/test`. They are not production routes.

`TestErrorController` (`src/test/java/in/medmate/pharmacy_servertest/TestErrorController.java:6-16`):

| Method and path | Behavior in the test slice | Response asserted by `ApiExceptionHandlerTest` |
| --- | --- | --- |
| `GET /test/bad-request` | Throws `IllegalArgumentException` with detail text `phone is invalid` | 400, title `Bad request`, that detail, `requestId` from the header |
| `GET /test/boom` | Throws `IllegalStateException` whose message contains the word password | 500, title and detail `Unexpected error`, detail does not contain that word, `requestId` echoed |

The slice disables servlet filters (`ApiExceptionHandlerTest.java:18-19`), so that test does not prove `RequestIdFilter` ran. The handler reads the attribute or, if absent, the header (`ProblemResponses.java:32-38`, `ApiExceptionHandler.java:26-31` and `:35-43`). Problem JSON from `ApiExceptionHandler` is a `ProblemDetail` with `title`, `status`, `detail`, and `requestId`. MVC problem details are enabled (`application.yml:21-23`).

`IdentityFlowIT.Probe` is a `@RestController` imported only into that IT (`IdentityFlowIT.java:43` and `:1506-1531`):

| Method and path | Behavior |
| --- | --- |
| `GET /probe/business` | Returns `{"ok": true}` |
| `GET /probe/permission/{key}` | Uses `Current.require` and `Access.pharmacy`. Missing permission throws `ApiProblem` 403, title `Forbidden`, detail `Permission is missing` |

### Security error shape on the secured chain

When the identity chain rejects a call, `ProblemResponses.write` sends `application/problem+json` with `type` `about:blank`, `title`, `status`, `detail`, and `requestId` (`ProblemResponses.java:18-29`).

| Status | Title | Detail | Trigger |
| --- | --- | --- | --- |
| 401 | Unauthorized | Sign in is required | Authentication entry point (`IdentityConfiguration.java:116-122`) |
| 401 | Unauthorized | Session was not accepted | JWT parse failure, unknown account, or disabled account (`JwtFilter.java:52`, `:57`, `:72`) |
| 401 | Unauthorized | This pharmacy is restricted. | Staff of a restricted pharmacy (`JwtFilter.java:75-77`) |
| 403 | Forbidden | This action is not allowed | Access-denied handler (`IdentityConfiguration.java:123-124`) |
| 403 | Forbidden | Pharmacy is not approved | Pharmacy gate (`PharmacyGateFilter.java:27-33`) |

Public paths on that chain, matched before `anyRequest().authenticated()` (`IdentityConfiguration.java:97-115`): `/actuator/**`, `/auth/**`, `/support/stream`, `/orders/track`, `/api/search`, `/api/products` and `/api/products/**`, `/api/v1/leads` and `/api/v1/leads/**`, `/api/v1/catalog` and `/api/v1/catalog/**`, `/api/v1/inventory-prep` and `/api/v1/inventory-prep/**`, `/webhooks/cashfree`, `/payments/cashfree/return`. Role checks inside the filters are identity's rules and are not repeated here.

`PharmacyGateFilter` also allows a pharmacy that is not yet approved to call `/auth/**`, `/actuator/**`, lead and catalog and product and inventory-prep paths, `GET /pharmacy/verification`, `GET` and `POST /pharmacy/application`, `POST /pharmacy/profile`, and `GET /pharmacies/.../documents/...` (`PharmacyGateFilter.java:36-63`).

## 5. Business Rules and Validations

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-APP-001 | An incoming request id is kept only when it is 1 to 64 characters from `A-Z`, `a-z`, `0-9`, `.`, `_`, and `-`. Otherwise the process generates a UUID | validation | `RequestIds.java:11-19`, called from `RequestIdFilter.java:24` | The request continues with the new id. The unsafe value is not echoed |
| BR-APP-002 | The chosen id is stored on the request, written to the response header, and placed on MDC key `requestId` for the rest of the filter chain. The MDC entry is removed afterward | default | `RequestIdFilter.java:25-31` | `finally` clears the MDC even when the chain throws |
| BR-APP-003 | Browser origins must match the allow-list: `https://*.nammamedmate.com`, `https://nammamedmate.com`, `https://*.medmatepharmacy.com`, `https://medmatepharmacy.com`, `https://www.medmatepharmacy.com`, `https://*.medmate.in`, `https://medmate.in`, `http://localhost:*`, `http://127.0.0.1:*`. Methods are GET, POST, PUT, PATCH, DELETE, OPTIONS. Every header is allowed. Preflight cache is 3600 seconds. The pattern applies to `/**` | constraint | `ApiCorsConfiguration.java:14-30`. Both security chains call `http.cors(Customizer.withDefaults())` (`OpenSecurityConfig.java:17`, `IdentityConfiguration.java:92`) | `ApiCorsTest` expects 403 for origin `https://evil.example` on the open chain (`ApiCorsTest.java:74-79`). The same list on the identity chain is not tested |
| BR-APP-004 | Exactly one application security chain loads. The open chain's profile is the complement of `local`, `prod`, and `identity-it` | authorization | `OpenSecurityConfig.java:12`; `IdentityConfiguration.java:34` | A process without those three profiles does not register `JwtFilter` or `PharmacyGateFilter` |
| BR-APP-005 | The open chain disables CSRF, enables the CORS bean, and permits every request | authorization | `OpenSecurityConfig.java:16-19` | No 401 from this chain |
| BR-APP-006 | On `local`, `prod`, and `identity-it` the chain is stateless, CSRF and HTTP basic and form login are off, the public list in section 4 is permitted, and every other request must be authenticated. `JwtFilter` runs before the username-password filter. `PharmacyGateFilter` runs after `JwtFilter` | authorization | `IdentityConfiguration.java:92-127` | 401 or 403 problem JSON from section 4 |
| BR-APP-007 | The primary database pool exists only on `local`, `prod`, and `identity-it`. It requires `spring.datasource.url`, username, and password. Max pool size is `medmate.datasource.maximum-pool-size`, default 16 | constraint | `LocalDataSourceConfig.java:12-24`. Base YAML excludes datasource auto-config (`application.yml:8-10`) | Missing required properties fail startup with Spring's missing-property error. The default profile does not open this pool |
| BR-APP-008 | Flyway is off unless the profile is `local`, `prod`, or `identity-it`. This module contains no `db/migration` scripts. `spring.flyway.locations` is not set | default | `application.yml:13-14`, `application-local.yml:8-9`, `application-prod.yml:11-12`, `application-identity-it.yml:2-3` | On the three profiles, Boot Flyway migrates whatever `classpath:db/migration` the feature jars contribute. The location string is Boot's default; it is not written in this repo |
| BR-APP-009 | The catalog database is a second pool, opened by the catalog module when the profile is one of the three and `medmate.catalog.url` is set. Pool max defaults to 12 there, unless `medmate.catalog.maximum-pool-size` is set | constraint | `CatalogConfiguration.java:16-28`. Local and prod YAML set the URL. `identity-it` YAML does not | Catalog controllers and services that use `@ConditionalOnProperty` on that URL are absent when the URL is absent |
| BR-APP-010 | Rider-live health is UP only when both the online set and the active-order set have been loaded. Otherwise it is DOWN | state transition | `RiderLiveHealth.java:20-24`, `RiderLive.java:35-36` | Detail `loading` is attached, then hidden by `show-details: never` |
| BR-APP-011 | Only health and info are exposed on the web. Probes are on. Details are never shown | constraint | `application.yml:29-38` | `/actuator/env` and `/actuator/heapdump` return 404 in `ActuatorHealthIT` |
| BR-APP-012 | One uploaded file may be at most 6MB. The whole multipart request may be at most 40MB | threshold | `application.yml:15-18` | The error body for an oversized upload is not tested in this module |
| BR-APP-013 | The process listens on 8080 and allows 20 seconds per graceful-shutdown phase | default | `application.yml:1-2` and `:19-20` | Not asserted by a test |
| BR-APP-014 | Cart fees default to handling 5.00, platform 10.00, tax 0.00, COD 0.00, instant 25.00. Dispatch defaults are radius 8 km, offer limit 8, window 45 seconds, widen radius 15 km, poll 10 seconds. Tracking heartbeat defaults to 25 seconds. Cashfree id and secret default empty; notify and return URLs default to the `pharmacy-server.medmate.in` paths in section 3 | default | `application.yml:45-69`; readers `CartOptions`, `DispatchSettings.java:17-22`, `OrderTrackHub.java:42`, `CashfreeOptions.java:16-18` and `:28-33` | Empty Cashfree id or secret leaves `configured()` false. Tests may override fees |
| BR-APP-015 | Mail mode `resend` selects Resend. Any other mode, including `recording` on `local` and `identity-it`, selects the recording sender. A non-blank SMS API key selects Telinfy; a blank key selects the recording sender | default | `application-prod.yml:23-26`, `application-local.yml:17-22`, `IdentityConfiguration.java:56-71` | Blank Resend or SMS credentials do not throw in this selection |
| BR-APP-016 | A blank upload bucket selects an in-memory document store. A non-blank bucket selects S3. `local` and `identity-it` set the bucket to empty. `prod` reads `S3_BUCKET` or `APP_UPLOADS_BUCKET` | default | `S3StorageClients.java:19-23`, `application-local.yml:23-26`, `application-prod.yml:27-35` | Empty prod bucket stays on the memory store |
| BR-APP-017 | Blank FCM credentials select `LoggingFcmClient`, which logs push type, id, and title and does not log the device token. A blank maps key makes the road-matrix call return empty. The HTTP client timeout is 1 second | default | `FcmClients.java:8-11`, `LoggingFcmClient.java:26`, `HttpRoadMatrix.java:32-39` | Push is not sent. Distance falls back in the orders module |
| BR-APP-018 | `prod` datasource, catalog, JWT secret, and admin bootstrap token have no default. `local` and `identity-it` set JWT secret, bootstrap token, and (on `local`) database passwords as literals in `src/main/resources`. Values are redacted | constraint | `application-prod.yml:6-19` and `:38-41`; `application-local.yml:4-16`; `application-identity-it.yml:10-14` | Unresolved `prod` placeholders fail startup. The literals are inside the packaged jar |
| BR-APP-019 | Access tokens last 900 seconds and refresh tokens last 2592000 seconds on `local`, `prod`, and `identity-it` | default | `application-local.yml:14-15`, `application-prod.yml:17-18`, `application-identity-it.yml:12-13` | `AccessTokens` is built with the secret and the access lifetime only (`IdentityConfiguration.java:50-51`). `SessionIssuer` reads both lifetimes, including refresh, from `medmate.jwt.access-seconds` and `medmate.jwt.refresh-seconds` (`SessionIssuer.java:30-31` and `:41-43`) |
| BR-APP-020 | `identity-it` caps the primary pool and the catalog pool at 2 connections | default | `application-identity-it.yml:6-8` | Overrides BR-APP-007's default of 16 and the catalog default of 12 for that profile only |
| BR-APP-021 | The container runs profile `prod`, heap 2g to 4g, and treats `GET /actuator/health` as the health check | default | `Dockerfile:95-99` | A DOWN aggregate fails the check after the start period |
| BR-APP-022 | On the open profile, `SupportController` is still registered. It asks `Current.require` for an `AccountPrincipal`. The service behind it is `ClosedSupportService` | authorization | `SupportController.java:22-33`; `Current.java:12-16`; `ClosedSupportService.java:12-14` and `:69-70` | Missing principal: 401 `Sign in is required`. A principal that somehow existed: 503 title `Unavailable`, detail `Support is not available.` Nothing in the open profile registers `JwtFilter`, so the 503 path has no caller in this wiring |

BR-APP-003 is applied from two chains, and the allow-list itself is one bean. The two chains do not apply the same authorization rule. That split is BR-APP-004, not a duplicated check that disagrees by accident.

A scan of production `@RestController` and `@Controller` types found three without `@Profile`: `ApiExceptionHandler`, `SupportExceptionHandler`, and `SupportController`. Other feature controllers sampled, including `BillController` (`BillController.java:13-14`), are `@Profile({"local", "prod", "identity-it"})`.

## 6. Data Used and Produced

Reads:

- Environment and YAML keys in section 3. Secret values are not copied into this document.
- Optional local secrets file. Path only. Contents not read.
- Header `X-Request-Id`.
- On the three database profiles, JDBC URL, username, and password for the primary pool.
- Catalog URL, username, and password when present, read by the catalog module.
- `RiderLive.ready()`, which is in-memory flags, not a table (`RiderLive.java:28-36`). The flags are filled from `RiderStore.onlineApproved()` and `OrderStore.activeRiders()` (`RiderLiveStartup.java:25`, `ActiveOrderStartup.java:29-32`). Those queries belong to the riders and orders documents.

Writes:

- This module does not insert, update, or delete rows.
- Enabling Flyway on the three profiles causes Flyway to apply scripts that live in other modules. Catalog migration is a separate Flyway call inside `CatalogConfiguration` when `medmate.catalog.migrate` is not false (`CatalogConfiguration.java:36-46`).
- The response gains `X-Request-Id`. The MDC gains and then loses `requestId`.

Data models: N/A for a domain table, because this module has no entity and no SQL. The configuration records (`MedmateIdentityProperties`, `CartOptions`, `CashfreeOptions`) live in other modules and bind the keys above.

Transactions and consistency: this module declares no `@Transactional` method and no `PlatformTransactionManager` bean. `IdentityConfiguration` and `SupportConfiguration` enable transaction management on the three profiles (`IdentityConfiguration.java:36`, `SupportConfiguration.java:20`). Whether Boot then creates a `DataSourceTransactionManager` for the primary pool was not verified in framework source.

Events: this module publishes and consumes none.

Sensitive data:

| Data | Where it sits | Handling |
| --- | --- | --- |
| Primary and catalog passwords | `local` literals; `prod` env `SPRING_DATASOURCE_PASSWORD`, `MEDICINE_DATASOURCE_PASSWORD` | Redacted here. Not logged by this module |
| JWT secret | `local` and `identity-it` literals; `prod` env `MEDMATE_JWT_SECRET` | Redacted. Packaged inside the jar for the non-prod profiles (GAP-APP-002) |
| Admin bootstrap token | same split; `prod` env `MEDMATE_ADMIN_BOOTSTRAP_TOKEN` | Redacted |
| SMS key, Resend key, S3 keys, FCM JSON, maps key, Cashfree secret | Env names in section 3, or empty literals | Empty means the recording, memory, logging, or disabled branch |
| Request id | Header, attribute, MDC, problem JSON | Not a credential. Unsafe characters are discarded (BR-APP-001) |

Lineage: YAML and env → Hikari primary `DataSource` → feature JDBC stores → feature HTTP responses. Header → `RequestIdFilter` → MDC, response header, and `ProblemResponses.requestId`. Rider and order tables → startup runners → `RiderLive` → `riderLive` health → `/actuator/health` status only.

## 7. Logging, Monitoring and Error Handling

This module does not call a logger. `RequestIdFilter` only writes the MDC. The base pattern prints the level and `requestId` (`application.yml:25-26`). `prod` switches the console to ECS (`application-prod.yml:1-4`). Whether that JSON document includes the MDC field is not set explicitly in this repo.

| Level | Message / event | Location | Context fields | Trigger |
| --- | --- | --- | --- | --- |
| N/A (MDC only) | `requestId` on the logging context | `RequestIdFilter.java:27-31` | The resolved request id | Every request that enters the filter |
| warn | `Rejected request` plus the request id | `ApiExceptionHandler.java:27` in shared | Request id. The exception message is the HTTP detail, not this log line | `IllegalArgumentException` |
| error | `Unhandled error` plus the request id, with the exception | `ApiExceptionHandler.java:40` | Request id and stack | Any other exception that is not an `ErrorResponse` |
| info | `Push not sent (FCM is off) type={} id={} title={}` | `LoggingFcmClient.java:26` | type, id, title. The device token is not in this message | Blank FCM credentials |
| warn | `Routes matrix status` plus the HTTP status | `HttpRoadMatrix.java:51` | Status code only | Google Routes non-200 |
| warn | `Push queue is full; the notice was dropped` | `PushConfiguration.java:25` | None | Push executor queue of 200 is full |

Audit logging: absent in this module.

Metrics and tracing: no Micrometer meter and no trace exporter are configured here. Actuator does not expose `metrics` or `prometheus` (`application.yml:33`). Correlation is the request id only. Health and info are the only management endpoints. Probes add the two health subpaths.

Error handling in this module:

- `RequestIdFilter` does not catch. The `finally` block clears the MDC (`RequestIdFilter.java:28-31`).
- `LocalDataSourceConfig` does not catch a bad URL.
- `RiderLiveHealth` does not catch a failure inside `ready()`.
- Unexpected MVC exceptions are mapped by shared `ApiExceptionHandler` to 500 `Unexpected error` and the cause is logged, not returned (`ApiExceptionHandler.java:35-44`). `ErrorResponse` exceptions are rethrown (`ApiExceptionHandler.java:36-37`).
- Security 401 and 403 on the secured chain are written by `ProblemResponses`, not by the advice (section 4).
- No retry and no fallback exist in this module. Maps and push fallbacks live in the modules cited above.

Sensitive data in logs: this module does not log headers, bodies, tokens, or passwords. The shared unexpected-error log includes the exception object, which can contain a message from lower code. Severity: Medium if a driver or client puts a credential in an exception message. The `/test/boom` test shows the HTTP body hides that kind of message; it does not show the log line.

## 8. Security Considerations

Authentication and authorization are the profile split in BR-APP-004 through BR-APP-006 and BR-APP-022.

The secured chain's public list includes catalog search, product reads, leads, inventory prep, auth, actuator, the Cashfree webhook and return URL, and the two WebSocket paths. Everything else requires an authenticated `AccountPrincipal` before the controller runs. Pharmacy approval is a second filter. Those rules are identity's. This module chooses when that chain exists.

The open chain permits every request and does not install the JWT filter. Today the only business controller registered on that profile still rejects a missing principal (BR-APP-022). A new controller that forgot both `@Profile` and `Current.require` would be reachable without a token. Docker and `make run` set `prod` and `local`, so they do not use the open chain (`Dockerfile:96`, `Makefile:20`).

CORS allows any header and allows `http://localhost:*` and `http://127.0.0.1:*` on every profile, including `prod` (`ApiCorsConfiguration.java:16-25`). `setAllowCredentials` is not called. The WebSocket handlers for `/orders/track` and `/support/stream` allow origin `*` (`OrderTrackConfiguration.java:16`, `SupportConfiguration.java:39`). That is wider than the HTTP allow-list, and those handlers are not in this module.

Input: the request id is the only value this module sanitizes (BR-APP-001). SQL injection is not applicable in this module. Feature stores own their SQL. `CatalogDatabase` and `PrepDatabase` in tests concatenate a database name into SQL; that name is the fixed string `medicine_data` in the portion that was read.

Secrets: `prod` takes them from the environment and fails closed when a required placeholder is missing (BR-APP-018). `local` and `identity-it` YAML files under `src/main/resources` contain literal JWT secrets, bootstrap tokens, and, on `local`, database passwords. Those files are packaged into `pharmacy_server.jar`. The values are redacted here. See GAP-APP-002.

Actuator exposure is limited to health and info (BR-APP-011). Health details are hidden, which also hides why `riderLive` is down. The Docker check is unauthenticated, which matches `permitAll` for `/actuator/**`.

`OpenSecurityConfig` does not disable HTTP basic or form login and does not set sessions to stateless. The identity chain does all three (`IdentityConfiguration.java:94-96`). On the open profile, session creation follows Boot's defaults for a custom chain. That default was not re-read in framework source.

## 9. Testing and Quality

Failsafe is bound to `integration-test` and `verify` in this module (`pom.xml:206-216`). The plugin configuration does not override includes. The server skill says Failsafe runs `*IT` classes. Tests were not executed in this pass.

`src/test/resources/docker-java.properties` sets `api.version=1.44` only.

Full-process tests use `@SpringBootTest(webEnvironment = RANDOM_PORT)`. Every `*IT` except `ActuatorHealthIT` sets `@ActiveProfiles("identity-it")` and registers a datasource. The shared pattern, read in full for `WardDatabase.java` and confirmed by the `register` method in the other helpers, is: if `docker info` succeeds within 15 seconds, start `postgres:16-alpine`; otherwise point at `jdbc:postgresql://127.0.0.1:5432/medmate_server_it` with a local username and password (password redacted). `CatalogDatabase` and `PrepDatabase` also register `medmate.catalog.*` and create a second database (`medicine_data` on the container, `medicine_data_it` on localhost) and run `CREATE EXTENSION IF NOT EXISTS pg_trgm` in the lines that were read.

| Test | Kind | What it covers |
| --- | --- | --- |
| `ActuatorHealthIT` | Full process, no profile | Health, liveness, readiness, info artifact and version, hidden env and heapdump, request-id echo and replacement |
| `ApiCorsTest` | `@WebMvcTest` of `TestErrorController`, imports `ApiCorsConfiguration` and `OpenSecurityConfig` | Preflight allow for dispensary, partner console, admin, and pharmacy-site origins; 403 for a foreign origin |
| `ApiExceptionHandlerTest` | MVC slice, filters off | 400 and 500 problem JSON for `/test/*` |
| `RequestIdsTest` | Plain JUnit of the shared type | Safe, missing, empty, unsafe, and 65-character ids |
| `SupportControllerTest` | MVC slice of `SupportController`, filters off | Support routes with a mocked service. Feature rules are not restated here |
| `RiderLocationControllerTest` | MVC slice, profile `identity-it`, filters off | `POST /api/v1/rider/location` |
| 29 other `*IT` classes | Full process, `identity-it`, Postgres | Feature flows in section 2 |
| `TestErrorController` | Test controller | Not production |
| `IdentityFlowIT.Probe` | Test controller inside one IT | Not production |
| 13 `*Database` helpers | Test fixtures | Datasource registration. `IdentityFlowIT` inlines the same container logic instead of a helper |

Untested critical paths in this module:

- `RiderLiveHealth` never goes DOWN or UP in a test.
- No test boots profile `prod` or `local`, and none asserts which `SecurityFilterChain` is present.
- CORS is not tested together with the identity chain.
- `RequestIdFilter` MDC cleanup is not asserted. The actuator test checks the response header only.
- The link from the filter's request attribute into problem JSON is not tested with filters enabled.
- Coupon, push-token, Cashfree, and ride-offer routes have no process test (section 2).
- Oversized multipart responses are not tested.

Code smells: the Testcontainers bootstrap is copied across the database helpers and `IdentityFlowIT`. `LocalDataSourceConfig` is named local and also builds the prod pool. No dead production type was found. No `TODO` or `FIXME`.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-APP-001 | rule inconsistency | The server skill says not to add Spring Security, Flyway, or S3, and says the default and `prod` profiles do not open a database. `prod` enables a required datasource and Flyway, the identity chain is Spring Security, and a non-blank bucket selects S3. The default profile does match the skill: datasource auto-config is excluded and `LocalDataSourceConfig` is inactive. JPA was not found | `.cursor/skills/medmate-server/SKILL.md:21` and `:36`; `.cursor/rules/medmate-server-java.mdc:13`; `application-prod.yml:6-12`; `IdentityConfiguration.java:90-127`; `S3StorageClients.java:19-23` | High | An operator who follows the skill will believe production has no database and no security filter | Update the skill and the rule to match the code |
| GAP-APP-002 | security | `application-local.yml` and `application-identity-it.yml` live in `src/main/resources`, so they ship inside `pharmacy_server.jar`. They contain a JWT secret, an admin bootstrap token, and on `local` database passwords. Values redacted. `prod` uses env vars with no defaults | `application-local.yml:4-16`; `application-identity-it.yml:10-14`; jar layout `pom.xml:189` and `Dockerfile:93` | High | Anyone who can start the jar with `local` or `identity-it` and a database can use the known token and signing secret | Move `identity-it` YAML to test resources. Keep local secrets in the untracked env file, not in the jar |
| GAP-APP-003 | security | With no `local`, `prod`, or `identity-it` profile, every request is permitted and the JWT filter is absent. The image and `make run` set a profile. `SupportController` is still mapped and currently returns 401 without a principal | `OpenSecurityConfig.java:12-19`; `SupportController.java:22-23`; `Dockerfile:96`; `Makefile:20` | Medium | A forgotten profile, or a future controller without its own principal check, serves traffic with no filter | Refuse to boot when none of the three profiles is active, or make the secured chain the default |
| GAP-APP-004 | security | Localhost CORS patterns apply on `prod` as well as `local`. There is no profile split | `ApiCorsConfiguration.java:16-25` | Medium | A page on localhost can call production from a browser if it has a bearer token | Limit `http://localhost:*` and `http://127.0.0.1:*` to the `local` profile |
| GAP-APP-005 | resilience | `riderLive` can make `/actuator/health` DOWN while runners load riders and orders. Details are hidden. Docker checks that URL, not the readiness probe. No test covers the DOWN body or the status code | `RiderLiveHealth.java:20-24`; `application.yml:36-38`; `Dockerfile:98-99`; runners `RiderLiveStartup.java:12` and `ActiveOrderStartup.java:14` | Medium | A slow load fails the container check, and the body does not say why | Point the container check at readiness, or add `riderLive` only to the group the orchestrator uses, and allow details on that internal URL |
| GAP-APP-006 | contract mismatch | `make run` sources `../../.secrets/pharmacy_server.env` from `apps/pharmacy_server` (the repo `.secrets` file, which exists). The YAML import is `../../../.secrets/pharmacy_server.env` from the process working directory | `Makefile:19-20`; `application-local.yml:2-3` | Medium | Spring's optional import does not point at the file the Makefile already loads. A start that is not `make run` looks one directory higher than the repo | Use one path |
| GAP-APP-007 | missing functionality | The process suite never calls coupon routes, push-token routes, the Cashfree webhook or return URL, or ride-offer routes | Search of `pharmacy_server_app/src/test` for those paths found no matches. Controllers exist: `CouponController.java:35`, `PushTokenController.java:25`, `CashfreeWebhookController.java:21`, `RideOfferController.java:23` | Medium | Payment, coupon, and offer regressions are not caught by this suite | Add process tests in the modules that own those routes, run from this app |
| GAP-APP-008 | naming drift | `LocalDataSourceConfig` builds the pool for `prod` and `identity-it` as well as `local` | `LocalDataSourceConfig.java:11-13` | Low | Readers will look for a separate prod pool and not find one | Rename when the class is next edited |
| GAP-APP-009 | hardcoded values | `prod` defaults the S3 region to `us-east-1` through `AWS_REGION`. `local` and `identity-it` set `ap-south-1` | `application-prod.yml:30`; `application-local.yml:26`; `application-identity-it.yml:25` | Low | A prod bucket with no region env is addressed in us-east-1 | Default `prod` to the same region the local file uses, or require `S3_REGION` with no default |
| GAP-APP-010 | security | HTTP CORS is an allow-list. The tracking and support sockets allow every origin. The secured chain permits both paths without authentication at the Spring Security layer | `ApiCorsConfiguration.java:16-30`; `OrderTrackConfiguration.java:16`; `SupportConfiguration.java:39`; `IdentityConfiguration.java:100-101` | Low | A browser on any origin can open those sockets. Token checks inside the socket handlers were not re-read | Align socket origins with the HTTP allow-list in the owning modules |
| GAP-APP-011 | contract mismatch | The inventory names `/test/bad-request` and `/test/boom` and does not name the Probe routes. The route appendix, which counts MVC mappings, also omits WebSocket `/orders/track` and `/support/stream` | `docs/modules/_module-inventory.md:66`; `IdentityFlowIT.java:1510-1515`; `OrderTrackConfiguration.java:16`; `SupportConfiguration.java:39` | Low | Readers will miss test-only and socket entry points | Add the Probe routes as test-only, and list the sockets beside the MVC appendix |
| GAP-APP-012 | security | The open chain does not set stateless sessions and does not disable HTTP basic or form login. The identity chain does | `OpenSecurityConfig.java:16-19`; `IdentityConfiguration.java:94-96` | Low | The unused profile can create a session if Boot's defaults still do that | Match the identity chain's session and login settings if the open chain remains |

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-APP-001 | Should a process with no `local`, `prod`, or `identity-it` profile refuse to start? |
| OQ-APP-002 | Is `identity-it`, including its bootstrap token, intended to be inside the production jar? |
| OQ-APP-003 | Should browsers on localhost be allowed to call the production API? |
| OQ-APP-004 | Which URL should the orchestrator use for readiness, given `riderLive` affects `/actuator/health` and this module does not add it to the readiness group? |
| OQ-APP-005 | Who owns production profile changes? No `CODEOWNERS` entry exists |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Open profile | Any active profiles other than `local`, `prod`, and `identity-it`. Uses `OpenSecurityConfig` and does not open the primary datasource |
| Secured profiles | `local`, `prod`, `identity-it`. Primary datasource, Flyway, identity security chain, rider-live health |
| Request id | Header `X-Request-Id`, attribute `medmate.requestId`, MDC `requestId` |
| Primary database | `spring.datasource.*`, pharmacy data, Hikari pool from `LocalDataSourceConfig` |
| Catalog database | `medmate.catalog.*`, medicine catalog, pool from `CatalogConfiguration` |
| `riderLive` | Actuator health indicator that stays down until online riders and active orders are loaded |
| `/test/*` and `/probe/*` | Routes that exist only in test sources |

### Files reviewed

Production, read in full:

- `apps/pharmacy_server/pharmacy_server_app/pom.xml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/LocalDataSourceConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/ApiCorsConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/riders/RiderLiveHealth.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml`
- `apps/pharmacy_server/pom.xml` (parent version, Java version, module list)
- `apps/pharmacy_server/Dockerfile`
- `apps/pharmacy_server/Makefile` (the `run` target)

Outbound types read because they change process behavior:

- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/MedmateIdentityProperties.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/documents/S3StorageClients.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/Current.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/SessionIssuer.java` (constructor and `issue` only)
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/RiderLive.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/RiderLiveConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/live/RiderLiveStartup.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/ActiveOrderStartup.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/DispatchSettings.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/stream/OrderTrackHub.java` (constructor and profile)
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/stream/OrderTrackConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/maps/RoadMatrixConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/maps/HttpRoadMatrix.java` (constructor, blank-key branch, timeout)
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/config/CatalogConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartOptions.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/cashfree/CashfreeOptions.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/PushConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/FcmClients.java`
- `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/LoggingFcmClient.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/config/SupportConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java` (class declaration and constructor)
- `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/ClosedSupportService.java`
- `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/BillController.java` (profile annotation only)

Tests read for annotations, method names, path literals, and datasource registration. Read in full: `ActuatorHealthIT.java`, `ApiCorsTest.java`, `ApiExceptionHandlerTest.java`, `RequestIdsTest.java`, `TestErrorController.java`, `WardDatabase.java`, `IdentityFlowIT` container setup and `Probe`. `SupportControllerTest` and `RiderLocationControllerTest` were read through their first tests and path list. `docker-java.properties` was read in full.

Also read: `docs/modules/_module-inventory.md`, `docs/modules/_analyst-brief.md`, `.cursor/skills/medmate-server/SKILL.md`.
