# Module: Identity

Evidence is the Java, SQL, and YAML in this repo on 2026-12-08. Values of secrets are not copied. A claim that is not in those files is marked "Not found in code".

## 1. Overview

Pharmacy owners, platform admins, platform staff, customers, and riders are accounts in this module. A pharmacy owner signs up with a one-time code, submits a licence application, and can use the rest of the API only after compliance and then a platform admin approve it. Approved owners set a 4-digit PIN, add counter staff with named permissions, and edit the profile and invoice layout. Platform staff review applications and can ask an admin to block an owner. The same module is the process-wide login layer: every other feature reads the account attached to the request, and two filters reject a bad token, a disabled account, or a pharmacy that is not approved.

Technically it is the Maven module `pharmacy_server_identity` (`apps/pharmacy_server/pharmacy_server_identity/pom.xml:13-14`), package `in.medmate.pharmacy_server.identity`. It depends on `pharmacy_server_shared` (`pom.xml:17-20`) and also on Spring Web, JDBC, Security, Flyway, Nimbus JOSE (`spring-security-oauth2-jose`), and AWS SDK S3 2.31.50 (`pom.xml:22-50`). Persistence is JDBC (`JdbcClient`), not JPA. Controllers, stores, and the security filter chain are Spring beans only on profiles `local`, `prod`, and `identity-it` (`IdentityConfiguration.java:33-34`). Routes are unversioned and sit at the server root.

Owner: Not found in code. There is no `CODEOWNERS` file in the repo.

Maturity: the module has unit tests for the pure rules and one full-process test `IdentityFlowIT` in `pharmacy_server_app` that walks signup, review, PIN, staff, block, profile, and invoice settings. No `TODO` or `FIXME` in `pharmacy_server_identity` Java (search returned no matches). Last commit that touched this module path is `65be644` on 2026-12-06. The subject is parcel photos. The identity diff is `JwtFilter`, `AuthService`, and `JwtFilterTest` (the stale-token bypass on credential routes).

## 2. Where It Is Used (Consumers and Dependencies)

On profiles `local`, `prod`, and `identity-it`, every HTTP request passes `JwtFilter` and then `PharmacyGateFilter` (`IdentityConfiguration.java:90-127`). `JwtFilter` turns a valid access token into an `AccountAuthentication` whose principal is `AccountPrincipal` (`JwtFilter.java:55-81`, `AccountAuthentication.java:5-23`). Controllers in this module call `Current.require` to read that principal (`Current.java:12-16`). Other modules do the same with `Current` or `Access`.

Inbound routes owned here are the 30 handlers in section 4. They exist only when those three profiles are active (`@Profile` on each controller, for example `AuthController.java:12`). On every other profile, `OpenSecurityConfig` permits all requests and these controllers are not registered (`OpenSecurityConfig.java:11-20`). `LocalDataSourceConfig` opens the Postgres pool on the same three profiles (`LocalDataSourceConfig.java:12-25`). The base `application.yml` excludes JDBC auto-configuration and disables Flyway (`application.yml:8-14`), so a profile outside that set does not start this module's database.

`PharmacyGateFilter` also names routes that belong to other modules. An unapproved pharmacy may still call `/auth/**`, `/actuator/**`, leads, search, products, catalog, and inventory prep (`PharmacyGateFilter.java:36-63`). The security chain's public list is wider and includes support stream, order tracking, and Cashfree paths (`IdentityConfiguration.java:97-113`).

Outbound, this module writes Postgres tables in section 6, stores uploads in S3 or in memory, sends OTP SMS through Telinfy or records them, and sends mail through Resend or records it (`IdentityConfiguration.java:54-77`).

| Direction | Counterpart | Mechanism | Purpose | Evidence |
| --- | --- | --- | --- | --- |
| Inbound | Browser and app clients | HTTP to the controllers in section 4 | Sign-in, onboarding, staff, review, block, documents | Controller `@PostMapping` / `@GetMapping` / `@PatchMapping` |
| Inbound | Every request on `local`, `prod`, `identity-it` | `JwtFilter` then `PharmacyGateFilter` | Authenticate the bearer token and hold an unapproved pharmacy | `IdentityConfiguration.java:125-126` |
| Inbound | Feature modules | `Current.require`, `Access.pharmacy`, `Access.platform`, `AccountPrincipal` | Authorize a pharmacy or platform action with the catalog in `PharmacyPermissions` | `Access.java:10-69`, `PharmacyPermissions.java:6-63` |
| Inbound | `pharmacy_server_billing` | `InvoiceNumbers.prefix` | Read `pharmacy.invoice_prefix` when numbering a bill | `JdbcInvoiceNumbers.java:19-26`, `BillService` constructor uses `InvoiceNumbers` |
| Inbound | `pharmacy_server_doctors`, `departments`, `wards` | `PharmacyStore.findById` / names | Read pharmacy identity fields while doing their own work | imports of `PharmacyStore` in those services |
| Inbound | `pharmacy_server_support` sockets and `pharmacy_server_orders` tracking | `AccessTokens`, `AccountDirectory` | Resolve the account on a token outside MVC | `SupportSocketHandler` takes `AccessTokens` and `AccountDirectory`; `OrderTrackHandler` calls `AccessTokens.expiresAt` |
| Inbound | `pharmacy_server_doctors`, `prescriptions`, `customer` | `DocumentStore` | Store and link files with the same S3 or memory bean | `IdentityConfiguration.java:74-77` |
| Outbound | Postgres `medmate_server` | `JdbcClient` on `IdentityStore`, `PharmacyStore`, `BlockStore`, `JdbcInvoiceNumbers` | Accounts, pharmacies, OTP, sessions, blocks | store classes under `identity/store` |
| Outbound | S3, or heap if `medmate.uploads.bucket` is blank | `S3DocumentStore` or `MemoryDocumentStore` | Licence, logo, banner, signature bytes | `S3StorageClients.java:19-23` |
| Outbound | Telinfy `https://hub.telinfy.com` | `TelinfySmsSender` when `medmate.sms.api-key` is non-blank | Deliver the OTP | `IdentityConfiguration.java:56-61`, `TelinfySmsSender.java:9-32` |
| Outbound | Resend `https://api.resend.com` | `ResendMailSender` when `medmate.mail.mode` is `resend` | Application received, approved, and rejected mail | `IdentityConfiguration.java:65-71`, `ResendMailSender.java:12-26` |
| Outbound | `pharmacy_server_shared` | `ApiProblem`, `ProblemResponses`, `PageQuery`, `RequestIds` | Error body, paging, request id | `ApiExceptionHandler.java:17-22`, `PageQuery.java:16-22` |

Maven modules that declare a dependency on `pharmacy_server_identity`: app, billing, care, cart, catalog, coupons, crm, customer, dashboard, departments, distributors, doctors, employees, expenses, leads, notifications, offers, orders, oversight, prep, prescriptions, reports, riders, stock, support, wards. `pharmacy_server_shared` does not.

```mermaid
flowchart LR
  client[Client] --> jwt[JwtFilter]
  jwt --> gate[PharmacyGateFilter]
  gate --> http[Identity controllers]
  http --> svc[Auth, application, staff, review, owners, invoice, documents]
  svc --> db[(Postgres)]
  svc --> docs[S3 or memory]
  svc --> sms[Telinfy or recording SMS]
  svc --> mail[Resend or recording mail]
  other[Other feature modules] --> jwt
  other --> access[Access and AccountPrincipal]
  access --> db
```

## 3. What It Contains

There is no `@Scheduled` method, no `@EventListener`, and no message listener in this module (search returned no matches). `Clock` is `Clock.systemUTC()` (`IdentityConfiguration.java:39-41`). Password hashing for PINs is `BCryptPasswordEncoder` (`IdentityConfiguration.java:44-46`).

### Key types

| Class | Role |
| --- | --- |
| `AuthController` / `AuthService` | OTP, PIN, refresh, sign-out, admin bootstrap |
| `SessionIssuer` | Inserts a refresh-token hash and returns the access token plus the account view |
| `PharmacyApplicationController` / `PharmacyApplicationService` | Submit and read the application, update the approved profile |
| `ReviewController` / `ReviewService` | Compliance queue and the two decision steps |
| `StaffController` / `StaffService` | Platform staff and pharmacy counter staff |
| `OwnerDirectoryController` / `OwnerDirectoryService` | Owner list and block workflow |
| `InvoiceSettingsController` / `InvoiceSettingsService` | Invoice layout; a new signature sends the pharmacy back to compliance |
| `DocumentController` / `DocumentService` | Download one stored slot |
| `JwtFilter` / `PharmacyGateFilter` | Request authentication and the unapproved-pharmacy hold |
| `IdentityStore` / `PharmacyStore` / `BlockStore` | SQL |
| `PharmacyRules` / `Verification` / `BlockRules` / `Access` | Rules that unit tests construct without Spring |
| `OtpMachine` / `Pins` / `PhoneNumbers` / `Secrets` | OTP lifetime, PIN shape, Indian mobile numbers, hashes and random tokens |
| `AccessTokens` | HS256 JWT whose subject is the account id |

### Config and flags

Beans read `MedmateIdentityProperties` (`prefix = "medmate"`, `MedmateIdentityProperties.java:4-22`).

| Key | Who reads it | What the code does with it |
| --- | --- | --- |
| `medmate.jwt.secret` | `AccessTokens` | Rejects a secret shorter than 32 bytes. Signs and checks HS256 (`AccessTokens.java:19-22`, `27-35`) |
| `medmate.jwt.access-seconds` | `AccessTokens` and `SessionIssuer` `@Value` default 900 | Access-token lifetime and `expiresIn` (`SessionIssuer.java:30-31`) |
| `medmate.jwt.refresh-seconds` | `SessionIssuer` `@Value` default 2592000 | Refresh-row expiry, 30 days (`SessionIssuer.java:31`, `41`) |
| `medmate.admin-bootstrap-token` | `AuthService.bootstrap` | Compared with the bootstrap `Authorization` bearer (`AuthService.java:182-186`) |
| `medmate.sms.api-key` | `IdentityConfiguration.smsSender` | Non-blank selects Telinfy; blank selects `RecordingSmsSender` (`IdentityConfiguration.java:56-61`) |
| `medmate.sms.base-url` | Not found in code as a read | The property exists (`MedmateIdentityProperties.java:10`). `TelinfySmsSender` always uses `https://hub.telinfy.com/unified/developer/api/v1` (`TelinfySmsSender.java:9-15`) |
| `medmate.mail.mode` | `IdentityConfiguration.mailSender` | `resend` selects `ResendMailSender`; anything else selects `RecordingMailSender` (`IdentityConfiguration.java:66-71`) |
| `medmate.mail.from`, `medmate.mail.resend-api-key` | `ResendMailSender` | From address and bearer for `POST /emails` (`ResendMailSender.java:12-26`) |
| `medmate.uploads.bucket` | `S3StorageClients.open` | Blank bucket selects `MemoryDocumentStore` (`S3StorageClients.java:19-23`) |
| `medmate.uploads.prefix` | `uploadPrefix()` | Default `app-uploads/medmate-server` (`MedmateIdentityProperties.java:24-28`) |
| `medmate.uploads.region`, `endpoint`, `public-endpoint`, `access-key`, `secret-key`, `force-path-style` | `S3StorageClients.open` | Client and presigner. Region defaults to `us-east-1`. Path-style defaults on when an endpoint is set (`S3StorageClients.java:24-48`) |
| `spring.datasource.url`, `username`, `password` | `LocalDataSourceConfig` | Required on `local`, `prod`, `identity-it` (`LocalDataSourceConfig.java:17-21`) |
| `medmate.datasource.maximum-pool-size` | `LocalDataSourceConfig` | Default 16 (`LocalDataSourceConfig.java:22-23`) |
| `spring.servlet.multipart.max-file-size` / `max-request-size` | Spring | 6MB per file, 40MB per request (`application.yml:15-18`) |
| `spring.flyway.enabled` | Spring Boot | `false` in the base file (`application.yml:13-14`); `true` on `local`, `prod`, and `identity-it` |

Profile files (keys and lines only; values omitted):

- `application-local.yml`: `spring.datasource.password` line 7 (literal), `medmate.jwt.secret` line 13 (literal), `medmate.admin-bootstrap-token` line 16 (literal), `medmate.sms.api-key` line 18 (environment placeholder), `medmate.mail.mode` line 20 is `recording`, `medmate.mail.resend-api-key` line 22 (empty), `medmate.uploads.bucket` line 24 (empty, so memory documents). The same file also has `medmate.catalog.password` at line 30 (literal); catalog is outside this module.
- `application-prod.yml`: `spring.datasource.password` line 10, `medmate.jwt.secret` line 16, `medmate.admin-bootstrap-token` line 19, `medmate.sms.api-key` line 22, `medmate.sms.base-url` line 21, `medmate.mail.mode` line 24 is `resend`, `medmate.mail.resend-api-key` line 26, `medmate.uploads.access-key` line 33, `medmate.uploads.secret-key` line 34. Those secret keys are environment placeholders. `logging.structured.format.console` is `ecs` (lines 1-4).
- `application-identity-it.yml`: `medmate.jwt.secret` line 11 (literal test value), `medmate.admin-bootstrap-token` line 14 (literal test value), `medmate.sms.api-key` line 17 (empty, so tests use the recording sender).

Local datasource URL in that file points at `127.0.0.1:5432/medmate_server` (`application-local.yml:5`). Prod URL is `${SPRING_DATASOURCE_URL}` (`application-prod.yml:8`).

### File index

Main sources, one line each:

| File | Purpose |
| --- | --- |
| `web/AuthController.java` | OTP, PIN, refresh, sign-out, bootstrap routes |
| `web/AuthService.java` | Those rules, SMS send, account create on verify |
| `web/SessionIssuer.java` | Refresh insert and the account JSON shape |
| `web/Current.java` | Requires an `AccountPrincipal` or 401 |
| `web/PharmacyApplicationController.java` | Multipart application and profile; JSON hours and extra details |
| `web/PharmacyApplicationService.java` | Submit, profile update, document replace, verification view |
| `web/ReviewController.java` | Application queue and two decision routes |
| `web/ReviewService.java` | Compliance and admin transitions, decision mail |
| `web/StaffController.java` | Platform and pharmacy staff routes |
| `web/StaffService.java` | Admin-only platform staff; owner-only pharmacy staff |
| `web/OwnerDirectoryController.java` | Owner list and block routes |
| `web/OwnerDirectoryService.java` | Block request, decision, direct block, unblock |
| `web/InvoiceSettingsController.java` | Invoice settings multipart |
| `web/InvoiceSettingsService.java` | Permission check, save, signature re-review |
| `web/DocumentController.java` | Byte download with `Cache-Control: no-store` |
| `web/DocumentService.java` | Slot allow-list and who may read |
| `security/JwtFilter.java` | Bearer parse, disabled and restricted-staff checks |
| `security/PharmacyGateFilter.java` | Holds a pharmacy until `approved`, with an allow-list |
| `config/IdentityConfiguration.java` | Clock, encoder, SMS, mail, documents, filter chain |
| `config/MedmateIdentityProperties.java` | `medmate.*` binding |
| `store/IdentityStore.java` | `account`, OTP, refresh, PIN, subtypes, permissions |
| `store/PharmacyStore.java` | Pharmacy row, documents, hours, reviews, owner pages |
| `store/BlockStore.java` | `pharmacy_block_request` |
| `session/AccountDirectory.java` | Loads the principal, including owner-disabled for staff |
| `session/AccountCreator.java` | Inserts an account; owners also get an incomplete pharmacy |
| `session/AccessTokens.java` | Issue and parse the JWT |
| `access/Access.java` | Platform subtype modules and pharmacy permission keys |
| `access/PharmacyPermissions.java` | The only accepted permission key list |
| `access/AccountPrincipal.java` | The authenticated account |
| `access/AccountAuthentication.java` | Spring `Authentication` with no authorities |
| `access/AccountType.java` | `admin`, `pharmacy`, `customer`, `rider`, `staff` |
| `access/PharmacyRole.java` | `owner` or `staff`, derived from rows, not stored |
| `access/VerificationStatus.java` | Five application statuses |
| `access/Verification.java` | Legal status transitions |
| `access/StaffSubtype.java` | `finance`, `support`, `sales`, `compliance`, `pharmacist` |
| `access/PlatformAccounts.java` | One admin or one staff row for a phone |
| `access/BlockRules.java` | Who may see owners, request, decide, and the block state |
| `pharmacy/PharmacyRules.java` | Field, file, hours, and invoice validation |
| `pharmacy/InvoiceNumbers.java` | Prefix lookup port |
| `pharmacy/JdbcInvoiceNumbers.java` | `SELECT invoice_prefix` |
| `otp/OtpMachine.java` | 10-minute TTL, 5 attempts |
| `otp/OtpPurpose.java` | `login`, `signup`, `pin_reset` |
| `pin/Pins.java` | Four digits |
| `phone/PhoneNumbers.java` | Indian mobile to E.164 |
| `crypto/Secrets.java` | SHA-256, 6-digit OTP, 32-byte token, constant-time compare |
| `documents/DocumentStore.java` | put, get, delete, url |
| `documents/S3DocumentStore.java` | S3 plus a 15-minute presigned GET |
| `documents/MemoryDocumentStore.java` | In-process bytes; url is the download route |
| `documents/S3StorageClients.java` | Chooses memory or S3 |
| `sms/SmsSender.java` | SMS port |
| `sms/TelinfySmsSender.java` | Telinfy templates |
| `sms/RecordingSmsSender.java` | Keeps the code in memory for local and tests |
| `mail/MailSender.java` | Mail port |
| `mail/ResendMailSender.java` | Resend HTTP |
| `mail/RecordingMailSender.java` | Keeps the message and logs recipient and subject |
| `db/migration/V1__identity.sql` | Core tables |
| `db/migration/V2__pharmacy_type.sql` | `pharmacy.pharmacy_type` |
| `db/migration/V3__pharmacy_block_request.sql` | Block requests and one-open index |
| `db/migration/V4__platform_phone_unique.sql` | One platform account per phone |
| `db/migration/V6__pharmacy_extra_details.sql` | `extra_details` JSON text |
| `db/migration/V8__pharmacy_invoice_settings.sql` | Invoice columns and defaults |
| `db/migration/V30__pharmacy_location_pin.sql` | Latitude, longitude, checks |
| `db/migration/V36__pharmacy_opening_hours.sql` | `pharmacy_hours` |
| `pom.xml` | Module dependencies |

Flyway versions are shared across modules. Identity does not own V5, V7, V9, and the other numbers; those scripts live in other modules' `db/migration` folders and run in the same Flyway history when Flyway is enabled.

Tests are listed in section 9. App-module files read only for the profile split: `OpenSecurityConfig.java`, `LocalDataSourceConfig.java`, `RequestIdFilter.java`, `application.yml`, `application-local.yml`, `application-prod.yml`, `application-identity-it.yml`.

## 4. Interfaces: Requests and Responses

Controllers return Jackson records. Failures thrown as `ApiProblem` become `ProblemDetail`: `title`, `status`, `detail` (the exception message), and a `requestId` property (`ApiExceptionHandler.java:17-22`). Filter failures written by `ProblemResponses` use `type` `about:blank`, `title`, `status`, `detail`, and `requestId`, with content type `application/problem+json` (`ProblemResponses.java:17-28`). The request id comes from header `X-Request-Id` or is generated (`RequestIds.java:8-9`, `RequestIdFilter.java:24-27`).

`ApiExceptionHandler` rethrows `ErrorResponse` (`ApiExceptionHandler.java:35-37`). A missing or malformed JSON body, and a non-multipart call to a multipart route, are therefore Spring MVC errors, not strings from this module. `spring.mvc.problemdetails.enabled` is true (`application.yml:21-23`). This module does not set those status texts.

There is no idempotency key, no API version prefix, and no rate limit in this module (search for rate limit and idempotency returned no matches). Paging, where it exists, is `page` and `size` query strings through `PageQuery`: default page 1, default size 25, maximum 100. Blank, non-numeric, page < 1, or size outside 1..100 returns 400 title `Bad request` detail `Page is not valid` (`PageQuery.java:7-22`, `55-56`). Sort and extra filters are fixed in SQL; clients cannot choose a sort.

Shared filter results, in addition to the service errors below:

| Status | Title | Detail | When |
| --- | --- | --- | --- |
| 401 | Unauthorized | Sign in is required | No bearer on a route that is not `permitAll`, via the entry point (`IdentityConfiguration.java:116-122`). Also `Current.require` when the principal is missing (`Current.java:13-16`) |
| 401 | Unauthorized | Session was not accepted | Bearer does not parse, account is gone, or the account is disabled and the route is not the disabled-owner refresh exception (`JwtFilter.java:44-73`) |
| 401 | Unauthorized | This pharmacy is restricted. | Pharmacy staff whose owner account is disabled (`JwtFilter.java:75-78`) |
| 403 | Forbidden | Pharmacy is not approved | Pharmacy account, status other than `approved`, path not on the gate allow-list (`PharmacyGateFilter.java:27-33`) |
| 403 | Forbidden | This action is not allowed | Access-denied handler on the chain (`IdentityConfiguration.java:123-124`). The chain's rules are only permit-all or authenticated, so this text is not what the identity services throw |

`permitAll` includes `/auth/**` (`IdentityConfiguration.java:97-113`). `JwtFilter` still rejects a bad bearer on every `/auth/**` route except credential exchange and bootstrap. Credential exchange, where a bad bearer is ignored so the body credential can be checked, is POST `/auth/refresh`, `/auth/sign-out`, `/auth/otp/send`, `/auth/otp/verify`, and `/auth/pin` (`JwtFilter.java:45-50`, `88-94`). POST `/auth/admin-bootstrap` skips the filter entirely (`JwtFilter.java:34-37`). POST `/auth/pin/set` is not in that list: a bad bearer is 401 `Session was not accepted` before the body is read.

Account JSON (`SessionIssuer.AccountResponse`, `SessionIssuer.java:50-91`): `id` (UUID), `accountType` (wire), `phone`, `displayName`, `pharmacyId`, `pharmacyRole` (`owner`, `staff`, or null), `verificationStatus`, `rejection` (`{stage, comment}` only when status is `rejected` and a comment is stored, else null), `subtypes`, `permissions`, `pinSetupRequired` (pharmacy owner, approved, PIN not set), `disabled`, `pharmacyType`.

Session JSON (`SessionIssuer.java:46`): `accessToken`, `refreshToken`, `expiresIn` (seconds), `account`.

### POST /auth/otp/send

Auth: anonymous. Body `OtpRequest`: `phone` string, `accountType` string, `purpose` string (`AuthController.java:21-23`, `67`). All three are required by the service even though Jackson does not mark them.

`phone`: trimmed, spaces removed; national `^[6-9][0-9]{9}$` becomes `+91` plus those digits; or already `+91` and the same (`PhoneNumbers.java:12-23`). Anything else is 400 `Enter an Indian mobile number`.

`accountType`: `admin`, `pharmacy`, `customer`, `rider`, `staff`, or the special value `platform` (case-insensitive). Other values 400 `Account type is required` (`AuthService.java:374-379`, `275-277`). `platform` means the single admin or staff row for that phone (`PlatformAccounts.java:12-24`).

`purpose`: `login`, `signup`, or `pin_reset`. Hyphens become underscores (`OtpPurpose.java:14-23`). Missing or unknown is 400 `Purpose is required`.

Success 200 `{"mode":"otp"}` or `{"mode":"pin"}`. `pin` means an approved pharmacy owner or staff member already has a PIN, so no SMS is sent (`AuthService.java:221-222`, `304-317`). `otp` is also returned when the code is deliberately not sent (unknown pharmacy, admin, or staff login, and unknown `platform` login) so the response does not reveal whether the account exists (`AuthService.java:227-228`, `336-351`).

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Enter an Indian mobile number | Phone fails normalization |
| 400 | Account type is required | Type missing or not an enum, and not `platform` |
| 400 | Purpose is required | Purpose missing or unknown |
| 400 | Signup is only for a pharmacy owner | `signup` with a non-pharmacy type, including `platform` |
| 400 | PIN reset is only for a pharmacy owner | `pin_reset` with a non-pharmacy type, including `platform` |
| 400 | PIN reset is not available | Pharmacy `pin_reset` when the account is missing, disabled, not the owner, not approved, or has no PIN (`AuthService.java:320-327`) |
| 409 | A pharmacy account already exists for this phone | `signup` and a pharmacy row already exists |
| 503 | OTP could not be sent | SMS throws. Title `OTP unavailable`. The challenge row is deleted first (`AuthService.java:233-238`) |

Example: `{"phone":"9800000001","accountType":"pharmacy","purpose":"signup"}` → `{"mode":"otp"}`.

### POST /auth/otp/verify

Auth: anonymous. Body: `phone`, `accountType`, `purpose`, `code` (`AuthController.java:26-28`, `69`). Phone, type, and purpose use the same rules as send. `platform` plus `signup` or `pin_reset` is 400 with the same signup or PIN-reset text. `platform` with no single admin or staff row is 401 `Code was not accepted` (`AuthService.java:243-256`).

Success 200 is a session. Signup of a new pharmacy phone creates the account and an `incomplete` pharmacy (`AccountCreator.java:24-29`, `AuthService.java:281-286`). Login of a missing customer or rider creates that account (`AuthService.java:294-299`). Login of a missing admin, staff, or pharmacy account is 401 `Code was not accepted`.

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Same phone, type, and purpose texts as send | Invalid input, including signup or PIN-reset type rules |
| 401 | Code was not accepted | Blank code, no challenge, hash mismatch, no account where one is required |
| 401 | Request a new code | Five or more attempts already recorded (`OtpMachine.java:10-30`) |
| 401 | Code has expired | Now is not before `expires_at` (10 minutes from issue, `OtpMachine.java:11`, `32-33`) |
| 401 | This pharmacy is restricted. | Staff of a pharmacy whose owner is disabled (`AuthService.java:104-105`) |
| 409 | A pharmacy account already exists for this phone | Signup raced with an existing row (`AuthService.java:282-288`) |

A mismatch increments `attempts` and then returns 401 (`AuthService.java:96-98`). The check runs before the increment, and the row is not locked. Success deletes the challenge (`AuthService.java:100`). A disabled account is 401 `Code was not accepted`, except a disabled pharmacy owner, who still receives a session (`AuthService.java:107-111`, `BlockRules.java:56-58`). `pin_reset` for anyone other than an approved, enabled owner who already has a PIN is 401 `Code was not accepted` at verify time (`AuthService.java:112-114`). Verify issues a normal session. It does not clear `pin_credential`.

Example: `{"phone":"+919800000001","accountType":"customer","purpose":"login","code":"000000"}` with a matching live challenge → session JSON.

### POST /auth/pin

Auth: anonymous. Body: `phone`, `accountType`, `pin` (`AuthController.java:31-33`, `71`).

Success 200 is a session. The PIN must match `^[0-9]{4}$` (`Pins.java:7-8`). Only `accountType` `pharmacy` can succeed. The account must be an approved owner or staff member with a stored PIN (`AuthService.java:304-317`). A disabled owner may still get a session. Staff of a restricted pharmacy are rejected before the hash check.

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Enter an Indian mobile number | Bad phone |
| 400 | Account type is required | Type missing or unknown, and the value is not `platform` |
| 400 | PIN must be 4 digits | PIN shape fails. This is checked before the platform and pharmacy-type rejections (`AuthService.java:119-124`) |
| 401 | PIN was not accepted | `platform`, a non-pharmacy type, no account, not approved, no PIN, not owner or staff, disabled staff, or bcrypt mismatch (`AuthService.java:118-140`) |
| 401 | This pharmacy is restricted. | Staff whose owner is disabled (`AuthService.java:131-132`) |

There is no PIN attempt counter in `IdentityStore` or `AuthService`.

Example: `{"phone":"9800000001","accountType":"pharmacy","pin":"0000"}` → session, or 401 `PIN was not accepted`.

### POST /auth/pin/set

Auth: valid access token. A missing token reaches `Current.require` and is 401 `Sign in is required`. Body: `pin` string (`AuthController.java:36-39`, `73`).

Success 200 is `AccountResponse` (not a new session). The PIN is bcrypt-encoded and upserted (`AuthService.java:154`, `IdentityStore.java:179-188`).

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | PIN must be 4 digits | Shape fails |
| 401 | Sign in is required | No principal |
| 401 | Session was not accepted | Bad or expired bearer (filter) |
| 403 | PIN can be set after the pharmacy is approved | Not a pharmacy owner, or not approved, or disabled (`AuthService.java:148-152`) |

Example: `{"pin":"0000"}` with an approved owner's bearer → account JSON with `pinSetupRequired` false.

### POST /auth/refresh

Auth: anonymous; the credential is the refresh token. Body: `refreshToken` string (`AuthController.java:42-44`, `75`). The method is `@Transactional` (`AuthService.java:158`). It loads the SHA-256 of the token, revokes that row, and issues a new pair (`AuthService.java:160-174`, `IdentityStore.java:173-176`).

Success 200 is a session. The new access token is built from the account as it is now, including permissions and disabled flag.

| Status | Detail | Trigger |
| --- | --- | --- |
| 401 | Session was not accepted | Blank token, unknown hash, revoked, expiry not strictly in the future, or account missing (`AuthService.java:354-364`, `163-173`) |
| 401 | This pharmacy is restricted. | Staff of a restricted pharmacy (`AuthService.java:166-167`) |

A disabled pharmacy owner is allowed to refresh (`AuthService.java:169-172`). A disabled staff member, customer, rider, admin, or platform staff member is 401 `Session was not accepted`. Revoke does not check that the row was still unrevoked (`IdentityStore.java:173-176`), so two concurrent calls can both observe `revoked = false` and both insert a new session. Confidence: High.

Example: `{"refreshToken":"<64 hex chars>"}` → a new session. The previous refresh token then fails.

### POST /auth/sign-out

Auth: anonymous. Body: `refreshToken`. Success 204 with an empty body (`AuthController.java:47-50`). The same acceptance rules as refresh apply, then the hash is revoked (`AuthService.java:177-179`). A second call with the same token is 401 `Session was not accepted` because the row is revoked. The access token is not stored and is not revoked here.

### POST /auth/admin-bootstrap

Auth: header `Authorization: Bearer <token>`, compared in constant time to `medmate.admin-bootstrap-token` (`AuthController.java:53-65`, `AuthService.java:182-186`, `Secrets.java:34-38`). A missing header, a non-Bearer header, a blank configured token, or a mismatch is 401 `Sign in is required`. The JWT filter does not run (`JwtFilter.java:34-37`).

Body: `phone`. Success 200 `{"accountId":"<uuid>","created":true}` when a new admin row is inserted, or `created` false when that phone is already an admin (`AuthService.java:189-205`). The insert sets `account_type` `admin` and `display_name` null (`AccountCreator.java:32-36`).

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Enter an Indian mobile number | Bad phone |
| 401 | Sign in is required | Bootstrap token mismatch or unset |
| 409 | A staff account already exists for this phone | A staff row already uses the phone, or the unique platform-phone index rejects the insert (`AuthService.java:194-206`, `V4__platform_phone_unique.sql:1-2`) |

Example: bearer bootstrap token and `{"phone":"9800000002"}` → `{"accountId":"<uuid>","created":true}`.

### POST /pharmacy/application

Auth: pharmacy owner bearer. Consumes `multipart/form-data` (`PharmacyApplicationController.java:29-30`). Success 200 is `VerificationResponse`: `pharmacyId`, `status`, `rejection`, `pinSetupRequired` (`PharmacyApplicationService.java:227-237`). Status after a legal submit is `pending_compliance`.

Every form field is optional at the HTTP layer (`required = false`). The service then requires a complete application. Files are `@RequestPart` parts: `logo`, `gstCertificate`, `panCard`, `drugLicence`, `fssaiLicence`, `tradeLicence`, `pharmacistCertificate`, `signature`. An empty part is treated as absent (`PharmacyApplicationController.java:235-239`). `businessTypes` may be repeated or comma-separated (`PharmacyApplicationController.java:217-232`). `openingHours` is a JSON string.

| Field | Required | Constraint |
| --- | --- | --- |
| `name` | yes | Trimmed, length 1..160 (`PharmacyRules.java:371-372`) |
| `tagline` | no | Trimmed length ≤ 160, else `Tagline is too long`. Blank stored as null |
| `email` | yes | Trimmed length ≤ 160 and `^[^@\s]+@[^@\s]+\.[^@\s]+$`. Stored lower-case (`PharmacyRules.java:386-389`, `PharmacyStore.java:322`) |
| `address` | yes | Trimmed 1..300 |
| `city` | yes | Trimmed 1..80 |
| `state` | yes | One of `PharmacyRules.REGIONS` (states and union territories listed at `PharmacyRules.java:43-79`) |
| `pincode` | yes | `^[1-9][0-9]{5}$` |
| `latitude`, `longitude` | both | Finite, latitude −90..90, longitude −180..180. Either missing → `Pin your pharmacy on the map` (`PharmacyRules.java:628-632`) |
| `businessTypes` | no | Each value must be one of Retail Pharmacy, Wholesale / Distribution, Hospital Pharmacy, Online Pharmacy, Ayurvedic / Generic, Surgicals & Equipment (`PharmacyRules.java:21-27`, `407-412`). Unknown → `Business type is not recognised`. Empty is allowed and stored as `[]` |
| `industry` | yes | Pharmacy & Healthcare, Retail, Wholesale, Hospital / Clinic, Diagnostics (`PharmacyRules.java:38-39`) |
| `registrationType` | yes | Proprietorship, Partnership, Private Limited Company, LLP, HUF, Public Limited Company, Not Registered (`PharmacyRules.java:29-36`) |
| `pharmacyType` | yes | `pharmacy` or `hospital` (`PharmacyRules.java:41`) |
| `gstin` | yes | `^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$` after trim and upper-case (`PharmacyRules.java:414-419`) |
| `gstCertificate` | yes unless slot `gst` is already stored | JPEG, PNG, WebP, or PDF, ≤ 5 MiB (`PharmacyRules.java:18`, `81`, `599-609`) |
| `pan` | yes | `^[A-Z]{5}[0-9]{4}[A-Z]$` after upper-case |
| `panCard` | yes unless slot `pan` is stored | Same document types and 5 MiB |
| `drugLicenceNo`, `fssaiNo`, `tradeLicenceNo` | yes | Trimmed 1..40 (`PharmacyRules.java:592-596`) |
| matching licence files | yes unless that slot is stored | Slots `drug-licence`, `fssai`, `trade-licence` |
| `pharmacistName` | yes | Trimmed 1..160 |
| `pharmacistCertificate` | yes unless slot stored | Document types, 5 MiB |
| `invoicePrefix` | yes | `^[A-Za-z0-9-]{1,16}$` |
| `signature` | yes unless slot `signature` is stored | Image only (JPEG, PNG, WebP), ≤ 2 MiB (`PharmacyRules.java:19`, `81-82`) |
| `terms` | no | Trimmed length ≤ 4000, else `Terms are too long`. Blank stored as null |
| `acceptOnlineOrders`, `selfOrderKiosk`, `eInvoicing`, `looseSelling`, `enableTds`, `enableTcs` | no | Null or false is stored as false (`PharmacyStore.java:338-345`) |
| `lowStockAlerts` | must not be false | `false` → `Low-stock alerts stay on` (`PharmacyRules.java:468-469`). The column is always written TRUE (`PharmacyStore.java:315`) |
| `phone` | no | If present, must normalize to the account phone, else `Phone number cannot be changed` (`PharmacyRules.java:365-369`) |
| `logo` | no | Image, ≤ 2 MiB, unless you rely on a stored logo |
| `openingHours` | no | If present, a JSON array of 7 days. See BR-IDENTITY-026 |

Content type `image/jpg` is stored as `image/jpeg` (`PharmacyRules.java:613-621`). The client content type is trusted; the bytes are not sniffed.

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | The `PharmacyRules.invalid` string | Any failed check above. Title `Bad request` |
| 400 | Opening hours messages | Bad `openingHours` JSON or window (`PharmacyApplicationController.java:209-214`) |
| 401 | Sign in is required | No principal |
| 403 | Only the pharmacy owner can submit | Not a pharmacy owner (`PharmacyApplicationService.java:60-62`) |
| 403 | Pharmacy is not approved | Not this route. This path is on the gate allow-list for GET and POST (`PharmacyGateFilter.java:57-58`) |
| 404 | Pharmacy was not found | Owner has no pharmacy row |
| 409 | The application is already under review | Status is not `incomplete` or `rejected` (`Verification.java:25-29`, `PharmacyApplicationService.java:66-68`) |

Example: multipart with `name=Care`, `email=owner@example.com`, `state=Karnataka`, `pincode=560001`, `latitude=12.97`, `longitude=77.59`, the licence fields, and small PNG parts → `{"pharmacyId":"<uuid>","status":"pending_compliance","rejection":null,"pinSetupRequired":false}`.

### POST /pharmacy/profile

Auth: pharmacy owner bearer. Multipart. Success 200 is the same verification object. Allowed while the pharmacy is not approved, because the gate allow-list includes POST `/pharmacy/profile` (`PharmacyGateFilter.java:60-61`). The service then requires status `approved` (`PharmacyApplicationService.java:94-97`).

Fields match the application except: there is no `pharmacyType`, `invoicePrefix`, `acceptOnlineOrders`, `selfOrderKiosk`, `looseSelling`, `lowStockAlerts`, or `signature` writer. The controller accepts `signature` and `terms` and the service drops them: `asApplication` passes null for the signature and for terms (`PharmacyRules.java:512-514`), `saveProfile` does not update `terms` (`PharmacyStore.java:354-378`), and `replaceProfileDocuments` does not put slot `signature` (`PharmacyApplicationService.java:175-184`). `IdentityFlowIT` asserts a profile save that sends new terms and a new signature leaves both unchanged (`IdentityFlowIT.java:1090-1104`). Confidence: High.

Extra fields on this route: `extraDetails` (JSON array), `openingHours` (JSON), `banner` (image, optional, 2 MiB), `removeLogo` and `removeBanner` (default false).

`extraDetails` items: label required, ≤ 80; value required, ≤ 200; at most 20 (`PharmacyRules.java:550-570`). Bad JSON → `Extra details are not valid.` (`PharmacyRules.java:192-207`). An omitted `extraDetails` becomes an empty list and the column is overwritten with `[]` (`PharmacyRules.java:192-194`, `PharmacyStore.java:377`). An omitted `openingHours` leaves stored hours in place (`PharmacyStore.java:763-765`). Omitting `businessTypes` stores `[]`. Omitting `enableTds` or `enableTcs` stores false. This is a full replacement of the columns in `saveProfile`, plus document slots that were uploaded or explicitly removed.

A licence-number change or a new GST, PAN, drug, FSSAI, trade, or pharmacist file sets status back to `pending_compliance` and sends the "application received" mail (`PharmacyRules.java:277-292`, `PharmacyApplicationService.java:115-136`). Logo, banner, address, and extra details do not, by themselves, do that. `pharmacyType` is not updated. If the stored type is missing, validation substitutes `pharmacy` and does not write it back (`PharmacyRules.java:478-481`).

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Profile and opening-hours messages | Same application checks, plus banner and extra-detail checks |
| 401 | Sign in is required | No principal |
| 403 | Only the pharmacy owner can update the profile | Not an owner |
| 404 | Pharmacy was not found | No pharmacy id or row |
| 409 | Profile can only be changed while the pharmacy is approved | Status is not `approved` |

Example: the same multipart as a full application, plus `extraDetails=[]`, while status is `approved` and licence numbers are unchanged → `{"status":"approved",...}`.

### GET /pharmacy/application

Auth: pharmacy owner. On the gate allow-list for GET (`PharmacyGateFilter.java:57-58`). Success 200 is `ApplicationDetail` (`ReviewService.java:198-234`): pharmacy id, status, rejection, phone, name, tagline, email, address, city, state, pincode, latitude, longitude, businessTypes, industry, registrationType, pharmacyType, gstin, pan, drugLicenceNo, fssaiNo, tradeLicenceNo, enableTds, enableTcs, pharmacistName, invoicePrefix, terms, acceptOnlineOrders, selfOrderKiosk, eInvoicing, looseSelling, lowStockAlerts, submittedAt, extraDetails, openingHours, documents (`slot`, `contentType`, `url`).

| Status | Detail | Trigger |
| --- | --- | --- |
| 401 | Sign in is required | No principal |
| 403 | Only the pharmacy owner can read the application | Not an owner (`PharmacyApplicationService.java:141-142`) |
| 404 | Pharmacy was not found | No id or row |

Document `url` is a 15-minute presigned S3 URL, or `/pharmacies/{id}/documents/{slot}` when the memory store is in use (`S3DocumentStore.java:15`, `52-58`, `MemoryDocumentStore.java:25-31`).

### GET /pharmacy/verification

Auth: any pharmacy account with a pharmacy id, including staff (`PharmacyApplicationService.java:153-156`). On the gate allow-list (`PharmacyGateFilter.java:54-55`), so an unapproved pharmacy can read it. Success 200 is `VerificationResponse`.

| Status | Detail | Trigger |
| --- | --- | --- |
| 401 | Sign in is required | No principal |
| 401 | Session was not accepted | Disabled owner. The filter rejects the access token even though login just issued it (`JwtFilter.java:65-73`). `IdentityFlowIT` asserts this (`IdentityFlowIT.java:829-835`) |
| 403 | Verification is for a pharmacy account | Not a pharmacy account, or pharmacy id is null |

### GET /pharmacy/invoice-settings

Auth: approved pharmacy, and `Access.pharmacy` for key `invoice-settings:read` (`InvoiceSettingsService.java:26-27`, `53-55`, `163-174`). Owners pass every key. Staff need the key in `pharmacy_permission`. Success 200 is `InvoiceView`: template, accent, title, prefix, signatory, bankLine, showBank, terms, showLogo, showStamp, logo, signature, and `pharmacy` header (name, joined address, phone, email, gstin, drugLicenceNo, pharmacistName) (`InvoiceSettingsService.java:207-229`). Null bank line and terms are returned as empty strings (`InvoiceSettingsService.java:109-111`). There is no `status` field on the GET body (`IdentityFlowIT.java:1080`).

| Status | Detail | Trigger |
| --- | --- | --- |
| 401 | Sign in is required | No principal |
| 403 | Pharmacy is not approved | Gate, once status is not `approved`. After a signature re-review the GET is 403 (`IdentityFlowIT.java:1139-1145` asserts 403; the gate text is `Pharmacy is not approved`) |
| 403 | Invoice settings cannot be read | Approved, but the staff member lacks the key, or the caller is not a pharmacy member (`InvoiceSettingsService.java:163-173`) |
| 404 | Pharmacy was not found | No pharmacy id, or no invoice row |

Example response shape: `{"template":"classic","accent":"#1B3D29","title":"TAX INVOICE","prefix":"CARE","signatory":"Authorised signatory","bankLine":"","showBank":false,"terms":"","showLogo":true,"showStamp":false,"logo":null,"signature":null,"pharmacy":{...}}`. Defaults come from `V8__pharmacy_invoice_settings.sql:1-9`.

### POST /pharmacy/invoice-settings

Auth: key `invoice-settings:update`, same approved-pharmacy check. Multipart. Success 200 is `InvoiceSaved`: the view fields without `pharmacy`, plus `status`, `rejection`, and `pinSetupRequired` (`InvoiceSettingsService.java:231-246`).

| Field | Required | Constraint |
| --- | --- | --- |
| `template` | yes | `classic`, `modern`, `minimal`, `thermal` (`PharmacyRules.java:295`, `312-313`) |
| `accent` | yes | `^#[0-9A-Fa-f]{6}$` |
| `title` | yes | Trimmed 1..80 |
| `prefix` | yes | `^[A-Za-z0-9-]{1,16}$`. Written to `invoice_prefix`, the same column as the application (`PharmacyStore.java:484`) |
| `signatory` | yes | Trimmed 1..80 |
| `bankLine` | no | Trimmed ≤ 160. Null stored as empty string (`PharmacyStore.java:500`) |
| `showBank`, `showLogo`, `showStamp` | yes | Null → the matching "is required" message (`PharmacyRules.java:336-343`) |
| `terms` | no | ≤ 4000. Written to `pharmacy.terms`, the same column as the application (`PharmacyStore.java:489`) |
| `logo` | no | Image ≤ 2 MiB |
| `signature` | required if none is stored | Image ≤ 2 MiB. A new file sets status to `pending_compliance` (`PharmacyRules.java:355-356`, `InvoiceSettingsService.java:70-76`) |

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Invoice template is not recognised, Accent colour is not valid, Document title is required or too long, Invoice prefix is required, Signatory label is required or too long, Bank details are too long, Show logo is required, Show stamp is required, Print bank details is required, Terms are too long, Logo must be an image, Logo is too large, Signature is required, Signature must be an image, Signature is too large | `PharmacyRules.invoiceInvalid` |
| 401 | Sign in is required | No principal |
| 403 | Pharmacy is not approved | Gate, when status is not approved |
| 403 | Invoice settings cannot be updated | Missing permission |
| 404 | Pharmacy was not found | No settings row |

Example: the required text fields with `template=classic`, `accent=#1B3D29`, `showLogo=true`, `showStamp=false`, `showBank=false`, and no new signature → 200 and `status` `approved`.

### GET /pharmacies/{pharmacyId}/documents/{slot}

Auth: bearer. Success 200 is the raw bytes, `Content-Type` from the stored type, `Cache-Control: no-store` (`DocumentController.java:23-30`). `{pharmacyId}` is a UUID. `{slot}` must be one of `logo`, `banner`, `gst`, `pan`, `drug-licence`, `fssai`, `trade-licence`, `pharmacist-certificate`, `signature` (`DocumentService.java:20-29`).

Who may read: a non-disabled platform admin, or platform staff with at least one subtype, for any pharmacy; or the pharmacy owner of that id (`DocumentService.java:54-63`, `BlockRules.java:38-46`). Pharmacy staff cannot. A disabled principal is rejected here as well as in the filter.

The gate allows this GET even when the pharmacy is not approved (`PharmacyGateFilter.java:63`).

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Document is not recognised | Slot not in the set. Also Spring 400 if `pharmacyId` is not a UUID (framework). Exact UUID message is Spring's, not this module |
| 401 | Sign in is required | No principal |
| 401 | Session was not accepted | Disabled owner (`IdentityFlowIT.java:861-866`) |
| 403 | Document is not available | Staff, wrong owner, or disabled caller who reached the service |
| 404 | Document was not found | No row, or memory store has no bytes (`DocumentService.java:46-51`) |

`S3DocumentStore.get` does not turn a missing object into an empty `Optional`. It calls `getObjectAsBytes` and returns the bytes (`S3DocumentStore.java:39-43`). A missing S3 object is an SDK exception. `ApiExceptionHandler` maps an ordinary exception to 500 title `Unexpected error` detail `Unexpected error` (`ApiExceptionHandler.java:34-43`). Confidence: High that no 404 mapping exists; Medium that every SDK exception takes that 500 path (an `ErrorResponse` would be rethrown).

Example: `GET /pharmacies/00000000-0000-0000-0000-000000000001/documents/logo` with the owner's bearer → image bytes.

### GET /staff

Auth: enabled platform admin (`StaffService.java:200-203`). Success 200 is a JSON array of `StaffResponse`, not a page. Order is `display_name`, then phone (`IdentityStore.java:71-74`). Only `account_type = staff` (`StaffService.java:97-107`).

`StaffResponse` (`StaffService.java:274-296`): `id`, `phone`, `displayName`, `accountType`, `pharmacyId`, `subtypes`, `permissions`, `disabled`, `pinSet`. The PIN value is not returned.

| Status | Detail | Trigger |
| --- | --- | --- |
| 401 | Sign in is required | No principal |
| 403 | Only an admin can manage platform staff | Not an admin, or the admin is disabled |

### POST /staff

Auth: enabled admin. Success 201 `StaffResponse`. Body `StaffRequest` (`StaffController.java:74-80`): this method reads `phone`, `displayName`, and `subtypes`. `permissions`, `disabled`, and `pin` bind and are ignored.

| Field | Required | Constraint |
| --- | --- | --- |
| `phone` | yes | Indian mobile |
| `displayName` | yes | Trimmed 1..80, else `Display name is required` (`StaffService.java:230-233`) |
| `subtypes` | yes, non-empty | Each is finance, support, sales, compliance, or pharmacist. Empty → `Choose a staff subtype`. Unknown → `Staff subtype is not recognised` (`StaffService.java:237-248`) |

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Enter an Indian mobile number, Display name is required, Choose a staff subtype, Staff subtype is not recognised | Validation |
| 401 | Sign in is required | No principal |
| 403 | Only an admin can manage platform staff | Not an admin |
| 409 | A platform admin already exists for this phone | Admin row exists (`StaffService.java:62-64`) |
| 409 | A staff account already exists for this phone | Staff row exists, or the platform-phone unique index fires (`StaffService.java:65-76`) |

Example: `{"phone":"9800000003","displayName":"Ada","subtypes":["compliance"]}` → 201 with `accountType` `staff` and `disabled` false.

### PATCH /staff/{id}

Auth: enabled admin. `{id}` UUID. Body fields that are null are left unchanged (`StaffService.java:85-93`). `displayName` when present uses the same 1..80 rule. `subtypes` when present replaces the set and cannot be empty. `disabled` when present sets `account.disabled`. `phone`, `pin`, and `permissions` are not applied.

Success 200 `StaffResponse`. 404 `Account was not found` when the id is missing or is not `staff` (`StaffService.java:192-196`). 403 same admin text. 400 same name and subtype texts.

### GET /pharmacy/staff

Auth: enabled, approved pharmacy owner (`StaffService.java:206-212`). Success 200 is an array of staff members of that pharmacy only (`StaffService.java:111-119`). The owner is not included. Disabled staff stay in the list (`IdentityFlowIT.java:648-654`). No paging.

| Status | Detail | Trigger |
| --- | --- | --- |
| 401 | Sign in is required | No principal |
| 403 | Only an approved pharmacy owner can manage staff | Not that owner |
| 403 | Pharmacy is not approved | Gate, if status is not approved |

### POST /pharmacy/staff

Auth: same owner. Success 201. Reads `phone`, `displayName`, `pin`, `permissions`. Ignores `subtypes` and `disabled`.

`pin` must be four digits. `permissions` null or omitted stores an empty set. Each key must be in `PharmacyPermissions.KEYS` (`PharmacyPermissions.java:6-63`, `StaffService.java:252-263`), else 400 `Permission key is invalid`. Duplicate keys collapse (`LinkedHashSet`).

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Enter an Indian mobile number, Display name is required, PIN must be 4 digits, Permission key is invalid | Validation |
| 401 | Sign in is required | No principal |
| 403 | Only an approved pharmacy owner can manage staff | Not that owner |
| 409 | A pharmacy account already exists for this phone | Phone already used by a pharmacy account, including the owner (`StaffService.java:131-142`) |

The new account is `pharmacy`, with a membership row and no owned pharmacy, so the directory treats them as `staff` (`AccountDirectory.java:78-88`). The PIN is bcrypt-hashed.

Example: `{"phone":"9800000004","displayName":"Counter","pin":"0000","permissions":["invoice-settings:read"]}` → 201, body has `pinSet` true and no `pin` field.

### PATCH /pharmacy/staff/{id}

Auth: same owner. Null fields are skipped (`StaffService.java:159-173`). `phone` when present and different must be a free pharmacy phone. `pin` when present replaces the hash. `permissions` when present replaces the set, including replacing with empty. `disabled` sets the flag. The target must be pharmacy staff of the caller's pharmacy, else 404 `Pharmacy staff were not found` (`StaffService.java:155-157`). A missing account or a non-pharmacy account is 404 `Account was not found`.

400 and 409 use the same texts as create. 403 is the owner text.

### GET /pharmacy-applications

Auth: enabled admin, or enabled platform staff whose subtypes include `compliance` (`ReviewService.java:44-46`, `Access.java:10-27`). Admins pass every platform module. Success 200 `{"applications":[...],"page":1,"size":25,"total":0}`. Each summary is `pharmacyId`, `name`, `phone`, `status`, `submittedAt` (`ReviewService.java:185-193`).

Query `status` optional. Omitted or blank lists `pending_compliance` and `pending_admin` (`ReviewService.java:57-65`). `pending_compliance` or `pending_admin` lists that one. Any other value, including `approved`, is 400 detail `Status is required`. Query `page` and `size` follow `PageQuery`.

Order is `submitted_at ASC NULLS LAST, id` (`PharmacyStore.java:649`). No search parameter.

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Status is required | Status is present and is not one of the two waiting values |
| 400 | Page is not valid | Bad page or size |
| 401 | Sign in is required | No principal |
| 403 | Compliance review is not allowed | Not admin and not compliance staff |

### GET /pharmacy-applications/{id}

Auth: same compliance reader. Success 200 is `ApplicationDetail` (same shape as GET `/pharmacy/application`), for any status, not only waiting ones (`ReviewService.java:68-75`). 404 `Pharmacy was not found`. 403 `Compliance review is not allowed`. `{id}` is a UUID.

### POST /pharmacy-applications/{id}/compliance-decision

Auth: same compliance reader. Body `decision` and `comment` (`ReviewController.java:50`). `decision` is `approve` or `reject`, case-insensitive (`Verification.java:11-19`). Success 200 `VerificationResponse`.

From `pending_compliance`, approve moves to `pending_admin` and reject moves to `rejected` (`Verification.java:32-39`). The pharmacy's rejection stage and comment are stored only on reject; an approve clears them (`ReviewService.java:127-129`). A `review_decision` row is always inserted, with `stage` `compliance` and `decision` `approve` or `reject` (`ReviewService.java:130-137`). Reject mail and approve mail are best-effort (`ReviewService.java:138-162`).

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | Decision is required | Decision missing or not approve/reject |
| 400 | A comment is required | Reject with a blank comment (`ReviewService.java:111-112`) |
| 400 | Comment is too long | Trimmed comment longer than 2000 (`ReviewService.java:114-115`) |
| 401 | Sign in is required | No principal |
| 403 | Compliance review is not allowed | Not a compliance reader |
| 404 | Pharmacy was not found | No row |
| 409 | The application is not waiting for this decision | Status is not `pending_compliance` |

Example: `{"decision":"approve","comment":"ok"}` → `{"status":"pending_admin","rejection":null,"pinSetupRequired":false}`.

### POST /pharmacy-applications/{id}/admin-decision

Auth: enabled admin only. Compliance staff receive 403 `Admin review is not allowed` (`ReviewService.java:90-92`). Same body and comment rules. From `pending_admin`, approve moves to `approved` and reject moves to `rejected` (`Verification.java:42-49`). Stage stored on the pharmacy is `admin` when rejected. 409 when the status is not `pending_admin`. Other errors match the compliance route, with the admin forbidden text.

Approved mail text tells the owner to sign in with a code and then set a PIN (`ReviewService.java:165-168`). Rejected mail includes the comment (`ReviewService.java:171-174`). Mail is skipped when email is blank (`ReviewService.java:155-157`). A mail exception is logged and swallowed (`ReviewService.java:158-162`).

### GET /pharmacy-owners

Auth: enabled admin, or enabled platform staff with at least one subtype (`BlockRules.java:38-46`, `OwnerDirectoryService.java:164-167`). Success 200 `{"owners":[...],"page":1,"size":25,"total":0}`. Each owner is `pharmacyId`, `name`, `phone`, `status`, `blockState` (`clear`, `requested`, or `blocked`). `blocked` wins when the owner account is disabled, even if a request is also open (`BlockRules.java:17-24`).

Order is null or blank names last, then lower-case name, then id (`PharmacyStore.java:596-599`). No status or search filter. Page rules are `PageQuery`. 403 detail `Pharmacy owners are not available`. 400 `Page is not valid`.

### GET /pharmacy-owners/{id}

Auth: same reader. Success 200 is `OwnerDetail` (`OwnerDirectoryService.java:220-260`): the application fields including `lowStockAlerts` (`OwnerDirectoryService.java:252` and `301`). `openingHours` is not on this record. Also `createdAt`, `reviews` (`stage`, `decision`, `comment`, `actor` display name, `at`), `blockHistory`, `documents`, `blockState`, and `request` (`id`, `reason`, `requestedAt`) when a row is `open`.

Reviews come from `review_decision` (`PharmacyStore.java:666-682`). Block history is non-open requests (`BlockStore.java:56-78`). 404 `Pharmacy was not found`. 403 `Pharmacy owners are not available`.

### POST /pharmacy-owners/{id}/block-requests

Auth: enabled platform staff with a subtype. An enabled admin is 403 `Platform admin decides a block directly.` (`OwnerDirectoryService.java:64-66`). Other callers are 403 `A block request is not allowed` (`BlockRules.java:48-49`).

Body: `reason` string. Trimmed empty is 400 `A reason is required.` (`BlockRules.java:92-97`, `OwnerDirectoryService.java:70-72`). No maximum length in code. Success 200 is `OwnerDetail` with `blockState` `requested` and `request` filled.

| Status | Detail | Trigger |
| --- | --- | --- |
| 400 | A reason is required. | Blank reason |
| 401 | Sign in is required | No principal |
| 403 | Platform admin decides a block directly. | Admin |
| 403 | A block request is not allowed | Not eligible staff |
| 404 | Pharmacy was not found | No pharmacy |
| 409 | This pharmacy is already blocked. | Owner account is disabled (`BlockRules.java:64-71`) |
| 409 | A block request is already open. | An open row exists, or the partial unique index rejects a race (`V3__pharmacy_block_request.sql:12-14`, `OwnerDirectoryService.java:75-80`) |

Example: `{"reason":"Missing licence"}` → owner detail with `blockState` `requested`.

### POST /pharmacy-owners/{id}/block-requests/{requestId}/decision

Auth: enabled admin (`BlockRules.java:52-54`). Others 403 `Only platform admin can decide a block`. Body: `decision` `approve` or `reject`. 400 `Decision is required` otherwise.

The request id must belong to that pharmacy and be `open`, else 404 `Block request was not found` or 409 `This block request is not open.` (`OwnerDirectoryService.java:92-102`). The update is conditional on `status = 'open'` and checks one row (`BlockStore.java:96-109`). Approve sets the owner account `disabled = true` (`OwnerDirectoryService.java:104-106`). Reject leaves `disabled` unchanged. The request status becomes `approve` or `reject` (the enum name lower-cased). Success 200 `OwnerDetail`.

### POST /pharmacy-owners/{id}/block

Auth: enabled admin. Success 200 `OwnerDetail` with `blockState` `blocked`. Sets the owner disabled (`OwnerDirectoryService.java:111-117`).

| Status | Detail | Trigger |
| --- | --- | --- |
| 403 | Only platform admin can decide a block | Not an admin |
| 404 | Pharmacy was not found | No row |
| 409 | This pharmacy is already blocked. | Owner already disabled |
| 409 | A block request is already open. | An open request exists. The admin must decide that request first (`BlockRules.java:74-81`) |

### POST /pharmacy-owners/{id}/unblock

Auth: enabled admin. Success 200 with `blockState` `clear` when no open request remains. Sets owner `disabled` false (`OwnerDirectoryService.java:120-126`). 409 `This pharmacy is not blocked.` when the owner is not disabled (`BlockRules.java:84-86`). Does not insert a block-history row. An open request is not closed by this method; a blocked owner is not supposed to have an open request because a request is refused while blocked.

## 5. Business Rules and Validations

| ID | Rule | Type | Where | Failure behavior |
| --- | --- | --- | --- | --- |
| BR-IDENTITY-001 | A phone is an Indian mobile, stored as `+91` plus 10 digits starting 6–9 | validation | `PhoneNumbers.java:12-23` | 400 `Enter an Indian mobile number` |
| BR-IDENTITY-002 | Account type is `admin`, `pharmacy`, `customer`, `rider`, `staff`, or the login scope `platform` | validation | `AccountType.java:16-24`, `AuthService.java:275-277` | 400 `Account type is required` |
| BR-IDENTITY-003 | OTP purpose is `login`, `signup`, or `pin_reset` | validation | `OtpPurpose.java:5-23` | 400 `Purpose is required` |
| BR-IDENTITY-004 | Signup OTP exists only for a pharmacy owner | authorization | `AuthService.java:212-213`, `247-248` | 400 `Signup is only for a pharmacy owner` |
| BR-IDENTITY-005 | Signup is refused when a pharmacy account already exists | constraint | `AuthService.java:218-219`, `282-288` | 409. Unique `(phone, account_type)` is the database copy (`V1__identity.sql:8`) |
| BR-IDENTITY-006 | Login OTP for an approved owner or staff member who already has a PIN is not sent; the client must use the PIN | state transition | `AuthService.java:221-222`, `304-317` | 200 `mode` `pin` |
| BR-IDENTITY-007 | PIN reset OTP is only for an approved, enabled pharmacy owner who already has a PIN | authorization | `AuthService.java:215-216`, `320-327` | 400 `PIN reset is only for a pharmacy owner` or `PIN reset is not available`. Staff are rejected (`IdentityFlowIT.java:622-630`) |
| BR-IDENTITY-008 | Verifying `pin_reset` issues a normal session and leaves the stored PIN in place until `POST /auth/pin/set` | state transition | `AuthService.java:112-115`, `144-155` | 401 when the owner is not allowed. The PIN row is unchanged by verify |
| BR-IDENTITY-009 | An OTP lives 10 minutes, allows 5 mismatches, and stores SHA-256 of the 6-digit code. A new send replaces the row and resets attempts | constraint | `OtpMachine.java:10-35`, `IdentityStore.java:109-116` | 401 `Request a new code`, `Code has expired`, or `Code was not accepted` |
| BR-IDENTITY-010 | Unknown pharmacy, admin, or staff login, and an unknown `platform` phone, still returns `mode` `otp` and does not send SMS | default | `AuthService.java:227-228`, `336-351` | 200 `otp`, then verify 401 |
| BR-IDENTITY-011 | Customer and rider login creates the account on successful verify if it is missing. The same phone may also be a pharmacy owner | state transition | `AuthService.java:294-299`, `V1__identity.sql:8` | Duplicate insert reads the row that won |
| BR-IDENTITY-012 | A disabled account cannot complete OTP or PIN login, except a disabled pharmacy owner | authorization | `AuthService.java:107-111`, `309-312`, `BlockRules.java:56-58` | 401 `Code was not accepted` or `PIN was not accepted`. The owner still receives tokens |
| BR-IDENTITY-013 | Staff of a pharmacy whose owner is disabled cannot verify, use a PIN, or refresh | authorization | `BlockRules.java:60-62`, `AuthService.java:104-105`, `131-132`, `166-167` | 401 `This pharmacy is restricted.` OTP send can still return `mode` `pin` (`IdentityFlowIT.java:882-897`) |
| BR-IDENTITY-014 | After login, a disabled owner's access token is rejected on ordinary routes. Refresh and sign-out still run. The owner is not told the pharmacy is restricted | authorization | `JwtFilter.java:60-73` | 401 `Session was not accepted`. Asserted in `IdentityFlowIT.java:829-835` |
| BR-IDENTITY-015 | PIN login is pharmacy-only, 4 digits, bcrypt, approved, PIN already set, role owner or staff | validation | `Pins.java:7-8`, `AuthService.java:118-141` | 400 for shape, 401 `PIN was not accepted` otherwise |
| BR-IDENTITY-016 | Only an approved, enabled owner can set a PIN | authorization | `AuthService.java:148-152` | 403 `PIN can be set after the pharmacy is approved` |
| BR-IDENTITY-017 | Refresh rotates the token. Sign-out revokes it. Expiry is 30 days by default. A revoked or expired token is dead | state transition | `AuthService.java:158-179`, `354-362`, `SessionIssuer.java:31` | 401 `Session was not accepted`. Second sign-out is 401 |
| BR-IDENTITY-018 | Bootstrap token must match, and one phone cannot be both admin and staff | authorization | `AuthService.java:182-206`, `V4__platform_phone_unique.sql:1-2` | 401 or 409 |
| BR-IDENTITY-019 | `platform` login uses the single admin or staff row. Zero or two rows do not resolve | constraint | `PlatformAccounts.java:12-24` | Send returns a fake `otp`. Verify is 401. The unique index makes two rows unreachable through SQL |
| BR-IDENTITY-020 | A new pharmacy starts `incomplete`. Submit from `incomplete` or `rejected` moves to `pending_compliance`. Other statuses cannot submit | state transition | `PharmacyStore.java:194-198`, `Verification.java:25-29` | 409 `The application is already under review` |
| BR-IDENTITY-021 | Compliance may approve only `pending_compliance` (to `pending_admin`) or reject it. Admin may approve only `pending_admin` (to `approved`) or reject it | state transition | `Verification.java:32-49`, `ReviewService.java:78-94` | 409 `The application is not waiting for this decision`. 403 when the role is wrong |
| BR-IDENTITY-022 | Reject requires a comment of at most 2000 characters. Approve clears the pharmacy rejection fields. The decision row still stores the comment | validation | `ReviewService.java:110-129` | 400 `A comment is required` or `Comment is too long` |
| BR-IDENTITY-023 | Application field checks in section 4, including GSTIN, PAN, licences, map pin, and regions | validation | `PharmacyRules.java:363-475` | 400 with that method's message |
| BR-IDENTITY-024 | Low-stock alerts cannot be turned off. Submit writes TRUE | constraint | `PharmacyRules.java:468-469`, `PharmacyStore.java:315` | 400 `Low-stock alerts stay on` |
| BR-IDENTITY-025 | Files are JPEG, PNG, WebP, or PDF up to 5 MiB. Logo, banner, and signature are images up to 2 MiB. A stored slot satisfies a required file | validation | `PharmacyRules.java:18-19`, `599-609` | 400 `<label> is required`, `must be an image`, `must be an image or PDF`, or `is too large` |
| BR-IDENTITY-026 | Opening hours, when sent, are the seven weekdays once. A closed day has null times. An open day is `HH:mm` with open before close | validation | `PharmacyRules.java:86-87`, `230-261`, `V36__pharmacy_opening_hours.sql:8-14` | 400 with the hours message. The SQL checks match the Java checks |
| BR-IDENTITY-027 | Profile updates run only while status is `approved`, and only by the owner | authorization | `PharmacyApplicationService.java:85-97` | 403 or 409 |
| BR-IDENTITY-028 | Changing GSTIN, PAN, a licence number, the pharmacist name, or uploading those certificates returns the pharmacy to `pending_compliance` | state transition | `PharmacyRules.java:277-292`, `PharmacyApplicationService.java:133-135` | Status in the 200 body is `pending_compliance`. Mail is best-effort |
| BR-IDENTITY-029 | Replacing the invoice signature does the same re-review. Other invoice fields do not | state transition | `PharmacyRules.java:355-356`, `InvoiceSettingsService.java:70-76` | 200 with `status` `pending_compliance`, then the gate blocks later invoice reads |
| BR-IDENTITY-030 | Profile save does not write `terms` or `signature`. Invoice settings writes both `terms` and `invoice_prefix` | constraint | `PharmacyRules.java:512-514`, `PharmacyStore.java:354-378`, `484-489`, `IdentityFlowIT.java:1090-1104` | Profile 200 leaves the previous terms and signature bytes |
| BR-IDENTITY-031 | An omitted profile `openingHours` keeps stored hours. An omitted `extraDetails` is stored as `[]` | default | `PharmacyStore.java:763-765`, `PharmacyRules.java:192-194` | Hours remain. Extra details are cleared |
| BR-IDENTITY-032 | Map pin is both coordinates or neither, with range checks, in Java and in SQL | constraint | `PharmacyRules.java:628-632`, `V30__pharmacy_location_pin.sql:5-11` | 400 from Java. A bypassed write fails the SQL check |
| BR-IDENTITY-033 | Invoice template, accent, title, prefix, signatory, and the three show flags are required | validation | `PharmacyRules.java:311-352` | 400 as listed in section 4 |
| BR-IDENTITY-034 | Invoice read and update need `invoice-settings:read` and `invoice-settings:update`. Owners have every key. Staff have only stored keys. The pharmacy must be approved and the caller must belong to it | authorization | `Access.java:30-48`, `InvoiceSettingsService.java:163-174` | 403 `Invoice settings cannot be read` or `cannot be updated`. The gate can 403 first |
| BR-IDENTITY-035 | Permission keys saved for pharmacy staff must be in `PharmacyPermissions.KEYS` | validation | `PharmacyPermissions.java:6-68`, `Access.java:67-68` | 400 `Permission key is invalid` |
| BR-IDENTITY-036 | Platform staff are created and edited only by an enabled admin, with at least one subtype and a display name of 1..80 characters | authorization | `StaffService.java:56-94`, `200-203`, `230-248` | 400, 403, or 409 as in section 4 |
| BR-IDENTITY-037 | Pharmacy staff are created and edited only by an enabled approved owner, for that owner's pharmacy, with a 4-digit PIN on create | authorization | `StaffService.java:124-174`, `206-212` | 400, 403, 404, or 409 |
| BR-IDENTITY-038 | One phone has at most one pharmacy account, so an owner cannot also be staff and two pharmacies cannot share a phone | constraint | `StaffService.java:131-132`, `V1__identity.sql:8` | 409 `A pharmacy account already exists for this phone` |
| BR-IDENTITY-039 | Document download allows the owning pharmacy owner, or any enabled admin, or any enabled platform staff with a subtype. Pharmacy staff are refused. Slot names are a fixed set | authorization | `DocumentService.java:20-63` | 400, 403, or 404 |
| BR-IDENTITY-040 | Any enabled platform staff subtype may list owners and file one block request. Admins list owners and decide. Admins cannot file a request | authorization | `BlockRules.java:38-54`, `OwnerDirectoryService.java:64-68` | 403 as in section 4 |
| BR-IDENTITY-041 | A block request needs a non-blank reason, and only one open request per pharmacy. A blocked pharmacy cannot take another request. A direct block is refused while a request is open | constraint | `BlockRules.java:64-81`, `V3__pharmacy_block_request.sql:12-14` | 400 or 409. The unique index is the race backstop |
| BR-IDENTITY-042 | Approving a block disables the owner account. Rejecting it does not. Unblock clears `disabled`. State `blocked` is shown ahead of `requested` | state transition | `OwnerDirectoryService.java:104-106`, `125`, `BlockRules.java:17-24` | 409 when the precondition fails |
| BR-IDENTITY-043 | An unapproved pharmacy may call auth, actuator, its own application and verification reads, profile POST, document GET, and the other modules' paths listed in the gate. Every other path is forbidden | authorization | `PharmacyGateFilter.java:27-63` | 403 `Pharmacy is not approved` |
| BR-IDENTITY-044 | A bad access token does not block OTP, PIN, refresh, or sign-out | authorization | `JwtFilter.java:45-50`, `88-94` | Those routes proceed. Other routes 401 `Session was not accepted` |
| BR-IDENTITY-045 | Access tokens last 900 seconds by default and carry only subject, issued-at, and expiry. Refresh tokens are 32 random bytes, stored as SHA-256 | default | `AccessTokens.java:27-35`, `Secrets.java:28-31`, `application-local.yml:14-15` | A short JWT secret fails startup (`AccessTokens.java:20-21`) |
| BR-IDENTITY-046 | List pages are 1-based, size 1..100, default 25. Application lists default to the two waiting statuses and sort oldest submission first | default | `PageQuery.java:9-22`, `ReviewService.java:57-60`, `PharmacyStore.java:649` | 400 `Page is not valid` or `Status is required` |
| BR-IDENTITY-047 | GSTIN and PAN are stored upper-case. Email is stored lower-case. Optional booleans use true only for Boolean.TRUE | default | `PharmacyStore.java:322-345` | Omitted flags become false on submit and on profile save |
| BR-IDENTITY-048 | Decision and application mail failures do not roll back the database write | default | `ReviewService.java:158-162`, `PharmacyApplicationService.java:211-216`, `InvoiceSettingsService.java:191-202` | 200 or the decision still commits. A warning is logged |

Duplicate enforcement, on purpose: phone shape in `PhoneNumbers` and again in `TelinfySmsSender.national` (`TelinfySmsSender.java:35-39`); hours and map pin in `PharmacyRules` and in SQL; one open block in `BlockRules` and in the partial unique index; one platform phone in `AuthService` checks and in `V4`; PIN shape in `Pins` for both auth and staff; permission keys in `Access.validKey` and in staff create.

```mermaid
stateDiagram-v2
  [*] --> incomplete: owner signup
  incomplete --> pending_compliance: submit
  rejected --> pending_compliance: submit
  pending_compliance --> pending_admin: compliance approve
  pending_compliance --> rejected: compliance reject
  pending_admin --> approved: admin approve
  pending_admin --> rejected: admin reject
  approved --> pending_compliance: licence change or new signature
```

```mermaid
stateDiagram-v2
  [*] --> clear
  clear --> requested: staff opens a request
  requested --> clear: admin rejects
  requested --> blocked: admin approves
  clear --> blocked: admin blocks directly
  blocked --> clear: admin unblocks
```

Block status strings stored on the request row are `open`, `approve`, and `reject` (`BlockStore.java:86`, `OwnerDirectoryService.java:100`). The owner JSON uses `clear`, `requested`, and `blocked`.

## 6. Data Used and Produced

Reads and writes go through `IdentityStore`, `PharmacyStore`, `BlockStore`, and `JdbcInvoiceNumbers`. There are no JPA entities. Column types below are the Flyway types plus later `ALTER`s.

### account

`V1__identity.sql:1-9`. `id` UUID PK, `phone` TEXT NOT NULL, `account_type` TEXT NOT NULL, `display_name` TEXT, `disabled` BOOLEAN NOT NULL default false, `created_at` TIMESTAMPTZ NOT NULL. Unique `(phone, account_type)`. Partial unique index on `phone` where type is `admin` or `staff` (`V4__platform_phone_unique.sql:1-2`). No check constraint on `account_type`.

### pharmacy

`V1__identity.sql:11-44` plus later columns. `id` UUID PK. `owner_account_id` UUID NOT NULL UNIQUE references `account`. `verification_status` TEXT NOT NULL. Rejection stage and comment TEXT. Profile and licence columns are TEXT except the booleans, which are NOT NULL with defaults (flags false, `low_stock_alerts` true). `business_types` TEXT NOT NULL default `[]`. `submitted_at` and `created_at` TIMESTAMPTZ. Added later: `pharmacy_type` TEXT (`V2__pharmacy_type.sql:1`), `extra_details` TEXT NOT NULL default `[]` (`V6__pharmacy_extra_details.sql:1`), invoice columns (`V8__pharmacy_invoice_settings.sql:1-9`), `latitude` and `longitude` DOUBLE PRECISION with the pair and range checks (`V30__pharmacy_location_pin.sql:1-11`). There is no index on `verification_status`. There is no check that status is one of the five wire values.

### pharmacy_document

`V1__identity.sql:46-52`. PK `(pharmacy_id, slot)`. `object_key` and `content_type` TEXT NOT NULL. `pharmacy_id` references `pharmacy`.

### pharmacy_membership

`V1__identity.sql:54-57`. `account_id` UUID PK references `account`. `pharmacy_id` UUID NOT NULL references `pharmacy`. This row is how staff are tied to a pharmacy. Owners are found by `pharmacy.owner_account_id`, not by membership (`AccountDirectory.java:69-88`).

### staff_subtype

`V1__identity.sql:59-63`. PK `(account_id, subtype)`. Both TEXT/UUID NOT NULL. `account_id` references `account`.

### pharmacy_permission

`V1__identity.sql:65-69`. PK `(account_id, permission_key)`.

### pin_credential

`V1__identity.sql:71-75`. `account_id` UUID PK references `account`. `pin_hash` TEXT NOT NULL. `updated_at` TIMESTAMPTZ NOT NULL.

### otp_challenge

`V1__identity.sql:77-85`. PK `(phone, account_type, purpose)`. `code_hash` TEXT NOT NULL, `expires_at` TIMESTAMPTZ NOT NULL, `attempts` INT NOT NULL.

### refresh_session

`V1__identity.sql:87-92`. `token_hash` TEXT PK. `account_id` UUID NOT NULL references `account`. `expires_at` TIMESTAMPTZ NOT NULL. `revoked` BOOLEAN NOT NULL default false. No index on `account_id`.

### review_decision

`V1__identity.sql:94-102`. `id` UUID PK. `pharmacy_id` and `actor_account_id` reference their tables. `stage`, `decision` TEXT NOT NULL. `comment` TEXT. `created_at` TIMESTAMPTZ NOT NULL. No index on `pharmacy_id`.

### pharmacy_block_request

`V3__pharmacy_block_request.sql:1-14`. `id` UUID PK. `pharmacy_id`, `reason`, `status`, `requested_by`, `requested_at` NOT NULL. `decided_by` and `decided_at` nullable. Unique partial index on `pharmacy_id` where `status = 'open'`.

### pharmacy_hours

`V36__pharmacy_opening_hours.sql:1-15`. PK `(pharmacy_id, day)`. `day` limited to the seven names. Closed rows must have null times; open rows must have both times. `ON DELETE CASCADE` from `pharmacy`. The Java code never deletes a pharmacy, so that cascade is unused by this module.

### Transactions and locking

`@Transactional` methods: `AccountCreator.create` and `createOwner` (`AccountCreator.java:23`, `32`); `SessionIssuer.issue` (`SessionIssuer.java:38`); `AuthService.refresh` (`AuthService.java:158`); staff create and update (`StaffService.java:55`, `80`, `123`, `145`); `PharmacyApplicationService.submit` and `updateProfile` (`PharmacyApplicationService.java:58`, `81`); `InvoiceSettingsService.update` (`InvoiceSettingsService.java:58`); review decisions (`ReviewService.java:78`, `87`); block mutations (`OwnerDirectoryService.java:62`, `85`, `110`, `120`). Reads of lists are not all marked read-only; staff lists are (`StaffService.java:97`, `110`).

No `SELECT … FOR UPDATE` appears in the three stores. Block decide and the one-open index are the conditional writes. `updateStatus` is an unconditional update (`PharmacyStore.java:514-525`). OTP attempt increment is a single auto-committed update (`IdentityStore.java:137-143`); `verify` is not transactional.

Document `put` deletes the previous S3 object and the SQL row, then uploads, then inserts (`PharmacyApplicationService.java:197-208`). That S3 delete is inside the database transaction and cannot be rolled back. Confidence: High.

### Events

Not found in code. Mail and SMS are direct calls. Domain events are not published.

### Sensitive data

| Data | Handling |
| --- | --- |
| PIN | Bcrypt via `BCryptPasswordEncoder`. Never returned in `StaffResponse` or account JSON. `pinSet` is a boolean |
| OTP | 6 digits from `SecureRandom` (`Secrets.java:24-26`). Stored as unsalted SHA-256 hex. Telinfy body contains the code. `RecordingSmsSender` keeps the code in a list in memory (`RecordingSmsSender.java:13-17`) and does not log it |
| Refresh token | 32 random bytes, hex. Only the SHA-256 is stored |
| Access token | HS256 JWT. Subject is the account UUID. Not stored server-side |
| Bootstrap token, JWT secret, SMS key, mail key, S3 keys, datasource passwords | Configuration. See section 8 for which files hold literals |
| Phone, email, PAN, GSTIN, licence numbers, pharmacist name | Stored in clear text in `account` and `pharmacy`. Document bytes in S3 or memory |
| Block reason and review comment | Clear text, comment capped at 2000 by the service, reason not capped |

Lineage: `AccountCreator` inserts the account. For an owner it also inserts `pharmacy` with status `incomplete` and a new pharmacy UUID (`AccountCreator.java:24-29`). Staff get `pharmacy_membership`, `pharmacy_permission`, and `pin_credential`. Documents use object key `{prefix}/pharmacy-documents/{pharmacyId}/{slot}` (`PharmacyApplicationService.java:205`). Review rows store the actor account id. Block rows store requester and decider ids. Display names on history are joined from `account.display_name` at read time (`BlockStore.java:59-65`).

## 7. Logging, Monitoring and Error Handling

Loggers are SLF4J `LoggerFactory.getLogger` on `AuthService`, `ReviewService`, `PharmacyApplicationService`, `InvoiceSettingsService`, and `RecordingMailSender`. The base pattern is `%5p [requestId=%X{requestId:-}]` (`application.yml:25-27`). `RequestIdFilter` puts `requestId` into MDC (`RequestIdFilter.java:19-28`), so a line emitted while that filter is on the stack includes the id in the level prefix when this pattern is used. Prod sets console format to ECS (`application-prod.yml:1-4`). Whether that ECS encoder maps MDC `requestId` is not defined in this module. Not found in code: Micrometer meters, spans, or a logger in the filters.

| Level | Message | Location | Context fields | Trigger |
| --- | --- | --- | --- | --- |
| warn | `OTP delivery failed for {}` | `AuthService.java:237` | The phone number. The exception is not a log argument | Telinfy or the recording sender throws. The challenge is deleted and the client gets 503 |
| warn | `Decision mail was not sent` | `ReviewService.java:161` | None. Exception swallowed | Resend or recording mail throws after a decision |
| warn | `Application mail was not sent` | `PharmacyApplicationService.java:215` and `InvoiceSettingsService.java:201` | None. Exception swallowed | Mail throws after submit, profile re-review, or signature re-review |
| info | `Recorded mail to {} subject {}` | `RecordingMailSender.java:20` | Recipient address and subject | `medmate.mail.mode` is not `resend`, which is the local and identity-it setting |

Audit of sign-in, sign-out, PIN failure, and bootstrap is absent. The durable audit rows that do exist are `review_decision` and `pharmacy_block_request`. They record actor ids, not a request id.

PII: the OTP warning includes the phone number (Medium). Recording mode logs the mail recipient (Medium, local and tests). OTP codes and PINs are not written to these log lines. Prod mail uses `ResendMailSender`, which does not log the recipient (`ResendMailSender.java:20-26`).

Retries: not found in code. SMS failure deletes the OTP and returns 503; the client must send again. Mail failure is ignored.

`AccessTokens.parse` and `expiresAt` catch `Exception` and return null (`AccessTokens.java:53-71`). That turns a bad token into 401 rather than 500. `PharmacyStore` JSON helpers throw `IllegalStateException` on corrupt `business_types` or `extra_details` (`PharmacyStore.java:785-819`), which the advice maps to 500 `Unexpected error`.

## 8. Security Considerations

Authentication is a bearer JWT on the three database profiles, checked on each request against the live account row (`JwtFilter.java:43-81`). Sessions are stateless (`IdentityConfiguration.java:96`). CSRF, HTTP basic, and form login are disabled (`IdentityConfiguration.java:93-95`). That matches a bearer API. CORS is the shared `Customizer` (`IdentityConfiguration.java:92`); the CORS policy class is `ApiCorsConfiguration` in the app module and is not an identity rule.

Authorization for identity's own routes is in the services (`Access`, `BlockRules`, role checks), not in `authorizeHttpRequests`. The chain only distinguishes anonymous from authenticated. `AccountAuthentication` has an empty authority list (`AccountAuthentication.java:10-11`).

Public routes while the chain is on: actuator, all of `/auth/**`, support stream, order track, product search, leads, catalog, inventory prep, and Cashfree (`IdentityConfiguration.java:97-113`). `/auth/pin/set` is inside `/auth/**` for the chain and still needs a principal in the controller.

Bootstrap is a shared secret, not proof of phone ownership (`AuthService.java:182-198`). Anyone who has the token can create an admin for any Indian mobile, or learn that the admin already exists (`created` false).

PIN comparison uses bcrypt. There is no failure counter, lock, or delay beyond bcrypt itself (`AuthService.java:137-140`). The PIN space is 10,000 values (`Pins.java:7-8`). An online caller who knows the phone can keep posting `/auth/pin`.

OTP comparison uses `MessageDigest.isEqual` on the hex hashes (`OtpMachine.java:35-38`). The hash is unsalted SHA-256 of a 6-digit string (`Secrets.java:15-21`, `24-26`). Five guesses apply to one challenge, and the next send replaces the row and sets attempts to 0 (`IdentityStore.java:109-116`). There is no per-phone send cap.

Sign-out and refresh revocation do not invalidate the access token. `JwtFilter` accepts any unexpired signature for an enabled account (`JwtFilter.java:43-81`). Default access lifetime is 900 seconds (`application-local.yml:14`, `application-prod.yml:17`).

Disabled accounts are enforced from the database on each request, so disable is not delayed until token expiry (`JwtFilter.java:65-73`). That part is immediate.

Document and profile uploads take the client `Content-Type` and the raw bytes (`PharmacyApplicationController.java:235-239`). They do not inspect file magic. SQL uses bound parameters on `JdbcClient` (`IdentityStore` and `PharmacyStore` `.param` calls). Table and column names are fixed in the Java strings. No string-concatenated SQL was found in the stores.

Secrets:

| Key | File:line | How it is supplied |
| --- | --- | --- |
| `spring.datasource.password` | `application-local.yml:7` | Literal in the repo |
| `medmate.jwt.secret` | `application-local.yml:13` | Literal in the repo |
| `medmate.admin-bootstrap-token` | `application-local.yml:16` | Literal in the repo |
| `medmate.sms.api-key` | `application-local.yml:18` | Environment placeholder |
| `medmate.mail.resend-api-key` | `application-local.yml:22` | Empty |
| `spring.datasource.password` | `application-prod.yml:10` | Environment placeholder |
| `medmate.jwt.secret` | `application-prod.yml:16` | Environment placeholder |
| `medmate.admin-bootstrap-token` | `application-prod.yml:19` | Environment placeholder |
| `medmate.sms.api-key` | `application-prod.yml:22` | Environment placeholder |
| `medmate.mail.resend-api-key` | `application-prod.yml:26` | Environment placeholder |
| `medmate.uploads.access-key` | `application-prod.yml:33` | Environment placeholder |
| `medmate.uploads.secret-key` | `application-prod.yml:34` | Environment placeholder |
| `medmate.jwt.secret` | `application-identity-it.yml:11` | Literal test value |
| `medmate.admin-bootstrap-token` | `application-identity-it.yml:14` | Literal test value |

`application-local.yml:30` is `medmate.catalog.password`, a literal for the catalog database, outside this module's tables.

KYC files: any enabled platform staff member with a subtype can download every pharmacy's PAN, GST, and licences (`DocumentService.java:54-63`). Compliance review of the queue requires the compliance subtype or an admin (`Access.java:20-22`). Those are different bars.

`RecordingSmsSender` is the production sender when the SMS API key is blank, including on the `prod` profile (`IdentityConfiguration.java:56-61`). Codes stay in process memory and are not delivered. The HTTP response is still `mode` `otp`.

Error bodies from this module's `ApiProblem` paths use fixed sentences. They do not include SQL or token contents. The 500 handler logs the exception and returns `Unexpected error` (`ApiExceptionHandler.java:39-42`).

The SMS template for `pin_reset` says "password":

```53:55:apps/pharmacy_server/pharmacy_server_identity/src/main/java/in/medmate/pharmacy_server/identity/sms/TelinfySmsSender.java
                    case PIN_RESET -> "{{1}} is your OTP to reset your MedMate account password. Valid for 10 minutes. If you did not request this, please ignore this message. - MedMate India Technology Pvt Ltd";
```

The product stores a PIN (`pin_credential`), and verify does not clear it (BR-IDENTITY-008).

## 9. Testing and Quality

Unit tests in `pharmacy_server_identity/src/test` run as Surefire (the server skill: unit tests and `@WebMvcTest` slices). They do not boot the database.

| Test | What it covers |
| --- | --- |
| `PhoneNumbersTest` | E.164 storage and rejection of other shapes |
| `PinsTest` | Four digits accepted; other shapes rejected |
| `OtpMachineTest` | Fresh code accepted; mismatch, expiry, and the fifth failure rejected |
| `AccessTest` | Admin covers every module name; each subtype covers only its module; pharmacy owner and granted staff; the permission catalog including keys that must be rejected |
| `VerificationTest` | Submit from incomplete and rejected; compliance and admin are separate steps |
| `BlockRulesTest` | Who may read, request, and decide; blocked wins over an open request; one open request blocks another and a direct block; a disabled owner may hold a session and their staff may not |
| `PlatformAccountsTest` | One admin, one staff, a pharmacy phone ignored, both admin and staff unresolved |
| `PharmacyRulesTest` | Complete application; map pin; GSTIN, alerts, and changed phone; pharmacy type; profile review versus a safe change; opening hours; invoice settings; a stored file standing in for a new upload |
| `JwtFilterTest` | A bad access token still allows credential exchange and still rejects a protected call |
| `TelinfySmsSenderTest` | The three template ids and bodies; a failed HTTP response throws |
| `DocumentLinksTest` | Memory URL is the download route; S3 URL is presigned; a custom public endpoint is what gets signed |
| `DirectoryPageControllerTest` | Standalone MockMvc. Size 101 on `/pharmacy-owners` is 400 `Page is not valid`. Both list routes keep `page`, `size`, and `total` |

`DirectoryPageControllerTest` builds `MockMvc` by hand (`DirectoryPageControllerTest.java:27-30`). It is not a `@WebMvcTest`. There is no slice test for `AuthController`, `StaffController`, `PharmacyApplicationController`, `InvoiceSettingsController`, or `DocumentController`.

`IdentityFlowIT` (`pharmacy_server_app/src/test/java/in/medmate/pharmacy_server/identity/IdentityFlowIT.java`) is the Failsafe test. It starts Postgres 16 and the `identity-it` profile. Scenarios, by test name:

- One phone can be a customer and a pharmacy owner, with different account ids.
- `platform` login resolves the staff account and its subtypes.
- An unknown platform phone returns `mode` `otp` and verify is 401 `Code was not accepted`.
- A phone cannot be both admin and staff. Bootstrap of a staff phone is 409.
- An admin lists, creates, and disables platform staff. A non-admin is 403.
- An incomplete application does not move status, and a business call is 403 `Pharmacy is not approved`.
- Compliance then admin, with a rejection that can be resubmitted. The test asserts the stored application fields, including the GST document download.
- A rejected resubmit keeps an omitted document and replaces another.
- An approved owner sets a PIN. Further login is `mode` `pin`. Staff receive only the keys they were given, can change phone and PIN, cannot reset a PIN by OTP, and a disabled staff PIN is `PIN was not accepted`.
- Refresh rotation and sign-out for a rider, including a second refresh failing.
- Owner directory list, block request, reject, direct block, unblock, approve, and the disabled-owner and restricted-staff session behavior (`IdentityFlowIT.java:705-915`).
- Profile update without review, and a licence change that locks the pharmacy.
- Invoice defaults, profile leaving terms and signature untouched, staff read versus update permissions, and a new signature moving status to `pending_compliance` so a later GET is 403 (`IdentityFlowIT.java:1040-1145`).

Other `*IT` classes under `pharmacy_server_app/src/test` call identity to obtain a session or a pharmacy. They are not identity rule tests. The only `*IT` in the identity package is `IdentityFlowIT`.

Untested in this module's own tests: `S3DocumentStore.get` when the object is missing; mail and SMS failure branches except the Telinfy HTTP failure unit test; concurrent review or refresh; PIN guessing; bootstrap with a wrong token (the IT uses the configured token); `AuthService` as a unit; corrupt JSON already stored in `extra_details`. `BlockRules.decide(boolean)` is asserted in `BlockRulesTest` and is not called by `OwnerDirectoryService` (search shows only the test).

Smells: `IdentityFlowIT` is one class past line 1500 with private helpers that also assert (`IdentityFlowIT.java:1148-1238`). `DirectoryPageControllerTest` builds a principal whose phone is `919800000000` and whose pharmacy role is `owner` on an admin account (`DirectoryPageControllerTest.java:56-71`). That principal is only a mock for paging. `RecordingSmsSender` holding live codes is what makes the IT able to read the OTP (`IdentityFlowIT` `verify` uses `send`, which reads the recording sender).

## 10. Gaps and Inconsistencies

| ID | Category | Description | Evidence | Severity | Impact | Recommendation |
| --- | --- | --- | --- | --- | --- | --- |
| GAP-IDENTITY-001 | security | PIN login has no attempt counter, lock, or per-phone limit. The PIN is four digits | `Pins.java:7-8`, `AuthService.java:118-141`. No attempt column in `V1__identity.sql` | High | A caller who knows the phone can try the 10,000 values. Bcrypt slows each try. A match for an owner is a full pharmacy session | Record failures and stop or delay that phone. Keep the generic 401 text |
| GAP-IDENTITY-002 | security | Each OTP send replaces the challenge and sets attempts back to 0. Nothing limits how often a phone can be sent | `IdentityStore.java:109-116`, `OtpMachine.java:10`. No rate-limit type in this module | High | The five-guess cap applies to one code only. Repeated sends also spend SMS and can harass a number | Cap sends per phone and per IP, and do not reset a lock by asking for a new code |
| GAP-IDENTITY-003 | security | OTP hashes are unsalted SHA-256 of a 6-digit code | `Secrets.java:15-26`, `IdentityStore.java:113-120` | High | Anyone who can read `otp_challenge` can recover a live code by hashing a million values | Store the OTP with a slow hash, or keep it only at the SMS provider |
| GAP-IDENTITY-004 | security | `application-local.yml` contains literal datasource password, JWT secret, and admin bootstrap token | `application-local.yml:7`, `:13`, `:16` | High | The values are in the repo. They sign local tokens and open the local database and bootstrap. Prod keys are environment placeholders (`application-prod.yml:10`, `:16`, `:19`) | Replace the literals with environment placeholders. Rotate any secret that has been shared |
| GAP-IDENTITY-005 | resilience | Replacing a document deletes the stored object, then uploads the new one, inside a database transaction | `PharmacyApplicationService.java:197-208`, `InvoiceSettingsService.java:177-188` | High | If the upload throws, the transaction rolls the SQL row back to the old key, and the old object is already gone | Upload the new object first, then swap the row, then delete the old key |
| GAP-IDENTITY-006 | data integrity | Application decisions update status with no "where status is still the one we read" | `PharmacyStore.java:514-525` versus `BlockStore.java:96-109` | Medium | Two reviewers can both pass the Java check and the later write wins. Both decision rows remain | Update `where verification_status = :expected` and insert the decision only when that returns one row |
| GAP-IDENTITY-007 | security | Refresh revoke does not require the row to still be unrevoked | `IdentityStore.java:173-176`, `AuthService.java:158-174` | Medium | Two concurrent refreshes of one token can both issue a live session | `UPDATE … WHERE revoked = false` and issue only when one row changed |
| GAP-IDENTITY-008 | security | Sign-out revokes the refresh token and leaves the access token valid until it expires | `AuthService.java:177-179`, `JwtFilter.java:43-54`, `application-prod.yml:17` | Medium | A stolen access token works for up to the access lifetime after sign-out. Disable is still immediate | Keep the 900-second lifetime, or record a session id in the token and reject it after sign-out |
| GAP-IDENTITY-009 | resilience | `medmate.sms.base-url` is configured and never read. A blank API key on `prod` selects the in-memory sender | `MedmateIdentityProperties.java:10`, `IdentityConfiguration.java:56-61`, `TelinfySmsSender.java:9`, `application-prod.yml:21-22` | Medium | Operators cannot point SMS at another host. A missing key looks like success (`mode` `otp`) and the code never leaves the process | Read the base URL or remove the key. Refuse to start `prod` when the API key is blank |
| GAP-IDENTITY-010 | logging | Mail failures drop the exception and the pharmacy id. OTP failure logs the phone | `ReviewService.java:158-162`, `PharmacyApplicationService.java:211-216`, `AuthService.java:237` | Medium | Production mail loss is invisible. Phone numbers land in logs | Log the exception and a pharmacy id. Log a hash or nothing for the phone |
| GAP-IDENTITY-011 | security | Every platform staff subtype can download every pharmacy's KYC documents. The review queue requires compliance or admin | `DocumentService.java:54-63`, `Access.java:20-22` | Medium | Sales, support, finance, and pharmacist staff can pull PAN, GST, and licences | Use the compliance check for licence slots, or document this as an explicit staff-wide right |
| GAP-IDENTITY-012 | contract mismatch | Profile accepts `terms` and `signature` and does not save them. Invoice settings is the writer. The IT locks the current behavior | `PharmacyApplicationController.java:140`, `153`, `PharmacyRules.java:512-514`, `PharmacyApplicationService.java:175-184`, `IdentityFlowIT.java:1090-1104` | Medium | A client that changes terms on the profile gets 200 and the old terms | Omit those parts from the profile route, or return 400, so the 200 means they were saved |
| GAP-IDENTITY-013 | data integrity | Omitted `extraDetails` on profile becomes `[]` and wipes stored extras. Omitted `openingHours` keeps stored hours. Omitted `businessTypes` becomes `[]` | `PharmacyRules.java:192-194`, `PharmacyStore.java:329`, `763-765` | Medium | A client that updates the address and leaves extras off clears them | Treat a missing extras or business-type field like missing hours: leave the stored value |
| GAP-IDENTITY-014 | error handling | `S3DocumentStore.get` does not map a missing object to empty. The service's 404 only runs when `Optional` is empty | `S3DocumentStore.java:39-43`, `DocumentService.java:49-51`, `ApiExceptionHandler.java:34-43` | Medium | A deleted object with a leftover row becomes 500 `Unexpected error` | Catch the not-found SDK error and return the same 404 as a missing row |
| GAP-IDENTITY-015 | contract mismatch | A list `status` that is present but not a waiting status returns `Status is required` | `ReviewService.java:57-65` | Low | Clients cannot tell a missing status from `approved` | Name the two allowed values in the detail |
| GAP-IDENTITY-016 | naming | The PIN-reset SMS says "password". Verify does not clear the PIN | `TelinfySmsSender.java:55`, `AuthService.java:112-115` | Low | The owner may think the PIN is already gone | Say PIN in the template. Clear or replace the PIN only in `POST /auth/pin/set`, and say that in the client |
| GAP-IDENTITY-017 | security | The JWT has no issuer or audience. Any token signed with the same secret is an account id | `AccessTokens.java:29-35` | Low | A token from another system that shares the secret would be accepted | Set issuer and audience and check them in `parse` |
| GAP-IDENTITY-018 | security | Signup returns 409 when the pharmacy phone already exists. Login of an unknown pharmacy returns a fake `otp` | `AuthService.java:218-219`, `227-228` | Low | Signup reveals that the phone is registered. Login does not | Return the same `otp` response for signup and create nothing until verify, or accept the enumeration as a product choice |
| GAP-IDENTITY-019 | contract mismatch | Owner detail includes `lowStockAlerts` and omits `openingHours`, which application detail includes | `OwnerDirectoryService.java:252` and `301`; no `openingHours` field on `OwnerDetail`; `ReviewService.java:233` | Low | The owner screen cannot show hours that the review screen shows | Add `openingHours` to `OwnerDetail` |
| GAP-IDENTITY-020 | logging | Sign-in, PIN failure, bootstrap, and sign-out are not written to an audit table | `AuthService.java` has no insert except through stores for OTP, refresh, and accounts. Section 7 | Low | A stolen PIN or bootstrap use leaves no actor trail | Append an audit row that stores account id, result, and time, without the PIN or the code |
| GAP-IDENTITY-021 | performance | `pharmacy.verification_status`, `review_decision.pharmacy_id`, and `refresh_session.account_id` are unindexed | `V1__identity.sql:14`, `94-102`, `87-92` | Low | Queue and history reads filter those columns. Fine at small volume | Add indexes when those lists grow |
| GAP-IDENTITY-022 | dead code | `BlockRules.decide(boolean)` is only referenced from its unit test. The service checks the status string itself | `BlockRules.java:88-90`, `OwnerDirectoryService.java:96-102`, `BlockRulesTest.java:59-60` | Low | Two copies of "is this request open" can drift | Call `BlockRules.decide` from the service or delete it |

`StaffRequest` is one record for six routes. Platform create ignores `pin`, `permissions`, and `disabled`. Pharmacy create ignores `subtypes` and `disabled` (`StaffController.java:74-80`, `StaffService.java:56-58`, `124-129`). That is the same class of silent field as GAP-IDENTITY-012, limited to unused JSON properties. Confidence: High.

## 11. Open Questions for Business or Engineering

| ID | Question |
| --- | --- |
| OQ-IDENTITY-001 | Is every platform staff subtype supposed to download PAN, GST, and licence files, or only compliance and admin? The code does the former (`DocumentService.java:54-63`) |
| OQ-IDENTITY-002 | Should a blocked owner receive a session at all? Login and refresh succeed, and the next business call is 401 `Session was not accepted` (`JwtFilter.java:65-73`, `IdentityFlowIT.java:852-860`). The product may want that session so the client can show `disabled: true` |
| OQ-IDENTITY-003 | Are drug, FSSAI, and trade licences required for both `pharmacy` and `hospital`? `PharmacyRules.invalid` requires all three for every type (`PharmacyRules.java:432-445`, `41`) |
| OQ-IDENTITY-004 | Should profile be a full form, given that omitted extras and business types clear stored data while omitted hours do not (GAP-IDENTITY-013)? |
| OQ-IDENTITY-005 | Is the literal JWT secret and bootstrap token in `application-local.yml:13` and `:16` acceptable for every developer clone, or should they move to the env file imported at `application-local.yml:3`? |

## 12. Appendix

### Glossary

| Term | Meaning in this module |
| --- | --- |
| Account | A row in `account`. Types: admin, staff, pharmacy, customer, rider |
| Platform | The `accountType` value `platform` on OTP routes. It means "the one admin or staff row for this phone" |
| Owner | The pharmacy account that `pharmacy.owner_account_id` points at. Role is derived, not stored |
| Staff (pharmacy) | A pharmacy account with a `pharmacy_membership` row and no owned pharmacy |
| Staff (platform) | `account_type` `staff` plus one or more `staff_subtype` rows |
| Verification status | `incomplete`, `pending_compliance`, `pending_admin`, `approved`, `rejected` |
| Block state | `clear`, `requested`, `blocked`, computed from `account.disabled` and an open block request |
| PIN | Four digits, bcrypt in `pin_credential`. Not the OTP |
| Slot | A document name: logo, banner, gst, pan, drug-licence, fssai, trade-licence, pharmacist-certificate, signature |
| Permission key | A string in `PharmacyPermissions.KEYS`, such as `invoice-settings:update` |
| Access token | HS256 JWT, subject = account id |
| Refresh token | Random hex secret. The database stores its SHA-256 |

### Files reviewed

Main Java: all 55 files under `apps/pharmacy_server/pharmacy_server_identity/src/main/java` listed in section 3. SQL: all eight files in `src/main/resources/db/migration`. `pom.xml`.

Tests: the twelve classes under `pharmacy_server_identity/src/test`. `IdentityFlowIT.java` was read for its test names and for the block, PIN, profile, and invoice assertions cited above; the private multipart builders were not line-audited past the cited helpers.

App module, only for which profile loads which filter and datasource: `OpenSecurityConfig.java`, `LocalDataSourceConfig.java`, `RequestIdFilter.java`, `application.yml`, `application-local.yml`, `application-prod.yml`, `application-identity-it.yml`. Shared error and paging types: `ApiProblem.java`, `ApiExceptionHandler.java`, `ProblemResponses.java`, `PageQuery.java`, `RequestIds.java`.

Not reviewed: `target/` and generated sources. Other feature modules were read only at the import and SQL call sites cited in section 2. `application.yml` was read through the Cashfree keys; those keys are not used by this module. `git log -1` for this module path was read (`65be644`). The full `IdentityFlowIT` helper bodies below the cited assertions were not line-audited.
