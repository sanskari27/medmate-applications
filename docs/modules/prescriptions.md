# Module: Prescriptions

Evidence date: 2026-12-08. This file covers one Maven module, `pharmacy_server_prescriptions`, and both Java packages inside it.

Confidence on a conclusion is High when the cited lines say it, Medium when it is inferred from how those lines are used, and Low when it comes from a name or a framework default.

## 1. Overview

A customer can upload a prescription file and wait for a person to approve specific medicines, or they can ask the platform to find one named medicine and deliver it. Staff then accept or reject that request. An approved upload, or a completed medicine request, can drop the chosen products into the customer's cart.

This is one Maven artifact, `in.medmate:pharmacy_server_prescriptions`, with two packages. `in.medmate.pharmacy_server.prescriptions` is the file-upload queue. `in.medmate.pharmacy_server.requests` is the medicine-request queue. Both are compiled into this module (`apps/pharmacy_server/pom.xml:45`, `apps/pharmacy_server/pharmacy_server_prescriptions/pom.xml:13`). There is no `package-info.java` and no Spring Modulith boundary.

The process is the single `pharmacy_server_app` (Java 21, Spring Boot 3.5.6: `apps/pharmacy_server/pom.xml:9-10`, `apps/pharmacy_server/pom.xml:52`). Persistence is JDBC (`JdbcClient`), not JPA. Rules are plain types. Controllers are thin and exist only on profiles `local`, `prod`, and `identity-it`, and only when `medmate.catalog.url` is set. Files go through identity's `DocumentStore` (memory when no bucket is configured, S3 when a bucket is set). Decisions publish an in-process `PushNotice`.

The name "prescription" is also used elsewhere. Care exposes `/api/v1/customer/prescriptions` for saved care prescriptions in `customer_prescription` (`apps/pharmacy_server/pharmacy_server_care/src/main/java/in/medmate/pharmacy_server/care/web/CareController.java:97-110`, `apps/pharmacy_server/pharmacy_server_care/src/main/resources/db/migration/V37__customer_care.sql:32-38`). That is a different feature and a different table. This module's customer routes are `/api/v1/customer/prescription-uploads`. Orders has a separate admin desk at `/api/v1/admin/order-prescriptions` (section 2). Those order routes are not specified here.

Module owner or team: Not found in code. No `CODEOWNERS` file is in the repo. Git history is not an ownership record. The latest commit that touches this path is `1665821` (2026-12-05), which added push publication in the two services. Medicine-request completion with a catalog product landed in `b9f5dba` (2026-11-29) with `V42__medicine_request_product.sql`.

Maturity: unit tests cover the pure rules. Full-process tests cover the main upload and request paths. No `TODO`, `FIXME`, or `HACK` in this module. Several failure branches are untested (section 9).

## 2. Where It Is Used (Consumers and Dependencies)

Inbound callers are HTTP clients, the cart (status lookup), and the orders module (direct SQL). This module does not subscribe to events or run a schedule.

Outbound calls are identity (principal, phone, file bytes), customer (who may act, and which address they own), catalog (search and product lookup on the medicine database), stock (which product ids have a usable batch), cart (lines and the attached upload id), shared (errors and push copy), Postgres, and the document store.

Related surface, not documented here: orders admin prescription desk. `StaffOrderController` maps `GET /api/v1/admin/order-prescriptions`, `GET /api/v1/admin/order-prescriptions/{orderId}`, `GET /api/v1/admin/order-prescriptions/{orderId}/file`, and `POST /api/v1/admin/order-prescriptions/{orderId}/decision` (`apps/pharmacy_server/pharmacy_server_orders/src/main/java/in/medmate/pharmacy_server/orders/web/StaffOrderController.java:70-89`). `adminDecide` moves an order between order statuses (`StaffOrderService.java:135-139`). It does not update `prescription_upload`. The only `UPDATE prescription_upload` statements in the server are in `PrescriptionStore`.

Name collision: care's `/api/v1/customer/prescriptions` reads `customer_prescription`, not `prescription_upload`.

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Customer and staff HTTP clients | HTTP | 19 routes in the two controllers | `PrescriptionController.java:35-86`, `MedicineRequestController.java:30-75` |
| Inbound | `cart` `CartService` | Function (`CartPrescriptionReader`) | Cart reads upload id, account, and status for the signed-in customer | `PrescriptionStatusReader.java:15-28`, `CartService.java:191-201` and `425-465` |
| Inbound | `orders` `OrderStore` | SQL on `prescription_upload` | Loads id, object key, content type, and file name for an order. `customer_order.prescription_upload_id` has no foreign key in `V46` | `OrderStore.java:858-871`, `V46__customer_order.sql:7` |
| Outbound | `identity` | Function | `Current.require`, `Access`, `PhoneNumbers.normalize`, `DocumentStore` | service constructors and `IdentityConfiguration.java:74-77` |
| Outbound | `customer` | Function | `CustomerAccess.allowed`; `AddressStore.find(accountId, id)` | `MedicineRequestService.java:83-84`, `AddressStore.java:69-74` |
| Outbound | `catalog` | JDBC on the medicine datasource | Search and `findMany` | `CatalogStore.java:8-21`, `JdbcCatalogStore.java:149-156` and `280-303` |
| Outbound | `stock` | JDBC on the main datasource | Product ids with qty > 0 and a usable expiry month | `StockStore.java:78-88` |
| Outbound | `cart` | JDBC plus `CartService.get` | Create cart row, save lines, attach upload id, return the cart view | `PrescriptionService.java:132-155`, `CartStore.java:41-50` and `86-97` and `149-159` |
| Outbound | `notifications` via `shared` | In-process event | `PushNotice` after a decision commit | `PushDispatch.java:27-33` |
| Outbound | Postgres | JDBC | `prescription_upload`, `prescription_upload_line`, `medicine_request`, `customer_cart.prescription_upload_id` | `V40`, `V41`, `V42` |
| Outbound | S3 or memory | `DocumentStore` | Object key `prescriptions/{accountId}/{uploadId}` | `PrescriptionService.java:89-90`, `S3StorageClients.java:19-22` |

```mermaid
flowchart LR
  clients[HTTP clients] --> controllers[Two controllers]
  controllers --> services[PrescriptionService and MedicineRequestService]
  services --> postgres[(Postgres)]
  services --> files[DocumentStore]
  services --> catalog[CatalogStore]
  services --> stock[StockStore]
  services --> cart[CartStore and CartService]
  services --> push[PushNotice]
  cartRead[CartService] --> reader[PrescriptionStatusReader]
  reader --> postgres
  orders[OrderStore] --> postgres
  push --> notify[PushDispatch]
```

## 3. What It Contains

```text
pharmacy_server_prescriptions/
  pom.xml
  src/main/java/.../prescriptions/PrescriptionRules.java
  src/main/java/.../prescriptions/store/PrescriptionStore.java
  src/main/java/.../prescriptions/web/PrescriptionController.java
  src/main/java/.../prescriptions/web/PrescriptionService.java
  src/main/java/.../prescriptions/web/PrescriptionViews.java
  src/main/java/.../prescriptions/web/PrescriptionStatusReader.java
  src/main/java/.../requests/MedicineRequestRules.java
  src/main/java/.../requests/store/MedicineRequestStore.java
  src/main/java/.../requests/web/MedicineRequestController.java
  src/main/java/.../requests/web/MedicineRequestService.java
  src/main/java/.../requests/web/MedicineRequestViews.java
  src/main/resources/db/migration/V40__prescription_upload.sql
  src/main/resources/db/migration/V41__medicine_request.sql
  src/main/resources/db/migration/V42__medicine_request_product.sql
  src/test/java/.../prescriptions/PrescriptionRulesTest.java
  src/test/java/.../requests/MedicineRequestRulesTest.java
```

Full-process tests live in the app module, not here: `PrescriptionUploadIT.java` and `MedicineRequestIT.java`.

| Type | Responsibility | Evidence |
| --- | --- | --- |
| `PrescriptionController` | Customer upload, list, read, file, cart. Staff list, medicine search, read, file, decision | `PrescriptionController.java:24-94` |
| `PrescriptionService` | Auth, file bytes, review, cart merge, push | `PrescriptionService.java:40-368` |
| `PrescriptionRules` | Content type, file name, decision parse, qty cap, stock diff | `PrescriptionRules.java:10-159` |
| `PrescriptionStore` | JDBC for uploads and lines. `delete` has no caller | `PrescriptionStore.java:14-174` |
| `PrescriptionViews` | JSON records for list, detail, and medicine picker | `PrescriptionViews.java:11-38` |
| `PrescriptionStatusReader` | Implements `CartPrescriptionReader` for the owning account | `PrescriptionStatusReader.java:11-28` |
| `MedicineRequestController` | Customer create, list, read, cancel, cart. Staff list, search, read, decision | `MedicineRequestController.java:19-76` |
| `MedicineRequestService` | Auth, draft, cancel, complete or reject, cart merge, push | `MedicineRequestService.java:39-369` |
| `MedicineRequestRules` | Draft and decision parse, status filter, qty cap | `MedicineRequestRules.java:9-201` |
| `MedicineRequestStore` | JDBC for requests | `MedicineRequestStore.java:14-195` |
| `MedicineRequestViews` | JSON records for list, detail, and medicine picker | `MedicineRequestViews.java:11-49` |

Configuration this module reads: profile `local`, `prod`, or `identity-it`, and property `medmate.catalog.url` (`@ConditionalOnProperty` on both controllers and both services). It does not read a feature flag of its own. The clock bean is `Clock.systemUTC()` from `IdentityConfiguration.java:39-41`. Month checks use `ZoneId.of("Asia/Kolkata")` inside the services (`PrescriptionService.java:45`, `MedicineRequestService.java:44`). Multipart limits are process config, not module config: `spring.servlet.multipart.max-file-size` 6MB and `max-request-size` 40MB (`application.yml:16-18`).

Document storage: empty bucket selects `MemoryDocumentStore`; a configured bucket selects `S3DocumentStore` (`S3StorageClients.java:19-22`). Local profile sets `medmate.uploads.bucket` to an empty string (`application-local.yml:23-26`). Prod bucket, region, endpoint, and keys come from environment variables (`application-prod.yml:27-35`). Secret values are not copied here.

Scheduled jobs, listeners, and consumers owned by this module: none. No `@Scheduled`, `@EventListener`, or messaging listener in this module. Push is published here and consumed in `notifications`.

## 4. Interfaces: Requests and Responses

Nineteen handler methods. The route appendix in `docs/modules/_module-inventory.md` matches these methods. No extra route was found in either controller.

Beans are absent unless the profile is `local`, `prod`, or `identity-it` and `medmate.catalog.url` is set. On other profiles `OpenSecurityConfig` permits every request, but these controllers are not registered (`OpenSecurityConfig.java:12-19`). The behavior below is the chain that is registered on `local`, `prod`, and `identity-it` (`IdentityConfiguration.java:33-34` and `89-127`).

Auth on that chain: stateless, CSRF off. These paths are not in the `permitAll` list, so Spring Security requires an authenticated request. `JwtFilter` reads `Authorization: Bearer`. A missing bearer header does not authenticate; the chain then returns 401. A bearer that does not parse, a missing account, or a disabled account returns 401 before the controller. `PharmacyGateFilter` returns 403 for a pharmacy account that is not `APPROVED`, and these paths are not on its allow list.

`Current.require` returns the `AccountPrincipal` or throws 401 when the principal is not an `AccountPrincipal` (`Current.java:12-16`). Customer routes then require `AccountType.CUSTOMER` and not disabled. Upload staff routes and medicine-request staff routes use different role checks (section 5 and section 8).

JSON bodies are `JsonNode`. Record fields serialize as camelCase. The IT reads `status`, `rejectionReason`, `prescriptionUploadId`, `addressLine`, `productId`, and `productName` as JSON names. Timestamps in requests must parse with `Instant.parse` (ISO-8601, for example a `Z` offset). Response timestamps are `Instant` values; Spring Boot's default Java time encoding is the expected wire form (Confidence: Medium, no custom `ObjectMapper` in this module). Null record components are included under Jackson's default inclusion (Confidence: Medium).

Success and error bodies:

- Created resources: HTTP 201 and a detail object.
- Other JSON successes: HTTP 200 and the record named on that route.
- File successes: HTTP 200, `Content-Type` from the stored object, `Cache-Control: no-store`, body is the raw bytes. No `Content-Disposition`.
- `ApiProblem` from this module becomes `ProblemDetail`: `title`, `status`, `detail`, and `requestId`. `ApiExceptionHandler` also leaves Spring's default `type` of `about:blank` (`ApiExceptionHandler.java:17-22`, `ApiProblem.java:10-13`).
- Filter failures use the same fields plus `type: about:blank`, written by `ProblemResponses.write` (`ProblemResponses.java:18-29`). `requestId` is the `X-Request-Id` header when it matches `^[A-Za-z0-9._-]{1,64}$`; otherwise a new UUID (`RequestIds.java:7-18`).
- `ApiExceptionHandler` rethrows `ErrorResponse` (`ApiExceptionHandler.java:35-37`). Bad UUID path values, missing parts, unreadable JSON, unsupported media type, and oversize multipart are therefore framework problem details. This module does not set their status text or add `requestId`. The exact framework detail string is not mapped in this repo.

Common errors on every route when the secured profiles are active:

| Status | Title | Detail | When |
| --- | --- | --- | --- |
| 401 | Unauthorized | Sign in is required | No usable authentication (`IdentityConfiguration.java:116-122`, `Current.java:16`) |
| 401 | Unauthorized | Session was not accepted | Bearer rejected, account missing, or account disabled (`JwtFilter.java:51-73`) |
| 401 | Unauthorized | This pharmacy is restricted. | Staff of a restricted pharmacy (`JwtFilter.java:75-78`) |
| 403 | Forbidden | Pharmacy is not approved | Pharmacy account whose verification is not approved (`PharmacyGateFilter.java:27-33`) |
| 403 | Forbidden | This action is not allowed. | Service role check failed |
| 500 | Unexpected error | Unexpected error | Unhandled exception, including a database constraint failure (`ApiExceptionHandler.java:34-44`) |

Pagination, sorting, filtering, idempotency, rate limiting: there is no page, cursor, or `PageQuery`. Lists are `ORDER BY created_at DESC, id DESC LIMIT 100`. Staff lists accept an optional `status` query. Nothing in this module stores an idempotency key or applies a rate limit. The path prefix is `/api/v1`.

Cart responses are `CartViews.Cart`: `lines`, `stacks`, `unfulfillableItems`, `pharmacies`, `coupon`, `prescription`, `totals`, `paymentMethods`, `deliveryTypes`, `selectionSource`, `notice`, `checkoutAllowed`, `checkoutBlockers`, `paymentMethod`, `deliveryType`, `prescriptionUploadId` (`CartViews.java:87-103`). Each line includes `productId`, `name`, `image`, `qty`, `assignedPharmacyId`, `onlineMrp`, `onlinePrice`, `lineTotal`, `available`, `requiresPrescription`, `alternatives` (`CartViews.java:21-31`). Those nested values are filled by `CartService.get`. Examples below show only the fields this module's tests lock down.

### 4.1 POST `/api/v1/customer/prescription-uploads`

Auth: customer (`PrescriptionController.java:35-39`).

Request: `multipart/form-data`. Part `file` is required (`@RequestPart("file")`). No other field is read. Content type is the part's content type. File name is the original filename.

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| file | bytes | yes | Non-empty. Type `application/pdf`, `image/jpeg`, `image/png`, or `image/webp` after `;` parameters are stripped and the type is lower-cased. Length at most `6 * 1024 * 1024` bytes. Servlet `max-file-size` is 6MB | none |

Success: 201 `PrescriptionViews.Detail`.

| Field | Type | Notes |
| --- | --- | --- |
| id | UUID | New random id |
| accountId | UUID | Caller |
| customerPhone | string | Account phone from `account.phone`. May be null if the join column is null |
| fileName | string | Sanitized name |
| contentType | string | Normalized type |
| status | string | `pending` |
| rejectionReason | string or null | null |
| createdAt | timestamp | Clock instant |
| reviewedAt | timestamp or null | null |
| lines | array | empty |

Errors specific to this route, besides the common set:

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Choose a prescription file | Null or empty part, or `IOException` while reading bytes (`PrescriptionService.java:77-78` and `321-326`) |
| 400 | Prescription must be a PDF or image | Content type not in the allow list. IT covers `text/plain` |
| 400 | Prescription file is too large | Byte length greater than 6 MiB after the servlet has already accepted the part |
| framework | not mapped here | Missing part `file`, wrong multipart type, or part over the servlet 6MB limit |

The object is stored at `prescriptions/{accountId}/{id}` before the row insert. If the insert throws, the code deletes that key and rethrows (`PrescriptionService.java:89-101`).

Paging: N/A, one resource.

Example:

```http
POST /api/v1/customer/prescription-uploads
Authorization: Bearer <token>
Content-Type: multipart/form-data
```

Part `file` named `rx.pdf` with content type `application/pdf`.

```json
{
  "id": "00000000-0000-0000-0000-000000000001",
  "accountId": "00000000-0000-0000-0000-000000000002",
  "customerPhone": "+919000000000",
  "fileName": "rx.pdf",
  "contentType": "application/pdf",
  "status": "pending",
  "rejectionReason": null,
  "createdAt": "2026-12-08T12:00:00Z",
  "reviewedAt": null,
  "lines": []
}
```

### 4.2 GET `/api/v1/customer/prescription-uploads`

Auth: customer (`PrescriptionController.java:42-44`). No query or body.

Success: 200 `UploadList`. `uploads` is an array of `Summary`: `id`, `customerPhone`, `fileName`, `contentType`, `status`, `createdAt`, `reviewedAt`. Lines and the rejection reason are not in this list. At most 100 rows.

Errors: common set only. Another customer's rows are simply absent, not an error.

Paging: fixed `LIMIT 100`, newest first. No total and no next page.

Example response:

```json
{
  "uploads": [
    {
      "id": "00000000-0000-0000-0000-000000000001",
      "customerPhone": "+919000000000",
      "fileName": "rx.pdf",
      "contentType": "application/pdf",
      "status": "pending",
      "createdAt": "2026-12-08T12:00:00Z",
      "reviewedAt": null
    }
  ]
}
```

### 4.3 GET `/api/v1/customer/prescription-uploads/{id}`

Auth: customer (`PrescriptionController.java:47-49`). Path `id`: UUID, required.

Success: 200 `Detail`, same shape as 4.1. After approval, `lines` contains `{ productId, name, qty }`. After rejection, `rejectionReason` and `reviewedAt` are set.

Errors: common set, plus 404 title `Not found`, detail `Prescription was not found`, when the id is missing or belongs to another account (`PrescriptionService.java:241-246` and `354-355`). A malformed `id` is a framework 400.

Paging: N/A.

Example: `GET /api/v1/customer/prescription-uploads/00000000-0000-0000-0000-000000000001` returns the 4.1 object, with `lines` filled only after approval.

### 4.4 GET `/api/v1/customer/prescription-uploads/{id}/file`

Auth: customer, and the upload must belong to them (`PrescriptionController.java:52-54`, `PrescriptionService.java:116-118`).

Success: 200 bytes. `Content-Type` is `MediaType.parseMediaType(stored.contentType())` where `stored` is `DocumentStore.get`, not the database column (`PrescriptionController.java:89-93`, `PrescriptionService.java:249-250`). `Cache-Control: no-store`.

Errors: common set; 404 `Prescription was not found` when the row is missing, not owned, or the memory store has no object. If S3 throws instead of returning empty, the handler maps that to 500 (section 10). A null content type would throw from `parseMediaType` and is not caught here.

Paging: N/A.

Example: `GET /api/v1/customer/prescription-uploads/{id}/file` returns the uploaded bytes with `Content-Type: application/pdf`.

### 4.5 POST `/api/v1/customer/prescription-uploads/{id}/cart`

Auth: customer (`PrescriptionController.java:57-59`). Path `id` UUID. No body is declared. The IT sends no body.

Success: 200 `CartViews.Cart`. The approved lines are merged into `customer_cart_line`, and `customer_cart.prescription_upload_id` is set to this id (`PrescriptionService.java:122-155`).

Errors:

| Status | Detail | Trigger |
| --- | --- | --- |
| 404 | Prescription was not found | Missing or not owned |
| 400 | This prescription is not approved | Status is not `approved`. IT covers a rejected upload |
| 400 | This prescription has no medicines | Approved row with zero lines |
| 400 | Cart is full | Distinct product count after the merge would exceed 50 (`CartRules.MAX_LINES`) |

A second call adds the quantities again, capped at 99 per product. The IT observes qty 2 then 4.

Paging: N/A. Not idempotent.

Example response fragment after an approved line of qty 2:

```json
{
  "lines": [{ "productId": "DRUG1", "qty": 2 }],
  "prescriptionUploadId": "00000000-0000-0000-0000-000000000001"
}
```

### 4.6 GET `/api/v1/prescription-uploads`

Auth: upload reviewer (admin, pharmacist staff, or approved pharmacy owner/staff). Not a customer. Sales staff receive 403 in the IT (`PrescriptionController.java:62-65`).

Query: `status` optional string. Omitted or blank lists every status. `pending`, `approved`, or `rejected` filter. Any other value is 400 `Status is not recognised`.

Success: 200 `UploadList`, same summary shape as 4.2, across all customers, at most 100 rows. `customerPhone` is each account's phone.

Errors: common set and the status 400. No pharmacy filter is applied.

Paging: `LIMIT 100`, newest first.

Example: `GET /api/v1/prescription-uploads?status=pending`.

### 4.7 GET `/api/v1/prescription-uploads/medicines`

Auth: upload reviewer (`PrescriptionController.java:68-70`).

Query: `q` required string. Passed to `CatalogRules.search(q, "50")`. Length after trim must be 2 to 80 or the response is 400 `Query is not valid` (`CatalogRules.java:71-74`). A missing `q` is a framework error before the service.

Success: 200 `{ "medicines": [ { "productId", "name" } ] }`. Catalog search asks for up to 50 drugs and up to 50 FMCG rows (`JdbcCatalogStore.java:149-156`). This method keeps items that are in `stock.availableProductIds` for the current `Asia/Kolkata` `YYYY-MM`, drugs first, then FMCG, and stops at 20 (`PrescriptionService.java:177-193` and `286-295`). `name` prefers display name, then product name, then product id, trimmed and cut at 120 characters.

Errors: common set; 400 `Query is not valid`.

Paging: cap 20 after the stock filter. No offset.

Example: `GET /api/v1/prescription-uploads/medicines?q=example` can return `{ "medicines": [{ "productId": "DRUG1", "name": "Example tablet" }] }`. The IT shows a one-row list when only one inserted drug is stocked.

### 4.8 GET `/api/v1/prescription-uploads/{id}`

Auth: upload reviewer (`PrescriptionController.java:73-75`). Any upload id, not scoped to the caller's pharmacy.

Success: 200 `Detail`, including `accountId`, `customerPhone`, `rejectionReason`, and `lines`.

Errors: common set; 404 `Prescription was not found` when the id does not exist. Ownership is not required.

Paging: N/A.

Example: same detail object as 4.1.

### 4.9 GET `/api/v1/prescription-uploads/{id}/file`

Auth: upload reviewer (`PrescriptionController.java:78-80`). Any customer's file.

Success and storage errors match 4.4. The IT checks that a pharmacist receives the PDF bytes and `application/pdf`.

Errors: common set; 404 when the row or memory object is missing.

Paging: N/A.

### 4.10 POST `/api/v1/prescription-uploads/{id}/decision`

Auth: upload reviewer (`PrescriptionController.java:83-86`). JSON body required.

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| decision | string | yes | `approve` or `reject` after trim | none |
| reason | string | required when `reject` | Trimmed length 1 to 240 | ignored on approve |
| lines | array | required when `approve` | Length 1 to 50 | ignored on reject |
| lines[].productId | string | yes | Trimmed length 1 to 80. Duplicates rejected | none |
| lines[].qty | JSON integral number | yes | 1 to 99. `1.0` and numeric strings fail `isIntegralNumber` | none |

Other JSON fields are ignored.

Success: 200 `Detail`. Approve sets `approved`, writes one `prescription_upload_line` per line, and publishes `PushCopy.prescriptionVerified`. Reject sets `rejected`, stores the reason, and publishes `PushCopy.prescriptionRejected`. Both updates require the row to still be `pending`.

Errors:

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Decision is required | Body missing, not an object, or `decision` not text |
| 400 | Decision is not recognised | Not `approve` or `reject` |
| 400 | A rejection reason is required | Blank or longer than 240 |
| 400 | Choose at least one medicine | `lines` missing, not an array, or empty |
| 400 | A prescription can include at most 50 medicines | More than 50 lines |
| 400 | Medicine is required | Line not an object, or product id blank or longer than 80 |
| 400 | Each medicine is listed once | Duplicate product id |
| 400 | Quantity must be a whole number | Qty missing or not an integral JSON number |
| 400 | Quantity must be from 1 to 99 | Qty outside 1..99 |
| 400 | Medicine was not found in the catalogue | `findMany` reports a missing id |
| 400 | Medicine is not stocked at a pharmacy | Id absent from the current month's available batches. IT covers this |
| 404 | Prescription was not found | Unknown id |
| 409 | This prescription is already reviewed | Status is not `pending`, or the conditional update changes 0 rows |

Paging: N/A. A second decision on the same id is a conflict, not a replay.

Example approve:

```json
{ "decision": "approve", "lines": [{ "productId": "DRUG1", "qty": 2 }] }
```

Example reject:

```json
{ "decision": "reject", "reason": "The scan is unreadable" }
```

Success body is the detail, with `status` `approved` or `rejected`.

### 4.11 POST `/api/v1/customer/medicine-requests`

Auth: customer (`MedicineRequestController.java:30-33`). JSON object required.

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| name | string | yes | Trimmed length 1 to 120 | none |
| details | string | no | Absent, blank, or null becomes null. Otherwise 1 to 240 | null |
| qty | JSON integral | yes | 1 to 99 | none |
| prescription | string | yes | `required`, `not_required`, or `unsure` | none |
| prescriptionUploadId | string UUID | no | If present and non-null, must parse and belong to the caller. Upload status is not checked | null |
| timing | string | yes | `asap` or `scheduled` | none |
| neededAt | string instant | required when `scheduled` | Must parse and be strictly after the server instant. Forbidden when `timing` is `asap` and the value parses | null for asap |
| addressId | string UUID | yes | Must be an address owned by the caller | none |
| phone | string | yes | 10 digits starting 6-9, or `+91` plus that. Spaces removed. Stored as `+91` plus 10 digits | none |
| note | string | no | Blank becomes null. Otherwise 1 to 500 | null |

Success: 201 `MedicineRequestViews.Detail`.

| Field | Type |
| --- | --- |
| id, accountId | UUID |
| customerPhone | account phone |
| name, details | strings, details nullable |
| qty | number |
| prescription | enum string |
| prescriptionUploadId | UUID or null |
| timing | `asap` or `scheduled` |
| neededAt | timestamp or null |
| addressId | UUID |
| addressLine | snapshot string |
| phone | contact phone in `+91` form |
| note | string or null |
| status | `pending` |
| rejectionReason, productId, productName, reviewedAt | null |
| createdAt | timestamp |

`addressLine` is `Home`, `Work`, or `Other`, then ` · `, `line1`, optional `, line2`, then `, city`, cut at 240 characters (`MedicineRequestService.java:325-340`). Pincode, landmark, and receiver are not copied.

Errors are 400 with the `Draft.problem` text:

| Detail | Trigger |
| --- | --- |
| Request is required | Body null or not an object |
| Enter the medicine name | Name blank |
| Medicine name is too long | Name longer than 120 |
| Strength or pack details are too long | Details longer than 240 |
| Quantity must be a whole number | Qty not an integral number |
| Quantity must be from 1 to 99 | Qty outside 1..99 |
| Say whether this needs a prescription | `prescription` not one of the three values |
| Prescription is not recognised | `prescriptionUploadId` present but not a UUID |
| Prescription was not found | UUID missing or owned by someone else |
| Choose when you need it | `timing` not `asap` or `scheduled` |
| Choose a delivery time | `neededAt` present but not parseable |
| A delivery time is only for a scheduled request | `asap` with a parsed `neededAt` |
| Choose a later delivery time | `scheduled` with null or a time that is not after now |
| Choose a delivery address | `addressId` missing, not a UUID, or not owned |
| Enter an Indian mobile number | Phone does not normalize |
| Note is too long | Note longer than 500 |

A malformed JSON body is a framework error. There is no 201 when validation fails.

Paging: N/A.

Example:

```json
{
  "name": "Example tablet",
  "details": "50 mcg",
  "qty": 1,
  "prescription": "unsure",
  "timing": "asap",
  "addressId": "00000000-0000-0000-0000-000000000003",
  "phone": "9000000000",
  "note": "Travelling"
}
```

`phone` in the response is `+919000000000`. `addressLine` starts with `Home`, `Work`, or `Other`.

### 4.12 GET `/api/v1/customer/medicine-requests`

Auth: customer (`MedicineRequestController.java:36-38`). No query.

Success: 200 `{ "requests": [ Summary ] }`. Summary fields: `id`, `customerPhone`, `name`, `qty`, `prescription`, `timing`, `neededAt`, `status`, `createdAt`, `reviewedAt`. At most 100. The contact phone, address, note, and product are not in the summary.

Errors: common set only.

Paging: `LIMIT 100`, newest first.

### 4.13 GET `/api/v1/customer/medicine-requests/{id}`

Auth: customer (`MedicineRequestController.java:41-43`).

Success: 200 `Detail` as in 4.11.

Errors: common set; 404 title `Not found`, detail `Request was not found`, when missing or not owned (`MedicineRequestService.java:239-244` and `355-356`).

Paging: N/A.

### 4.14 POST `/api/v1/customer/medicine-requests/{id}/cancel`

Auth: customer and owner (`MedicineRequestController.java:46-48`). No body.

Success: 200 `Detail` with `status` `cancelled`. Reviewer and `reviewedAt` stay null. The database check allows that (`V41__medicine_request.sql:33-35`).

Errors:

| Status | Detail | Trigger |
| --- | --- | --- |
| 404 | Request was not found | Missing, or owned by someone else (checked after the lock) |
| 400 | This request is already closed | Status is not `pending` |
| 409 | This request is already closed | Update changed 0 rows after the pending check |

The IT asserts 400 when cancelling a rejected request and does not assert the detail string. The detail above is the service text (`MedicineRequestService.java:135-139`).

Paging: N/A.

### 4.15 POST `/api/v1/customer/medicine-requests/{id}/cart`

Auth: customer (`MedicineRequestController.java:51-53`). No body.

Success: 200 `CartViews.Cart`. One line is saved for `productId` at the merged quantity. This method does not set `prescription_upload_id` (`MedicineRequestService.java:144-165`).

Errors:

| Status | Detail | Trigger |
| --- | --- | --- |
| 404 | Request was not found | Missing or not owned |
| 400 | This request is not completed | Status is not `completed`, or `productId` is null. IT covers a cancelled request |
| 400 | Cart is full | Product is not already in the cart and the cart already has 50 lines |

Repeating the call adds `qty` again, capped at 99. The IT observes 2 then 4.

Paging: N/A. Not idempotent.

Example fragment: `{ "lines": [{ "productId": "DRUG1", "qty": 2 }] }`.

### 4.16 GET `/api/v1/medicine-requests`

Auth: platform admin or staff subtype `pharmacist` only (`MedicineRequestController.java:56-59`, `MedicineRequestService.java:349-352`). An approved pharmacy user is 403. Sales staff are 403 in the IT.

Query `status`: optional. Blank lists all. Allowed: `pending`, `completed`, `rejected`, `cancelled`. Anything else is 400 `Status is not recognised`.

Success: 200 `RequestList` of summaries, all customers, `LIMIT 100`.

Paging: `LIMIT 100`, newest first.

Example: `GET /api/v1/medicine-requests?status=pending`.

### 4.17 GET `/api/v1/medicine-requests/medicines`

Auth: pharmacist or admin (`MedicineRequestController.java:62-64`).

Query `q` required. Same search and 20-item stock filter as 4.7 (`MedicineRequestService.java:182-198`).

Errors: common set; 400 `Query is not valid`; framework error when `q` is missing.

Example: `GET /api/v1/medicine-requests/medicines?q=example`.

### 4.18 GET `/api/v1/medicine-requests/{id}`

Auth: pharmacist or admin (`MedicineRequestController.java:67-69`). Any customer's request.

Success: 200 `Detail`, including contact `phone`, `addressLine`, `note`, `accountId`, and `customerPhone`.

Errors: common set; 404 `Request was not found`.

Paging: N/A.

### 4.19 POST `/api/v1/medicine-requests/{id}/decision`

Auth: pharmacist or admin (`MedicineRequestController.java:72-75`).

| Field | Type | Required | Constraints | Default |
| --- | --- | --- | --- | --- |
| decision | string | yes | `complete` or `reject` | none |
| productId | string | required when `complete` | Trimmed length 1 to 80. Must exist in the catalog and be stocked | ignored on reject |
| reason | string | required when `reject` | Trimmed length 1 to 240 | ignored on complete |

`approve` is not a valid decision on this route. The rules test expects `Decision is not recognised`.

Success: 200 `Detail`. `complete` sets `completed`, `productId`, `productName`, reviewer, and `reviewedAt`, then publishes `PushCopy.medicineAvailable`. `reject` sets `rejected` and the reason, then publishes `PushCopy.medicineRejected`. `productName` uses the drug display name when the catalog row is a drug, otherwise the FMCG name, otherwise the literal `Medicine` if both lists are empty (`MedicineRequestService.java:301-310`). A successful `findMany` puts the id in one of those lists (`JdbcCatalogStore.java:292-303`), so `Medicine` is not used on the success path (Confidence: High).

Errors:

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Decision is required | Body not an object or `decision` not text |
| 400 | Decision is not recognised | Not `complete` or `reject` |
| 400 | Choose a medicine | Complete with blank or over-long product id. IT covers a missing product id |
| 400 | A rejection reason is required | Blank or longer than 240 |
| 400 | Medicine was not found in the catalogue | Catalog `missing` not empty |
| 400 | Medicine is not stocked at a pharmacy | Not in the month's available set. IT covers this |
| 400 | This request is already reviewed | Status is not `pending`, including `cancelled` |
| 404 | Request was not found | Unknown id |
| 409 | This request is already reviewed | Conditional update changed 0 rows |

```208:211:apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestService.java
        MedicineRequestStore.RequestRow row = requests.lock(id).orElseThrow(MedicineRequestService::missing);
        if (!"pending".equals(row.status())) {
            throw bad("This request is already reviewed");
        }
```

The upload queue uses 409 for the same situation (`PrescriptionService.java:204-206`). See GAP-PRESCRIPTIONS-004.

Paging: N/A.

Example complete: `{ "decision": "complete", "productId": "DRUG1" }`.

Example reject: `{ "decision": "reject", "reason": "Not available" }`.

## 5. Business Rules and Validations

Upload states: `pending`, `approved`, `rejected`. A new row is `pending`. Only `pending` can move, and only to `approved` or `rejected`. There is no customer cancel and no reopen.

Medicine-request states: `pending`, `completed`, `rejected`, `cancelled`. A new row is `pending`. The customer can cancel only `pending`. A pharmacist can complete or reject only `pending`. The other three states are terminal in this module.

```mermaid
stateDiagram-v2
  [*] --> pending: customer uploads a file
  pending --> approved: reviewer approve
  pending --> rejected: reviewer reject
```

```mermaid
stateDiagram-v2
  [*] --> pending: customer creates a request
  pending --> completed: pharmacist complete
  pending --> rejected: pharmacist reject
  pending --> cancelled: customer cancel
```

The same file rules are enforced in Java and in the SQL checks for status, content type, name length, reason length, qty, and the review columns. Decision text is enforced only in Java. The SQL `CHECK` still rejects a row that Java failed to shape. Stock and catalog membership are enforced only in Java.

| ID | Rule | Type | Where enforced | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-PRESCRIPTIONS-001 | Customer upload routes require `AccountType.CUSTOMER` and a principal that is not disabled | authorization | `PrescriptionService.java:329-332`, `CustomerAccess.java:10-12`. JwtFilter also rejects disabled accounts first | 403 `This action is not allowed.` |
| BR-PRESCRIPTIONS-002 | The file part must be non-empty. The content type, with parameters removed, must be PDF, JPEG, PNG, or WebP. The byte length must be at most 6 MiB | validation | `PrescriptionService.java:77-86`, `PrescriptionRules.java:12` and `35-48`. SQL repeats the type check (`V40__prescription_upload.sql:13-14`). Servlet max-file-size is also 6MB | 400 with the messages in 4.1 |
| BR-PRESCRIPTIONS-003 | The stored file name drops a directory prefix and ISO control characters. Blank becomes `prescription`. Longer than 120 characters keeps the last 120 | validation | `PrescriptionRules.java:51-71`. SQL requires length 1 to 120 | No error. The cleaned name is stored |
| BR-PRESCRIPTIONS-004 | Insert writes `pending`. A customer can read, download, or cart only their own row. Another account's id is treated as missing | state transition, authorization | `PrescriptionStore.java:43-44`, `PrescriptionService.java:241-246` | 404 `Prescription was not found` |
| BR-PRESCRIPTIONS-005 | Upload staff routes allow `ADMIN`, `STAFF` with subtype `PHARMACIST`, or an approved pharmacy `OWNER` or `STAFF`. The pharmacy check compares the caller's pharmacy id to itself. No permission key is required. The queue is not limited to one pharmacy | authorization | `PrescriptionService.java:335-351`, `Access.java:10-27` and `51-64` | 403. Unapproved pharmacies are already stopped by `PharmacyGateFilter` |
| BR-PRESCRIPTIONS-006 | Staff upload `status` blank means all rows. `pending`, `approved`, and `rejected` filter. Any other text is rejected | validation | `PrescriptionRules.java:74-81`, `PrescriptionService.java:160-163` | 400 `Status is not recognised` |
| BR-PRESCRIPTIONS-007 | Upload `decision` must be `approve` or `reject` | validation | `PrescriptionRules.java:109-125` | 400 `Decision is required` or `Decision is not recognised` |
| BR-PRESCRIPTIONS-008 | A rejection reason must be 1 to 240 characters after trim | validation | `PrescriptionRules.java:114-120`. SQL requires a reason iff status is `rejected` (`V40__prescription_upload.sql:16-18`) | 400 `A rejection reason is required` |
| BR-PRESCRIPTIONS-009 | Approve needs 1 to 50 lines, each with a unique product id of 1 to 80 characters and an integral qty from 1 to 99 | validation | `PrescriptionRules.java:14` and `126-158`. SQL unique `(prescription_id, product_id)` and qty 1..99 (`V40__prescription_upload.sql:36-38`) | 400 with the line messages in 4.10 |
| BR-PRESCRIPTIONS-010 | A non-pending upload cannot be decided. The update also matches `status = 'pending'` | state transition | `PrescriptionRules.java:84-88`, `PrescriptionService.java:203-211` and `230-231`, `PrescriptionStore.java:92` and `108` | 409 `This prescription is already reviewed` |
| BR-PRESCRIPTIONS-011 | Every approved product must be in the catalog and in `inventory_batch` with `qty > 0` and `expiry` blank or greater than or equal to the current `YYYY-MM` in Asia/Kolkata. Any pharmacy's batch counts | constraint | `PrescriptionService.java:220-228`, `StockStore.java:78-88` | 400 catalogue or stock message |
| BR-PRESCRIPTIONS-012 | Cart add requires `approved` and at least one line. Distinct products after the merge cannot exceed 50. Each qty becomes `min(99, current + added)`. The cart's `prescription_upload_id` is set | calculation, state transition | `PrescriptionService.java:122-155`, `PrescriptionRules.java:101-107`, `CartRules.java:14` | 400 `not approved`, `no medicines`, or `Cart is full` |
| BR-PRESCRIPTIONS-013 | Both medicine pickers require `q` of length 2 to 80, keep only stocked products, and return at most 20, drugs before FMCG | validation | `PrescriptionService.java:177-193`, `MedicineRequestService.java:182-198`, `CatalogRules.java:71-92` | 400 `Query is not valid` |
| BR-PRESCRIPTIONS-014 | A successful upload approve or reject publishes a customer push. The listener runs after commit | state transition | `PrescriptionService.java:213` and `237`, `PushCopy.java:13-24`, `PushDispatch.java:27-28` | HTTP success still stands if push queueing fails. The dispatcher logs a warning |
| BR-PRESCRIPTIONS-015 | Customer medicine-request routes require a customer principal | authorization | `MedicineRequestService.java:343-346` | 403 |
| BR-PRESCRIPTIONS-016 | Medicine-request staff routes require `ADMIN` or `STAFF` subtype `PHARMACIST`. Pharmacy members fail this check | authorization | `MedicineRequestService.java:349-352`, `Access.java:14-16` and `25` | 403. IT shows sales staff receive 403 |
| BR-PRESCRIPTIONS-017 | Create validates name, details, qty, prescription flag, timing, future `neededAt`, address id, Indian mobile, and note, with the lengths in section 4.11 | validation | `MedicineRequestRules.java:58-117`, `PhoneNumbers.java:12-23`. SQL checks match (`V41__medicine_request.sql:20-28`) | 400 with the draft message |
| BR-PRESCRIPTIONS-018 | A present `prescriptionUploadId` must be a UUID owned by the caller. The upload's status is not read | validation, authorization | `MedicineRequestRules.java:84-90`, `MedicineRequestService.java:85-91` | 400 `Prescription is not recognised` or `Prescription was not found` |
| BR-PRESCRIPTIONS-019 | The insert status is `pending`. The address row must belong to the caller. The snapshot is label, line 1, optional line 2, and city | default, constraint | `MedicineRequestService.java:83-114` and `325-340`, `AddressStore.java:69-74` | 400 `Choose a delivery address` |
| BR-PRESCRIPTIONS-020 | Cancel requires the owner and status `pending`. The update matches `pending` only | state transition | `MedicineRequestService.java:128-140`, `MedicineRequestStore.java:141-148` | 400 or 409 `This request is already closed` |
| BR-PRESCRIPTIONS-021 | A decision on a medicine request requires `pending`, otherwise 400 `This request is already reviewed`. The update is also conditional on `pending` | state transition | `MedicineRequestService.java:208-234`, `MedicineRequestStore.java:114` and `131` | 400, or 409 if the update count is not 1 |
| BR-PRESCRIPTIONS-022 | `complete` needs one catalog product id that is stocked. `reject` needs a reason of 1 to 240 characters. `approve` is rejected | validation, constraint | `MedicineRequestRules.java:120-139`, `MedicineRequestService.java:213-222`. SQL requires product columns iff `completed` (`V42__medicine_request_product.sql:4-12`) | 400 |
| BR-PRESCRIPTIONS-023 | Cart add from a request requires `completed` and a product id. A new product is refused at 50 lines. Qty caps at 99. The cart prescription id is left unchanged | calculation | `MedicineRequestService.java:144-165`, `MedicineRequestRules.java:142-147` | 400 `This request is not completed` or `Cart is full` |
| BR-PRESCRIPTIONS-024 | Staff request `status` blank means all. Allowed filters are `pending`, `completed`, `rejected`, `cancelled` | validation | `MedicineRequestRules.java:48-55`, `MedicineRequestService.java:168-173` | 400 `Status is not recognised` |
| BR-PRESCRIPTIONS-025 | Complete publishes `medicineAvailable`. Reject publishes `medicineRejected`. Both run after commit | state transition | `MedicineRequestService.java:224-230`, `PushCopy.java:27-43` | Push failure does not roll the decision back |
| BR-PRESCRIPTIONS-026 | Every list is newest first and stops at 100 rows | constraint | `PrescriptionStore.java:70` and `76-79`, `MedicineRequestStore.java:88` and `95-97` | HTTP 200 with a truncated array. No error |
| BR-PRESCRIPTIONS-027 | HTTP and service beans exist only on `local`, `prod`, and `identity-it` when `medmate.catalog.url` is set. Stores are registered for those profiles even without the property | constraint | Controller and service class annotations; store `@Profile` only | Routes are not registered otherwise |

`BR-PRESCRIPTIONS-010` and `BR-PRESCRIPTIONS-021` are the same business idea with different HTTP statuses. `BR-PRESCRIPTIONS-005` and `BR-PRESCRIPTIONS-016` are the same word "staff" with different callers. Both mismatches are GAP-PRESCRIPTIONS-004 and the security gap in section 10.

Push copy, not re-specified as routes: verified title `Prescription verified` and body `You can continue your order.`; rejected title `Prescription not verified` and the reason, or `Your prescription needs attention.` when the reason is blank; medicine available title `Medicine is available`; medicine rejected title `Medicine request update` (`PushCopy.java:13-43`). This module always passes a non-blank reason on reject.

## 6. Data Used and Produced

Reads:

| Source | Fields used | When |
| --- | --- | --- |
| `account` | `id`, `phone` joined as the customer phone | Every upload and request read |
| `prescription_upload` | All columns except the reviewer id is not returned on the wire. `object_key` is used only to load bytes | Read, review, cart, cart status reader |
| `prescription_upload_line` | `product_id`, `name`, `qty` | Detail and cart add |
| `medicine_request` | All mapped columns, including contact phone, address snapshot, note, product | Read, review, cart |
| `customer_delivery_address` | `id`, `label`, `line1`, `line2`, `city`, scoped by `account_id` | Create |
| `customer_cart`, `customer_cart_line` | Existing product ids and qty | Cart add |
| Catalog drugs and FMCG | `productId`, display name, product name | Search and decision |
| `inventory_batch` | `product_id` where `qty > 0` and expiry is blank or `>=` the month string | Search and decision |
| `DocumentStore` | content type and bytes | File GET and upload PUT |
| Clock | `Instant` | Created, reviewed, `neededAt` comparison, cart timestamps |

Writes:

| Write | When |
| --- | --- |
| Insert `prescription_upload` as `pending`, plus the object bytes | Customer upload |
| Delete the object key | Only when the insert throws |
| Update upload to `approved` or `rejected`, set reviewer and `reviewed_at` | Decision, and only from `pending` |
| Insert lines | After a successful approve, inside the same transaction |
| Insert `medicine_request` as `pending` with the address snapshot | Create. Product columns stay null |
| Update request to `cancelled` | Customer cancel from `pending` |
| Update request to `completed` with product id and name, or `rejected` with reason | Pharmacist decision from `pending` |
| Upsert cart lines and, for an upload only, set `customer_cart.prescription_upload_id` | Cart routes |

`PrescriptionStore.delete` is never called. There is no HTTP delete.

No cache and no queue table. Events published: `PushNotice` of type `prescription` or `medicine_request` (`PushCopy.java:13-43`). Events consumed by this module: none.

Transactions:

| Method | Transaction | Lock |
| --- | --- | --- |
| Upload | none. Object put, then insert, then compensating delete | none |
| Upload and request reads, file, and medicine search | none | none |
| Upload `decide` and `addToCart` | `@Transactional` | `decide` uses `FOR UPDATE OF u` |
| Request `create` | none | none |
| Request `cancel`, `decide`, `addToCart` | `@Transactional` | `cancel` and `decide` use `FOR UPDATE OF r` |

The upload decision holds that row lock while it calls catalog `findMany` and stock `availableProductIds` (`PrescriptionService.java:203-228`). The request decision does the same (`MedicineRequestService.java:208-222`). Catalog uses a second datasource (`CatalogConfiguration` builds `JdbcCatalogStore` from `catalogDataSource`), so those reads are not on the locked connection. The main-row lock still stays open until the method returns (Confidence: High on the call order).

Sensitive data: prescription file bytes, account phone, contact phone, delivery address snapshot, free-text note, and rejection reason. The object key is not in the JSON. Customer responses include the caller's own account phone. Staff upload responses include every listed customer's account phone, and staff file routes return the bytes. Request detail adds the contact phone, address line, and note. Phones are stored; they are not hashed. The SQL phone check is `^\+91[6-9][0-9]{9}$` (`V41__medicine_request.sql:27`). File responses send `Cache-Control: no-store`. This module does not encrypt a column.

Lineage:

- File: multipart bytes → content-type and name rules → `DocumentStore` and `prescription_upload` → detail JSON, or bytes on the file route → cart lines and `prescription_upload_id` after approval.
- Request: JSON draft plus address row → `medicine_request` snapshot → detail JSON → one cart line after completion. The linked upload id is stored and returned. It is not copied onto the cart by this module.
- Orders, outside this module, copies `prescription_upload_id` onto `customer_order` and later reads `object_key`, `content_type`, and `file_name`.

Indexes: `(account_id, created_at DESC, id DESC)` and `(status, created_at DESC, id DESC)` on both tables. Lines are indexed by `(prescription_id, name, product_id)`. `object_key` is unique.

Deleting the customer account cascades the upload and the request (`ON DELETE CASCADE`). Deleting an upload sets `customer_cart.prescription_upload_id` and `medicine_request.prescription_upload_id` to null. Deleting an address sets `medicine_request.address_id` to null and leaves `address_line`. Reviewer account delete is `ON DELETE SET NULL`, which conflicts with the check that a reviewed row must keep a reviewer id (GAP-PRESCRIPTIONS-018).

## 7. Logging, Monitoring and Error Handling

This module has no logger. Nothing here writes the file name, phone, note, rejection reason, or file bytes to a log line.

| Level | Message / event | Location | Context fields | Trigger |
| --- | --- | --- | --- | --- |
| warn | `Rejected request` plus the request id | `ApiExceptionHandler.java:27` | request id only | `IllegalArgumentException`. These services throw `ApiProblem`, not `IllegalArgumentException` |
| error | `Unhandled error` plus the request id, with the stack | `ApiExceptionHandler.java:40` | request id, exception | Any non-`ErrorResponse` exception that is not `ApiProblem` |
| warn | `Push was not queued type={}` | `PushDispatch.java:32` | `notice.type()`, exception | Executor rejects the push task |
| warn | `Push failed type={} id={}` | `PushSender.java:69` | push type and subject id | Send throws |

The process log pattern includes `requestId` from the MDC (`application.yml:25-26`). Prod console logging is ECS JSON (`application-prod.yml:1-4`). No metric, span, or audit event is emitted by this module. Actuator exposure for the process is `health` and `info` only (`application.yml:29-33`). File downloads and decision changes are not audited.

Error handling in this module:

- Expected failures throw `ApiProblem` (400, 403, 404, 409). The advice maps them to `ProblemDetail` and does not log them.
- Upload catches `IOException` from `getBytes` and turns it into 400 `Choose a prescription file` (`PrescriptionService.java:321-326`). The IO exception is not attached as a cause.
- Upload catches any `RuntimeException` from the insert, deletes the object, and rethrows. If `delete` throws, the insert exception is lost (`PrescriptionService.java:99-101`).
- `MedicineRequestRules.instant` catches `DateTimeParseException` and returns null, which becomes a 400 validation message (`MedicineRequestRules.java:163-170`).
- UUID parse failures are caught and become validation or not-found messages (`MedicineRequestRules.java:174-181`).
- No retries and no fallback catalog. A catalog or stock failure during decide escapes as 500 and rolls back the transactional decision.
- Push is after commit (`fallbackExecution = true` only when there is no transaction). `decide` is transactional, so a later rollback drops the event. `upload` and `create` do not publish.

Sensitive data in logs: not from this module's own statements. The rejection reason is the push body that notifications may deliver to the device. `PushSender` logs the type and subject id, not the body (Confidence: High for the cited warn line). Severity if a future log included the reason or the file: high, because both are prescription content. Today that log line is absent.

## 8. Security Considerations

Authentication is the identity JWT filter plus `Current.require`. These routes are authenticated on `local`, `prod`, and `identity-it`. They are not registered on the permit-all profile.

Authorization:

| Action | Who the code allows |
| --- | --- |
| Upload file, list own, read own, download own, add own approved upload to cart | Customer account |
| List, read, download, search, and decide any upload | `ADMIN`, staff `PHARMACIST`, or any approved pharmacy owner or staff member, with no pharmacy scope and no permission key |
| Create, list own, read own, cancel own, add own completed request to cart | Customer account |
| List, read, search, and decide any medicine request | `ADMIN` or staff `PHARMACIST` only |

A customer who asks for another customer's id gets 404, not 403, for both resources. A medicine-request link to another customer's upload gets 400 `Prescription was not found`. Address lookup is `account_id` plus address id.

Input handling: JSON is interpreted by the rules, not by Bean Validation. There are no `@Valid` annotations. SQL uses bound parameters. File names drop path separators and ISO controls; other characters, including quotes, are kept. The file route does not put the name in a header. Content type is the client part header, not a byte signature (GAP-PRESCRIPTIONS-006).

Injection: the store queries are parameterized. The dynamic list SQL only switches between a fixed `WHERE status = :status` clause and an unfiltered clause (`PrescriptionStore.java:76-83`, `MedicineRequestStore.java:94-101`). The status value is bound, and it has already been restricted to the known tokens.

Secrets: this module does not read JWT, S3, or database secrets. Those stay in the app profile. Object keys are not returned. File responses are `no-store`.

Access-control gaps are section 10. The largest is that any approved pharmacy member can download every customer's prescription and see every customer phone on the upload queue. Medicine requests do not grant that to pharmacy members. Neither path writes an access audit record.

`ADMIN` is allowed on both staff surfaces because `Access.platform` returns true for every module when the type is `ADMIN` (`Access.java:14-16`). The upload IT uses a pharmacist and an approved pharmacy user. It does not call the route as admin. The code path is still that return (Confidence: High).

## 9. Testing and Quality

| Test | What it locks | What it does not touch |
| --- | --- | --- |
| `PrescriptionRulesTest` | Content types, file-name trimming and the 120-character tail, approve and reject parsing, duplicate product, empty lines, blank reason, unstocked ids, review problem, qty cap 98+5=99, status filter | Service, HTTP, database |
| `MedicineRequestRulesTest` | Asap draft, phone normalized to `+91`, blank details become null, scheduled time in the past, complete and reject parsing, `approve` rejected, qty cap, status filter | Address ownership, upload link, HTTP |
| `PrescriptionUploadIT` | Wrong content type 400, sales staff 403, reject then customer list, pharmacist file download, stocked search, unstocked approve 400, approve, cart attach and qty 2 then 4, rejected cart 400, approved pharmacy user can list pending and approve | 409, cart full, oversize file, customer file download, admin caller, cross-account 404, push |
| `MedicineRequestIT` | Sales staff 403, create, reject, cancel of a rejected row is 400, missing product id, search, unstocked complete, complete, cart qty 2 then 4, list of two, cancel, cart of a cancelled row is 400 | Pharmacy user forbidden, 409, cart full, upload link, scheduled validation through HTTP, push |

The rules tests match the production parsers. The IT assertions that were checked match the service: stock message, cart merge, and role 403 for sales. The IT does not prove the 409 branch.

Bruno collections under `bruno/pharmacy-server/prescriptions` and `bruno/pharmacy-server/medicine-requests` call the customer and decision routes. They do not call the file routes, the staff detail routes, or `GET /api/v1/medicine-requests`. `list-my-prescriptions.bru` says approved rows include the selected medicines. The list record has no lines (GAP-PRESCRIPTIONS-012). `auth: none` in those `.bru` files is collection boilerplate; the server still requires a bearer on the secured profiles.

Untested critical paths: concurrent decision (the 409 after `FOR UPDATE`), cart-full refusal, file larger than 6 MiB, missing S3 object, customer download of their own file, pharmacy user calling a medicine-request staff route, and push publication.

Code smells: `addMedicine` and `label` are copied in both services. `PrescriptionStore.delete` is unused. Upload `decide` is one method that validates, locks, calls two other databases, writes lines, and publishes. No `TODO` or `FIXME`.

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-PRESCRIPTIONS-001 | security | Any approved pharmacy owner or staff member can list, read, download, and decide every customer's upload. The row has no pharmacy id, and `pharmacyMember` is called with the caller's own pharmacy id as both sides. No permission key is checked | `PrescriptionService.java:158-174` and `335-351`, `Access.java:51-64`, `V40__prescription_upload.sql:1-8` | High | A pharmacy account can read other customers' prescription files and account phones | Scope the queue, or limit it to platform pharmacist the way medicine requests already do |
| GAP-PRESCRIPTIONS-002 | logging | File download and decision have no audit record. The module has no logger | `PrescriptionController.java:89-93`; no logger in the module | High | There is no record of who opened a prescription image | Record reviewer, upload id, and action without the file bytes or the phone |
| GAP-PRESCRIPTIONS-003 | missing functionality | Lists stop at 100 newest rows and return no total. The staff queue is `created_at DESC`, so older `pending` rows fall off the page with no way to ask for them | `PrescriptionStore.java:70` and `76-79`, `MedicineRequestStore.java:88` and `95-97` | High | A pending upload or request older than the newest 100 never appears in the staff list | Return a cursor or refuse to hide `pending` rows |
| GAP-PRESCRIPTIONS-004 | rule inconsistency | An upload that is already decided returns 409. A medicine request that is not pending returns 400 `This request is already reviewed`, including when the customer cancelled it. Cancel of a non-pending request says `already closed` | `PrescriptionService.java:204-206`, `MedicineRequestService.java:135-136` and `208-211` | Medium | Clients cannot share one handler for "this item was already decided" | Use one status and one sentence for a terminal row |
| GAP-PRESCRIPTIONS-005 | missing functionality | Adding a completed medicine request to the cart does not attach `prescriptionUploadId`, even when the request stored one | `MedicineRequestService.java:144-165` compared with `PrescriptionService.java:154` | Medium | An Rx line can sit in the cart without the upload the customer already linked. Cart checkout then blocks on `PRESCRIPTION_REQUIRED` until some other call attaches an upload | Attach the linked upload when the cart add succeeds, if the product still needs one |
| GAP-PRESCRIPTIONS-006 | security | The stored content type is the multipart part header. Bytes are not checked. The file route serves that type back | `PrescriptionService.java:80-90`, `PrescriptionController.java:89-93` | Medium | A non-image labeled `image/jpeg` or `application/pdf` is stored and returned with that type | Sniff the bytes or store and serve a forced attachment type |
| GAP-PRESCRIPTIONS-007 | error handling | The service maps only an empty `Optional` to 404. `MemoryDocumentStore.get` returns empty. `S3DocumentStore.get` calls `getObjectAsBytes` with no catch, so a missing object throws | `PrescriptionService.java:249-250`, `MemoryDocumentStore.java:16-17`, `S3DocumentStore.java:39-43` | Medium | On prod, a lost object becomes 500 `Unexpected error` instead of 404 | Catch the missing-object failure and return the same 404 as the memory store |
| GAP-PRESCRIPTIONS-008 | resilience | The upload writes the object, then the row, with no transaction. A crash between them leaves an object and no row. If `delete` throws, the insert exception is replaced | `PrescriptionService.java:89-101` | Medium | Orphan objects, and a harder insert failure to diagnose | Write the row and the object so one failure cleans the other, and keep the insert exception if delete fails |
| GAP-PRESCRIPTIONS-009 | missing functionality | "Stocked" means any pharmacy batch for the current month. The cart add does not check stock again, and approval does not record which pharmacy holds the batch | `StockStore.java:78-88`, `PrescriptionService.java:122-155`, `MedicineRequestService.java:144-165` | Medium | A product can be approved from stock the customer's cart cannot buy, and it can sell out before cart add | Tie the check to the fulfilling pharmacy and recheck on cart add |
| GAP-PRESCRIPTIONS-010 | data integrity | Orders reads `prescription_upload` itself and stores the id on `customer_order` with no foreign key in `V46`. This module does not mediate that read | `OrderStore.java:858-871`, `V46__customer_order.sql:7` | Medium | A schema change here can break order file loading, and an order can keep an id after the upload row is gone | Read through a prescriptions type, and reference the upload row |
| GAP-PRESCRIPTIONS-011 | performance | `decide` locks the row, then calls catalog and stock, then updates | `PrescriptionService.java:203-236`, `MedicineRequestService.java:208-232` | Medium | A slow catalog query holds the row lock and can turn a second decision into a wait | Resolve catalog and stock before taking the lock, then recheck under the lock |
| GAP-PRESCRIPTIONS-012 | contract mismatch | Bruno says each customer upload row includes the medicines a pharmacist selected. `Summary` has no lines. Lines are only on `Detail` | `bruno/pharmacy-server/prescriptions/list-my-prescriptions.bru:19`, `PrescriptionViews.java:12-20` and `23-34` | Medium | A client that trusts the Bruno note will look for medicines on the list and not find them | Change the Bruno sentence, or add lines to the summary if the product needs them |
| GAP-PRESCRIPTIONS-013 | dead code | `PrescriptionStore.delete` has no caller in the server | `PrescriptionStore.java:145-148` | Low | A delete path that looks supported is not reachable | Remove it, or wire a real withdraw flow |
| GAP-PRESCRIPTIONS-014 | calculation | Merged cart qty above 99 is stored as 99 with HTTP 200 | `PrescriptionRules.java:101-106`, `MedicineRequestRules.java:142-147` | Low | A second cart add silently drops units from the approved or requested quantity | Return 409 when the cap would drop units |
| GAP-PRESCRIPTIONS-015 | error handling | Framework errors are rethrown and do not receive `requestId` from `ApiExceptionHandler` | `ApiExceptionHandler.java:35-37` | Low | Oversize uploads, bad UUIDs, and bad JSON are harder to correlate than `ApiProblem` responses | Map those exceptions in the shared handler |
| GAP-PRESCRIPTIONS-016 | hardcoded | 6 MiB is both `PrescriptionRules.MAX_BYTES` and `spring.servlet.multipart.max-file-size`. The service message is unreachable while the servlet limit rejects the part first | `PrescriptionRules.java:12`, `application.yml:16-18`, `PrescriptionService.java:85-86` | Low | Raising only one of the two limits changes which error the client sees | Keep a single limit and one error body |
| GAP-PRESCRIPTIONS-017 | validation | Qty uses `isIntegralNumber` then `intValue()`. A JSON integer outside the 32-bit range is still integral and is narrowed before the 1..99 check | `PrescriptionRules.java:148-154`, `MedicineRequestRules.java:73-78` | Low | A huge integral qty could pass or fail depending on the narrowed int | Reject numbers that do not fit in an int before the range check |
| GAP-PRESCRIPTIONS-018 | data integrity | Reviewed rows must keep `reviewer_account_id` and `reviewed_at`. The reviewer foreign key is `ON DELETE SET NULL`. Those two constraints cannot both succeed if that account is deleted | `V40__prescription_upload.sql:9` and `19-21`, `V41__medicine_request.sql:17` and `33-35` | Low | Deleting a reviewer account can fail or leave a reviewed row that the check no longer allows | Keep the reviewer id, or store a reviewer snapshot that the check accepts |

## 11. Open Questions for Business or Engineering

| ID | Question | Why the code cannot answer it |
| --- | --- | --- |
| OQ-PRESCRIPTIONS-001 | Should every approved pharmacy review every upload, or only a platform pharmacist, or only a pharmacy that can dispense the lines? | The code allows all three populations for uploads and only the platform pharmacist for medicine requests, with no comment that says which population is the product rule |
| OQ-PRESCRIPTIONS-002 | When a completed medicine request is added to the cart, should the linked prescription upload be attached as well? | The upload cart route attaches the id. The request cart route does not. Both are implemented on purpose in the sense that the calls differ; the product choice is not written down |
| OQ-PRESCRIPTIONS-003 | Is capping a merged line at 99, and returning 200, the intended customer experience? | The cap is tested in the rules. Nothing says whether the dropped units should be an error |
| OQ-PRESCRIPTIONS-004 | Are this queue and the orders admin order-prescription desk meant to stay independent? | Order decide does not update `prescription_upload`. An upload can be `pending` here while an order that copied the same id is reviewed there |
| OQ-PRESCRIPTIONS-005 | Does "stocked at a pharmacy" mean any pharmacy on the platform, which is what the SQL does? | The error text matches the global query. It does not say whether the customer's eventual pharmacy must hold the batch |
| OQ-PRESCRIPTIONS-006 | May a reviewer approve an FMCG product, or a drug the catalog does not mark as prescription-required? | The picker adds both drugs and FMCG. This module never reads `prescription_required` |
| OQ-PRESCRIPTIONS-007 | Should the stored address line include pincode and landmark? | The snapshot uses label, line 1, line 2, and city only. The address row has more columns |

## 12. Appendix

Glossary:

| Term | Meaning in this module |
| --- | --- |
| Prescription upload | A customer file in `prescription_upload`, plus optional approved lines. Not a care prescription |
| Care prescription | A `customer_prescription` row served by the care module at `/api/v1/customer/prescriptions` |
| Medicine request | A customer request for one named product, reviewed into a single catalog product |
| Reviewer | The account id stored on approve, reject, or complete. Not stored on customer cancel |
| Stocked | Present in `inventory_batch` this Asia/Kolkata month with qty greater than 0 and a blank or not-yet-expired `expiry` string |
| Upload reviewer | Admin, pharmacist staff, or any approved pharmacy owner or staff member |
| Request reviewer | Admin or pharmacist staff |

Files reviewed:

- `apps/pharmacy_server/pharmacy_server_prescriptions/pom.xml`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/PrescriptionRules.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/store/PrescriptionStore.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionController.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionService.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionViews.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/prescriptions/web/PrescriptionStatusReader.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/MedicineRequestRules.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/store/MedicineRequestStore.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestController.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestService.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/java/in/medmate/pharmacy_server/requests/web/MedicineRequestViews.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/resources/db/migration/V40__prescription_upload.sql`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/resources/db/migration/V41__medicine_request.sql`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/main/resources/db/migration/V42__medicine_request_product.sql`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/test/java/in/medmate/pharmacy_server/prescriptions/PrescriptionRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_prescriptions/src/test/java/in/medmate/pharmacy_server/requests/MedicineRequestRulesTest.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/prescriptions/PrescriptionUploadIT.java`
- `apps/pharmacy_server/pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/requests/MedicineRequestIT.java`
- Cited sections only of `Access.java`, `Current.java`, `CustomerAccess.java`, `PhoneNumbers.java`, `JwtFilter.java`, `PharmacyGateFilter.java`, `IdentityConfiguration.java`, `OpenSecurityConfig.java`, `ApiProblem.java`, `ApiExceptionHandler.java`, `ProblemResponses.java`, `RequestIds.java`, `DocumentStore.java`, `MemoryDocumentStore.java`, `S3DocumentStore.java`, `S3StorageClients.java`, `PushCopy.java`, `PushDispatch.java`, `PushSender.java` (warn line), `CatalogRules.java` (`search`), `CatalogStore.java`, `JdbcCatalogStore.java` (`search`, `findMany`), `StockStore.java` (`availableProductIds`), `CartRules.java`, `CartStore.java` (`ensure`, `saveLine`, `attachPrescription`), `CartService.java` (attach and prescription status), `CartViews.java`, `CartPrescriptionReader.java`, `AddressStore.java` (`find`), `CareController.java` (prescription routes), `V37__customer_care.sql` (table header), `StaffOrderController.java` (order-prescription mappings), `StaffOrderService.java` (`adminDecide`), `OrderStore.java` (`prescriptionFile`), `V46__customer_order.sql` (column), `application.yml`, `application-local.yml` (uploads and catalog keys), `application-prod.yml` (uploads keys), `application-identity-it.yml` (header), parent `pom.xml`, and the Bruno files named in section 9 and section 10.

Skipped: `target/`, the rest of `JdbcCatalogStore`, the rest of `OrderService` and `StaffOrderService`, and Bruno files beyond the docs lines cited above.
