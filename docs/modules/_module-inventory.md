# Pharmacy server module inventory

Evidence date: 2026-12-08. Scope is the Maven reactor at `apps/pharmacy_server`. Counts are `src/**/*.java` (main and test) unless noted. Secret values in YAML are not copied here.

## Module rule

A **module** is one directory declared in the parent reactor `<modules>` list at `apps/pharmacy_server/pom.xml:20-48`. Each directory is its own Maven artifact `in.medmate:pharmacy_server_<name>` and, except the composition root, owns the Java package `in.medmate.pharmacy_server.<name>`.

This matches the project rule that a new CRM area is a sibling Maven module (`apps/pharmacy_server` layout in `.cursor/skills/medmate-server/SKILL.md` and `.cursor/rules/medmate-server-java.mdc`). There is no Spring Modulith registry and no `package-info.java`. `pharmacy_server_app` is the only runnable (`MedmateServerApplication`, `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java:6-11`). It depends on every feature module (`apps/pharmacy_server/pharmacy_server_app/pom.xml:19-149`).

Two exceptions inside that rule:

- `pharmacy_server_prescriptions` also contains package `in.medmate.pharmacy_server.requests` (medicine requests). It stays one module because it is one Maven artifact.
- Cross-cutting code that holds behavior is still a module: `pharmacy_server_shared` and `pharmacy_server_app`. Authentication filters live inside `pharmacy_server_identity` and are listed under cross-cutting as well, not as a 29th module.

Complexity is a reading aid, not a metric from the code: **H** = auth, money, or order orchestration, or more than about 4,000 Java lines; **M** = multi-entity rules between about 1,500 and 4,000 lines; **L** = a narrow surface under about 1,500 lines.

## How the process is wired

| Concern | What the code does | Evidence |
| --- | --- | --- |
| Process | Spring Boot 3.5.6, Java 21, port 8080, graceful shutdown | `apps/pharmacy_server/pom.xml:6-10`, `apps/pharmacy_server/pom.xml:52`, `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:1-2` |
| Component scan | `@SpringBootApplication` on `in.medmate.pharmacy_server` picks up every feature package on the classpath | `MedmateServerApplication.java:5-6` |
| HTTP errors | `ApiExceptionHandler` (`@RestControllerAdvice`) emits `ProblemDetail`. MVC problem details are enabled | `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java:12`, `application.yml:21-23` |
| Auth | Custom `JwtFilter` and `PharmacyGateFilter` in identity. `OpenSecurityConfig` permits every request, and only on profiles other than `local`, `prod`, and `identity-it` | `JwtFilter.java` and `PharmacyGateFilter.java` under `identity/security/`; `OpenSecurityConfig.java:12-20` |
| Database | Default and non-db profiles exclude JDBC auto-config and set `spring.flyway.enabled: false`. Profiles `local` and `prod` enable a Postgres datasource and Flyway. SQL lives in each feature module at `src/main/resources/db/migration/`. Catalog has a second database and its own Flyway run | `application.yml:8-14`, `application-local.yml:4-9`, `application-prod.yml:6-12`, `CatalogConfiguration.java` (Flyway import) |
| Schedulers | Ride-offer sweep every 2s in orders. Rider idle sweep every 60s in riders. `@EnableScheduling` is on `RiderLiveConfiguration` | `OfferScheduler.java:64`, `RiderIdleSweep.java:25`, `RiderLiveConfiguration.java:14` |
| Messaging | No Kafka, Rabbit, or JMS listener annotations were found | search for `@KafkaListener`, `@RabbitListener`, `@JmsListener` returned no matches |
| Actuator | Exposure is `health` and `info`. Probes add `/actuator/health/liveness` and `/actuator/health/readiness`. Health details hidden | `application.yml:29-38` |
| Owners | No `CODEOWNERS` file in the repo | search for `CODEOWNERS` returned no file |

Maven dependency edges below are taken from each module `pom.xml` `<artifactId>pharmacy_server_*</artifactId>` dependency. `pharmacy_server_app` depends on all of them and is omitted from the "Depends on" column. Almost every feature module depends on `shared` and `identity`.

## Modules

| # | Module | Path(s) | Responsibility (1 line) | Entry points (routes / events / jobs) | Approx. size (files / LOC) | Depends on (modules) | Complexity (L/M/H) |
| --- | --- | --- | --- | --- | --- | --- | --- |
| 1 | shared | `apps/pharmacy_server/pharmacy_server_shared` | Shared HTTP errors, paging, day ranges, request ids, and push-copy types | No routes. `ApiExceptionHandler` advice | 12 java / 571 | none | L |
| 2 | identity | `apps/pharmacy_server/pharmacy_server_identity` | Accounts, OTP and PIN login, pharmacy onboarding, staff, owner blocking, invoice settings, documents | 30 handlers: `/auth/*` (7), `/pharmacy/application`, `/pharmacy/profile`, `/pharmacy/verification`, `/pharmacy/invoice-settings` (2), `/pharmacies/{pharmacyId}/documents/{slot}`, `/staff` and `/pharmacy/staff` (6), `/pharmacy-applications` (4), `/pharmacy-owners` (6). Filters: `JwtFilter`, `PharmacyGateFilter` | 67 java / 7,307 | shared | H |
| 3 | support | `apps/pharmacy_server/pharmacy_server_support` | FAQ catalog and support cases with messages, claim, and resolve | 11 HTTP handlers under `/support/faqs` and `/support/cases`, plus WebSocket `/support/stream` | 15 java / 1,743 | shared, identity | M |
| 4 | employees | `apps/pharmacy_server/pharmacy_server_employees` | Pharmacy employee records, photos, and documents | 8 handlers under `/pharmacy/employees` (JSON and multipart create/patch) | 6 java / 1,588 | shared, identity | M |
| 5 | distributors | `apps/pharmacy_server/pharmacy_server_distributors` | Distributor master and distributor payments | 6 handlers under `/pharmacy/distributors` | 8 java / 1,484 | shared, identity | M |
| 6 | catalog | `apps/pharmacy_server/pharmacy_server_catalog` | Drug and FMCG product catalog, search, and categories. Own medicine database | 9 handlers: `/api/search`, `/api/v1/catalog`, `/api/v1/catalog/categories`, `/api/products`, `/api/products/{productId}`, `/api/v1/catalog/drugs`, `/api/v1/catalog/fmcg` | 12 java / 3,073 | shared, identity | M |
| 7 | stock | `apps/pharmacy_server/pharmacy_server_stock` | Purchases, purchase returns, inventory, racks, online price, medicine search and validate | 15 handlers under `/pharmacy/purchases`, `/pharmacy/inventory`, `/pharmacy/racks`, `/pharmacy/medicines` | 21 java / 4,041 | shared, identity, distributors, catalog | H |
| 8 | offers | `apps/pharmacy_server/pharmacy_server_offers` | In-store offer definitions | 4 handlers under `/pharmacy/offers` | 9 java / 873 | shared, identity, stock | L |
| 9 | billing | `apps/pharmacy_server/pharmacy_server_billing` | Counter bills, sales list, sale returns, and online-invoice rules | `POST /pharmacy/bills`; `GET /pharmacy/sales`, `GET /pharmacy/sales/{id}`, `POST /pharmacy/sales/{invoiceNumber}/returns` | 19 java / 2,879 | shared, identity, stock, offers | H |
| 10 | crm | `apps/pharmacy_server/pharmacy_server_crm` | Patients, repayments, reminders, redemptions, feedback, campaigns, CRM analytics | 13 handlers under `/pharmacy/patients` and `/pharmacy/crm` | 7 java / 1,909 | shared, identity, billing | M |
| 11 | expenses | `apps/pharmacy_server/pharmacy_server_expenses` | Pharmacy expense list, export, and create | `GET /pharmacy/expenses`, `GET /pharmacy/expenses/export`, `POST /pharmacy/expenses` | 7 java / 800 | shared, identity | L |
| 12 | reports | `apps/pharmacy_server/pharmacy_server_reports` | Named pharmacy reports and CSV export | `GET /pharmacy/reports/{id}`, `GET /pharmacy/reports/{id}/export` | 7 java / 2,637 | shared, identity | M |
| 13 | dashboard | `apps/pharmacy_server/pharmacy_server_dashboard` | Pharmacy home dashboard figures | `GET /pharmacy/dashboard` | 5 java / 1,047 | shared, identity, reports | L |
| 14 | leads | `apps/pharmacy_server/pharmacy_server_leads` | Inbound sales or partner leads | `POST/GET /api/v1/leads`, `GET/PATCH /api/v1/leads/{id}` | 8 java / 1,034 | shared, identity | L |
| 15 | departments | `apps/pharmacy_server/pharmacy_server_departments` | Hospital-style department master | 4 handlers under `/pharmacy/departments` | 6 java / 765 | shared, identity | L |
| 16 | wards | `apps/pharmacy_server/pharmacy_server_wards` | Wards and inpatient admissions, transfer, discharge | 9 handlers: 4 under `/pharmacy/wards` and 5 under `/pharmacy/admissions` | 6 java / 1,484 | shared, identity | M |
| 17 | doctors | `apps/pharmacy_server/pharmacy_server_doctors` | Doctor master, photo, and documents | 8 handlers under `/pharmacy/doctors` (JSON and multipart) | 6 java / 2,190 | shared, identity, departments | M |
| 18 | oversight | `apps/pharmacy_server/pharmacy_server_oversight` | Cross-pharmacy insight list and detail for platform staff | `GET /pharmacy-insights`, `GET /pharmacy-insights/{id}` | 7 java / 1,560 | shared, identity, reports, dashboard | M |
| 19 | prep | `apps/pharmacy_server/pharmacy_server_prep` | Inventory preparation sheets and export | 7 handlers under `/api/v1/inventory-prep` | 8 java / 1,165 | shared, identity, catalog | L |
| 20 | customer | `apps/pharmacy_server/pharmacy_server_customer` | Customer profile, privacy, addresses, wallet, nearby pharmacies, shelf, and app sections | 23 handlers under `/api/v1/customer/*`, `/api/v1/app-sections`, and `/api/v1/customer/pharmacies/{pharmacyId}/catalog` | 54 java / 7,205 | shared, identity, catalog, stock | H |
| 21 | coupons | `apps/pharmacy_server/pharmacy_server_coupons` | Platform and pharmacy coupons, customer list and preview | 9 handlers under `/api/v1/coupons`, `/pharmacy/coupons`, and `/api/v1/customer/.../coupons` | 10 java / 2,471 | shared, identity, customer | M |
| 22 | cart | `apps/pharmacy_server/pharmacy_server_cart` | Customer cart lines, pharmacy, coupon, payment method, delivery type, prescription | 9 handlers under `/api/v1/customer/cart` | 19 java / 2,742 | shared, identity, customer, coupons, stock, catalog | H |
| 23 | orders | `apps/pharmacy_server/pharmacy_server_orders` | Checkout, customer orders, pharmacy and admin order desks, rider delivery, Cashfree pay-in, ride offers | 32 HTTP handlers: customer `/api/v1/customer/orders` and checkout (7), rider `/api/v1/rider/orders` (10), ride offers (3), staff/admin (10), `POST /webhooks/cashfree`, `GET /payments/cashfree/return`. WebSocket `/orders/track`. Job: `OfferScheduler` fixed delay 2s | 66 java / 8,744 | shared, identity, customer, catalog, cart, billing, riders | H |
| 24 | care | `apps/pharmacy_server/pharmacy_server_care` | Family members, dosage, customer medicines, and saved prescriptions | 15 handlers under `/api/v1/customer/family`, `/dosage`, `/medicines`, `/prescriptions` | 7 java / 2,641 | shared, identity, customer, catalog | M |
| 25 | prescriptions | `apps/pharmacy_server/pharmacy_server_prescriptions` (packages `prescriptions` and `requests`) | Customer prescription uploads and medicine requests, plus staff review | 10 handlers under `/api/v1/customer/prescription-uploads` and `/api/v1/prescription-uploads`; 9 under `/api/v1/customer/medicine-requests` and `/api/v1/medicine-requests` | 13 java / 1,907 | shared, identity, customer, catalog, stock, cart | M |
| 26 | riders | `apps/pharmacy_server/pharmacy_server_riders` | Rider profile, documents, presence, location, work rates, wallet, admin review | 17 handlers under `/api/v1/rider/*` and `/api/v1/admin/riders`. Job: `RiderIdleSweep` fixed delay 60s | 39 java / 4,692 | shared, identity | H |
| 27 | notifications | `apps/pharmacy_server/pharmacy_server_notifications` | Device push tokens and FCM send path used by other modules | 4 handlers: put/delete `/api/v1/customer/push-token` and `/api/v1/rider/push-token`. `PushSender` is called in-process | 15 java / 736 | shared, identity | L |
| 28 | app | `apps/pharmacy_server/pharmacy_server_app` | Runnable process: profile config, CORS, permit-all security chain, local datasource, request-id filter, rider live health, full-process `*IT` tests | No production controllers. Actuator: `GET /actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/info`. Test-only `GET /test/bad-request` and `GET /test/boom` | 55 java / 11,300 (6 main, 49 test) | every other module | M |

Handler counts are `@GetMapping`, `@PostMapping`, `@PutMapping`, `@PatchMapping`, and `@DeleteMapping` methods on `*Controller.java` under `src/main`. Content-type overloads of the same path are counted separately because they are separate methods. Integration tests under `pharmacy_server_app` call these routes; they are not extra production routes.

## Cross-cutting components

These are not extra modules. They are called out so readers do not look for a separate auth or middleware artifact.

| Component | Where it lives | What it does | Evidence |
| --- | --- | --- | --- |
| Error mapping | shared `shared/error` | `ApiProblem`, `ProblemResponses`, `ApiExceptionHandler` | `pharmacy_server_shared/src/main/java/.../shared/error/` |
| Request id | app `RequestIdFilter` plus shared `RequestIds` | Puts `requestId` on the logging MDC. Log pattern prints it | `RequestIdFilter.java`, `RequestIds.java`, `application.yml:25-26` |
| Paging and dates | shared `shared/web` | `PageQuery`, `DayRange` | those two types |
| Authn | identity `JwtFilter` | Bearer JWT on the request. Applies to routes that are not excluded inside the filter. Exact allow-list is for the identity doc | `identity/security/JwtFilter.java` |
| Pharmacy gate | identity `PharmacyGateFilter` | Blocks a pharmacy that is not allowed to operate | `identity/security/PharmacyGateFilter.java` |
| Framework security | app `OpenSecurityConfig` | CSRF off, every request `permitAll`, profile `!local & !prod & !identity-it` | `OpenSecurityConfig.java:12-20` |
| CORS | app `ApiCorsConfiguration` | CORS rules for the API | `config/ApiCorsConfiguration.java` |
| Datasource | app `LocalDataSourceConfig` and profile YAML | Default profile has no datasource auto-config. `local` and `prod` open Postgres. A second catalog datasource is configured under `medmate.catalog` | `application.yml:8-11`, `application-local.yml:4-9`, `application-local.yml:27-30` |
| Migrations | feature modules `db/migration`, catalog `db/catalog` | Flyway off by default, on for `local` and `prod`. Catalog module runs its own Flyway | `application.yml:13-14`, `CatalogConfiguration.java` |
| Uploads | identity `S3DocumentStore` / `MemoryDocumentStore` | S3 when bucket config is set; memory store otherwise. Bucket, region, and keys are env-driven on `prod` | `identity/documents/`, `application-prod.yml:27-35` |
| Push copy | shared `shared/push` | `PushNotice`, `PushAudience`, `PushCopy`. Sending is notifications `PushSender` / `FcmClient` | shared push package; `notifications/PushSender.java` |
| Logging | process YAML | Default pattern is level plus `requestId`. `prod` switches console to ECS JSON | `application.yml:25-26`, `application-prod.yml:1-4` |
| Config keys | `medmate.*` in app YAML | Cart fees, FCM credentials env, maps key, dispatch radii, tracking heartbeat, Cashfree env, JWT and SMS and mail on profile files | `application.yml:45-69`. Values of secrets are redacted |
| Validation | per module | No shared Bean Validation starter was confirmed in this pass. Each module doc must record the checks it actually runs | Phase 1 |
| Caching | not found as a platform cache | No Spring Cache annotations were searched in this pass. Phase 1 confirms per module | Phase 1 |

`identity` is both a business module (onboarding, staff, owners) and the auth implementation every other module uses through Maven and the servlet filters.

## Orphan code and dead-code candidates

Nothing under `apps/pharmacy_server` sits outside a reactor module. Candidates below are placement or reachability questions, not confirmed dead code. Phase 1 must verify each one.

| Item | Why it is flagged | Evidence |
| --- | --- | --- |
| `requests` package inside prescriptions | Second bounded area (medicine requests) compiled into the prescriptions artifact | `pharmacy_server_prescriptions/src/main/java/.../requests/web/MedicineRequestController.java` |
| `RiderLiveHealth` in the app module | Rider health contributor lives under `pharmacy_server_app/.../riders/`, not in the riders module | `pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/riders/RiderLiveHealth.java` |
| `TestErrorController` | Routes `/test/bad-request` and `/test/boom` exist only in app test sources | `pharmacy_server_app/src/test/java/in/medmate/pharmacy_servertest/TestErrorController.java:6-14` |
| `OpenSecurityConfig` | Bean is absent on `local`, `prod`, and `identity-it`. Those profiles need a different chain, which this inventory did not open | `OpenSecurityConfig.java:12` |
| Memory and JDBC store pairs | Several modules have an in-memory store and a `@Profile` JDBC store. Both can be live, on different profiles. Not deleted until a module doc shows one has no callers | example: `OrderStore.java:23-24` is `@Profile({"local", "prod", "identity-it"})` |
| Skill text vs code | `.cursor/skills/medmate-server/SKILL.md:21` says the server has no Spring Security, Flyway, or S3. The tree has `OpenSecurityConfig`, Flyway SQL, and `S3DocumentStore` | skill line 21; files cited above |
| `LineShares` | The conversation git snapshot listed untracked `LineShares.java` and `LineSharesTest.java` under shared. A file search at inventory time found neither | glob `**/LineShares.java` = 0 files |

## What this inventory does not claim

Per-route auth, request schemas, business rules, and which store profile is actually registered are not in this file. Those belong in the module documents. Dependency column is Maven, not a trace of runtime calls. A module may call another module that its `pom.xml` does not name if the call goes through a type re-exported by a direct dependency. Phase 1 records the runtime calls.

## Route appendix

Production `@*Mapping` methods: **268**. Repeated paths are separate methods (usually JSON and multipart). Test sources are excluded. Two WebSockets are registered outside those annotations: `/support/stream` and `/orders/track`. Four actuator routes come from Spring Boot configuration, not a `@*Mapping` in this repo.

### app (4 actuator)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/actuator/health` | `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:29-38` |
| GET | `/actuator/health/liveness` | `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:34-37` |
| GET | `/actuator/health/readiness` | `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:34-37` |
| GET | `/actuator/info` | `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml:29-43` |

### billing (4)

| Method | Path | Evidence |
| --- | --- | --- |
| POST | `/pharmacy/bills` | `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/BillController.java:23` |
| GET | `/pharmacy/sales` | `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/SaleController.java:28` |
| GET | `/pharmacy/sales/{id}` | `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/SaleController.java:41` |
| POST | `/pharmacy/sales/{invoiceNumber}/returns` | `apps/pharmacy_server/pharmacy_server_billing/src/main/java/in/medmate/pharmacy_server/billing/web/SaleController.java:46` |

### care (15)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/api/v1/customer/dosage` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:51` |
| POST | `/api/v1/customer/dosage/doses/{id}/pending` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:69` |
| POST | `/api/v1/customer/dosage/doses/{id}/skipped` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:64` |
| POST | `/api/v1/customer/dosage/doses/{id}/taken` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:59` |
| GET | `/api/v1/customer/family` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:30` |
| POST | `/api/v1/customer/family` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:35` |
| GET | `/api/v1/customer/family/{id}` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:40` |
| PATCH | `/api/v1/customer/family/{id}` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:45` |
| POST | `/api/v1/customer/medicines` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:74` |
| GET | `/api/v1/customer/medicines/{id}` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:81` |
| PATCH | `/api/v1/customer/medicines/{id}` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:86` |
| POST | `/api/v1/customer/medicines/{id}/complete` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:92` |
| GET | `/api/v1/customer/prescriptions` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:97` |
| GET | `/api/v1/customer/prescriptions/{id}` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:102` |
| POST | `/api/v1/customer/prescriptions/{id}/schedules` | `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:107` |

### cart (9)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/api/v1/customer/cart` | `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartController.java:26` |
| DELETE | `/api/v1/customer/cart/coupon` | `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartController.java:51` |
| PUT | `/api/v1/customer/cart/coupon` | `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartController.java:46` |
| PUT | `/api/v1/customer/cart/delivery-type` | `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartController.java:61` |
| PUT | `/api/v1/customer/cart/lines` | `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartController.java:31` |
| DELETE | `/api/v1/customer/cart/lines/{productId}` | `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartController.java:36` |
| PUT | `/api/v1/customer/cart/payment-method` | `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartController.java:56` |
| PUT | `/api/v1/customer/cart/pharmacies` | `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartController.java:41` |
| PUT | `/api/v1/customer/cart/prescription` | `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartController.java:66` |

### catalog (9)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/api/products` | `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java:70` |
| GET | `/api/products/{productId}` | `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java:75` |
| GET | `/api/search` | `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java:32` |
| GET | `/api/v1/catalog` | `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java:38` |
| GET | `/api/v1/catalog/categories` | `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java:65` |
| POST | `/api/v1/catalog/drugs` | `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java:84` |
| PUT | `/api/v1/catalog/drugs/{productId}` | `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java:90` |
| POST | `/api/v1/catalog/fmcg` | `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java:96` |
| PUT | `/api/v1/catalog/fmcg/{productId}` | `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java:102` |

### coupons (9)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/api/v1/coupons` | `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponController.java:35` |
| POST | `/api/v1/coupons` | `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponController.java:48` |
| GET | `/api/v1/coupons/{id}` | `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponController.java:43` |
| PUT | `/api/v1/coupons/{id}` | `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponController.java:57` |
| POST | `/api/v1/customer/coupons/preview` | `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponController.java:94` |
| GET | `/api/v1/customer/pharmacies/{pharmacyId}/coupons` | `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponController.java:89` |
| GET | `/pharmacy/coupons` | `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponController.java:66` |
| POST | `/pharmacy/coupons` | `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponController.java:71` |
| PUT | `/pharmacy/coupons/{id}` | `apps/pharmacy_server/pharmacy_server_coupons/src/main/java/in/medmate/pharmacy_server/coupons/web/CouponController.java:80` |

### crm (13)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/crm/analytics` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:108` |
| GET | `/pharmacy/crm/campaigns` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:86` |
| POST | `/pharmacy/crm/campaigns` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:91` |
| GET | `/pharmacy/crm/feedback` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:103` |
| GET | `/pharmacy/crm/reminders` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:98` |
| GET | `/pharmacy/patients` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:28` |
| GET | `/pharmacy/patients/export` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:39` |
| GET | `/pharmacy/patients/{phone}` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:48` |
| PATCH | `/pharmacy/patients/{phone}` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:53` |
| POST | `/pharmacy/patients/{phone}/feedback` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:79` |
| POST | `/pharmacy/patients/{phone}/redemptions` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:73` |
| POST | `/pharmacy/patients/{phone}/reminders` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:66` |
| POST | `/pharmacy/patients/{phone}/repayments` | `apps/pharmacy_server/pharmacy_server_crm/src/main/java/in/medmate/pharmacy_server/crm/web/PatientController.java:59` |

### customer (23)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/api/v1/app-sections` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/AppSectionController.java:37` |
| POST | `/api/v1/app-sections` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/AppSectionController.java:47` |
| DELETE | `/api/v1/app-sections/{id}` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/AppSectionController.java:80` |
| PUT | `/api/v1/app-sections/{id}` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/AppSectionController.java:63` |
| GET | `/api/v1/customer/addresses` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/AddressController.java:27` |
| POST | `/api/v1/customer/addresses` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/AddressController.java:32` |
| PATCH | `/api/v1/customer/addresses/{id}` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/AddressController.java:37` |
| POST | `/api/v1/customer/addresses/{id}/select` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/AddressController.java:43` |
| GET | `/api/v1/customer/app-sections` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/AppSectionController.java:42` |
| GET | `/api/v1/customer/catalog` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/CustomerCatalogController.java:23` |
| GET | `/api/v1/customer/catalog/{productId}` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/CustomerCatalogController.java:33` |
| POST | `/api/v1/customer/partner-interest` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/ProfileController.java:38` |
| GET | `/api/v1/customer/pharmacies/nearby` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/NearbyController.java:20` |
| GET | `/api/v1/customer/pharmacies/{pharmacyId}/catalog` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/PharmacyShelfController.java:23` |
| GET | `/api/v1/customer/privacy` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/ProfileController.java:43` |
| PUT | `/api/v1/customer/privacy` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/ProfileController.java:48` |
| GET | `/api/v1/customer/profile` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/ProfileController.java:23` |
| PUT | `/api/v1/customer/profile` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/ProfileController.java:28` |
| POST | `/api/v1/customer/profile/delete` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/ProfileController.java:33` |
| GET | `/api/v1/customer/wallet` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/WalletController.java:22` |
| GET | `/api/v1/customer/wallet/entries` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/WalletController.java:27` |
| POST | `/api/v1/customer/wallet/quote` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/WalletController.java:37` |
| POST | `/api/v1/customer/wallet/referral` | `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/WalletController.java:32` |

### dashboard (1)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/dashboard` | `apps/pharmacy_server/pharmacy_server_dashboard/src/main/java/in/medmate/pharmacy_server/dashboard/web/DashboardController.java:21` |

### departments (4)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/departments` | `apps/pharmacy_server/pharmacy_server_departments/src/main/java/in/medmate/pharmacy_server/departments/web/DepartmentController.java:27` |
| POST | `/pharmacy/departments` | `apps/pharmacy_server/pharmacy_server_departments/src/main/java/in/medmate/pharmacy_server/departments/web/DepartmentController.java:37` |
| GET | `/pharmacy/departments/{id}` | `apps/pharmacy_server/pharmacy_server_departments/src/main/java/in/medmate/pharmacy_server/departments/web/DepartmentController.java:32` |
| PATCH | `/pharmacy/departments/{id}` | `apps/pharmacy_server/pharmacy_server_departments/src/main/java/in/medmate/pharmacy_server/departments/web/DepartmentController.java:44` |

### distributors (6)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/distributors` | `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorController.java:29` |
| POST | `/pharmacy/distributors` | `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorController.java:39` |
| GET | `/pharmacy/distributors/{code}` | `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorController.java:34` |
| PATCH | `/pharmacy/distributors/{code}` | `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorController.java:46` |
| GET | `/pharmacy/distributors/{code}/payments` | `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorController.java:52` |
| POST | `/pharmacy/distributors/{code}/payments` | `apps/pharmacy_server/pharmacy_server_distributors/src/main/java/in/medmate/pharmacy_server/distributors/web/DistributorController.java:64` |

### doctors (8)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/doctors` | `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorController.java:43` |
| POST | `/pharmacy/doctors` | `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorController.java:53` |
| POST | `/pharmacy/doctors` | `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorController.java:59` |
| GET | `/pharmacy/doctors/{id}` | `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorController.java:48` |
| PATCH | `/pharmacy/doctors/{id}` | `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorController.java:136` |
| PATCH | `/pharmacy/doctors/{id}` | `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorController.java:142` |
| GET | `/pharmacy/doctors/{id}/documents/{documentId}` | `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorController.java:227` |
| GET | `/pharmacy/doctors/{id}/photo` | `apps/pharmacy_server/pharmacy_server_doctors/src/main/java/in/medmate/pharmacy_server/doctors/web/DoctorController.java:222` |

### employees (8)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/employees` | `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeController.java:39` |
| POST | `/pharmacy/employees` | `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeController.java:49` |
| POST | `/pharmacy/employees` | `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeController.java:55` |
| GET | `/pharmacy/employees/{code}` | `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeController.java:44` |
| PATCH | `/pharmacy/employees/{code}` | `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeController.java:115` |
| PATCH | `/pharmacy/employees/{code}` | `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeController.java:121` |
| GET | `/pharmacy/employees/{code}/documents/{documentId}` | `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeController.java:189` |
| GET | `/pharmacy/employees/{code}/photo` | `apps/pharmacy_server/pharmacy_server_employees/src/main/java/in/medmate/pharmacy_server/employees/web/EmployeeController.java:183` |

### expenses (3)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/expenses` | `apps/pharmacy_server/pharmacy_server_expenses/src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseController.java:26` |
| POST | `/pharmacy/expenses` | `apps/pharmacy_server/pharmacy_server_expenses/src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseController.java:48` |
| GET | `/pharmacy/expenses/export` | `apps/pharmacy_server/pharmacy_server_expenses/src/main/java/in/medmate/pharmacy_server/expenses/web/ExpenseController.java:38` |

### identity (30)

| Method | Path | Evidence |
| --- | --- | --- |
| POST | `/auth/admin-bootstrap` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/AuthController.java:53` |
| POST | `/auth/otp/send` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/AuthController.java:21` |
| POST | `/auth/otp/verify` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/AuthController.java:26` |
| POST | `/auth/pin` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/AuthController.java:31` |
| POST | `/auth/pin/set` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/AuthController.java:36` |
| POST | `/auth/refresh` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/AuthController.java:42` |
| POST | `/auth/sign-out` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/AuthController.java:47` |
| GET | `/pharmacies/{pharmacyId}/documents/{slot}` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/DocumentController.java:23` |
| GET | `/pharmacy-applications` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/ReviewController.java:24` |
| GET | `/pharmacy-applications/{id}` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/ReviewController.java:33` |
| POST | `/pharmacy-applications/{id}/admin-decision` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/ReviewController.java:44` |
| POST | `/pharmacy-applications/{id}/compliance-decision` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/ReviewController.java:38` |
| GET | `/pharmacy-owners` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/OwnerDirectoryController.java:24` |
| GET | `/pharmacy-owners/{id}` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/OwnerDirectoryController.java:32` |
| POST | `/pharmacy-owners/{id}/block` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/OwnerDirectoryController.java:52` |
| POST | `/pharmacy-owners/{id}/block-requests` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/OwnerDirectoryController.java:37` |
| POST | `/pharmacy-owners/{id}/block-requests/{requestId}/decision` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/OwnerDirectoryController.java:43` |
| POST | `/pharmacy-owners/{id}/unblock` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/OwnerDirectoryController.java:57` |
| GET | `/pharmacy/application` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/PharmacyApplicationController.java:199` |
| POST | `/pharmacy/application` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/PharmacyApplicationController.java:29` |
| GET | `/pharmacy/invoice-settings` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/InvoiceSettingsController.java:26` |
| POST | `/pharmacy/invoice-settings` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/InvoiceSettingsController.java:31` |
| POST | `/pharmacy/profile` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/PharmacyApplicationController.java:115` |
| GET | `/pharmacy/staff` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/StaffController.java:45` |
| POST | `/pharmacy/staff` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/StaffController.java:50` |
| PATCH | `/pharmacy/staff/{id}` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/StaffController.java:61` |
| GET | `/pharmacy/verification` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/PharmacyApplicationController.java:204` |
| GET | `/staff` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/StaffController.java:26` |
| POST | `/staff` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/StaffController.java:31` |
| PATCH | `/staff/{id}` | `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/web/StaffController.java:38` |

### leads (4)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/api/v1/leads` | `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/web/LeadController.java:33` |
| POST | `/api/v1/leads` | `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/web/LeadController.java:28` |
| GET | `/api/v1/leads/{id}` | `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/web/LeadController.java:44` |
| PATCH | `/api/v1/leads/{id}` | `apps/pharmacy_server/pharmacy_server_leads/src/main/java/in/medmate/pharmacy_server/leads/web/LeadController.java:49` |

### notifications (4)

| Method | Path | Evidence |
| --- | --- | --- |
| DELETE | `/api/v1/customer/push-token` | `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/web/PushTokenController.java:31` |
| PUT | `/api/v1/customer/push-token` | `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/web/PushTokenController.java:25` |
| DELETE | `/api/v1/rider/push-token` | `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/web/PushTokenController.java:43` |
| PUT | `/api/v1/rider/push-token` | `apps/pharmacy_server/pharmacy_server_notifications/src/main/java/in/medmate/pharmacy_server/notifications/web/PushTokenController.java:37` |

### offers (4)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/offers` | `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/web/OfferController.java:27` |
| POST | `/pharmacy/offers` | `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/web/OfferController.java:32` |
| DELETE | `/pharmacy/offers/{code}` | `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/web/OfferController.java:43` |
| PATCH | `/pharmacy/offers/{code}` | `apps/pharmacy_server/pharmacy_server_offers/src/main/java/in/medmate/pharmacy_server/offers/web/OfferController.java:37` |

### orders (32 HTTP + 1 WebSocket)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/api/v1/admin/order-prescriptions` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:70` |
| GET | `/api/v1/admin/order-prescriptions/{orderId}` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:76` |
| POST | `/api/v1/admin/order-prescriptions/{orderId}/decision` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:86` |
| GET | `/api/v1/admin/order-prescriptions/{orderId}/file` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:81` |
| GET | `/api/v1/admin/orders` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:32` |
| GET | `/api/v1/admin/orders/{orderId}` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:60` |
| GET | `/api/v1/admin/orders/{orderId}/parcel-photo` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:65` |
| POST | `/api/v1/customer/cart/checkout` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderController.java:26` |
| GET | `/api/v1/customer/orders` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderController.java:31` |
| GET | `/api/v1/customer/orders/{orderId}` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderController.java:36` |
| POST | `/api/v1/customer/orders/{orderId}/cancel` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderController.java:46` |
| POST | `/api/v1/customer/orders/{orderId}/payment` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderController.java:56` |
| POST | `/api/v1/customer/orders/{orderId}/payment/confirm` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderController.java:51` |
| GET | `/api/v1/orders/{orderId}/tracking` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/OrderController.java:41` |
| GET | `/api/v1/pharmacy/online-orders` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:92` |
| GET | `/api/v1/pharmacy/online-orders/{orderId}` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:97` |
| POST | `/api/v1/pharmacy/online-orders/{orderId}/decision` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:102` |
| GET | `/api/v1/rider/orders` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderController.java:32` |
| GET | `/api/v1/rider/orders/{orderId}` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderController.java:37` |
| POST | `/api/v1/rider/orders/{orderId}/arrived` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderController.java:47` |
| POST | `/api/v1/rider/orders/{orderId}/arrived-customer` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderController.java:57` |
| POST | `/api/v1/rider/orders/{orderId}/claim` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderController.java:42` |
| POST | `/api/v1/rider/orders/{orderId}/deliver` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderController.java:85` |
| POST | `/api/v1/rider/orders/{orderId}/delivery-otp` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderController.java:74` |
| POST | `/api/v1/rider/orders/{orderId}/on-the-way` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderController.java:52` |
| POST | `/api/v1/rider/orders/{orderId}/parcel-photo` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderController.java:62` |
| POST | `/api/v1/rider/orders/{orderId}/payment` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RiderOrderController.java:80` |
| POST | `/api/v1/rider/ride-offer/poll` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RideOfferController.java:23` |
| POST | `/api/v1/rider/ride-offer/{orderId}/approve` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RideOfferController.java:28` |
| POST | `/api/v1/rider/ride-offer/{orderId}/deny` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/RideOfferController.java:33` |
| GET | `/payments/cashfree/return` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/CashfreeReturnController.java:29` |
| POST | `/webhooks/cashfree` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/CashfreeWebhookController.java:21` |
| WS | `/orders/track` | `apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/stream/OrderTrackConfiguration.java:16` |

### oversight (2)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy-insights` | `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightController.java:23` |
| GET | `/pharmacy-insights/{id}` | `apps/pharmacy_server/pharmacy_server_oversight/src/main/java/in/medmate/pharmacy_server/oversight/web/InsightController.java:28` |

### prep (7)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/api/v1/inventory-prep` | `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/web/PrepController.java:33` |
| POST | `/api/v1/inventory-prep` | `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/web/PrepController.java:28` |
| DELETE | `/api/v1/inventory-prep/{id}` | `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/web/PrepController.java:53` |
| GET | `/api/v1/inventory-prep/{id}` | `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/web/PrepController.java:38` |
| PATCH | `/api/v1/inventory-prep/{id}` | `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/web/PrepController.java:43` |
| POST | `/api/v1/inventory-prep/{id}/export` | `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/web/PrepController.java:59` |
| PUT | `/api/v1/inventory-prep/{id}/lines` | `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/web/PrepController.java:48` |

### prescriptions (19)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/api/v1/customer/medicine-requests` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestController.java:36` |
| POST | `/api/v1/customer/medicine-requests` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestController.java:30` |
| GET | `/api/v1/customer/medicine-requests/{id}` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestController.java:41` |
| POST | `/api/v1/customer/medicine-requests/{id}/cancel` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestController.java:46` |
| POST | `/api/v1/customer/medicine-requests/{id}/cart` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestController.java:51` |
| GET | `/api/v1/customer/prescription-uploads` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java:42` |
| POST | `/api/v1/customer/prescription-uploads` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java:35` |
| GET | `/api/v1/customer/prescription-uploads/{id}` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java:47` |
| POST | `/api/v1/customer/prescription-uploads/{id}/cart` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java:57` |
| GET | `/api/v1/customer/prescription-uploads/{id}/file` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java:52` |
| GET | `/api/v1/medicine-requests` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestController.java:56` |
| GET | `/api/v1/medicine-requests/medicines` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestController.java:62` |
| GET | `/api/v1/medicine-requests/{id}` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestController.java:67` |
| POST | `/api/v1/medicine-requests/{id}/decision` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestController.java:72` |
| GET | `/api/v1/prescription-uploads` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java:62` |
| GET | `/api/v1/prescription-uploads/medicines` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java:68` |
| GET | `/api/v1/prescription-uploads/{id}` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java:73` |
| POST | `/api/v1/prescription-uploads/{id}/decision` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java:83` |
| GET | `/api/v1/prescription-uploads/{id}/file` | `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java:78` |

### reports (2)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/reports/{id}` | `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/web/ReportController.java:26` |
| GET | `/pharmacy/reports/{id}/export` | `apps/pharmacy_server/pharmacy_server_reports/src/main/java/in/medmate/pharmacy_server/reports/web/ReportController.java:35` |

### riders (17)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/api/v1/admin/rider-work-rates` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderWorkRatesController.java:26` |
| PUT | `/api/v1/admin/rider-work-rates` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderWorkRatesController.java:31` |
| GET | `/api/v1/admin/riders` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/AdminRiderController.java:28` |
| GET | `/api/v1/admin/riders/{accountId}` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/AdminRiderController.java:37` |
| GET | `/api/v1/admin/riders/{accountId}/documents/{slot}` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/AdminRiderController.java:52` |
| GET | `/api/v1/admin/riders/{accountId}/photos/{photoId}` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/AdminRiderController.java:62` |
| POST | `/api/v1/admin/riders/{accountId}/review` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/AdminRiderController.java:42` |
| GET | `/api/v1/rider/documents/{slot}` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderProfileController.java:140` |
| POST | `/api/v1/rider/location` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderLocationController.java:21` |
| GET | `/api/v1/rider/photos/{photoId}` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderProfileController.java:149` |
| POST | `/api/v1/rider/presence` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderProfileController.java:135` |
| GET | `/api/v1/rider/profile` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderProfileController.java:40` |
| PUT | `/api/v1/rider/profile` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderProfileController.java:45` |
| GET | `/api/v1/rider/wallet` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderWalletController.java:22` |
| POST | `/api/v1/rider/wallet/cashout` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderWalletController.java:32` |
| GET | `/api/v1/rider/wallet/entries` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderWalletController.java:27` |
| GET | `/api/v1/rider/work-rates` | `apps/pharmacy_server/pharmacy_server_riders/src/main/java/in/medmate/pharmacy_server/riders/web/RiderWorkRatesController.java:21` |

### stock (15)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/inventory` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:67` |
| POST | `/pharmacy/inventory/location/bulk` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:115` |
| GET | `/pharmacy/inventory/{productId}` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:77` |
| PATCH | `/pharmacy/inventory/{productId}` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:82` |
| PATCH | `/pharmacy/inventory/{productId}/location` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:109` |
| DELETE | `/pharmacy/inventory/{productId}/online-price` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:94` |
| PUT | `/pharmacy/inventory/{productId}/online-price` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:88` |
| GET | `/pharmacy/medicines/search` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:120` |
| POST | `/pharmacy/medicines/validate` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:128` |
| GET | `/pharmacy/purchases` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:31` |
| POST | `/pharmacy/purchases` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:55` |
| GET | `/pharmacy/purchases/{id}` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:50` |
| POST | `/pharmacy/purchases/{id}/returns` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:60` |
| GET | `/pharmacy/racks` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:99` |
| POST | `/pharmacy/racks` | `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java:104` |

### support (11 HTTP + 1 WebSocket)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/support/cases` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:66` |
| POST | `/support/cases` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:56` |
| GET | `/support/cases/{id}` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:74` |
| POST | `/support/cases/{id}/claim` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:97` |
| POST | `/support/cases/{id}/messages` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:79` |
| POST | `/support/cases/{id}/messages` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:85` |
| POST | `/support/cases/{id}/resolve` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:102` |
| GET | `/support/faqs` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:31` |
| POST | `/support/faqs` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:36` |
| POST | `/support/faqs/order` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:51` |
| PATCH | `/support/faqs/{id}` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/web/SupportController.java:41` |
| WS | `/support/stream` | `apps/pharmacy_server/pharmacy_server_support/src/main/java/in/medmate/pharmacy_server/support/config/SupportConfiguration.java:39` |

### wards (9)

| Method | Path | Evidence |
| --- | --- | --- |
| GET | `/pharmacy/admissions` | `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardController.java:48` |
| POST | `/pharmacy/admissions` | `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardController.java:58` |
| GET | `/pharmacy/admissions/{id}` | `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardController.java:53` |
| POST | `/pharmacy/admissions/{id}/discharge` | `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardController.java:69` |
| POST | `/pharmacy/admissions/{id}/transfer` | `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardController.java:63` |
| GET | `/pharmacy/wards` | `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardController.java:27` |
| POST | `/pharmacy/wards` | `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardController.java:37` |
| GET | `/pharmacy/wards/{id}` | `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardController.java:32` |
| PATCH | `/pharmacy/wards/{id}` | `apps/pharmacy_server/pharmacy_server_wards/src/main/java/in/medmate/pharmacy_server/wards/web/WardController.java:42` |

