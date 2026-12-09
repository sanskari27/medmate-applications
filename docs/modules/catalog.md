# Module: Catalog

## 1. Overview

The catalog is the medicine and non-drug product master used by the pharmacy server. It stores two product families: drugs, and the FMCG catalog kept in `otc_fmcg`. Staff with an admin account, or staff whose subtype is sales, can list that master, read its category labels, and create or replace a product. Anyone who can reach the process can search by text and read a product by id. Other areas of the same process use the store directly to name cart lines, check that a product exists, and show what is in stock.

Technically this is a library module, `pharmacy_server_catalog`, inside the only deployable, `pharmacy_server_app`. Java 21 and Spring Boot 3.5.6 (`apps/pharmacy_server/pom.xml:9-11`, `apps/pharmacy_server/pom.xml:52`). Persistence is JDBC (`JdbcClient`), not JPA. The module opens its own Postgres pool and runs its own Flyway scripts from `classpath:db/catalog`. Rules that do not need the database live in `CatalogRules`. HTTP errors from the catalog service are `ApiProblem`, turned into `ProblemDetail` by `ApiExceptionHandler` in `pharmacy_server_shared`. Controllers are component-scanned because `MedmateServerApplication` is `@SpringBootApplication` on `in.medmate.pharmacy_server` (`apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java:6-7`).

Module owner or team: Not found in code. No `CODEOWNERS` file was found in the repo.

Maturity: unit tests and a MockMvc slice live in this module. A Spring Boot integration test lives in `pharmacy_server_app` (`CatalogIT`). TODO, FIXME, and HACK: none in this module (search of `apps/pharmacy_server/pharmacy_server_catalog`). Latest commit that touches the module path: `8440a0f` on 2026-12-04, message "Update authentication flow by removing SMS mock dependencies and refining OTP handling". Confidence: High that this is the latest touch; the diff of that commit was not reviewed.

The route appendix in `docs/modules/_module-inventory.md` lists 9 catalog routes. All 9 are present on `CatalogController`. No extra route was found. Confidence: High.

## 2. Where It Is Used (Consumers and Dependencies)

Inbound HTTP is served only when the active profile is `local`, `prod`, or `identity-it` and `medmate.catalog.url` is set (`CatalogController.java:21-24`). On any other profile the controller is not registered. `OpenSecurityConfig` permits every request, but only on `!local & !prod & !identity-it` (`OpenSecurityConfig.java:12-19`), so it does not expose these routes.

On `local`, `prod`, and `identity-it`, `IdentityConfiguration` permits these paths without authentication (`IdentityConfiguration.java:97-113`):

- `/api/search`
- `/api/products` and `/api/products/**`
- `/api/v1/catalog` and `/api/v1/catalog/**`

`JwtFilter` still runs. A missing `Authorization` header is left anonymous (`JwtFilter.java:38-41`). A `Bearer` token that does not parse, or a session the directory rejects, or a disabled account, is rejected with 401 before the controller (`JwtFilter.java:43-73`). Catalog paths are not in `anonymousCredential` (`JwtFilter.java:88-94`). An unapproved pharmacy account is allowed through the pharmacy gate for these paths (`PharmacyGateFilter.java:45-50`).

Staff list, categories, and writes then apply `CatalogAccess.write` in the service. Search and product reads do not.

Other modules call `CatalogStore` in-process. They do not call `CatalogController`.

| Caller | What it calls | Purpose | Evidence |
| --- | --- | --- | --- |
| `CatalogService` | search, list, categories, findMany, create, update | This module's HTTP API | `CatalogService.java:32-161` |
| `StoreMedicineCatalog` (`local` and `prod` only) | `search`, `findMany` | Pharmacy purchase search and product validation. `GET /pharmacy/medicines/search` and `POST /pharmacy/medicines/validate`. Also backfills a missing prescription flag; that path swallows `CatalogUnavailable` and returns | `StoreMedicineCatalog.java:11-69`, `StockController.java:120-130`, `StockService.java:141-156`, `StockService.java:405-418`, `StockService.java:716-725` |
| `FakeMedicineCatalog` | none | On `identity-it`, stock uses a fake catalog instead of this store | `FakeMedicineCatalog.java:10-18` |
| `CustomerCatalogService` | `available`, `findMany` | Customer catalog page, product detail, and similar items, limited to stocked ids | `CustomerCatalogService.java:56-97`, `CustomerCatalogService.java:201-207` |
| `PharmacyShelfService` | `available`, `primaryCategories` | One pharmacy's online shelf | `PharmacyShelfService.java:75-78`, `PharmacyShelfService.java:128-136` |
| `AppSectionService` | `canonicalCategory` | Rejects an app-section category that is not in the catalog | `AppSectionService.java:229-238` |
| `CartService` | `findMany` | Line name, image, prescription flag, and "is this product known" | `CartService.java:617-694` |
| `CareService` | `findMany` | Prescription-required flag, and reject an unknown product id | `CareService.java:410-425`, `CareService.java:558-565` |
| `PrepService` | `findMany` via `ObjectProvider` | Export refuses a missing or ambiguous id. If the store bean is absent, prep returns 503 | `PrepService.java:136-167` |
| `PrescriptionService` | `CatalogRules.search`, `search`, `findMany` | Reviewer medicine search (limit fixed at 50) and approve-time existence check | `PrescriptionService.java:177-192`, `PrescriptionService.java:216-223` |
| `MedicineRequestService` | `CatalogRules.search`, `search`, `findMany` | Pharmacist medicine search (limit fixed at 50) and complete-time existence check | `MedicineRequestService.java:182-198`, `MedicineRequestService.java:213-217` |

`pharmacy_server_orders` declares a Maven dependency on this module (`pharmacy_server_orders/pom.xml:32-36`). No Java file under `pharmacy_server_orders` imports `in.medmate.pharmacy_server.catalog`. Confidence: High.

Bruno calls the HTTP API from `bruno/pharmacy-server/catalog/`: search, read one product, create drug, update drug, list, and categories. That folder also contains app-section requests, which are not this module. No Bruno request was found for FMCG create or update, or for `GET /api/products?ids=`.

Outbound: `pharmacy_server_shared` (problems, `PageQuery`, request ids) and `pharmacy_server_identity` (`AccountPrincipal`, `Access.platform`). The catalog database is a second Postgres, not the CRM database. No cache server, queue, or third-party HTTP client is used by this module. Confidence: High.

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | HTTP clients | HTTP | Search, read, list, categories, drug and FMCG writes | `CatalogController.java:32-106` |
| Inbound | stock, customer, cart, care, prep, prescriptions | Java call | Lookups described above | call sites in the caller table |
| Outbound | `pharmacy_server_shared` | function | `ApiProblem`, `PageQuery`, `ProblemDetail` request id | `CatalogService.java:10`, `CatalogRules.java:5`, `CatalogController.java:79` |
| Outbound | `pharmacy_server_identity` | function | Who may use the staff catalog | `CatalogAccess.java:10-15`, `Access.java:10-27` |
| Outbound | medicine catalog Postgres | JDBC | All product reads and writes, and this module's Flyway | `CatalogConfiguration.java:21-48` |
| Outbound | CRM Postgres (`spring.datasource`) | none from this module | Opened by the app on the same profiles; catalog code does not use it | `LocalDataSourceConfig.java:12-25` |

```mermaid
flowchart LR
  http[HTTP clients]
  app[pharmacy_server_app]
  controller[CatalogController]
  service[CatalogService]
  rules[CatalogRules]
  access[CatalogAccess]
  identity[identity Access.platform]
  store[JdbcCatalogStore]
  medicine[(medicine catalog Postgres)]
  crm[(CRM Postgres)]
  stock[stock]
  customer[customer]
  cart[cart]
  care[care]
  prep[prep]
  rx[prescriptions]

  http --> app --> controller --> service
  service --> rules
  service --> access --> identity
  service --> store --> medicine
  stock --> store
  customer --> store
  cart --> store
  care --> store
  prep --> store
  rx --> store
  app --> crm
```

## 3. What It Contains

`apps/pharmacy_server/pharmacy_server_catalog/`

| Path | Purpose |
| --- | --- |
| `pom.xml` | Depends on shared, identity, web, JDBC, Flyway core, Flyway PostgreSQL, HikariCP, and test starter |
| `src/main/java/.../catalog/CatalogAccess.java` | Staff gate: admin, or sales subtype, and not disabled |
| `src/main/java/.../catalog/CatalogConflict.java` | Duplicate product id |
| `src/main/java/.../catalog/CatalogMissing.java` | Update or re-read found no row |
| `src/main/java/.../catalog/CatalogDocuments.java` | Response and draft records |
| `src/main/java/.../catalog/CatalogRules.java` | Query, filter, and body rules with no Spring |
| `src/main/java/.../catalog/CatalogStore.java` | Store interface other modules call |
| `src/main/java/.../catalog/config/CatalogConfiguration.java` | Catalog pool, Flyway, store bean |
| `src/main/java/.../catalog/store/JdbcCatalogStore.java` | SQL, search timeouts, count cache, writes |
| `src/main/java/.../catalog/web/CatalogController.java` | Nine HTTP routes |
| `src/main/java/.../catalog/web/CatalogService.java` | Auth, rule checks, store calls, HTTP status |
| `src/main/resources/db/catalog/V1__medicine_catalog.sql` | Drug and FMCG tables and trigram indexes |
| `src/main/resources/db/catalog/V2__display_name.sql` | `display_name` and its trigram indexes |
| `src/main/resources/db/catalog/V3__catalog_search_indexes.sql` | Concurrent btree indexes for ordered search |
| `src/main/resources/db/catalog/V4__drug_categories.sql` | `drug_categories` |
| `src/test/java/.../catalog/CatalogRulesTest.java` | Rule unit tests |
| `src/test/java/.../catalog/web/CatalogControllerTest.java` | MockMvc slice with a mock store |

| Class | Responsibility | Evidence |
| --- | --- | --- |
| `CatalogController` | Maps nine routes. Copies `requestId` onto a product 404 body | `CatalogController.java:32-106` |
| `CatalogService` | Requires a principal for staff routes, parses rules, maps store failures to HTTP | `CatalogService.java:32-190` |
| `CatalogRules` | Bounds, filters, and JSON shape | `CatalogRules.java:71-441` |
| `CatalogAccess` | Calls `Access.platform(..., "sales")` | `CatalogAccess.java:10-15` |
| `JdbcCatalogStore` | Reads and writes `drugs` and `otc_fmcg` | `JdbcCatalogStore.java:148-381` |
| `CatalogConfiguration` | Hikari pool named `catalog`, then Flyway, then the store | `CatalogConfiguration.java:21-48` |

Configuration this module reads:

| Key | Behavior | Evidence |
| --- | --- | --- |
| Profile `local`, `prod`, or `identity-it` | Controller, service, and configuration beans exist only on these profiles | `CatalogConfiguration.java:17` |
| `medmate.catalog.url` | Bean condition. Also the JDBC URL. Required when the bean is created | `CatalogConfiguration.java:18`, `CatalogConfiguration.java:25` |
| `medmate.catalog.username` | Pool user. Required | `CatalogConfiguration.java:26` |
| `medmate.catalog.password` | Pool password. Required | `CatalogConfiguration.java:27` |
| `medmate.catalog.maximum-pool-size` | Hikari max. Default 12. `identity-it` YAML sets 2 | `CatalogConfiguration.java:28`, `application-identity-it.yml:7-9` |
| `medmate.catalog.migrate` | Run Flyway before the store is returned. Default true. Not set in the YAML files read | `CatalogConfiguration.java:36-46` |

Local catalog URL is `jdbc:postgresql://127.0.0.1:5432/medicine_data` (`application-local.yml:27-30`). The username and password are in that file. Values are not copied here. Production uses `MEDICINE_DATASOURCE_URL`, `MEDICINE_DATASOURCE_USERNAME`, and `MEDICINE_DATASOURCE_PASSWORD` (`application-prod.yml:38-41`). `application-identity-it.yml` sets the catalog pool size and does not set `medmate.catalog.url`, so the catalog stays off on that profile unless a test or the environment sets the URL. `CatalogIT` sets it (`CatalogDatabase.java:23-25`).

Each new catalog connection runs `SET plan_cache_mode = force_custom_plan` (`CatalogConfiguration.java:29`).

No feature flags were found. No scheduled jobs, listeners, or message consumers are owned by this module.

### Both databases

The process can open two Postgres databases. This module uses only the second.

| Database | Who opens it | When | Flyway | Evidence |
| --- | --- | --- | --- | --- |
| CRM. Local name `medmate_server`. Production URL from `SPRING_DATASOURCE_URL` | `LocalDataSourceConfig` `@Primary` | Profiles `local`, `prod`, `identity-it`. The default profile excludes `DataSourceAutoConfiguration` and sets `spring.flyway.enabled: false` | App Flyway, not this module. On for `local` and `prod` | `application.yml:8-14`, `application-local.yml:4-9`, `application-prod.yml:6-12`, `LocalDataSourceConfig.java:12-25` |
| Medicine catalog. Local name `medicine_data`. Production URL from `MEDICINE_DATASOURCE_URL` | `CatalogConfiguration.catalogDataSource` | Same three profiles, and only if `medmate.catalog.url` is set | This module, `classpath:db/catalog`, baseline version `0`, `baselineOnMigrate`, PostgreSQL transactional lock turned off | `CatalogConfiguration.java:21-48`, `V1__medicine_catalog.sql:1-3` |

`.cursor/skills/medmate-server/SKILL.md:35-36` says the default and `prod` profiles do not open a database. `application-prod.yml` opens both the CRM datasource and the catalog datasource. The same skill says not to add Flyway unless a requirement and an ADR require it (`SKILL.md:21`). This module runs Flyway. Those are disagreements between the skill file and the code.

## 4. Interfaces: Requests and Responses

Beans and routes exist only on `local`, `prod`, and `identity-it` when `medmate.catalog.url` is set. There is no idempotency key, no rate limit, and no client-controlled sort. Page order is fixed in SQL or in memory. Two URL shapes exist: `/api/search` and `/api/products` have no version segment; staff routes use `/api/v1/catalog`.

Optional header on every route: `X-Request-Id`. `RequestIdFilter` keeps a value matching `^[A-Za-z0-9._-]{1,64}$` and otherwise generates a UUID. It stores the id, echoes it on the response, and puts it in the MDC key `requestId` (`RequestIds.java:8-19`, `RequestIdFilter.java:16-31`). Logging pattern includes that MDC value (`application.yml:25-27`).

Error bodies thrown as `ApiProblem` are a `ProblemDetail`: the handler sets title, status, and detail, and adds `requestId` (`ApiExceptionHandler.java:17-22`). This repository does not set `type` or `instance` there. `JwtFilter` writes its own body with `type` `about:blank`, `title`, `status`, `detail`, and `requestId` (`ProblemResponses.java:18-28`).

A JSON body the parser rejects never reaches `CatalogRules`. `ApiExceptionHandler` rethrows `ErrorResponse` (`ApiExceptionHandler.java:35-38`). This module does not map that failure.

Catalog records are not annotated with `JsonInclude`. The field `package` is serialized as `package` via `@JsonProperty` (`CatalogDocuments.java:20`, `CatalogDocuments.java:33`, `CatalogDocuments.java:60`, `CatalogDocuments.java:88`).

### GET `/api/search`

Auth: the security chain permits the path. The service does not check a role. A bad `Bearer` token is still 401.

Query parameters, all optional:

| Name | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `q` | string | optional | Trimmed length 2 to 80. Shorter, longer, or absent fails | none; absent becomes an empty string and fails |
| `limit` | string | optional | Digits only, integer, at least 1. Values above 50 are stored as 50 | 20 when null or blank |

Success: 200 `CatalogDocuments.SearchResponse`.

| Field | Type |
| --- | --- |
| `drug` | array of drug summaries, at most `limit`, ordered by `productName` then `productId` |
| `fmcg` | array of FMCG summaries, at most `limit`, ordered by `productName` (nulls last) then `productId` |

Drug summary: `productId`, `productName`, `displayName`, `marketerName`, `medicineType`, `productForm` (strings), `mrp` (number), `prescriptionRequired` (boolean), `package` (string), `qtyAmount` (number), `qtyUnit` (string).

FMCG summary: `productId`, `productName`, `displayName`, `marketerName`, `marketingCompany`, `type`, `productForm` (strings), `mrp` (number), `package` (string), `qtyAmount` (number), `qtyUnit` (string).

Errors:

| Status | Detail | When |
| --- | --- | --- |
| 400 | Query is not valid | Query length, or limit not a positive integer. Title `Bad request` |
| 401 | Session was not accepted | Bad, unknown, or disabled bearer token |
| 503 | Medicine catalog is unavailable | `DataAccessException` from the store. Title `Service Unavailable` |

A search branch that hits its statement timeout adds no rows and does not fail the request (`JdbcCatalogStore.java:1142-1153`, `JdbcCatalogStore.java:1347-1356`).

Example: `GET /api/search?q=crocin&limit=2` with no token. After the drug fixture used by `CatalogIT` (`CatalogIT.java:320-331`), the drug array contains the saved product. The test asserts `productName` `Crocin Advance` (`CatalogIT.java:112-114`).

### GET `/api/v1/catalog`

Auth: security permits the path. The service requires `CatalogAccess.write`. Anonymous, pharmacy, support, and any non-sales staff get 403. A disabled account is already 401 if it sent a bearer token (`JwtFilter.java:65-72`). Admin is allowed even without the sales subtype (`Access.java:14-16`). Sales staff are allowed (`Access.java:23`, `CatalogControllerTest.java:123-128`).

Query parameters, all optional strings:

| Name | Constraints | Default |
| --- | --- | --- |
| `kind` | `""` or `both`, or `drug`, or `fmcg`. Case sensitive | `both` |
| `q` | Trimmed. Empty becomes no text filter. Longer than 80 fails | no text filter |
| `displayName` | `""` or `any`, or `missing`, or `present` | `any` |
| `prescription` | `""` or `any`, or `yes`, or `no` | `any` |
| `form` | Trimmed, empty ignored, longer than 80 fails | none |
| `medicineType` | Same as `form` | none |
| `fmcgType` | Same as `form` | none |
| `marketer` | Same as `form` | none |
| `page` | Whole number, at least 1. Blank fails. Absent uses the default | 1 (`PageQuery.java:9-22`) |
| `size` | Whole number, 1 to 100. Blank fails | 25 |

Which side is queried:

```58:64:apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogRules.java
        public boolean includeDrugs() {
            return kind != Kind.FMCG && fmcgType == null;
        }

        public boolean includeFmcg() {
            return kind != Kind.DRUG && prescription == Rx.ANY && medicineType == null;
        }
```

A drug-only filter and an FMCG-only filter together return empty drug and empty FMCG pages. `CatalogIT` covers `prescription=no` with `fmcgType=soap` (`CatalogIT.java:180-183`).

Success: 200 `CatalogList`. `drug` and `fmcg` are each `{ items, page, size, total }`. `items` are the summaries above. `page` and `size` echo the parsed query. `total` is the SQL count for that side, or 0 when that side is excluded.

Without `q`, rows come from `ORDER BY product_name, product_id` with `LIMIT` and `OFFSET`. FMCG uses `NULLS LAST` (`JdbcCatalogStore.java:1155-1168`). With `q`, rows are the timed search, deduped by id, sorted, then sliced in memory (`JdbcCatalogStore.java:165-177`, `JdbcCatalogStore.java:1543-1548`).

Errors: 400 `Page is not valid`, `Filter is not valid`, or `Query is not valid`; 401 as above; 403 `This action is not allowed.`; 503 as above.

Example: `GET /api/v1/catalog?page=1&size=1` with `Authorization: Bearer <admin access token>`. `CatalogIT` expects `drug.total` 2 and the first item id `DR100` when those two drugs exist (`CatalogIT.java:166-172`).

### GET `/api/v1/catalog/categories`

Auth: same staff gate as the list.

No query parameters. Success: 200 `{ "categories": [ "<segment>", ... ] }`. Labels are distinct case-insensitively. The displayed spelling is `MIN(segment)`. Order is the lower-cased label, then that spelling (`JdbcCatalogStore.java:245-258`).

Errors: 401, 403 `This action is not allowed.`, 503. No 400 was found for this route.

`AvailableCatalogIT` expects `Pain` then `Skin` for its fixture (`AvailableCatalogIT.java:167-168`).

### GET `/api/products`

Auth: public, same token rules as search. No role check (`CatalogService.java:66-73`).

| Name | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| `ids` | string | optional | Comma-separated. Blanks and duplicates are skipped. Each id at most 80 characters. At most 200 ids. Empty after that fails. One id over the cap fails the whole list | none; absent fails |

Success: 200 `ProductPage`: `drug` (drug details, request order among found drugs), `fmcg` (FMCG details), `missing` (requested ids found in neither table). An id present in both tables is returned in both arrays and is not listed as missing (`JdbcCatalogStore.java:280-305`).

Drug detail and FMCG detail fields are the write bodies in the create sections below. Child arrays keep database `position` order.

Errors: 400 `Product ids are not valid`; 401; 503. This route does not return 404. Unknown ids are listed in `missing`.

Example: `GET /api/products?ids=DR100,missing`. `CatalogIT` expects `missing[0]` `missing` and one drug (`CatalogIT.java:116-118`).

### GET `/api/products/{productId}`

Auth: public. The path id is not passed through `CatalogRules.pathId` or `CatalogRules.ids` (`CatalogService.java:75-76`).

Success: 200 `Products`: `drug` and `fmcg` arrays. A hit in both tables returns both. There is no `missing` field.

Not found: 404 `ProblemDetail`, title `Not found`, detail `Product was not found`, properties `drug` `[]`, `fmcg` `[]`, and `requestId` (`CatalogService.java:77-82`, `CatalogController.java:76-80`). This 404 shape is not the update 404 shape.

Other errors: 401; 503.

Example: `GET /api/products/does-not-exist` returns that 404. `CatalogIT` asserts the detail and both empty arrays (`CatalogIT.java:135-140`).

### POST `/api/v1/catalog/drugs`

Auth: staff gate. Header `Content-Type: application/json`. Body is a JSON object.

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `productId` | string | required | Trimmed, non-blank, at most 80 characters |
| `productName` | string | required | Trimmed, non-blank |
| `displayName` | string | optional | Blank or null is stored as null |
| `marketerName`, `marketerAddress`, `medicineType`, `introduction`, `benefits`, `howToUse`, `ifMiss`, `packagingDetail`, `package`, `qtyUnit`, `qtyRaw`, `productForm`, `storage`, `howItWorks`, `countryOfOrigin`, `sourceFile` | string | optional | Must be JSON strings if present. Trimmed. Blank becomes null |
| `qtyAmount`, `mrp` | number | optional | JSON number or null. A numeric string is rejected |
| `prescriptionRequired` | boolean | required | JSON boolean. Null is rejected |
| `categories`, `uses`, `sideEffects`, `images` | string array | optional | Missing or null becomes `[]`. Not an array, or more than 200 items, is rejected. Each item a non-blank string |
| `ingredients` | object array | optional | Each object: `name` required string; `strength` optional string; `amount` optional number; `unit` optional string |
| `safety` | object array | optional | `topic` required; `level` and `detail` optional strings |
| `facts` | object array | optional | `label` required; `value` optional |
| `questions` | object array | optional | `question` required; `answer` optional |
| `interactions` | object array | optional | `drug`, `route`, `severity`, `otherProduct`, `interactsWith`, `detail` all optional |

Any failed field becomes the same detail, `Product is not valid`. The parser does not say which field failed (`CatalogRules.java:193-198`).

Success: 201 `Products` with the saved drug in `drug` and `fmcg` empty. The saved row is read back inside the transaction (`JdbcCatalogStore.java:309-316`).

Errors:

| Status | Detail | When |
| --- | --- | --- |
| 400 | Product is not valid | Body shape |
| 401 | Session was not accepted | Bad bearer token |
| 403 | This action is not allowed. | No admin or sales principal |
| 409 | Product already exists | Duplicate primary key. Title `Conflict` |
| 503 | Medicine catalog is unavailable | Other data-access failure |

Example body, from the `CatalogIT` fixture (`CatalogIT.java:320-331`):

```json
{
  "productId": "DR100",
  "productName": "Crocin Advance",
  "marketerName": "GSK",
  "prescriptionRequired": false,
  "package": "Strip",
  "mrp": 25,
  "ingredients": [
    {"name": "Paracetamol", "strength": "500 mg"},
    {"name": "Caffeine", "strength": "20 mg"}
  ]
}
```

Response 201 includes that product in `drug`, with `package` `Strip` and the first ingredient name `Paracetamol` (`CatalogIT.java:99-110`).

### PUT `/api/v1/catalog/drugs/{productId}`

Auth and body: same as create. The path is trimmed and must be 1 to 80 characters, and `productId` in the body must equal that path (`CatalogRules.java:170-178`, `CatalogRules.java:308-313`).

Success: 200 `Products` with the replaced drug. Child rows for that id are deleted and inserted again in one transaction (`JdbcCatalogStore.java:324-341`). The parent id is not changed.

Errors: 400 `Product is not valid` (bad path or body); 401; 403; 404 `Product was not found` when the update matches no row (no `drug` or `fmcg` properties); 503. A duplicate key on update is not mapped to 409. Only create catches `CatalogConflict` (`CatalogService.java:97-101` versus `CatalogService.java:115-122`).

### POST `/api/v1/catalog/fmcg`

Auth: staff gate. Body object:

| Field | Type | Required | Constraints |
| --- | --- | --- | --- |
| `productId` | string | required | Same as a drug id |
| `productName` | string | required | Non-blank string. The database column is nullable; the API is not (`V1__medicine_catalog.sql:104`, `CatalogRules.java:249`) |
| `displayName`, `marketingCompany`, `type`, `packaging`, `package`, `qtyUnit`, `qtyRaw`, `productForm`, `information`, `directionsForUse`, `countryOfOrigin`, `marketerName`, `marketerAddress`, `sourceFile` | string | optional | Blank becomes null |
| `qtyAmount`, `mrp` | number | optional | JSON number or null |
| `categories`, `highlights`, `ingredients`, `benefits`, `safety`, `images` | string array | optional | Same array rules as drug string lists. FMCG ingredients, benefits, and safety are strings, not objects |

There is no `prescriptionRequired` field.

Success: 201 `Products` with `drug` empty and the saved FMCG row in `fmcg`.

Errors: same set as drug create, including 409 when the FMCG primary key already exists.

`CatalogIT` creates `{ "productId": "OT1", "productName": "Daily Wash", "type": "Soap", "marketingCompany": "Hindustan", "productForm": "Liquid" }` and then finds it with `q=soa` and `q=hindu` (`CatalogIT.java:238-269`).

### PUT `/api/v1/catalog/fmcg/{productId}`

Same auth, path match, and replacement of child rows as the drug update (`CatalogService.java:142-161`, `JdbcCatalogStore.java:363-380`). Success 200. Missing id is 404 `Product was not found`. No 409 mapping on this route.

### In-process `CatalogStore`

These are not HTTP routes. Callers pass already parsed values. The store does not check `CatalogAccess`. A database error is a `DataAccessException`, except create, which turns a duplicate key into `CatalogConflict`, and update, which throws `CatalogMissing` when no parent row changes.

| Method | Inputs | Result | Evidence |
| --- | --- | --- | --- |
| `search(query, limit)` | Text and a positive limit. Callers that use `CatalogRules.search` have already bounded them. The store does not re-check | `SearchResponse` | `JdbcCatalogStore.java:149-157` |
| `list(listing)` | A `Listing` with a null problem | `CatalogList` | `JdbcCatalogStore.java:160-181` |
| `findMany(ids)` | Id list. Empty returns three empty lists | `Found` of drugs, FMCG, and missing ids | `JdbcCatalogStore.java:280-306` |
| `available(ids, category, query, page, size)` | Empty ids return an empty page and do not query. `category` empty skips the category test. `query` blank skips the name test. Match is case-insensitive contains on product name or display name. Category match is case-insensitive equality on `segment`. Page is `LIMIT`/`OFFSET`, offset at least 0 | `AvailablePage`: `productId`, `name`, `displayName`, `price` (the MRP), `image` (first image by `position`), `rxRequired` (drug flag; FMCG is always false), `marketerName`, `pack`, `productForm`, `composition` (drug ingredients joined with ` + `, strength in parentheses). Order: rows with a blank image last, then lower name, then id | `JdbcCatalogStore.java:185-218`, `JdbcCatalogStore.java:65-117` |
| `primaryCategories(ids)` | Null or empty returns an empty list | One row per id: lowest `position`, drug categories before FMCG categories, then lower `segment` | `JdbcCatalogStore.java:221-241` |
| `categories()` | none | Distinct category labels | `JdbcCatalogStore.java:245-258` |
| `canonicalCategory(category)` | Compared case-insensitively | `Optional` of `MIN(segment)` for that spelling, or empty | `JdbcCatalogStore.java:262-277` |
| `createDrug` / `createFmcg` | Draft | Saved detail, or `CatalogConflict` | `JdbcCatalogStore.java:309-360` |
| `updateDrug` / `updateFmcg` | Draft | Saved detail, or `CatalogMissing` | `JdbcCatalogStore.java:324-381` |

`available` joins ids with the character U+001F and splits them in SQL (`JdbcCatalogStore.java:64`, `JdbcCatalogStore.java:87`). An id that contains that character would be split. `findMany` binds a real SQL list instead (`JdbcCatalogStore.java:403`).

## 5. Business Rules and Validations

| ID | Rule (plain language) | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-CATALOG-001 | Search text is trimmed and must be 2 to 80 characters | validation | `CatalogRules.java:71-75`, and again in stock with a different message (`StockService.java:143-146`) and in prescriptions and medicine requests via `CatalogRules.search` | Catalog HTTP 400 `Query is not valid`. Stock 400 `q must be 2 to 80 characters` |
| BR-CATALOG-002 | A blank search limit means 20. Otherwise it must be a positive integer and is capped at 50 | validation / default | `CatalogRules.java:76-92` | 400 `Query is not valid` |
| BR-CATALOG-003 | `%`, `_`, and `\` in a LIKE pattern are escaped | constraint | `CatalogRules.java:181-191` | The pattern is stored escaped. Unit-tested in `CatalogRulesTest.java:20-21` |
| BR-CATALOG-004 | Product id lists skip blanks and duplicates, reject an id longer than 80, and reject more than 200 ids | validation | `CatalogRules.java:14`, `CatalogRules.java:95-113` | 400 `Product ids are not valid` |
| BR-CATALOG-005 | List page defaults to 1 and size 25. Size must be 1 to 100. Page must be at least 1. A blank page or size is invalid | validation / default | `CatalogRules.java:127-135`, `PageQuery.java:9-22` | 400 `Page is not valid` |
| BR-CATALOG-006 | `kind` accepts only empty, `both`, `drug`, or `fmcg`, case sensitive | validation | `CatalogRules.java:399-407` | 400 `Filter is not valid` |
| BR-CATALOG-007 | List text longer than 80 is rejected. Blank list text means no text filter | validation | `CatalogRules.java:140-158` | 400 `Query is not valid` |
| BR-CATALOG-008 | `displayName` accepts empty, `any`, `missing`, `present`. `prescription` accepts empty, `any`, `yes`, `no` | validation | `CatalogRules.java:409-427` | 400 `Filter is not valid` |
| BR-CATALOG-009 | `form`, `medicineType`, `fmcgType`, and `marketer` are trimmed, empty means unset, and longer than 80 is rejected | validation | `CatalogRules.java:429-440` | 400 `Filter is not valid` |
| BR-CATALOG-010 | FMCG type hides drugs. Drug kind, a prescription filter other than any, or a medicine type hides FMCG | calculation | `CatalogRules.java:58-64` | The hidden side is an empty page with total 0. Not an error |
| BR-CATALOG-011 | A write path id is trimmed and must be 1 to 80 characters | validation | `CatalogRules.java:170-178`, `CatalogService.java:107-110` | 400 `Product is not valid` |
| BR-CATALOG-012 | A write body must be a JSON object. `productId` is required, trimmed, at most 80 characters, and on update must equal the path | validation | `CatalogRules.java:302-314` | 400 `Product is not valid` |
| BR-CATALOG-013 | `productName` is a required non-blank string for drugs and FMCG | validation | `CatalogRules.java:213`, `CatalogRules.java:249` | 400 `Product is not valid` |
| BR-CATALOG-014 | Optional strings must be JSON strings. Blank becomes null | validation / default | `CatalogRules.java:324-337` | 400 `Product is not valid`, or the value is stored null |
| BR-CATALOG-015 | A drug requires `prescriptionRequired` as a JSON boolean | validation | `CatalogRules.java:229`, `CatalogRules.java:339-345` | 400 `Product is not valid` |
| BR-CATALOG-016 | `qtyAmount`, `mrp`, and ingredient `amount` are null or a JSON number | validation | `CatalogRules.java:347-356` | 400 `Product is not valid` |
| BR-CATALOG-017 | Child collections are arrays of at most 200 items. Missing or null means empty. String items must be non-blank | validation / default | `CatalogRules.java:15`, `CatalogRules.java:358-394` | 400 `Product is not valid` |
| BR-CATALOG-018 | Ingredient `name`, safety `topic`, fact `label`, and question `question` are required. Interaction fields are all optional | validation | `CatalogRules.java:274-300` | 400 `Product is not valid` |
| BR-CATALOG-019 | List, categories, and all four writes require a non-disabled admin, or a non-disabled staff user with subtype sales | authorization | `CatalogService.java:171-175`, `CatalogAccess.java:10-15`, `Access.java:10-27` | 403 `This action is not allowed.` The security chain does not do this check |
| BR-CATALOG-020 | Search and both product reads do not call `CatalogAccess` | authorization | `CatalogService.java:32-38`, `CatalogService.java:66-85`, `IdentityConfiguration.java:102-108` | Anonymous success when the database is up |
| BR-CATALOG-021 | Creating a product id that already exists in that table is a conflict | constraint | `JdbcCatalogStore.java:318-320`, `CatalogService.java:97-98` | 409 `Product already exists` |
| BR-CATALOG-022 | Updating an id that is not in that table is not found | state transition | `JdbcCatalogStore.java:326-328`, `CatalogService.java:118-119` | 404 `Product was not found` |
| BR-CATALOG-023 | A single-product read that hits neither table is not found and includes empty `drug` and `fmcg` arrays | state transition | `CatalogService.java:77-82` | 404 with those extra properties |
| BR-CATALOG-024 | The same id may exist in both tables. Reads return both. This module does not call that ambiguous | constraint | `JdbcCatalogStore.java:292-303` | Both arrays are filled. Stock and prep treat that as ambiguous (`StoreMedicineCatalog.java:57-58`, `PrepService.java:161-163`) |
| BR-CATALOG-025 | A data-access failure on a catalog HTTP call becomes 503 | default | `CatalogService.java:163-179` | 503 `Medicine catalog is unavailable`. The original exception is not logged here |
| BR-CATALOG-026 | Search matches exact `product_id`, contains on name, display name, and marketer, and a prefix of a known form or type. FMCG also contains on `marketing_company`. Each side is limited, then deduped and sorted by name | calculation | `JdbcCatalogStore.java:959-986`, `JdbcCatalogStore.java:1543-1548` | Fewer rows when a branch times out. Not an error |
| BR-CATALOG-027 | A search statement that times out contributes no rows | default | `JdbcCatalogStore.java:44-51`, `JdbcCatalogStore.java:1347-1371` | Empty contribution from that branch |
| BR-CATALOG-028 | A contains-search of fewer than 3 characters does not fall back to the trigram index when the walk times out | default | `JdbcCatalogStore.java:1045-1054` | That arm returns nothing |
| BR-CATALOG-029 | Unfiltered drug and FMCG totals are cached in memory for 5 minutes. A write clears that side | default | `JdbcCatalogStore.java:43`, `JdbcCatalogStore.java:1191-1246` | Callers can see a stale total until the TTL or the next write in this process |
| BR-CATALOG-030 | `prescription=yes` means `prescription_required = true`. `no` means false. FMCG has no such column and is excluded by BR-CATALOG-010 | calculation | `JdbcCatalogStore.java:1420-1424` | Drugs filtered. FMCG page empty |
| BR-CATALOG-031 | `displayName=missing` means the column is null. `present` means it is not null | calculation | `JdbcCatalogStore.java:1459-1464` | Rows filtered |
| BR-CATALOG-032 | `form` is a contains match on `product_form`. `marketer` contains on drug `marketer_name`. On FMCG it contains on `marketer_name` or `marketing_company` | calculation | `JdbcCatalogStore.java:1425-1454` | Rows filtered |
| BR-CATALOG-033 | `medicineType` contains on drug `medicine_type`. `fmcgType` contains on FMCG `type` | calculation | `JdbcCatalogStore.java:1425-1450` | The other catalog is dropped by BR-CATALOG-010 |
| BR-CATALOG-034 | A write inserts or updates the parent and replaces every child table for that id in one transaction, then reads the row back | state transition | `JdbcCatalogStore.java:309-381` | Runtime failure rolls back that transaction. No `updated_at` or actor column is written |
| BR-CATALOG-035 | Child `position` starts at 1 and follows request order | default | `JdbcCatalogStore.java:618-697`, `JdbcCatalogStore.java:787-796` | Later reads use `ORDER BY position` |
| BR-CATALOG-036 | Flyway runs on startup when `medmate.catalog.migrate` is not false, from `classpath:db/catalog`, baseline 0 | default | `CatalogConfiguration.java:36-46` | A failed migration stops bean creation. `pg_trgm` is not created here (`V1__medicine_catalog.sql:3`) |
| BR-CATALOG-037 | The catalog pool defaults to 12 connections. Reads share a fixed pool of 2 daemon threads named `catalog-read` | default | `CatalogConfiguration.java:28`, `JdbcCatalogStore.java:136-142` | Extra read tasks wait for one of the two threads |
| BR-CATALOG-038 | Statement timeouts are 1000 ms for an ordered id or label arm, 400 ms for a product-name walk, 120 ms for a marketer or company walk, 300 ms for a trigram lookup, and 1000 ms for loading form and type vocabulary | default | `JdbcCatalogStore.java:43-50`, `JdbcCatalogStore.java:966-985`, `JdbcCatalogStore.java:1316-1317` | Timeout becomes no rows for that arm |
| BR-CATALOG-039 | `available` treats an empty id list as an empty page, matches category case-insensitively, and forces FMCG `rxRequired` to false | default | `JdbcCatalogStore.java:187-189`, `JdbcCatalogStore.java:96-112` | Empty page, or FMCG cards with `rxRequired` false |
| BR-CATALOG-040 | The primary category for an id is the lowest position, with a drug label preferred over an FMCG label | calculation | `JdbcCatalogStore.java:228-235` | One label per id |
| BR-CATALOG-041 | Category lists collapse spellings that differ only by case to `MIN(segment)` | calculation | `JdbcCatalogStore.java:248-256`, `JdbcCatalogStore.java:265-272` | One label per lower-case value |
| BR-CATALOG-042 | Catalog HTTP routes are `permitAll`. A bearer token that fails `JwtFilter` is still 401, including on public reads | authorization | `IdentityConfiguration.java:97-113`, `JwtFilter.java:38-53` | 401 `Session was not accepted`, or the controller runs |

The same length rule for search text is enforced in `CatalogRules` and, separately, in `StockService` with a different error sentence (BR-CATALOG-001). Prescriptions and medicine requests call `CatalogRules.search` directly, so they share the catalog sentence. The staff gate is only in `CatalogService`. Direct store callers do not repeat it. That matches the split between public lookups and staff edits. Confidence: High.

## 6. Data Used and Produced

### Reads

Catalog SQL reads only the medicine database.

| Table | Fields used | When |
| --- | --- | --- |
| `drugs` | Identity, names, marketer, type, form, MRP, prescription flag, package, quantity on summaries. Full text columns on detail | Search, list, find, available |
| `otc_fmcg` | Same idea, plus `marketing_company` and `type`. No prescription column | Search, list, find, available |
| `drug_categories`, `otc_fmcg_categories` | `segment`, `position` | Detail, categories, available filter, primary category |
| `drug_ingredients` | `name`, `strength`, `amount`, `unit` | Detail, and composition on available cards |
| `drug_safety`, `drug_facts`, `drug_uses`, `drug_side_effects`, `drug_questions`, `drug_interactions` | The columns in V1 | Drug detail |
| `drug_images`, `otc_fmcg_images` | `url`, `position` | Detail, and the first image on an available card |
| `otc_fmcg_highlights`, `otc_fmcg_ingredients`, `otc_fmcg_benefits`, `otc_fmcg_safety` | The text column and `position` | FMCG detail |

Form and type vocabulary is `SELECT` of distinct lower-cased `product_form`, `medicine_type`, and FMCG `type` (`JdbcCatalogStore.java:1267-1271`). Environment keys are in section 3. No file, HTTP API, or remote cache is read.

### Writes

Create inserts the parent and children when the id is new. Update overwrites parent columns except `product_id`, deletes every child row for that id, and inserts the new children. There is no delete of a product. Conditions are the HTTP staff writes, or a direct store call. No other module was found calling create or update.

### Models

`drugs.product_id` and `otc_fmcg.product_id` are text primary keys. Drug `product_name` and `prescription_required` are not null. FMCG `product_name` is nullable. `mrp` is `numeric(12, 2)`. `qty_amount` is `numeric` (`V1__medicine_catalog.sql:6-27`, `V1__medicine_catalog.sql:102-120`). Child tables reference the parent with no `ON DELETE` action. Their primary key is `(product_id, position)`.

`display_name` was added in V2 and stays null on existing rows (`V2__display_name.sql:1-4`). `drug_categories` was added in V4, matching FMCG categories (`V4__drug_categories.sql:1-8`).

Indexes:

| Index | Source |
| --- | --- |
| GIN trigram on drug name, marketer, medicine type, product form | `V1__medicine_catalog.sql:97-100` |
| GIN trigram on FMCG name, marketer, marketing company, type, product form | `V1__medicine_catalog.sql:164-168` |
| GIN trigram on both `display_name` columns | `V2__display_name.sql:6-7` |
| Btree `(product_name, product_id)` and the display-name, marketer, and marketing-company equivalents. Form and type indexes use `text_pattern_ops` on `lower(...)` | `V3__catalog_search_indexes.sql:5-21`. `CREATE INDEX CONCURRENTLY`, Flyway `executeInTransaction=false` |

`drug_categories` has only its primary key. `pg_trgm` is assumed to exist already (`V1__medicine_catalog.sql:3`). `CatalogDatabase` creates that extension outside Flyway (`CatalogDatabase.java:49`).

### Transactions and consistency

Writes use a `TransactionTemplate` on a `DataSourceTransactionManager` for the catalog pool (`JdbcCatalogStore.java:136-138`). No isolation or transaction timeout is set in this module. A `CatalogMissing` or `DuplicateKeyException` thrown inside the template is a runtime exception, so that unit of work rolls back. Create then maps the duplicate key to `CatalogConflict`.

Each timed search arm is its own transaction so `set_config(..., true)` stays local (`JdbcCatalogStore.java:1102-1104`, `JdbcCatalogStore.java:1129-1139`). There is no `SELECT FOR UPDATE`. Two updates of the same id last-write-win. The 5-minute count cache is per process (`JdbcCatalogStore.java:122-128`, `JdbcCatalogStore.java:1191-1216`).

### Events

None published or consumed. Not found in code.

### Sensitive data

No customer phone, account id, or credential is stored in these tables. The tables hold medicine text (how to use, side effects, interactions), marketer name and address, image URLs, MRP, and `source_file`. None of that is encrypted or redacted by this module. Public `GET /api/products/{productId}` returns the full drug or FMCG detail, including `marketerAddress` and `sourceFile`.

Catalog database credentials are environment values in production and committed local values in `application-local.yml:27-30`. This document does not copy them.

### Lineage

HTTP JSON or an in-process id list → `CatalogRules` for HTTP bodies and filters → `JdbcCatalogStore` SQL against `medicine_data` → `CatalogDocuments` records → HTTP JSON, or the caller's own view. Writes reverse that: JSON → draft → insert or replace → read-back → HTTP 201 or 200.

## 7. Logging, Monitoring and Error Handling

This module does not create a logger, write a log line, emit a metric, or start a span. Not found in code.

The app filter puts `requestId` in MDC (`RequestIdFilter.java:19-31`). The default log pattern prints it (`application.yml:25-27`). Production console logs use ECS (`application-prod.yml:1-4`). Catalog code adds no fields of its own.

| Level | Message / event | Location | Context fields logged | Trigger |
| --- | --- | --- | --- | --- |
| none in this module | Catalog 400, 403, 404, 409, and 503 are `ApiProblem` | `CatalogService.java:181-189` | The handler does not log `ApiProblem` | Those statuses |
| error | `Unhandled error` plus the request id and the stack | `ApiExceptionHandler.java:39-40` | request id, exception | An exception that is not `ApiProblem`, `IllegalArgumentException`, or `ErrorResponse` |
| none | Statement timeout swallowed | `JdbcCatalogStore.java:1347-1356` | nothing | Search arm exceeds its timeout |

Audit logging of who created or changed a product: absent. The principal is checked and then discarded. Tables have no actor or timestamp columns (`JdbcCatalogStore.java:526-539`).

`CatalogService.read` and the write methods catch `DataAccessException` and throw 503 without logging the cause (`CatalogService.java:99-101`, `CatalogService.java:163-168`). Timeouts are not errors.

`StoreMedicineCatalog` and `PrepService` also catch `DataAccessException` (`StoreMedicineCatalog.java:43-45`, `PrepService.java:144-148`). Cart, care, customer catalog, shelf, app sections, prescriptions, and medicine requests do not. Those failures reach `ApiExceptionHandler` as 500 `Unexpected error` unless the caller has another handler. Confidence: High for the missing catch; the caller methods were read at the call sites listed in section 2.

No sensitive-data log line was found in this module, because it does not log. Severity of a future stack trace: a `DataAccessException` message can include SQL. Today those exceptions are discarded on the HTTP catalog path, not printed.

## 8. Security Considerations

Authentication on `local`, `prod`, and `identity-it` is the identity filter chain, not `OpenSecurityConfig`. Catalog paths are `permitAll`. Staff actions are authorized only inside `CatalogService.require`. Pharmacy owners, pharmacy staff, support, finance, compliance, and pharmacist subtypes fail that check (`Access.java:20-26`, `CatalogControllerTest.java:133-148`). Admin passes (`Access.java:14-16`).

A missing token on a write is 403 from the service, not 401, because the route is permitted. A bad token is 401 from `JwtFilter` even for public search.

Input that becomes SQL is bound as parameters. LIKE metacharacters are escaped (BR-CATALOG-003). Table and column names concatenated in `insertTexts`, `deleteChildren`, `texts`, and `labels` are literals in this class, not request fields (`JdbcCatalogStore.java:787-804`, `JdbcCatalogStore.java:912-915`). Statement-timeout milliseconds are constants interpolated into `set_config` (`JdbcCatalogStore.java:1131-1132`). They are not request input.

`available` splits ids on U+001F. That is an injection of an extra id only if a caller passes an id containing that character. HTTP id lists do not use that method.

Secrets: the pool password is `medmate.catalog.password`. Production reads it from the environment. The local YAML contains a password. No secret is written to a catalog response by this module.

Access-control gaps are recorded in section 10: public full product bodies, writes allowed at the filter, and no audit.

## 9. Testing and Quality

| Test | What it covers | Evidence |
| --- | --- | --- |
| `CatalogRulesTest` | Search bounds and LIKE escaping, id limits, drug and FMCG child order, missing child field, mismatched update id, blank display name, list defaults, prescription hiding FMCG, a drug filter plus an FMCG type hiding both, bad kind, long query, long form, page 0 | `CatalogRulesTest.java:12-146` |
| `CatalogControllerTest` | Anonymous search and short query, display name on a summary, list allowed for admin and forbidden for anonymous and support, bad kind, missing product 404 body, duplicate create 409, sales update 404, pharmacy and support cannot write | `CatalogControllerTest.java:45-152` |
| `CatalogIT` in the app module, profile `identity-it`, real catalog database | Flyway objects, anonymous search, anonymous create 403, drug create 201, search, id page with `missing`, duplicate 409, ingredient replacement, single-product 404, display name null until update, list paging, conflicting filters, display-name search, kind 400, name order, form and type prefix, marketer and marketing-company search, FMCG create | `CatalogIT.java:68-280` |
| `AvailableCatalogIT` | Customer catalog uses `available`, including category case and composition. Admin `GET /api/v1/catalog/categories` returns `Pain`, `Skin` | `AvailableCatalogIT.java:140-168` |

The slice builds `MockMvc` without the security chain (`CatalogControllerTest.java:40-43`), so it does not prove `permitAll` or the 401 path. `CatalogIT` does prove anonymous search and anonymous 403 on create.

Untested in the tests that were read: `canonicalCategory` failure and success through HTTP (there is no HTTP route for it), `primaryCategories` directly, a sales token against the real filter chain, FMCG update, a catalog 503, a statement timeout, the 5-minute count cache, and a product id that exists in both tables. `CatalogControllerTest` mocks `CatalogConflict` and `CatalogMissing`; it does not hit SQL.

Code smells: `JdbcCatalogStore` is 1,738 lines, with parallel drug and FMCG methods (`drugBranch` / `fmcgBranch`, `drugWhere` / `fmcgWhere`). `CatalogAccess.write` is also the gate for reads. The single-product 404 is built by hand; other errors use `ApiProblem`. No TODO, FIXME, or HACK. No dead store method was found; `available`, `primaryCategories`, and `canonicalCategory` exist for other modules and have no catalog HTTP route.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-CATALOG-001 | data integrity | Text search drops a timed-out arm and still returns 200. List totals for a text query use a separate count with no statement timeout, so `total` can be larger than the rows the arms returned | `JdbcCatalogStore.java:44-51`, `JdbcCatalogStore.java:160-181`, `JdbcCatalogStore.java:1347-1356`, `JdbcCatalogStore.java:1406-1417` | High | Search and the staff text list can omit products with no error. Callers such as prescription review use the same `search` | Surface a partial result, or fail the request when an arm times out, and use one query for page and total |
| GAP-CATALOG-002 | logging | Catalog 503 and swallowed timeouts are not logged. `ApiExceptionHandler` does not log `ApiProblem` | `CatalogService.java:163-179`, `ApiExceptionHandler.java:17-22`, `JdbcCatalogStore.java:1347-1356` | High | A down catalog or a slow query is invisible in logs | Log the data-access exception and each swallowed timeout with the request id, without logging the SQL bind values |
| GAP-CATALOG-003 | security | `GET /api/products/{productId}` is public and returns the full write body, including marketer address and `sourceFile`. The staff list that shows summaries requires admin or sales | `CatalogService.java:75-85`, `CatalogService.java:171-175`, `IdentityConfiguration.java:102-108` | Med | Internal source file names and marketer addresses are readable without an account | Return a public view from the public route, or require a role for the full detail |
| GAP-CATALOG-004 | data integrity | Creates and updates do not record the actor or a timestamp | `JdbcCatalogStore.java:526-539`, `CatalogService.java:87-96` | Med | No audit of catalog edits | Store the principal id and time if the business needs a history |
| GAP-CATALOG-005 | security | `/api/v1/catalog/**` is `permitAll`. Authorization is only the service check | `IdentityConfiguration.java:107-108`, `CatalogService.java:171-175` | Med | A new handler that skips `require` would be public | Require an authenticated admin or sales role on the write and staff-read matchers |
| GAP-CATALOG-006 | resilience | Trigram indexes need `pg_trgm`, which Flyway does not create. A database without the extension fails migration | `V1__medicine_catalog.sql:3`, `V1__medicine_catalog.sql:97`, `CatalogDatabase.java:49` | Med | A new catalog database does not start until someone creates the extension | Create the extension in an early migration, or document it as an environment prerequisite next to the prod env vars |
| GAP-CATALOG-007 | contract mismatch | One `productId` may exist as both a drug and an FMCG product. This API returns both. Stock and prep treat that as ambiguous | `JdbcCatalogStore.java:292-303`, `StoreMedicineCatalog.java:57-58`, `PrepService.java:161-163` | Med | Purchases and prep exports reject an id the public product route accepts | Reject the second insert, or define which row wins |
| GAP-CATALOG-008 | contract mismatch | Single-product 404 adds `drug` and `fmcg` arrays. Update 404 is a normal problem with neither array | `CatalogService.java:77-82`, `CatalogService.java:118-119` | Med | Clients cannot use one not-found parser | Use one problem shape |
| GAP-CATALOG-009 | resilience | No rate limit on public search, which runs several timed queries per request | `CatalogController.java:32-36`, `JdbcCatalogStore.java:136-142` | Med | Unauthenticated search can occupy the two read threads and the catalog pool | Limit public search if that is a concern |
| GAP-CATALOG-010 | error-handling | Only the catalog HTTP service, prep, and `StoreMedicineCatalog` turn `DataAccessException` into a controlled error. Cart, care, customer, prescriptions, and medicine requests do not | `CatalogService.java:163-168`, `CartService.java:625`, `CustomerCatalogService.java:68-69`, `PrescriptionService.java:185`, `CareService.java:420` | Med | The same database outage is 503 on catalog routes and 500 `Unexpected error` on those callers | Catch catalog data-access failures at the store boundary once |
| GAP-CATALOG-011 | resilience | Statement timeouts wrap text-search arms and vocabulary loads only. `findMany`, `available`, category queries, non-text pages, and filtered counts have none | `JdbcCatalogStore.java:1129-1140`, `JdbcCatalogStore.java:1316-1317`, `JdbcCatalogStore.java:185-218` | Med | A heavy id list or category scan can hold a connection until the database or pool times out | Put a timeout on those statements if the catalog is large |
| GAP-CATALOG-012 | naming drift | `CatalogAccess.write` also gates list and categories | `CatalogAccess.java:10-15`, `CatalogService.java:52`, `CatalogService.java:62` | Low | A reader can think those GETs are unrestricted | Name the check for the staff catalog, not for writes |
| GAP-CATALOG-013 | data integrity | FMCG `product_name` is nullable in SQL and required by the API. V1 says rows may be loaded outside the application | `V1__medicine_catalog.sql:1-3`, `V1__medicine_catalog.sql:104`, `CatalogRules.java:249` | Low | Imported rows can have a null name. Search sorts those last | Align the column with the API, or accept null names in the API |
| GAP-CATALOG-014 | validation | `GET /api/products/{productId}` does not apply the 80-character id rule used by writes and id lists | `CatalogService.java:75-76`, `CatalogRules.java:170-178` | Low | A very long path is sent to SQL | Reuse `pathId` |
| GAP-CATALOG-015 | missing functionality | No delete or retire operation | `CatalogStore.java:21-29` | Low | A bad product stays until it is overwritten in place | Add a retire action if the business needs one |
| GAP-CATALOG-016 | dead code | `pharmacy_server_orders` depends on this module and does not call it | `pharmacy_server_orders/pom.xml:32-36` | Low | An unused Maven edge | Drop the dependency if nothing in orders needs the types |
| GAP-CATALOG-017 | contract mismatch | The server skill says `prod` does not open a database and that Flyway is not added without an ADR. Prod YAML opens both databases, and this module runs Flyway | `SKILL.md:21`, `SKILL.md:35-36`, `application-prod.yml:6-12`, `application-prod.yml:38-41`, `CatalogConfiguration.java:36-46` | Low | Operators following the skill will misread production | Correct the skill to match `application-prod.yml` |
| GAP-CATALOG-018 | missing functionality | Bruno has no FMCG write and no `GET /api/products?ids=`. The catalog Bruno folder also holds app-section requests | `bruno/pharmacy-server/catalog/` URL lines | Low | The collection does not cover every route | Add the missing requests and move app sections out of this folder |
| GAP-CATALOG-019 | security | The local catalog password is committed in profile YAML | `application-local.yml:27-30` | Low | The value is a local default, and it is in the repo | Keep production on `MEDICINE_DATASOURCE_PASSWORD`. Do not reuse the local value there |
| GAP-CATALOG-020 | performance | `categories()` and `canonicalCategory` scan both category tables. `drug_categories` has no index beyond the primary key | `JdbcCatalogStore.java:245-276`, `V4__drug_categories.sql:3-8` | Low | Category reads get slower as labels grow | Index `lower(segment)` if those queries show up in production |
| GAP-CATALOG-021 | data integrity | `available` splits ids on U+001F. `findMany` does not | `JdbcCatalogStore.java:64`, `JdbcCatalogStore.java:87`, `JdbcCatalogStore.java:403` | Low | An id containing that character is queried as several ids | Bind ids as an array in both methods |

Inventory check: all 9 appendix rows exist. No controller route is missing from the appendix. Confidence: High.

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-CATALOG-001 | Is the public product route supposed to return marketer address and `sourceFile`, or only the fields a shopper sees? |
| OQ-CATALOG-002 | Should pharmacists create or edit catalog rows, or is admin plus sales the full editor set? |
| OQ-CATALOG-003 | May one product id exist in both `drugs` and `otc_fmcg`? Stock and prep already reject that case. |
| OQ-CATALOG-004 | V1 says rows may be loaded outside this application, and `pg_trgm` is created outside Flyway. What job loads `medicine_data`, and who creates the extension in production? |
| OQ-CATALOG-005 | When a search arm times out, should the client see an error, a partial flag, or today's silent shorter list? |
| OQ-CATALOG-006 | Is a product ever removed, or is overwrite the only lifecycle? |
| OQ-CATALOG-007 | The count cache is per process and lasts 5 minutes. How many app instances serve production, and is a stale total acceptable? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Drug | A row in `drugs` plus its child tables. API array name `drug` |
| FMCG | The non-drug catalog. API name `fmcg`. Table `otc_fmcg`. The module does not define the acronym |
| Product id | Text primary key, at most 80 characters on the HTTP write and id-list paths. Not a UUID |
| Display name | Optional label added in V2. Blank input is stored as null. Search can match it |
| MRP | Numeric column `mrp`. The module does not define the acronym. `available` returns it as `price` |
| Prescription / Rx | Drug boolean `prescription_required`. List filter `prescription`. Available field `rxRequired`. FMCG is always false there |
| Segment | A category string on `drug_categories` or `otc_fmcg_categories` |
| Medicine catalog database | The Postgres named `medicine_data` locally, configured as `medmate.catalog.url` |
| CRM database | The app's primary Postgres. This module does not query it |

### Files reviewed

Module (every main and test Java file, the POM, and every SQL migration):

- `apps/pharmacy_server/pharmacy_server_catalog/pom.xml`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogAccess.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogConflict.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogDocuments.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogMissing.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogRules.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/CatalogStore.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/config/CatalogConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/store/JdbcCatalogStore.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogController.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/java/in/medmate/pharmacy_server/catalog/web/CatalogService.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/resources/db/catalog/V1__medicine_catalog.sql`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/resources/db/catalog/V2__display_name.sql`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/resources/db/catalog/V3__catalog_search_indexes.sql`
- `apps/pharmacy_server/pharmacy_server_catalog/src/main/resources/db/catalog/V4__drug_categories.sql`
- `apps/pharmacy_server/pharmacy_server_catalog/src/test/java/in/medmate/pharmacy_server/catalog/CatalogRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_catalog/src/test/java/in/medmate/pharmacy_server/catalog/web/CatalogControllerTest.java`

Read to verify shared behavior, security, both databases, and callers:

- `apps/pharmacy_server/pom.xml` (Java 21, Spring Boot 3.5.6)
- `apps/pharmacy_server/pharmacy_server_app/pom.xml` (app depends on catalog)
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/LocalDataSourceConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/OpenSecurityConfig.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/config/RequestIdFilter.java`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-local.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-prod.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/main/resources/application-identity-it.yml`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/catalog/CatalogIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/catalog/CatalogDatabase.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/customer/AvailableCatalogIT.java` lines 140-219 and the category assertion at 167-168
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiExceptionHandler.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ApiProblem.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/error/ProblemResponses.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/PageQuery.java`
- `apps/pharmacy_server/pharmacy_server_shared/src/main/java/in/medmate/pharmacy_server/shared/web/RequestIds.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/access/Access.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/config/IdentityConfiguration.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/JwtFilter.java`
- `apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/security/PharmacyGateFilter.java`
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/StoreMedicineCatalog.java`
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/FakeMedicineCatalog.java` lines 1-20
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockController.java` lines 115-131
- `apps/pharmacy_server/pharmacy_server_stock/src/main/java/in/medmate/pharmacy_server/stock/web/StockService.java` lines 141-156, 405-418, 716-725
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/CustomerCatalogService.java` lines 56-97 and 201-207
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/PharmacyShelfService.java` lines 60-136
- `apps/pharmacy_server/pharmacy_server_customer/src/main/java/in/medmate/pharmacy_server/customer/web/AppSectionService.java` lines 229-240
- `apps/pharmacy_server/pharmacy_server_cart/src/main/java/in/medmate/pharmacy_server/cart/web/CartService.java` lines 617-694
- `apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareService.java` lines 410-425 and 558-565
- `apps/pharmacy_server/pharmacy_server_prep/src/main/java/in/medmate/pharmacy_server/prep/web/PrepService.java` lines 136-167
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionService.java` lines 177-229
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestService.java` lines 182-217
- `apps/pharmacy_server/pharmacy_server_orders/pom.xml` lines 32-36
- `docs/modules/_module-inventory.md` catalog rows and route appendix
- `.cursor/skills/medmate-server/SKILL.md` lines 21 and 35-36
- Bruno URL lines under `bruno/pharmacy-server/catalog/`

`git log -1` and `git log -5` for `apps/pharmacy_server/pharmacy_server_catalog`.
