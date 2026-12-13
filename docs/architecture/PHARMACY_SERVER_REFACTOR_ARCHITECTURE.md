# Pharmacy server — refactor architecture

This document is the target for a **new** pharmacy backend. It is written from the current `apps/pharmacy_server` (one Spring Boot 3.5.6 process, Java 21, 27 Maven modules, JDBC, two Postgres databases) and from the shape in the Java backend refactor guide: layers, one request path, schema only through migrations, auth resolved once, writes in one transaction, work that must survive a restart stored in a table, side effects after commit.

The new application does not import `in.medmate.pharmacy_server`. It does not share that process’s database, and it does not call that process’s APIs. It copies the **rules that already work**, and it closes the gaps that make the current CRM unsafe to extend.

The as-is evidence lives in `docs/modules/` (evidence date 2026-12-08, sampled and matched). This document was written on 2026-12-13 against the same tree, including Flyway through `V74`. When a sentence here and a module file disagree, re-read the Java and the SQL. The module files remain the place for every field, every numbered rule, and every gap id.

Replace `in.medmate.pharmacy` if the new repository uses another base package. Keep one deployable.

---

## 1. What to take, and what to leave

### Take these rules from the current server

| Rule | Why it exists |
|---|---|
| One process, one pharmacy database, one catalog database | Stock, bills, orders, and patients are one business. Splitting them into network services would split one sale. |
| Controllers delegate. Money and status rules live in plain types with unit tests | `BillRules`, `PurchaseRules`, `OrderRules`, `PatientRules`, and `WardRules` can be tested without Spring. Keep that. |
| `ProblemDetail` plus `requestId` on every error | Customer, pharmacy, rider, and admin apps already speak this. |
| JWT carries only the account id. Role, pharmacy, and permissions are loaded from the database | A revoked staff key takes effect on the next request. |
| Pharmacy owner bypasses staff keys. Staff must hold the exact key. A pharmacy that is not `approved` cannot trade | This is the tenancy model. |
| Stock is batch-level: paid qty plus free qty, GST slab, expiry `YYYY-MM`, MRP, rate | Indian retail pharmacy billing is batch and expiry, not a single quantity. |
| Counter sale prices from batch MRP. Online sale prices from the pharmacy’s `online_price` | The two channels are different prices on purpose. |
| Invoice numbers come from `pharmacy.invoice_prefix` and one counter | Counter and online share one series today. Keep one series until finance asks for a second. |
| Purchases post a distributor ledger in whole rupees and add `qty + free_qty` to the batch | The supplier invoice and the goods receipt are one document today. |
| Patients on the counter are a phone on a bill, not an app account | Walk-in credit (udhaar) is how a neighbourhood pharmacy actually works. |
| Online checkout splits a cart into one order per pharmacy after payment | One rider trip is one pharmacy. |
| Ride offers, delivery OTP, and parcel photo are part of the order, not a separate logistics product | The pharmacy desk and the rider app share one status machine. |
| Hospital departments, doctors, and wards exist only when `pharmacy_type` is `hospital` | A retail outlet must not grow an empty ward module. |
| Catalog (drugs and FMCG) is a platform master in `medicine_data`. A purchase copies a snapshot into `inventory_product` | A pharmacy’s shelf can drift from the master. The snapshot is the selling record. |

### Take these rules from the target Java guide

| Rule | Why the current server does not have it yet |
|---|---|
| HTTP, use case, domain, and I/O live in different packages, enforced by an architecture test | Today a `*Service` both authorizes and runs SQL, and several stores read another module’s tables. |
| The authenticated principal is the only source of the pharmacy id | Already true. Keep it. Never accept `pharmacyId` from a JSON body for a staff action. |
| A use case commits or rolls back as one unit. Object storage and payment calls do not sit inside that unit | Document replace deletes the old S3 object before the new row commits. OTP verify and session issue are separate commits. |
| Side effects (push, socket, mail, SMS) run after commit | Push already listens after commit. Mail failure on pharmacy approval is swallowed. Sockets are in-memory, so a second instance never sees them. |
| Work that must survive a restart lives in a table. A singleton schedule takes a lock | Ride offers are rows, which is right. The offer sweeper and the rider-offline sweeper have no distributed lock. Rider location is process memory. |
| Every tenant query names the pharmacy id | Most stores do. Prescription uploads, prep lists, support FAQs, and catalog rows do not, and that is only correct when they are platform-owned. |
| Logs carry request id, account id, class, and method | Today the log line carries `requestId` only, and many modules log nothing. |

### Leave these behind

- Maven-module-per-feature as the only boundary. The new server is one artifact. Packages and an architecture test replace the reactor. The current reactor is useful as a map of capabilities, not as a deploy plan.
- In-memory rider location, in-memory support sessions, and in-memory uploads (`MemoryDocumentStore`).
- A patient that is recomputed by loading every bill on every CRM request.
- `pay_mode = credit` for a card or UPI order the customer already paid.
- Two copies of sale math (`BillRules` / `SaleReturnRules` and `ReportRules` / `DashboardRules`).
- Permission keys that no service reads (`support:read`, `support:write`, `users:*`, `inventory:export`, `distributors:delete`).
- Controllers that rebuild a JSON tree from multipart fields (`EmployeeController`, `DoctorController`, `PharmacyApplicationController`).
- The skill text that says production has no database, no Flyway, and no Spring Security. Production opens Postgres, runs Flyway, and installs `JwtFilter`.
- Secrets that ship inside `application-local.yml` and `application-identity-it.yml` in `src/main/resources`.
- WhatsApp-product names, vendor SDKs, and package names from the generic Java guide. Cashfree, FCM, Telinfy, Resend, and S3 stay, behind ports.

---

## 2. Target stack

| Concern | Choice for the new pharmacy server |
|---|---|
| Language | Java 21 |
| Framework | Spring Boot 3.5.x, MVC. Do not jump to Boot 4 in the same rewrite. |
| Build | One Maven module, committed `./mvnw`. Spotless with the formatter the team will actually run. |
| Operational database | PostgreSQL. Flyway `classpath:db/migration`. Version numbers stay one global sequence. |
| Medicine master | A second database, `medicine_data`, with its own Flyway location `classpath:db/catalog`. Do not merge the two version sequences. V1–V4 exist in both. |
| Persistence | Repositories behind interfaces. SQL stays explicit for stock, bills, and reports. Add JPA only for a new aggregate that is a simple row, and only after the first vertical slice is live. `ddl-auto` stays off. |
| Cache | Redis for rider presence, rate limits, and OTP send caps. The system of record stays in Postgres. |
| Auth | The current model: short JWT (`sub` only), rotating refresh token stored as a hash, permissions read from the database. Spring Security filter chain. Method security is optional. The service still checks the fine permission. |
| Passwords / PIN | PIN stays 4 digits for the counter, with a lockout. BCrypt. OTP stays 6 digits, hashed, with a send cap and an attempt cap that a resend does not reset. |
| HTTP errors | `ProblemDetail` (`application/problem+json`) and `requestId`. One advice. Do not introduce a second envelope while the current apps are the clients. |
| HTTP docs | springdoc, tagged by capability. Public routes are the exception list in security config. |
| Background locks | ShedLock, JDBC provider, for the offer sweeper and the idle sweeper. |
| Files | S3 (or compatible) through a port. Write the new object, commit the row, delete the old object after commit. |
| Metrics | Actuator health and info, then Prometheus once a queue or Cashfree timer exists. |
| Logs | SLF4J. JSON on the production profile. MDC: `requestId`, `accountId`, and on schedulers `schedulerName`. |
| Tests | JUnit 5 and AssertJ for rules. MockMvc for the HTTP edge. Testcontainers PostgreSQL for `*IT`. An architecture test for the package law. |
| Money | `numeric` at scale 2 in the database. JSON money is a string at scale 2. Whole rupees (distributor ledger, rider wallet) are named as rupees in the field. Credits are named as credits. |

Zone for “today”, expiry month, and invoice dates is `Asia/Kolkata`. Put that in one clock. Do not call `LocalDate.now()` inside a rule.

---

## 3. Who the product serves

Medmate’s pharmacy server is a retail-and-hospital pharmacy CRM with a customer app and a rider app on the same process.

| Actor | Account type | What they are for |
|---|---|---|
| Platform admin | `admin` | Bootstrap, final pharmacy approval, owner block, fleet insight, coupons, app sections, rider review, work rates |
| Platform staff | `staff` plus a subtype | `compliance` reviews applications. `pharmacist` reviews prescriptions and medicine requests. `support` answers cases. `sales` maintains the catalog and prep sheets. `finance` is a subtype with no ledger of its own |
| Pharmacy owner | `pharmacy`, role `owner` | Onboarding, PIN, every permission, staff accounts |
| Pharmacy staff | `pharmacy`, role `staff` | Only the permission keys they hold, and only after the pharmacy is `approved` |
| Customer | `customer` | Created on first OTP login. Shops, uploads prescriptions, tracks a dose, never sees the counter CRM |
| Rider | `rider` | Created on first OTP login. Onboards, goes online, delivers one order at a time |
| Anonymous | none | OTP, PIN login, refresh, public catalog search, public leads, Cashfree webhook and return, the two websocket paths (they authenticate on the first frame) |

There is no `X-Pharmacy-Id`. The pharmacy id is the owner’s pharmacy or the staff membership loaded with the account. Customers, riders, and platform users have a null pharmacy id. A staff action that targets another pharmacy is forbidden.

Two pharmacies can exist in the product sense:

- `pharmacy_type = pharmacy` — counter, stock, purchase, CRM, online orders.
- `pharmacy_type = hospital` — those, plus departments, doctors, and wards.

A retail pharmacy receives 403 on doctor, department, and ward routes.

---

## 4. How the business runs

These five flows are the product. A module that does not sit on one of them is a master, a report, or a gap.

### 4.1 Outlet onboarding

```text
OTP signup (pharmacy) → application + licence files
  → pending_compliance → compliance approve → pending_admin
  → admin approve → owner sets PIN → staff can trade
```

A later change to GSTIN, PAN, drug licence, FSSAI, trade licence, pharmacist name, or those files sends the outlet back to `pending_compliance`. Staff of that outlet then fail the approval gate. Invoice signature replacement does the same.

Block is separate. An admin can disable the owner. Staff of a blocked owner cannot sign in. The owner can still OTP and refresh, which is how they learn they are blocked.

### 4.2 Purchase to shelf

```text
Catalog search (medicine_data)
  → purchase against an active distributor (supplier invoice = receipt)
  → inventory_product snapshot + inventory_batch (paid + free)
  → distributor ledger (integer rupees, GST on paid qty only)
  → optional rack, reorder level, HSN, online MRP and online price
```

There is no purchase order and no separate goods-receipt. `purchase.code` (`PUR-…`) is what the purchase report labels “GRN”. A purchase return (`RET-…` in the purchase-return table) takes units off the batch and posts a ledger credit.

Prep sheets are a platform sales user’s draft CSV. They do not become a purchase.

### 4.3 Counter sale to patient

```text
Cashier picks batch → offer off MRP → line discount → bill discount
  → stock decrement → invoice number → bill (channel counter)
  → CRM later reads that bill by 10-digit phone
```

Credit (`pay_mode = credit`) is udhaar. It is refused for the names `Walk-in` and `Kiosk (self-order)`. A repayment is a later CRM write. Loyalty points are `floor(spent / 100)` and a redemption burns up to 50 points without changing a bill. Reminders and campaigns insert a row and do not send WhatsApp or SMS.

GST on the shelf price is inclusive. Reports back-calculate taxable value. Purchase GST is added on top of rate. Reports then halve the tax into CGST and SGST. There is no IGST, no IRN, and no place of supply.

### 4.4 Online order to the door

```text
Cart (lines, pharmacies, coupon, COD|CARD|UPI, INSTANT|STANDARD, optional approved upload)
  → checkout
       COD: one order per pharmacy, cart cleared
       CARD/UPI: one PAYMENT_PENDING order, Cashfree session, cart cleared
  → paid: split into one order per pharmacy
  → PRESCRIPTION_PENDING if any line requires a prescription (platform pharmacist)
  → CONFIRMATION_PENDING
  → pharmacy accept: FIFO batches, decrement stock, write bill channel=online, open rider offers
  → rider offer waves → claim → arrived at pharmacy → parcel photo → on the way
  → arrived at customer → delivery OTP → COD UPI QR if needed → DELIVERED → rider earn
```

Order statuses: `PAYMENT_PENDING`, `PRESCRIPTION_PENDING`, `CONFIRMATION_PENDING`, `ASSIGNING_RIDER`, `RIDER_ASSIGNED`, `RIDER_ARRIVED_PHARMACY`, `RIDER_ON_THE_WAY`, `RIDER_ARRIVED_CUSTOMER`, `DELIVERED`, `CANCELLED`.

Payment statuses: `NOT_REQUIRED`, `PENDING`, `PAID`, `FAILED`, `REFUNDED`.

Customer cancel is allowed only before pharmacy accept. Accept is the moment stock leaves and the tax invoice is written. A prepaid cancel refunds the payable minus the platform fee. COD is not refunded. Nothing refunds after `DELIVERED`.

The online bill stores card and UPI as `pay_mode = credit` and the name `Online customer`. CRM then treats that paid order as money owed. That mapping is the first defect to remove in the new server.

### 4.5 Hospital stay

```text
Ward (capacity, held beds, daily rate) → admission (UHID, one open stay)
  → transfer (bed label) → discharge (rate × ceiling-days, one pay mode)
```

Discharge does not write a tax invoice, does not prorate a transfer, and does not add medicines. The doctor on the admission is a string. The doctor master is a different module. This flow is a bed board, not hospital billing.

### 4.6 What does not connect, and should

| From | To | Today | The new server |
|---|---|---|---|
| Online bill | Patient CRM | Phone on the bill, card/UPI stored as credit | A tender field: `paid_online` vs `udhaar`. CRM reads tender. |
| Prescription upload | Order prescription gate | Two queues. An approved upload does not approve the order | One prescription decision, referenced by the order |
| Care dose board | Push / CRM adherence | A boolean and a log row. Nothing sends | A reminder row with `run_at`, claimed by a worker, then push or SMS |
| Ward discharge | Billing | A settled amount on the admission | A bill, or an explicit “not a tax invoice” receipt with its own series |
| Employee pharmacist | Pharmacy `pharmacist_name` | Two strings | One person record the drug licence points at |
| Doctor | Prescription and admission | Not linked | Optional `doctor_id` on the admission and on a prescription |
| Coupon redemption | Checkout | Table exists, no insert | Insert in the checkout transaction |
| Wallet debit | Checkout | Quote exists, checkout only grants +15 credits | Spend in checkout, or remove the quote |
| Prep CSV | Purchase | No importer | Either import into a draft purchase or stop calling it inventory prep |
| Customer account | Counter patient | Different keys (account id vs 10-digit phone) | A link table when the phones match. Do not merge the rows blindly |

---

## 5. Current shape

```text
HTTP controller  →  *Service (auth + rules + SQL)  →  *Store (JdbcClient)
                         ↘ *Rules (pure)             ↘ another module’s tables
identity filters sit in front of every secured route
catalog SQL uses a second DataSource
```

```mermaid
flowchart TB
  subgraph clients [Clients]
    desk[Pharmacy desk]
    cust[Customer app]
    rider[Rider app]
    admin[Platform admin]
  end
  subgraph process [pharmacy_server_app]
    filters[JwtFilter and PharmacyGateFilter]
    idn[identity]
    trade[stock distributors offers billing expenses]
    crmbox[crm reports dashboard oversight]
    hosp[departments doctors wards employees]
    shop[customer coupons cart orders prescriptions care]
    move[riders notifications support leads]
    cat[catalog]
  end
  pg[(pharmacy_server)]
  med[(medicine_data)]
  clients --> filters --> process
  idn --> pg
  trade --> pg
  crmbox --> pg
  hosp --> pg
  shop --> pg
  move --> pg
  cat --> med
  shop --> cat
  trade --> cat
```

Maven edges that carry behaviour, beyond `shared` and `identity`:

| Module | Also depends on |
|---|---|
| stock | distributors, catalog |
| offers | stock |
| billing | stock, offers |
| crm | billing |
| dashboard | reports |
| doctors | departments |
| oversight | reports, dashboard |
| prep | catalog |
| customer | catalog, stock |
| coupons | customer |
| cart | customer, coupons, stock, catalog |
| care | customer, catalog |
| prescriptions | customer, catalog, stock, cart |
| orders | customer, catalog, cart, billing, riders |

SQL crosses those edges without a Java dependency. Reports read bills, purchases, expenses, and offers. Oversight reads support, CRM, employees, and distributors. Distributors read purchase tables. Riders read `customer_order`. Orders read `prescription_upload` and `bill`. Push reads `customer_privacy` and `rider_profile`. A package move will not make those reads fail at compile time.

Runtime cycles that already work only because everything is one classpath:

- Cart declares `CartPrescriptionReader`. Prescriptions implements it. Prescriptions depends on cart. Cart does not depend on prescriptions.
- Orders calls riders. Riders reads `customer_order`.
- Stock calls the distributor store. Distributors reads purchase tables.

Profiles: the default process has no database and permits every request, and the feature beans are absent. `local`, `prod`, and `identity-it` open both databases, run Flyway, and install the JWT chain. About 170 types are limited to those three profiles.

Uploads: S3 when `medmate.uploads.bucket` is set, otherwise a map in memory. Support chat images are `bytea` on the message, not S3. Presigned URLs last 15 minutes.

Jobs: ride-offer sweep every 2 seconds, rider idle sweep every 60 seconds. No cron, no ShedLock, no queue table.

---

## 6. Target shape

```text
HTTP feature  →  application service  →  domain rules + repository
                                  ↘
                                    ports → infrastructure
shared has errors, paging, clock, and principal. It has no business rules.
```

```mermaid
flowchart LR
  Client --> Feature
  Feature --> Application
  Application --> Domain
  Application --> Persistence
  Application --> Ports
  Ports --> Infrastructure
  Persistence --> Domain
```

### Dependency law

| Package | May use | Must not use |
|---|---|---|
| `feature` | `application`, `shared` | repositories, domain rows, S3, Cashfree, FCM |
| `application` | `domain`, repository interfaces, ports it owns, `shared` | HTTP types, servlet APIs, vendor SDKs |
| `domain` | JDK | Spring Web, JDBC, vendor SDKs |
| `persistence` | `domain`, SQL | `feature`, vendor SDKs |
| `infrastructure` | ports, `shared` | `feature`. It does not decide a discount or a status |
| `shared` | JDK, `ProblemDetail`, SLF4J | services, stores, entities |

`feature` maps the body to an input record, calls one service method, and maps the output to the HTTP body. The pharmacy id comes from the principal.

Enforce this with an architecture test. A review comment is not enough.

### Package layout

```text
in.medmate.pharmacy
├── PharmacyApplication.java
├── feature/{capability}/          {Capability}Controller, dto
├── application/{capability}/      services, guards, ports, input and output records
├── domain/{capability}/           rules, statuses, money types
├── persistence/{capability}/      repositories, SQL
├── infrastructure/
│   ├── security/                  JWT filter, pharmacy gate, principal
│   ├── scheduler/                 ShedLock jobs
│   ├── storage/                   S3
│   ├── catalogdb/                 second DataSource and catalog Flyway
│   └── external/                  cashfree, fcm, sms, mail, maps
└── shared/
    ├── web/                       ProblemDetail handler, page, day range
    ├── security/                  Current principal
    └── clock/                     Asia/Kolkata
```

One capability folder per row in section 7. Do not recreate 27 Maven modules. Do not put every service in one `service` package.

### One request

1. The JWT filter loads the account and stores the principal. The pharmacy gate rejects an unapproved pharmacy on trading routes.
2. The logging filter sets `requestId` and `accountId`, and clears them in `finally`.
3. The controller validates the body and passes server-resolved ids into one service method.
4. The service checks the permission key, locks the pharmacy row when it allocates a code or a bill number, mutates through a repository, and returns an output record.
5. Push, mail, and websocket publish run after commit.
6. `ApiProblem` and validation failures become one `ProblemDetail`.

### Capabilities, grouped the way the business works

| Bounded context | Capabilities | Current modules |
|---|---|---|
| Tenancy | identity | identity, app security |
| People at the outlet | employees, doctors, departments | employees, doctors, departments |
| Hospital stay | wards | wards |
| Master data | catalog | catalog |
| Procurement and shelf | distributors, stock, offers, prep | distributors, stock, offers, prep |
| Counter money | billing, expenses | billing, expenses |
| Patient relationship | crm | crm |
| Insight | reports, dashboard, oversight | reports, dashboard, oversight |
| Customer | customer, coupons, cart | customer, coupons, cart |
| Clinical request | prescriptions, care | prescriptions, care |
| Fulfillment | orders, riders, notifications | orders, riders, notifications |
| Platform help and demand | support, leads | support, leads |

---

## 7. Module by module

Each section states why the module exists, what creates its data, what it stores, what it calls, and what the new server should change. Routes are the production surface. Field-level contracts stay in `docs/modules/<name>.md` and `docs/modules/_api-catalog.md`.

### 7.1 shared

**Need.** One error shape, one page size, one calendar, and the words push notifications use.

**Created by.** Nothing is stored.

**Holds.** `ApiProblem`, `ApiExceptionHandler`, `ProblemResponses`, `PageQuery` (page 1, size 25, max 100), `DayRange` (`Asia/Kolkata`), `RequestIds`, push copy types.

**Links.** Every module.

**New server.** Keep it as `shared`. Add the clock here. Do not put permission keys or money rounding here. Support’s second exception handler goes away. Catalog’s extra 404 properties go away.

### 7.2 identity

**Need.** An Indian pharmacy cannot buy or sell until the outlet is known: GSTIN, PAN, drug licence, FSSAI, trade licence, a named pharmacist, a map pin, and a human approval. The same module decides who may act for that outlet, and it signs in customers and riders.

**Created by.** OTP signup creates the owner and a pharmacy in `incomplete`. Submit moves it to `pending_compliance`. Compliance and admin decisions append `review_decision`. PIN set writes `pin_credential`. Owner creates staff (`pharmacy_membership`, `pharmacy_permission`, a PIN). Admin bootstrap creates the first `admin` with a shared secret, and does not issue a session.

**Stores.** `account`, `pharmacy`, `pharmacy_hours`, `pharmacy_document`, `pharmacy_membership`, `staff_subtype`, `pharmacy_permission`, `pin_credential`, `otp_challenge`, `refresh_session`, `review_decision`, `pharmacy_block_request`.

**Routes.**

| Area | Paths |
|---|---|
| Session | `POST /auth/otp/send`, `/auth/otp/verify`, `/auth/pin`, `/auth/pin/set`, `/auth/refresh`, `/auth/sign-out`, `/auth/admin-bootstrap` |
| Outlet | `POST|GET /pharmacy/application`, `GET /pharmacy/verification`, `POST /pharmacy/profile`, `GET|POST /pharmacy/invoice-settings`, `GET /pharmacies/{pharmacyId}/documents/{slot}` |
| People | `GET|POST|PATCH /staff`, `GET|POST|PATCH /pharmacy/staff` |
| Platform | `GET|POST /pharmacy-applications…`, `GET|POST /pharmacy-owners…` block and unblock |

**Rules worth keeping.** Indian mobile `+91`. OTP 10 minutes, 5 attempts, purposes `login`, `signup`, `pin_reset`. Approved pharmacy with a PIN is sent to PIN login and is not texted. PIN is 4 digits, pharmacy only. GSTIN and PAN are format checks. Seven opening days. Licence file change re-opens compliance. `low_stock_alerts` cannot be turned off. Invoice prefix is 1–16 of letters, digits, and hyphen.

**Links.** Document store, SMS, mail. Exposes `Access`, `AccountDirectory`, and `PharmacyStore` to every other module. `JdbcInvoiceNumbers` only reads the prefix. Billing owns the sequence.

**New server.**

- Add a PIN lockout and an OTP send cap. A resend must not reset the guess count.
- Stop shipping the local JWT secret and the bootstrap token inside the jar.
- Make `users:*` real or delete the keys. Staff management is owner-only today, and the keys are unused.
- Write the new licence file, commit, then delete the old object.
- Put OTP delete and session issue in one transaction.
- Leave TDS, TCS, and e-invoicing flags as flags until a finance slice calculates them. Do not pretend the boolean is an IRN.
- Drug licence needs an expiry date and the pharmacist as a person, when that product decision is made. Until then, keep the current required strings.

### 7.3 employees

**Need.** The outlet’s staff file: role, a salary figure, bank details, and scans. This is not the login account. A pharmacist licence scan lives here and is not tied to `pharmacy.pharmacist_name`.

**Created by.** Owner or staff with `employees:create`. Codes `EMP-001` under a pharmacy row lock. Setting `inactive` requires `employees:delete`. There is no DELETE route.

**Stores.** `employee` (primary key pharmacy + code), `employee_document`. Photos and files in object storage.

**Routes.** `GET|POST|PATCH /pharmacy/employees`, `GET /pharmacy/employees/{code}`, photo and document bytes.

**Links.** Pharmacy name and logo for the workplace header. No link to `department`, payroll, or `account`.

**New server.** Keep the directory. Do not build payroll in this slice. Store PAN and Aadhaar as sensitive fields that a list response does not return. Stop attaching 15-minute document URLs to the list. Map the pharmacist position to the outlet’s named pharmacist only after identity grows a person id. Department stays free text until a retail outlet is allowed to use the hospital department tree.

### 7.4 departments

**Need.** A hospital groups doctors into a tree (ICU, maternity). The live ward table does not point at a department. Doctors do.

**Created by.** Hospital pharmacy, `departments:create`. Code unique per pharmacy, case-insensitive. Parent must be the same pharmacy. Cycles are rejected in memory.

**Stores.** `department` with a self foreign key `ON DELETE RESTRICT`.

**Routes.** `GET|POST /pharmacy/departments`, `GET|PATCH /pharmacy/departments/{id}`. List is also allowed for someone who can create or update a doctor, so the doctor form can pick a parent.

**Links.** `DoctorStore` reads `DepartmentStore`. Wards do not.

**New server.** Keep the tree for hospitals. One `requireHospital` guard, shared with doctors and wards. Deactivate must say what happens to doctors already on that department (today they stay). No cost centre until finance asks.

### 7.5 doctors

**Need.** A hospital pharmacy records who may be named on a stay: registration, workplace, consultation windows and fees, department.

**Created by.** Hospital pharmacy, `doctors:create`. At least one window. Fee is a display amount. Document verification status is set by the same user who uploads the file.

**Stores.** `doctor`, `doctor_window`, `doctor_document`. `department_id` `ON DELETE RESTRICT`.

**Routes.** `GET|POST|PATCH /pharmacy/doctors`, photo and document bytes. JSON and multipart.

**Links.** Departments and pharmacy type. Ward admissions store a doctor name, not `doctor.id`. Prescriptions and bills do not read this table. Online bills set `prescribed_by` null.

**New server.** Keep the master. Add an optional `doctor_id` on admission when the name matches. Do not invent appointments, slot capacity, or a consultation invoice until a clinic product asks. Registration number stays a string. The uploader must not be the only verifier if the status is shown to patients. That status can stay an internal note.

### 7.6 wards

**Need.** A hospital bed board: how many beds, which are held, who is admitted under a UHID, and a room-rent figure when they leave.

**Created by.** `V26` replaced an earlier bed-and-segment model. The live model is a ward with a bed count and an admission row. Bed identity is the label `{code}-{n}`. Held beds are the highest numbers. One open stay per UHID per pharmacy.

**Stores.** `ward`, `admission`. Status `admitted|discharged`. Payer `self|insurance`. Pay mode `cash|upi|card|insurance`.

**Routes.** `GET|POST|PATCH /pharmacy/wards`. `GET|POST /pharmacy/admissions`, `POST …/transfer`, `POST …/discharge`.

**Rules worth keeping.** Stay length is the ceiling of elapsed time in days, minimum 1. Charge is current ward daily rate times days, half up. A positive charge needs a pay mode. Transfer onto another ward rewrites the bed label. Shrinking capacity fails if an occupied bed would fall off.

**Links.** Pharmacy type and the row lock. No bill, no stock, no CRM patient, no doctor id.

**New server.** Keep the board. Discharge should write a receipt the reports can see, with its own series, or it should stay labelled “not a tax invoice” in the API. Do not silently create a GST bill. Store the rate used for each segment if transfers must prorate. Return `payMode` and `dischargedAt` on the admission the client already stored. Insurance remains a label until a TPA amount exists.

### 7.7 catalog

**Need.** The platform’s drug and FMCG master: name, pack, catalog MRP, whether a prescription is required, composition, categories. A pharmacy does not stock this database. A purchase copies a snapshot.

**Created by.** Platform `sales` staff, and only when `medmate.catalog.url` is set. Public search needs no auth.

**Stores.** In `medicine_data`: `drugs` and children (ingredients, safety, facts, uses, side effects, questions, interactions, images, categories), `otc_fmcg` and its children. `prescription_required` is a boolean. There is no schedule H/H1/X, no HSN, no GST.

**Routes.** `GET /api/search`, `GET /api/products`, `GET /api/products/{id}` are public. `GET|POST|PUT /api/v1/catalog…` are sales staff.

**Links.** Stock, prep, customer shelf, cart, care, and prescription review read it. Billing does not.

**New server.** Keep the second database and the separate Flyway location. Add schedule class and HSN on the master when compliance asks, and copy them onto `inventory_product` at purchase time. Do not block a sale on a field the master does not have yet. Search must not return 200 when a query arm timed out and dropped rows. `JdbcCatalogStore` is about 1,700 lines. Split read models (search, admin list, product by id) before adding columns.

### 7.8 distributors

**Need.** Who the pharmacy buys from, and how much it owes them.

**Created by.** `distributors:create` assigns `DST-###`. Opening balance locks after the first ledger line. Stock posts `purchase` and `return`. This module posts `payment` only. A payment cannot exceed outstanding.

**Stores.** `distributor`, `distributor_transaction` (`purchase|payment|return`, whole rupees). Payment terms are labels (`Advance`, `On delivery`, `7 days credit`, `15 days credit`, `30 days credit`, `45 days credit`). They do not compute a due date.

**Routes.** `GET|POST|PATCH /pharmacy/distributors`, `GET|POST …/payments`. `distributors:delete` has no route.

**Links.** `purchase` foreign key. Reports and oversight read the ledger. Outstanding is opening plus purchases minus payments minus returns.

**New server.** Keep the ledger in whole rupees until finance moves the purchase ledger to paise, and change both together. Name the unit on the API. Delete the unused delete permission or add the route. Due dates can wait. A distributor drug-licence expiry can wait. Do not let a purchase post against an inactive distributor. That rule already exists. Keep it in the purchase use case, not only in the distributor form.

### 7.9 stock

**Need.** The shelf: supplier receipt, batches, racks, reorder, HSN, and the price the app sells at. Counter and online both sell these batches.

**Created by.** `POST /pharmacy/purchases` writes the purchase, adds `qty + free_qty` to the batch, and posts the distributor ledger. The first receipt sets `reorder_level` to 20. A later receipt overwrites expiry, rate, MRP, GST, and `prescription_required` on that batch key. It does not reset reorder.

**Stores.** `purchase`, `purchase_line`, `purchase_return`, `purchase_return_line`, `inventory_product`, `inventory_batch` (primary key pharmacy + product + batch), `rack`. HSN is added by billing migration `V74`. Online price by `V34`.

**Routes.** Purchases and returns. Inventory list, patch reorder, HSN, online price, racks, location, bulk location. `GET /pharmacy/medicines/search` and `POST /pharmacy/medicines/validate` read the catalog.

**Rules worth keeping.** GST slabs 0, 5, 12, 18. Free qty is stock and is not taxed. Ledger is taxable plus GST, rounded to a rupee, posted when at least 1. Same product and batch on one invoice must share expiry, rate, MRP, and GST. Invoice date cannot be after today. HSN is 4 or 6 digits or blank. Online price cannot exceed online MRP. Expiring means qty above zero and expiry from this month through this month plus 4. The current month is still sellable on the counter.

**Links.** Distributors, catalog, billing (`CounterStock`), cart and customer shelf (online price), reports.

**New server.**

- Add an `inventory_movement` row for every purchase, purchase return, sale, sale return, and online accept. COGS and recall need the rate at the time of the movement. Today a later purchase overwrites `inventory_batch.rate` and historical profit changes.
- Counter sale keeps cashier-chosen batch. Online accept keeps earliest-expiry, and it must refuse an expired batch and a null GST the way the counter does.
- `low` on the list includes zero stock. The pure rule `InventoryRules.low` does not. Pick one and use it on the dashboard too.
- There is no negative stock. Keep that.
- Purchase order and a separate GRN are a later slice. Do not rename `PUR-` to a real GRN until the documents differ.

`StockService` is about 900 lines and `StockStore` about 1,000. Split purchase, batch, and rack use cases when moving them.

### 7.10 offers

**Need.** A promotion the counter applies automatically. The cashier does not type the code. The best saving wins.

**Created by.** `offers:create`. Internal id `OFR-###`. The body `code` is stored uppercased and is not consulted at sale time.

**Stores.** `offer` (`pct|flat`, scope `all|product`), `offer_code`. The `online` column was dropped.

**Routes.** `GET|POST|PATCH|DELETE /pharmacy/offers`.

**Links.** `BillRules.winner` and the rate-list report. Cart pricing uses `online_price`, not this table. A percent above 100 is rejected in `OfferRules`.

**New server.** Keep counter offers off MRP. Put the winner rule in one domain type that billing and the rate list both call. Add a date window only when a merchant asks. Do not merge offers with customer coupons. Coupons are typed codes with a scope of pharmacies. Offers are automatic counter markdowns.

### 7.11 billing

**Need.** The tax invoice: counter sale, sale return, and the invoice written when a pharmacy accepts an online order.

**Created by.** `POST /pharmacy/bills` locks the pharmacy, prices, decrements batches, allocates the number, inserts the bill. Sale return increments the same batches and writes `sale_return` (`RET-###`, a different sequence from purchase returns). `OnlineInvoiceService.create` has no controller. `StaffOrderService` calls it on accept.

**Stores.** `bill_counter`, `bill`, `bill_line`, `sale_return`, `sale_return_line`. Channel `counter|online`. Pay mode `cash|credit`. Patient phone is 10 digits.

**Rules worth keeping.** One invoice series. Staff line-discount cap 10 percent. Owner cap 100. Duplicate product and batch on one bill merge quantity. Prescription-required lines need `prescribedBy` and `prescriptionNumber` on the counter. Unit price cannot fall to zero or below batch rate when rate is positive. Bill-level extra cannot push payable under the cost floor. Sale-return money is the line’s share of the payable, in paise, with the remainder on the first units.

**The defect.** Online `CARD` and `UPI` are stored as `credit`. COD is `cash`. The header payable includes a fee share that the lines do not explain. `prescribed_by` is null, so the sale counts as non-prescription in CRM.

**Links.** Stock, offers, identity prefix, orders, CRM (`JdbcPatientBills`), reports.

**New server.** One sale use case with two channels. Tender is `cash`, `udhaar`, `card`, `upi`, `cod`. CRM outstanding reads `udhaar` only. Persist fee and discount so line amounts add up to `bill.payable`. Freeze batch rate on the line for COGS. Keep the cost-floor rule. Do not add e-invoice IRN in the first slice. Leave `e_invoicing` as a pharmacy flag until a gateway exists.

### 7.12 expenses

**Need.** Operating costs for the P&L: rent, salary, and the rest, with an inclusive GST slice. They do not move stock.

**Created by.** `expenses:create`. Number `EXP-1001` upward. Date cannot be after today. GST may be 0, 5, 12, 18, or 28. Sale and purchase GST do not allow 28.

**Stores.** `expense`.

**Routes.** `GET /pharmacy/expenses`, `GET …/export` (CSV text inside JSON), `POST /pharmacy/expenses`.

**Links.** Reports and dashboard. Expense GST is not in the purchase GST report.

**New server.** Keep the book. Use the same GST set as purchases unless a real 28 percent expense exists, and then document it. Export can be `text/csv` like reports. “Raw material” must not pretend to be stock.

### 7.13 reports

**Need.** The pharmacist’s and the owner’s worksheets: GST, profit, stock, and who owes money. Figures are computed from bills, returns, purchases, expenses, stock, offers, and repayments. Several reports ignore the date range and say “as of today”.

**Created by.** Nothing. `GET /pharmacy/reports/{id}` and `GET …/export` (`text/csv`). Permission `reports:read` and `reports:export`. Unknown id is 404.

**The 23 ids.** `gstr1`, `gstr2`, `gstr3b`, `pnl`, `sales-summary`, `audit-trail`, `bill-wise-profit`, `cash-bank`, `daybook`, `expense-category`, `expense-transaction`, `purchase-summary`, `item-by-party`, `party-by-item`, `item-sales-purchase`, `low-stock`, `rate-list`, `stock-detail`, `stock-summary`, `receivable-ageing`, `party-ledger`, `party-outstanding`, `sales-category-wise`.

**Rules worth keeping.** Sale GST is backed out of an inclusive price. Purchase GST is added on rate, free qty excluded. CGST and SGST split the tax, SGST takes the remainder paise. Ageing buckets `0–30`, `31–60`, `61–90`, `90+`. Credit outstanding walks bills, then refunds, then repayments.

**Links.** Reads stock, billing, distributors, offers, expenses, CRM repayments. Dashboard and oversight recompute or parse the same numbers. `ReportRules` is about 1,800 lines.

**New server.** One read model for a sale line and one for a purchase line, shared with dashboard and oversight. COGS uses the rate frozen on the movement, not the live batch. These reports are management worksheets. Label them that way until they are a filed GSTR. Add distributor ageing when the purchase ledger has due dates. Do not parse report cell text in oversight. Return structured totals.

### 7.14 dashboard

**Need.** The pharmacy home: today, this month, credit dues, stock risk, a chart.

**Created by.** `GET /pharmacy/dashboard?range=7d|30d|12m`. Any approved pharmacy member, not only `reports:read`.

**Links.** `ReportStore.load` and a second copy of the movement math in `DashboardRules` (about 680 lines).

**New server.** Call the same read model as reports. Expiring stock should match the stock screen: current month through plus 4, and expired listed apart. The dashboard today folds already-expired batches into “expiring”. Show distributor dues beside patient dues.

### 7.15 oversight

**Need.** A platform view across outlets: who is approved, who has gone quiet, support speed, and a ranking, plus one outlet’s commercial snapshot.

**Created by.** `GET /pharmacy-insights` and `GET /pharmacy-insights/{id}`. Platform only.

**Links.** Reads pharmacy flags, reviews, support cases, bills, distributor balances, stock, racks, staff membership, CRM consent and campaigns, employees, offers. It calls report ids and then parses strings such as bill counts out of a cell.

**New server.** Keep it as a read model over the other contexts. Feed it structured totals. Counting `e_invoicing` or `loose_selling` is a count of flags, not proof those features run. Say that in the payload.

### 7.16 prep

**Need.** A platform sales user drafts a product and batch sheet and exports CSV. It does not receive stock and it is not a purchase order.

**Created by.** `PrepAccess` (platform `sales`). Rows belong to `account.id`, not a pharmacy. Lines replace wholesale, max 2,000. Export requires a complete row and a catalog id that resolves.

**Stores.** `prep_list`, `prep_line`.

**Routes.** `/api/v1/inventory-prep` create, list, get, rename, replace lines, delete, export.

**Links.** Catalog on export only. `POST /pharmacy/purchases` does not import the file.

**New server.** Either make export a draft purchase a pharmacy can accept, or rename the capability so operators do not treat it as stock. Do not leave a CSV as the integration.

### 7.17 crm

**Need.** The counter’s relationship with a person who bought medicine: who they are, what they owe, whether to call them back, and a simple loyalty balance. This is the medical CRM. It is not the customer app.

**Created by.** A patient appears when a bill has a 10-digit phone and the name is not `Walk-in` or `Kiosk (self-order)`. `Online customer` is kept, so prepaid app orders enter the directory. A profile row is written only when staff patch age, gender, blood group, conditions, allergies, note, or consent. Repayments, reminders, redemptions, feedback, and campaigns are explicit writes.

**Stores.** `patient_profile`, `credit_repayment`, `credit_repayment_counter`, `patient_reminder`, `loyalty_redemption`, `crm_campaign`, `patient_feedback`. The directory itself is not a table.

**Routes.** `GET /pharmacy/patients`, export, `GET|PATCH /pharmacy/patients/{phone}`, repayments, reminders, redemptions, feedback. `GET|POST /pharmacy/crm/campaigns`, `GET /pharmacy/crm/reminders`, `/feedback`, `/analytics`. Permissions `patients:read` and `patients:update`.

**Rules worth keeping.** Outstanding is credit-bill payable minus sale returns minus repayments (`cash|upi|card`). Points are `floor(spent / 100)`. Tiers from the point balance: New, Silver at 12, Gold at 50, Platinum at 120. Segments `high-value`, `lapsed`, `credit`, `new`, `regular`. Redeem burns `min(available, 50)` and does not discount a bill. Reminder kinds `refill`, `adherence`, `followup`, `winback`. Campaign channels `whatsapp` and `sms` are labels.

**What is unfinished.** `chronic` is a legal segment and is never assigned. `refillsDue` is hardcoded 0. Nothing sends the reminder or the campaign. Each request loads every sale for the pharmacy. A retried repayment inserts a second row. Campaign sales count a phone once per campaign whose segment matches today, not the segment on the day it was sent.

**Links.** `PatientBills` in billing. No call into orders, care, doctors, or notifications.

**New server.** This is the heart of the refactor.

- A `patient` row keyed by pharmacy and phone, created when the first included bill commits. Stop scanning every bill to draw the directory.
- Outstanding from `udhaar` tenders only, after the billing fix.
- A credit limit on the patient, checked by the counter sale.
- Reminders and campaigns become work-queue rows. A worker sends them. `sent_at` is the send time.
- Loyalty either reduces a future bill or it is described as a stamp count. Do not leave a burn that changes nothing.
- Record who exported the directory.
- Idempotency key on repayment.
- Link to `customer_account` when the phone matches. Clinical notes on the app (care) and clinical notes on the counter (CRM) stay separate until a consent row says they may be read together.

### 7.18 customer

**Need.** The person in the app: profile, privacy flags, delivery addresses, a credit wallet, nearby pharmacies, a pharmacy shelf, and the home banners staff edit.

**Created by.** The account is created by identity OTP. Profile, privacy, address, and wallet rows are created on first use. Partner interest is a form, separate from website leads. App sections are staff content.

**Stores.** `customer_profile`, `customer_privacy`, `customer_partner_interest`, `customer_delivery_address`, `customer_wallet`, `wallet_entry` (`order` +15, `referral` +100, `payment` unused), `app_section`, `app_section_category`, `app_section_category_image`.

**Routes.** `/api/v1/customer/profile`, privacy, addresses, wallet, catalog, nearby, `…/pharmacies/{id}/catalog`. Staff `/api/v1/app-sections`. Customer `GET /api/v1/customer/app-sections`.

**Rules worth keeping.** Address pincode is `560xxx` (Bengaluru). One selected address. Referral code attaches once. Nearby uses that address and pharmacy coordinates.

**Links.** Catalog and stock for the shelf. Cart and orders read addresses and the wallet. CRM does not read `customer_profile`.

**New server.** Profile delete must cover addresses, wallet, care, uploads, and partner interest in one decision: erase, or keep for a stated retention and say so. Wallet spend is part of checkout or the quote route goes away. Widen the pincode when the product leaves Bengaluru. That is a product decision, not a silent regex change. Home sections stay a content capability, not part of catalog.

### 7.19 coupons

**Need.** A code the customer applies: platform-wide or owned by one pharmacy. Distinct from counter offers.

**Created by.** Admin at `/api/v1/coupons`. Pharmacy at `/pharmacy/coupons` (`owner_pharmacy_id`). Preview does not redeem.

**Stores.** `coupon` (`pct|flat`, scope `all|selected`), `coupon_pharmacy`, `coupon_redemption`. Nothing inserts `coupon_redemption`.

**Routes.** Admin CRUD, pharmacy list and write, `GET /api/v1/customer/pharmacies/{id}/coupons`, `POST /api/v1/customer/coupons/preview`.

**Links.** `CartService` calls `quoteFor`. Checkout copies the code onto the order.

**New server.** Insert the redemption in the checkout transaction and enforce `max_redemptions` and `max_per_customer` there. Banner files need a URL the memory store and S3 can both serve. One `CouponService` can stay if quote, pharmacy write, and admin write are three methods with one rule type.

### 7.20 cart

**Need.** The basket before money moves: lines, which pharmacies will fulfil them, coupon, pay method, delivery speed, and an approved prescription.

**Created by.** The customer, one cart per account. Quantity 1–99. Checkout lives in orders and then clears the cart.

**Stores.** `customer_cart`, `customer_cart_line`, `customer_cart_pharmacy`. Fees are config: handling, platform, tax, COD, instant (`medmate.cart.fees`).

**Routes.** `GET /api/v1/customer/cart`, put and delete lines, put pharmacies, put and delete coupon, put payment method, put delivery type, put prescription.

**Links.** Coupons, catalog, stock, addresses, nearby. `CashfreePayments` lives in this module and is used by orders.

**New server.** Cart is pricing and availability. Cashfree moves to `infrastructure.external.cashfree`. Checkout re-reads price and stock. It does not trust the cart total it showed a minute earlier. Reject an unknown pharmacy id with 400 before the foreign key becomes a 500. `CartService` is about 800 lines. Split quote from the mutations.

### 7.21 prescriptions

**Need.** Two ways a customer asks for a medicine the app cannot put straight in the cart: a photo of a prescription, or a named request. A reviewer binds catalog products. The customer then adds those lines to the cart. This does not place the order, and it does not fill the care dose board.

**Created by.** Customer upload (pdf, jpeg, png, webp, max 6 MB) or medicine request (`prescription` `required|not_required|unsure`, `timing` `asap|scheduled`). Reviewer decision writes lines or one product. Push follows.

**Stores.** `prescription_upload` (`pending|approved|rejected`) and lines. `medicine_request` (`pending|completed|rejected|cancelled`). No pharmacy id on the upload. Package `requests` lives in the prescriptions Maven module.

**Routes.** Customer `/api/v1/customer/prescription-uploads` and `/api/v1/customer/medicine-requests`. Review `/api/v1/prescription-uploads` and `/api/v1/medicine-requests`.

**Links.** Cart on “add to cart”. Catalog and “stocked somewhere this month” for the reviewer search. Orders have a second prescription gate on the order itself.

**New server.** One clinical-request capability with two kinds: file and named medicine. The order stores the request id and does not run a second, disconnected decision. Restrict who may open a file. Today any approved pharmacy member can read every customer’s upload. That is a privacy defect. Platform pharmacist, or the pharmacy the customer selected, and record the reviewer. Add an expiry date on the approval when a pharmacist must limit repeats. Schedule class still depends on the catalog.

### 7.22 care

**Need.** The customer’s home cabinet: family members, a typed prescription, a medicine schedule, and a 7-day dose board. This is adherence, which a pharmacy CRM promises and this server only stores.

**Created by.** The customer creates members and medicines. `customer_prescription` has readers and no production insert. Schedules copy unscheduled lines into medicines. Opening the board inserts doses for today and the previous six days. `taken` reduces `stock_units` on the care row only.

**Stores.** `customer_family_member` (one `self`), `customer_prescription`, `customer_prescription_line`, `customer_medicine`, `customer_medicine_time`, `customer_dose` (`pending|taken|skipped`). Dose unit `tablet|capsule|ml`. Food `before|after|any`.

**Routes.** `/api/v1/customer/family`, `/dosage`, `/medicines`, `/prescriptions`.

**Links.** Catalog when the medicine has a product id. No prescriptions module, no CRM, no push. `reminders` is a column.

**New server.**

- Add the missing prescription writer, or drop the routes until it exists.
- Dose status changes must be conditional (`WHERE status = expected`) so two taps cannot subtract stock twice.
- Store the units actually removed on the dose, and add that amount back on undo.
- A due dose with `reminders` true becomes a queue row and a push. That is the adherence product.
- “Refill soon” can create a CRM `refill` reminder only with consent and a phone match.
- Profile delete includes these rows.
- `CareRules` is about 970 lines. Keep the board math as a pure type. Move parsing next to the controller’s input records.

### 7.23 orders

**Need.** The online sale from checkout through the door: payment, prescription hold, pharmacy accept, rider assignment, OTP, and the tracking socket.

**Created by.** Checkout. Cashfree webhook, confirm, and the browser return settle payment. Pharmacy accept calls billing and opens offers. The offer sweeper (every 2 seconds) writes the next wave. The rider’s claim and the later posts move the status. Deliver credits the rider wallet.

**Stores.** `customer_order`, `customer_order_pharmacy`, `customer_order_line`, `customer_order_event`, `order_offers`, `rider_ride_offers`, `order_parcel_photo`, `order_handover`.

**Routes.** Customer checkout, list, get, cancel, payment, tracking. Pharmacy `/api/v1/pharmacy/online-orders`. Admin orders and order-prescriptions. Rider claim through deliver, plus ride-offer poll, approve, deny. `POST /webhooks/cashfree`. `GET /payments/cashfree/return`. WebSocket `/orders/track`.

**Rules worth keeping.** Online payable at least 1.00. One active order per rider. Arrive checks are within 0.1 km of the pin. Delivery OTP is 4 digits, 5 failures lock it. COD cannot complete until `payment_status` is `PAID`. Denial blocks that rider for 300 seconds. Offer waves `NEAR`, `WIDE`, `GRACE`, `WIDE_RETRY`. Customer cancel only from `PAYMENT_PENDING`, `PRESCRIPTION_PENDING`, or `CONFIRMATION_PENDING`. Accept does not need to restore stock on a later cancel, because cancel is then refused.

**The defect.** Cancel of a `PAYMENT_PENDING` order refunds only when Cashfree already reports paid. A success webhook that arrives after cancel finds an order that is no longer payable and does not refund. The customer can be charged for a cancelled checkout.

**Links.** Cart, addresses, wallet credit, billing invoice, rider live index, rider wallet, push, document store. `OrderService` is about 960 lines. `OrderStore` is about 1,200.

**New server.**

- Payment and cancel share one rule: a capture on a cancelled order is refunded. A cancel while a session is open either waits or is the defined winner.
- Reserve or re-check quantity at accept, and use the counter’s expiry and GST checks.
- Move Cashfree behind a port. Verify the webhook signature before any state change. Persist the event, commit, then do slow work.
- Tracking stays a socket if the rider app needs it. Publish location from a store both instances can read. Heartbeat stays configurable (`medmate.tracking.heartbeat-seconds`, default 25).
- Split the use cases: checkout, payment, pharmacy decision, rider trip, offer dispatch. Do not merge them back into one class.
- `orders` depends on `catalog` in Maven and does not import it. Drop that edge. Read the upload through the prescriptions port.

### 7.24 riders

**Need.** The person who carries the order: identity documents, approval, online or offline, a live position, pay rates, and a wallet of earnings.

**Created by.** OTP creates the account. The rider submits profile and documents (`incomplete` → `pending`). Admin approves or rejects. Presence goes online only when `approved` and not busy. Location pings are memory. Idle sweep (60 seconds) marks a rider offline after 180 seconds without a ping. Deliver, in orders, credits earn. Cashout inserts `requested` and never moves to paid.

**Stores.** `rider_profile`, `rider_document`, `rider_photo`, `rider_work_rates`, `rider_daily_bonus_stage`, `rider_wallet`, `rider_cashout`, `rider_wallet_entry` (`earn|cashout`). Document slots `aadhaar`, `pan`, `driving_licence`, `registration_certificate`, `insurance`. Partner type `DELIVERY_PARTNER|MEDMATE_EMPLOYEE`. Payout `bank|upi`.

**Routes.** `/api/v1/rider/profile`, presence, documents, photos, location, wallet, cashout, work rates. Admin `/api/v1/admin/riders` and `/api/v1/admin/rider-work-rates`.

**Links.** Orders call the live index and credit earn on deliver. This module reads `customer_order` for the busy map. Push on review.

**New server.** Presence and the last fix go to Redis or a table so a second instance can offer a ride. Cashout needs `requested|paid|rejected`. COD collected by UPI QR is not cash in the rider’s hand. Do not add a cash float until operations asks. Admin detail should not return identity numbers to a role that only needs approval status. `RiderRules` is about 800 lines. Keep onboarding validation as a pure type.

`RiderLiveHealth` in the app module is the actuator indicator that startup has loaded online riders and active orders. Keep that indicator next to the presence store.

### 7.25 notifications

**Need.** A device token for the customer app and the rider app, and a sender the other modules call after commit.

**Created by.** `PUT` saves a token. `DELETE` drops it. Producers today: order status, prescription and medicine-request decisions, rider review, COD collected, ride offer.

**Stores.** `device_push_token`. Audience `CUSTOMER|RIDER`. Platform `IOS|ANDROID`.

**Routes.** `PUT|DELETE /api/v1/customer/push-token` and the rider pair.

**Links.** `PushDispatch` after commit. It also reads privacy and rider profile. FCM credentials are `MEDMATE_FCM_CREDENTIALS_JSON`. Care and CRM do not publish.

**New server.** The port is `send(notice)`. The adapter is FCM. Copy the logging context onto the executor. Care reminders and CRM campaigns publish the same notice type. A missing credential logs once and skips. It does not fail the sale.

### 7.26 support

**Need.** A pharmacy owner, a customer, or a rider asks the platform for help. Platform support staff claim the chat. FAQs are global.

**Created by.** `POST /support/cases` inserts `waiting`. Claim moves `waiting` to `open`. Reply is allowed until resolved. There is no reopen. FAQ writes are platform support and admin.

**Stores.** `support_faq` (global), `support_case` (pharmacy id null for a personal case), `support_message` with optional image `bytea` (max 2 MB). Ticket numbers `TKT-{n}`.

**Routes.** `/support/faqs`, `/support/cases`, messages, claim, resolve. WebSocket `/support/stream` authenticates on the first frame.

**The mismatch.** Pharmacy permission keys `support:read` and `support:write` are unused. Pharmacy staff cannot open a case. Only the owner can. Admin can read and cannot reply. The hub is in-memory.

**Links.** Account display names. No order id and no bill id on a case.

**New server.** Either honour `support:*` for staff or delete the keys and document that the owner is the only pharmacy caller. A case may store an optional order id or bill number as text the user typed, verified against that pharmacy before it is stored. Images can stay `bytea` at 2 MB or move to object storage. Pick one. The socket registry must be per instance with a published event, or support stays single-instance on purpose and the deploy notes say so.

### 7.27 leads

**Need.** The public websites (`nammamedmate`, `medmatepharmacy`) capture contact, demo, early-access, and pharmacy-partner forms. This is demand, not a patient and not a customer account.

**Created by.** `POST /api/v1/leads` with no auth. Admin or staff subtype `support` list and mark `new|contacted`.

**Stores.** `website_leads`.

**Routes.** `POST|GET /api/v1/leads`, `GET|PATCH /api/v1/leads/{id}`.

**Links.** None to CRM or to `customer_partner_interest`.

**New server.** Keep it small. Add a rate limit on the public post. When a lead is `contacted`, that is a status, not a CRM patient. A pharmacy-partner lead can later start an identity application. Do not auto-create an outlet.

### 7.28 app

**Need.** The process: configuration, CORS, the datasource, the request id, actuator, and the full-process tests.

**Created by.** `MedmateServerApplication` scans `in.medmate.pharmacy_server`. `LocalDataSourceConfig` is the primary pool on `local`, `prod`, and `identity-it` (size default 16). Catalog pool is separate (default 12). `OpenSecurityConfig` permits everything on every other profile.

**Holds.** `RequestIdFilter`, CORS for the Medmate and localhost origins, rider-live health. No production controller. Test routes `/test/bad-request` and `/test/boom` live outside the scan package.

**New server.** One application class. Security config is always the real chain. A “no database” profile exists only for a health test and must not be the production default. Move `identity-it` YAML to test resources. CORS origins come from config. Websocket origins are configured with the same list. The current socket code uses `*`.

---

## 8. Business gaps to close in the new server

Severity here is product risk for a pharmacy CRM, not the full 498-row register. The register stays the engineering backlog. These are the ones that change money, privacy, or a clinical promise.

### Must fix before the new server takes a real order

| Gap | What happens today | What the new server does |
|---|---|---|
| Prepaid sale becomes udhaar | Card and UPI online bills use `pay_mode = credit`, and CRM adds them to debt | Tender `card` and `upi` are paid. Only `udhaar` is outstanding |
| Cancel versus capture | A late Cashfree success on a cancelled checkout is not refunded | The paid webhook on a cancelled order refunds. One winner |
| Online stock is looser than the counter | Accept can sell an expired batch and store null GST as 0 | The same expiry and GST checks as the counter, before decrement |
| Coupon limits | `coupon_redemption` is never inserted | Redemption is in the checkout transaction |
| Prescription files | Any approved pharmacy member can read every upload | Platform pharmacist, or the pharmacy the customer chose. Reviewer is stored |
| PIN and OTP | 4-digit PIN with no lock. OTP resend resets the guess count | Lockout and a send cap |
| Document replace | The old object is deleted before the new row commits | Write new, commit, delete old after commit |
| Account delete | Profile and privacy go away. Care, addresses, wallet, and partner phones stay | One erasure use case, or a written retention rule the code enforces |

### Must fix before calling CRM or care “clinical”

| Gap | Why it matters in a pharmacy |
|---|---|
| Reminders and campaigns do not send | A refill or adherence promise that only inserts a row trains staff to ignore it |
| `refillsDue` and `chronic` are always empty | The segments and the home summary lie |
| Two prescription decisions | The customer can be approved on an upload and still wait on the order |
| No schedule class | `prescription_required` cannot express Schedule H, H1, or X. Do not fake it with the boolean |
| Care has no prescription writer | The schedule-from-prescription API has nothing to schedule unless a test inserted the row |
| Dose stock races | Two “taken” taps can subtract twice. The cabinet count is the adherence signal |
| No audit of who read a patient | Conditions, allergies, and an export are health data |

### Fix when that product is actually sold

| Gap | When |
|---|---|
| E-invoice IRN, TDS, TCS | When `e_invoicing` or the tax flags must do more than display |
| Purchase order versus goods receipt | When the outlet receives goods against an order, not against the supplier invoice alone |
| Ward tax invoice and prorated room rent | When a hospital bills the stay from this server |
| Doctor on the prescription and on the admission | When the hospital wants a prescriber, not a name string |
| Payroll, PF, ESI | When employees stop being a directory |
| Rider cashout paid state, COD cash float | When finance pays riders from this ledger |
| Distributor due dates | When credit terms stop being labels |
| Filed GSTR | When a CA uploads from this server rather than using it as a worksheet |
| Pincodes outside Bengaluru | When delivery leaves `560xxx` |
| Wallet debit at checkout | When credits are a tender, not a stamp |

### Do not build in the first rewrite

Appointments, slot capacity, consultation GST, a controlled-drug statutory register, a full hospital EMR, multi-warehouse, inter-pharmacy stock transfer, and a second deployable for “the CRM”. Those are different products. The current modules do not contain them, and the new server should not invent them while moving the sale.

---

## 9. Suggestions

### Structure

1. One Maven artifact. Capabilities are packages. The 27 modules are the migration checklist, not the target build.
2. Keep JDBC and explicit SQL for stock, bills, and reports. The generic guide’s JPA default fights a batch ledger. Repository interfaces still give the dependency law.
3. Keep `ProblemDetail`. The generic guide’s `ApiResponse` envelope would force every app to change for no pharmacy reason.
4. Keep Java 21 and Boot 3.5. A framework upgrade is a separate release.
5. Keep two databases. Catalog Flyway stays on its own location with the transactional lock off, because index builds use `CONCURRENTLY`.
6. Introduce Redis only for presence, OTP send rate, and PIN failures. Do not put carts or bills in Redis.
7. Add ShedLock before running two instances. The 2-second offer sweep will double-offer without it.
8. Add `inventory_movement` before rewriting reports. Profit and recall are wrong without a frozen rate.

### Boundaries that will otherwise rot

- Billing is the only writer of `bill`. CRM, reports, dashboard, and oversight read a sale view billing publishes. They do not query `bill_line` with their own GST math.
- Stock is the only writer of `inventory_batch`. Purchases, sale, sale return, and online accept call it.
- Identity is the only writer of `account` and `pharmacy`.
- Orders is the only writer of `customer_order`. Riders receive “this rider is busy” through a port. They do not `SELECT` the order table.
- Prescriptions is the only writer of uploads. Orders store the decision id.
- Notifications is the only FCM caller.

The architecture test fails if a feature package imports a repository, and if `domain` imports Spring Web.

### Money

- One rounding helper: scale 2, half up, and a paise split that puts the remainder on the first units. Sale return already does this. Reports must call it.
- Counter price and online price stay different. Document that on the bill line (`price_source = mrp_offer | online`).
- Distributor amounts stay integer rupees until the purchase ledger moves. The API field says rupees.
- Customer wallet amounts are credits. Rider wallet amounts are rupees. Do not reuse `balance` for both.

### Security and privacy

- Public routes stay a short list: auth, actuator, catalog search and product read, lead create, Cashfree webhook and return, and the two sockets. Inventory prep is public in the current security matcher and then checked inside the service. The new server authenticates it.
- Staff permission keys are the list in `PharmacyPermissions`, minus the keys no use case reads, plus any new key in the same catalog. A missing key is no access. The owner has every key.
- Prescription files, rider documents, and employee identity numbers are downloaded through an authenticated route. List payloads do not embed them.
- Webhook: verify, persist, return. The Cashfree return URL may redirect to the app. It is not the settlement authority. The webhook is.

### Clinical honesty

A pharmacy CRM earns trust by not showing a feature it does not perform.

- If a campaign does not send, the API does not return `sentAt`.
- If chronic detection does not exist, the segment is not in the client’s filter.
- If schedule H is only a prescription boolean, the label in the admin UI says “prescription required”.
- Care reminders that do not notify are not marketed as adherence.

The new server should either send or not expose the control.

### Migration order

Follow the generic guide’s phases, with this pharmacy order inside them.

| Phase | Exit |
|---|---|
| 0. This document and `docs/modules` | A reader can name the capability, the table owner, and the principal |
| 1. Error and principal skeleton | One `ProblemDetail` advice. A test for 400, 401, 403, 404, and 500. Architecture test is empty and green |
| 2. Identity | OTP, PIN with lockout, refresh, pharmacy gate, permission guard. Tenant A cannot read tenant B |
| 3. Catalog and stock | Second database. Purchase and batch. Movement row. No billing yet |
| 4. Billing counter | One sale, one return, invoice number, movement. CRM not wired |
| 5. Patient | Patient row written from the bill. Udhaar and repayment. No fake campaigns |
| 6. Customer, cart, coupons | Quote. Redemption on checkout. Cashfree port |
| 7. Orders | The status machine, the cancel-versus-capture rule, accept that calls billing |
| 8. Riders and notifications | Presence outside the process. Push after commit. ShedLock on the sweepers |
| 9. Prescriptions and care | One review path. Dose board. Reminder queue |
| 10. Hospital, expenses, reports, support, leads | Read models share the sale view. Ward receipt is explicit |
| 11. Production shape | JSON logs, secrets only from the environment, CORS list, two instances in a test without double-offer or double-sweep |

Each phase deletes the old classes it replaces. Do not leave a second `BillService` beside the new one.

The smallest slice that proves the template is **racks** or **expenses**: a pharmacy-scoped create and list, a permission key, a Flyway table, a rule test, and a MockMvc test. Do that inside phase 1 or 2 so later money modules copy a real example.

### Client compatibility

Keep the current paths through the rewrite. The desk, the customer app, and the rider app are the clients. A new path is allowed when the behaviour changes on purpose (tender no longer called `credit` for a paid card). That change needs a version note and a short period where readers accept both, or a single release of server and apps together. Do not silently keep writing `credit` for card “so old reports still work”. Fix the reports in the same release.

---

## 10. Definition of done

The new pharmacy server matches this document when all of the following are true.

1. A new teammate can place a class by answering whether it is HTTP, a use case, a rule, a query, or I/O.
2. The architecture test fails the build if a controller depends on a repository.
3. An empty operational database becomes the current schema only by starting the application. The catalog database migrates on its own Flyway.
4. Every pharmacy query uses the pharmacy id from the principal.
5. 400, 401, 403, 404, 409, and 500 return `ProblemDetail` with `requestId`.
6. A card or UPI order does not increase patient outstanding. An udhaar bill does.
7. A paid webhook for a cancelled order refunds.
8. An online accept refuses an expired batch.
9. A coupon with a use limit cannot be applied once the limit is reached.
10. A prescription file is not readable by every pharmacy.
11. Replacing a stored document cannot delete the only copy when the request fails.
12. Ride offers and the idle sweep do not run twice when two instances are up.
13. An error log for a request includes `requestId` and `accountId`.
14. Nothing in the new repository imports `in.medmate.pharmacy_server`.
15. Reminders that the API calls sent have a send result. Reminders that were not sent are not called sent.

When a later feature needs an exception, change this document first and say why.

---

## 11. Where the detail lives

| Need | Document |
|---|---|
| Every route | `docs/modules/_api-catalog.md` |
| Every numbered rule | `docs/modules/_business-rules-catalog.md` |
| Every gap id and the top 10 engineering fixes | `docs/modules/_master-gap-register.md` |
| Who calls whom, and which tables have two writers | `docs/modules/_dependency-map.md` |
| Places modules disagree | `docs/modules/_cross-module-inconsistencies.md` |
| One module’s fields, errors, and tests | `docs/modules/<module>.md` |
| This target | `docs/architecture/PHARMACY_SERVER_REFACTOR_ARCHITECTURE.md` |

Module documents were sampled on 2026-12-08. Since then, offer create rejects a percent above 100 (`OfferRules.percentProblem`). Re-check a gap id against the Java before treating the register as a defect that is still open.
