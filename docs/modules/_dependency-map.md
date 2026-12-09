# Dependency map

Evidence date: 2026-12-08. Scope is the 28 reactor modules under `apps/pharmacy_server`. This file reconciles section 2 and section 6 of `docs/modules/<module>.md`. It does not change Java or those module docs.

## How this review was done

Section 2 and section 6 were read for shared, identity, support, employees, distributors, catalog, stock, offers, billing, crm, expenses, reports, dashboard, leads, departments, wards, doctors, oversight, prep, customer, coupons, cart, orders, care, prescriptions, riders, notifications, and app.

An inbound or outbound claim counts as matched when the other module's section 2 names the caller or the callee. Two collectives count as a name: shared's "all feature modules" for `ApiProblem`, and identity's "feature modules" for `Current`, `Access`, and `AccountPrincipal`. A purpose noun counted as the module when it was unambiguous: bills, purchases, expenses, repayments, distributor payments, stock, offers, support. The word "people" did not count as employees. App's Maven dependency on every sibling, and component scan, is the composition root. Modules that do not repeat "hosted by app" are not listed as missing reverse edges.

Disputed edges were checked against the module `pom.xml` and the Java the docs cite. Maven edges in `docs/modules/_module-inventory.md` match those poms. The Maven graph is a DAG: no reactor cycle. Runtime calls and SQL differ from Maven where the mismatch table says so.

A `SELECT … FOR UPDATE` on `pharmacy` is a read. A second module that calls the owner's store method is a writer of that table, even when the SQL text lives only in the owner. `INSERT`/`UPDATE`/`DELETE` were taken from `src/main` Java. Test SQL is not a production writer.

`V26__ward_capacity.sql` drops `bed`, `inpatient`, and `admission_segment` and replaces `ward` and `admission`. Those dropped names are not rows. `coupon_redemption` and `customer_prescription` have no production `INSERT` in this repo. Their create cell is blank.

Cart's outbound table omits prescriptions. Cart's section 2 diagram shows `CartPrescriptionReader` calling the prescriptions store, and prescriptions lists cart. That edge is treated as documented on both sides.

Secrets are not copied. Table names below are names that appear in Flyway `CREATE TABLE` or in the module doc's section 6.

## System diagram

Every feature module calls shared (errors, paging, push types) and identity (filters, `Current`, `Access`), except shared itself, which calls no sibling. App depends on all 27 and is the only process. Those fan-in edges are omitted here. Solid arrows are in-process calls. Dotted arrows are SQL into another module's tables without a Maven dependency on that module. Primary Postgres is the store for every table except the catalog tables, which live in the catalog database.

```mermaid
flowchart LR
  subgraph external [External systems]
    pg[(Postgres)]
    catdb[(Catalog Postgres)]
    s3[S3 or memory files]
    sms[SMS]
    mail[Mail]
    fcm[FCM]
    cf[Cashfree]
    maps[Maps]
  end

  stock --> distributors
  stock --> catalog
  offers --> stock
  billing --> stock
  billing --> offers
  crm --> billing
  dashboard --> reports
  oversight --> reports
  oversight --> dashboard
  doctors --> departments
  prep --> catalog
  customer --> catalog
  customer --> stock
  customer --> identity
  coupons --> customer
  cart --> customer
  cart --> coupons
  cart --> stock
  cart --> catalog
  cart --> prescriptions
  prescriptions --> cart
  prescriptions --> customer
  prescriptions --> catalog
  prescriptions --> stock
  orders --> cart
  orders --> customer
  orders --> billing
  orders --> riders
  orders --> identity
  care --> customer
  care --> catalog
  orders --> notifications
  prescriptions --> notifications
  riders --> notifications

  distributors -.-> stock
  riders -.-> orders
  orders -.-> prescriptions
  reports -.-> billing
  reports -.-> stock
  reports -.-> expenses
  reports -.-> crm
  reports -.-> distributors
  reports -.-> offers
  oversight -.-> support
  oversight -.-> employees
  oversight -.-> crm
  oversight -.-> billing
  oversight -.-> stock
  oversight -.-> offers
  notifications -.-> customer
  notifications -.-> riders

  identity --> pg
  identity --> s3
  identity --> sms
  identity --> mail
  catalog --> catdb
  notifications --> fcm
  cart --> cf
  orders --> cf
  orders --> maps
```

## Mismatches

| ID | Kind | Modules | Description | Evidence | Severity |
| --- | --- | --- | --- | --- | --- |
| DEP-001 | missing reverse edge | identity, employees, coupons, riders, orders | Identity section 2 lists `DocumentStore` callers as doctors, prescriptions, and customer. Employees, coupons, riders, and orders also call that bean. | `docs/modules/identity.md` section 2; `EmployeeService.java` import; `CouponService.java` import; `RiderProfileService.java` and `AdminRiderService.java` imports; `StaffOrderService.java` and `RiderOrderService.java` imports | Medium |
| DEP-002 | missing reverse edge | identity, employees, orders | Identity section 2 lists `PharmacyStore` callers as doctors, departments, and wards. Employees calls `PharmacyStore.application`. Orders holds `PharmacyStore`. | `docs/modules/identity.md` section 2; `docs/modules/employees.md` section 2; `OrderService.java:11` and `:49` | Medium |
| DEP-003 | missing reverse edge | identity, customer | Customer updates `account.display_name` and sets `account.disabled` through `IdentityStore`. Identity section 2 does not name customer for that store. Customer is listed only under `DocumentStore`. | `docs/modules/customer.md` section 2; `ProfileService.java:52` and `:61`; `IdentityStore.java:89` and `:103` | Medium |
| DEP-004 | missing reverse edge | identity, customer | Customer SQL reads `pharmacy`, `pharmacy_hours`, and `pharmacy_document`. Identity section 2 does not list that read. | `docs/modules/customer.md` section 2; `NearbyStore.java:75-79` and `:102-106` | Low |
| DEP-005 | missing reverse edge | offers, reports | `ReportStore` reads active `offer` rows. Offers section 2 lists the partner console, Bruno, and billing. It does not list reports. Reports has no Maven dependency on offers. | `ReportStore.java:115`; `docs/modules/offers.md` section 2; `pharmacy_server_reports/pom.xml` | Medium |
| DEP-006 | missing reverse edge | offers, oversight | Oversight reads active `offer` rows and its section 2 names offers. Offers section 2 does not list oversight. Oversight has no Maven dependency on offers. | `InsightStore.java:349`; `docs/modules/oversight.md` section 2; `docs/modules/offers.md` section 2 | Medium |
| DEP-007 | missing reverse edge | orders, riders | Riders counts delivered `customer_order` rows. Orders section 2 says no other feature module imports orders and does not list this read. Riders has no Maven dependency on orders. | `RiderStore.java:391-397`; `docs/modules/riders.md` section 2; `docs/modules/orders.md` section 2; `pharmacy_server_riders/pom.xml` | High |
| DEP-008 | missing reverse edge | riders, notifications | Notifications reads `rider_profile` for online approved riders. Riders section 2 lists the review push to notifications and does not list this read. Customer does list the matching read of `customer_privacy`. | `PushTokenStore.java:85-92`; `docs/modules/riders.md` section 2; `docs/modules/customer.md` section 2; `docs/modules/notifications.md` section 2 | Low |
| DEP-009 | missing reverse edge | support, oversight | Oversight section 2 names support, and `InsightStore` reads `support_case`. Support section 2 does not name oversight. | `InsightStore.java:127`; `docs/modules/oversight.md` section 2; `docs/modules/support.md` section 2 | Medium |
| DEP-010 | missing reverse edge | employees, oversight | Employees section 2 lists oversight SQL on `employee`. Oversight section 2 says "people" and does not name employees. Section 6 does name the table. | `docs/modules/employees.md` section 2; `docs/modules/oversight.md` sections 2 and 6; `InsightStore.java:292` | Low |
| DEP-011 | missing reverse edge | crm, oversight | CRM section 2 lists oversight reads of CRM tables. Oversight section 2 does not name CRM. Section 6 reads `patient_profile`, `patient_reminder`, `loyalty_redemption`, `crm_campaign`, and `patient_feedback`. | `docs/modules/crm.md` section 2; `docs/modules/oversight.md` sections 2 and 6; `InsightStore.java:222-332` | Medium |
| DEP-012 | missing reverse edge | billing, oversight | Billing section 2 lists oversight as a SQL reader. Oversight section 2 does not name billing. Section 6 reads `bill` and `bill_line`. | `docs/modules/billing.md` section 2; `docs/modules/oversight.md` sections 2 and 6; `InsightStore.java:115` and `:238` | Low |
| DEP-013 | missing reverse edge | distributors, oversight | Distributors section 2 lists oversight. Oversight section 2 does not name distributors. Section 6 sums `distributor.opening_balance`. | `docs/modules/distributors.md` section 2; `docs/modules/oversight.md` sections 2 and 6; `InsightStore.java:165` | Low |
| DEP-014 | missing reverse edge | billing, dashboard | Billing section 2 says dashboard SQL-reads bills. Dashboard loads `reports.load` and does not name billing. | `docs/modules/billing.md` section 2; `docs/modules/dashboard.md` section 2; `DashboardService.java:42` | Low |
| DEP-015 | missing reverse edge | expenses, dashboard, oversight | Expenses section 2 names dashboard and oversight as readers of `expense`. Dashboard does not name expenses. Oversight section 2 does not name expenses. Oversight section 6 says `ReportStore.load` includes expenses. | `docs/modules/expenses.md` section 2; `docs/modules/dashboard.md` section 2; `docs/modules/oversight.md` section 6; `ReportStore.java:78` | Low |
| DEP-016 | missing reverse edge | identity, distributors | Distributors section 2 names an identity `pharmacy` row lock. Identity section 2 does not list distributors. | `docs/modules/distributors.md` section 2; `DistributorStore.java:72-77`; `docs/modules/identity.md` section 2 | Low |
| DEP-017 | maven-only | orders, catalog | Orders declares `pharmacy_server_catalog`. No production file under orders imports `in.medmate.pharmacy_server.catalog`. Catalog section 2 records that and does not list orders as a runtime caller. | `pharmacy_server_orders/pom.xml` catalog dependency; `docs/modules/catalog.md` section 2; `docs/modules/orders.md` section 2 | Low |
| DEP-018 | runtime-only | orders, prescriptions, riders, notifications | Those three modules publish `PushNotice`. Notifications listens. None of the four poms depend on each other for that edge. Notifications depends on shared and identity. Both sides of the docs record the event. | `notifications/pom.xml`; `PushDispatch.java:27-30`; `docs/modules/notifications.md` section 2; orders, prescriptions, and riders section 2 | Medium |
| DEP-019 | runtime-only | notifications, customer | Notifications reads `customer_privacy` and has no Maven dependency on customer. Customer section 2 lists the read. The `rider_profile` read is DEP-008. | `PushTokenStore.java:74-82`; `pharmacy_server_notifications/pom.xml`; `docs/modules/customer.md` section 2 | Medium |
| DEP-020 | runtime-only | distributors, stock | Distributors reads `purchase` and `purchase_return`. Its pom depends on shared and identity. Stock section 2 lists the read. This read is also one side of DEP-024. | `DistributorStore.java:156-192`; `pharmacy_server_distributors/pom.xml`; `docs/modules/stock.md` section 2 | Medium |
| DEP-021 | runtime-only | reports, billing, stock, expenses, crm, distributors, offers | `ReportStore` reads those modules' tables. The reports pom depends on shared and identity. The owning modules name reports, except offers (DEP-005). | `ReportStore.java:37-155`; `pharmacy_server_reports/pom.xml` | High |
| DEP-022 | runtime-only | oversight, support, employees, crm, distributors, billing, stock, offers | Oversight pom depends on shared, identity, reports, and dashboard. `InsightStore` also reads tables owned by the other modules in this row. | `pharmacy_server_oversight/pom.xml`; `InsightStore.java:92-349` | High |
| DEP-023 | circular | cart, prescriptions | Cart calls `CartPrescriptionReader`, implemented by prescriptions. Prescriptions writes the cart through `CartStore`. | `CartService.java:60`; `PrescriptionStatusReader.java:15`; `PrescriptionService.java:133-155`; `MedicineRequestService.java:152-165` | Medium |
| DEP-024 | circular | stock, distributors | Stock calls `DistributorStore`, and its pom depends on distributors. Distributors reads stock's purchase tables and its pom does not depend on stock. | `StockService.java:375`; `pharmacy_server_stock/pom.xml`; `DistributorStore.java:156-192` | Medium |
| DEP-025 | circular | orders, riders | Orders calls rider presence, location, rates, and wallet, and its pom depends on riders. Riders reads `customer_order` and its pom does not depend on orders. Orders section 2 omits that read (DEP-007). | `pharmacy_server_orders/pom.xml`; `RiderOrderService.java:337`; `RiderStore.java:391-397` | High |
| DEP-026 | dual writer | distributors, stock | `distributor_transaction` is inserted by distributor payments and by stock purchase and return posts. Both call `DistributorStore.insertTransaction`. | `DistributorService.java:123`; `StockService.java:375`; `V9__distributors.sql` | Low |
| DEP-027 | dual writer | stock, billing | `inventory_batch` quantity is changed by stock and by billing `CounterStock` on a counter bill, an online invoice, and a sale return. The SQL is in `StockStore`. | `JdbcCounterStock.java`; `BillService.java`; `OnlineInvoiceService.java:66-84`; `SaleService.java`; `StockStore.java:409` | Low |
| DEP-028 | dual writer | billing, orders | Orders calls `OnlineInvoiceService.create`, which allocates `bill_counter` and inserts `bill` and `bill_line`. Billing's own HTTP paths write the same tables. | `OnlineInvoiceService.java:86-108`; `BillStore.java`; `docs/modules/orders.md` section 2 | Low |
| DEP-029 | dual writer | cart, prescriptions, orders | Prescriptions inserts cart rows and lines and sets `prescription_upload_id`. Orders `CartStore.clear` deletes lines and chosen pharmacies and updates the cart row. Cart's own routes write the same tables. | `CartStore.java:44-200`; `PrescriptionService.java:154`; `docs/modules/cart.md` section 2 | Low |
| DEP-030 | dual writer | customer, orders | Customer wallet routes and `WalletService.onOrderPlaced` both insert `wallet_entry` and update `customer_wallet`. Orders calls `onOrderPlaced`. | `WalletService.java:97-125`; `WalletStore.java`; `docs/modules/orders.md` section 2 | Low |
| DEP-031 | dual writer | riders, orders | Rider cash-out and orders delivery credit both update `rider_wallet` and insert `rider_wallet_entry`. Orders calls `RiderWalletService.creditEarn`. | `RiderOrderService.java:337`; `RiderWalletStore.java`; `docs/modules/riders.md` section 2 | Low |
| DEP-032 | dual writer | identity, customer | Identity writes `account`. Customer profile save and delete call `IdentityStore.updateDisplayName` and `setDisabled`. | `ProfileService.java:52` and `:61`; `IdentityStore.java:89` and `:103` | Medium |
| DEP-033 | runtime-only | orders, prescriptions | `OrderStore` reads `prescription_upload`. Both section 2 tables record it. The orders pom does not depend on prescriptions. | `OrderStore.java:862`; `docs/modules/orders.md` section 2; `docs/modules/prescriptions.md` section 2; `pharmacy_server_orders/pom.xml` | Medium |

## Module-to-data-entity matrix

Rows are tables, then external stores. Columns are modules. A cell is a subset of C, R, U, D in that order. A blank cell means this review found no read or write. R includes a direct `SELECT` and a call into the owner's store that reads the table. C, U, and D include a second module that calls the owner's write method.

Dashboard and oversight R on the report books is `ReportStore.load` (`DashboardService.java:42`, oversight section 6). Oversight R on insight tables is `InsightStore` as well.

`otp_challenge` is C, R, U, and D (`IdentityStore` insert, update of attempts, delete). Catalog child rows are deleted and inserted again on update (`JdbcCatalogStore.deleteChildren` and `insertTexts`), so those cells are C, R, and D.

`customer_prescription` and `customer_prescription_line` have no production insert. Care reads both and updates `scheduled` on the line (`CareStore.java:424`, `docs/modules/care.md` section 6). `coupon_redemption` is read by coupons and has no production insert (`docs/modules/coupons.md` section 6).

| Entity | shared | identity | support | employees | distributors | catalog | stock | offers | billing | crm | expenses | reports | dashboard | leads | departments | wards | doctors | oversight | prep | customer | coupons | cart | orders | care | prescriptions | riders | notifications | app |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `account` |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  | U |  |  | R |  |  | R |  |  |
| `pharmacy` |  | CRU |  | R | R |  | R | R |  |  |  |  |  |  | R | R | R | R |  | R | R |  | R |  |  |  |  |  |
| `pharmacy_document` |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |
| `pharmacy_membership` |  | CR |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `staff_subtype` |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `pharmacy_permission` |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `pin_credential` |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `otp_challenge` |  | CRUD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `refresh_session` |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `review_decision` |  | CR |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `pharmacy_block_request` |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `pharmacy_hours` |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |
| `support_faq` |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `support_case` |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `support_message` |  |  | CR |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `employee` |  |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `employee_document` |  |  |  | CR |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `distributor` |  |  |  |  | CRU |  |  |  |  |  |  | R | R |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `distributor_transaction` |  |  |  |  | CR |  | C |  |  |  |  | R | R |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `drugs` |  |  |  |  |  | CRU | R |  |  |  |  |  |  |  |  |  |  |  | R | R |  | R |  | R | R |  |  |  |
| `otc_fmcg` |  |  |  |  |  | CRU | R |  |  |  |  |  |  |  |  |  |  |  | R | R |  | R |  | R | R |  |  |  |
| `drug_ingredients` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `drug_safety` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `drug_facts` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `drug_uses` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `drug_side_effects` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `drug_questions` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `drug_interactions` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `drug_images` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `drug_categories` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `otc_fmcg_categories` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `otc_fmcg_highlights` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `otc_fmcg_ingredients` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `otc_fmcg_benefits` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `otc_fmcg_safety` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `otc_fmcg_images` |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `purchase` |  |  |  |  | R |  | CR |  |  |  |  | R | R |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `purchase_line` |  |  |  |  |  |  | CR |  |  |  |  | R | R |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `purchase_return` |  |  |  |  | R |  | CR |  |  |  |  | R | R |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `purchase_return_line` |  |  |  |  |  |  | CR |  |  |  |  | R | R |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `inventory_product` |  |  |  |  |  |  | CRU | R |  |  |  | R | R |  |  |  |  | R |  | R |  | R |  |  |  |  |  |  |
| `inventory_batch` |  |  |  |  |  |  | CRU |  | RU |  |  | R | R |  |  |  |  | R |  | R |  | R |  |  | R |  |  |  |
| `rack` |  |  |  |  |  |  | CR |  |  |  |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `offer` |  |  |  |  |  |  |  | CRUD | R |  |  | R | R |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `offer_code` |  |  |  |  |  |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `bill_counter` |  |  |  |  |  |  |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  | U |  |  |  |  |  |
| `bill` |  |  |  |  |  |  |  |  | CR | R |  | R | R |  |  |  |  | R |  |  |  |  | CR |  |  |  |  |  |
| `bill_line` |  |  |  |  |  |  |  |  | CRU |  |  | R | R |  |  |  |  | R |  |  |  |  | C |  |  |  |  |  |
| `sale_return` |  |  |  |  |  |  |  |  | CR | R |  | R | R |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `sale_return_line` |  |  |  |  |  |  |  |  | CR |  |  | R | R |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `patient_profile` |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `credit_repayment_counter` |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `credit_repayment` |  |  |  |  |  |  |  |  |  | CR |  | R | R |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `patient_reminder` |  |  |  |  |  |  |  |  |  | CR |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `loyalty_redemption` |  |  |  |  |  |  |  |  |  | CR |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `crm_campaign` |  |  |  |  |  |  |  |  |  | CR |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `patient_feedback` |  |  |  |  |  |  |  |  |  | CR |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `expense` |  |  |  |  |  |  |  |  |  |  | CR | R | R |  |  |  |  | R |  |  |  |  |  |  |  |  |  |  |
| `website_leads` |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `department` |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `ward` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |
| `admission` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |  |
| `doctor` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |
| `doctor_window` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |  |  |
| `doctor_document` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |  |  |  |  |  |  |  |
| `prep_list` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRUD |  |  |  |  |  |  |  |  |  |
| `prep_line` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |  |
| `customer_profile` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |
| `customer_partner_interest` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CR |  |  |  |  |  |  |  |  |
| `customer_privacy` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |  |  |  |  |  | R |  |
| `customer_delivery_address` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  | R |  |  |  |  |  |
| `customer_wallet` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  | U |  |  |  |  |  |
| `wallet_entry` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CR |  |  | C |  |  |  |  |  |
| `app_section` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRUD |  |  |  |  |  |  |  |  |
| `app_section_category` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |  |  |  |  |  |  |  |
| `app_section_category_image` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CR |  |  |  |  |  |  |  |  |
| `coupon` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |  |  |  |
| `coupon_pharmacy` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |  |  |  |  |  |  |
| `coupon_redemption` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  |  |  |  |  |  |  |
| `customer_cart` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU | U |  | CU |  |  |  |
| `customer_cart_line` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD | D |  | C |  |  |  |
| `customer_cart_pharmacy` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD | D |  |  |  |  |  |
| `customer_order` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  | R |  |  |
| `customer_order_pharmacy` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |  |  |  |  |
| `customer_order_line` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |  |  |  |  |
| `customer_order_event` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CR |  |  |  |  |  |
| `order_offers` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |  |
| `rider_ride_offers` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRUD |  |  |  |  |  |
| `order_parcel_photo` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CR |  |  |  |  |  |
| `order_handover` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CR |  |  |  |  |  |
| `customer_family_member` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |
| `customer_prescription` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  |  |  |  |
| `customer_prescription_line` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | RU |  |  |  |  |
| `customer_medicine` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  |  |  |
| `customer_medicine_time` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |  |  |  |
| `customer_dose` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRUD |  |  |  |  |
| `prescription_upload` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  | CRUD |  |  |  |
| `prescription_upload_line` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CR |  |  |  |
| `medicine_request` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU |  |  |  |
| `rider_profile` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRU | R |  |
| `rider_document` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CR |  |  |
| `rider_photo` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |  |
| `rider_work_rates` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CR |  |  |
| `rider_daily_bonus_stage` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |  |
| `rider_wallet` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | U |  |  | CRU |  |  |
| `rider_cashout` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CR |  |  |
| `rider_wallet_entry` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | C |  |  | CR |  |  |
| `device_push_token` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CRD |  |
| `S3 or memory object store` |  | CRD |  | CRD |  |  |  |  |  |  |  |  |  |  |  |  | CR |  |  | CRD | CR |  | CR |  | CR | CRD |  |  |
| `Telinfy SMS` |  | C |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `Resend mail` |  | C |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |
| `Firebase Cloud Messaging` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | C |  |
| `Cashfree` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | CR | CR |  |  |  |  |  |
| `Google Routes` |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  |  | R |  |  |  |  |  |

### Write evidence

Single-owner writes use that module's section 6 and the store that contains the SQL. Cross-module writes cite the caller as well.

| Table | Writers | Evidence |
| --- | --- | --- |
| `account` | identity C/U; customer U | `IdentityStore.java:79-103`; `ProfileService.java:52` and `:61`; `docs/modules/identity.md` section 6 |
| `pharmacy`, `pharmacy_document`, `pharmacy_hours`, `pharmacy_membership`, `pharmacy_permission`, `staff_subtype`, `pin_credential`, `otp_challenge`, `refresh_session`, `review_decision`, `pharmacy_block_request` | identity | `PharmacyStore.java`, `IdentityStore.java`, `BlockStore.java`; `docs/modules/identity.md` section 6. `pin_credential` update is `ON CONFLICT DO UPDATE` at `IdentityStore.java:182-183` |
| `support_faq`, `support_case`, `support_message` | support | `SupportStore.java`; `V5__support.sql`; `docs/modules/support.md` section 6 |
| `employee`, `employee_document` | employees | `EmployeeStore.java`; `V7__employees.sql`; `docs/modules/employees.md` section 6 |
| `distributor` | distributors | `DistributorStore.java`; `V9__distributors.sql` |
| `distributor_transaction` | distributors C; stock C | `DistributorStore.java:278`; `DistributorService.java:123`; `StockService.java:375` |
| `drugs`, `otc_fmcg`, and catalog child tables | catalog | `JdbcCatalogStore.java`; `db/catalog/V1__medicine_catalog.sql` and `V4__drug_categories.sql`; `docs/modules/catalog.md` section 6 |
| `purchase`, `purchase_line`, `purchase_return`, `purchase_return_line`, `inventory_product`, `rack` | stock | `StockStore.java`; `V10__stock.sql`; `V13__racks.sql` |
| `inventory_batch` | stock C/U; billing U | `StockStore.java:386-423`; `OnlineInvoiceService.java:82`; `JdbcCounterStock.java` |
| `offer`, `offer_code` | offers | `OfferStore.java`; `V11__offers.sql` |
| `bill`, `bill_line`, `bill_counter` | billing; orders C/U | `BillStore.java`; `OnlineInvoiceService.java:86-108`; `V15__bills.sql` |
| `sale_return`, `sale_return_line` | billing | `BillStore.java:352-366`; `V17__sale_returns.sql` |
| `patient_profile` and other CRM tables | crm | `CrmStore.java`; `V19__crm.sql`. Profile update is `ON CONFLICT DO UPDATE` at `CrmStore.java:32-35` |
| `expense` | expenses | `ExpenseStore.java`; `V20__expenses.sql` |
| `website_leads` | leads | `LeadStore.java`; `V21__website_leads.sql` |
| `department` | departments | `DepartmentStore.java`; `V23__departments.sql` |
| `ward`, `admission` | wards | `WardStore.java`; `V26__ward_capacity.sql` |
| `doctor`, `doctor_window`, `doctor_document` | doctors | `DoctorStore.java`; `V22__doctors.sql` |
| `prep_list`, `prep_line` | prep | `PrepStore.java`; `V27__prepare_inventory.sql` |
| `customer_profile`, `customer_privacy`, `customer_partner_interest` | customer | `ProfileStore.java`; `V43__customer_profile.sql`; `V44__customer_privacy.sql` |
| `customer_delivery_address` | customer | `AddressStore.java`; `V28__customer_delivery_addresses.sql` |
| `customer_wallet`, `wallet_entry` | customer; orders C/U | `WalletStore.java`; `WalletService.java:97-125`; `V33__customer_wallet.sql` |
| `app_section`, `app_section_category`, `app_section_category_image` | customer | `AppSectionStore.java`; `V32__app_sections.sql`; `V38__app_section_categories.sql` |
| `coupon`, `coupon_pharmacy` | coupons | `CouponStore.java`; `V31__coupons.sql` |
| `customer_cart`, `customer_cart_line`, `customer_cart_pharmacy` | cart; prescriptions C/U; orders U/D | `CartStore.java:44-200`; `PrescriptionService.java:133-155`; `docs/modules/cart.md` section 2 |
| `customer_order` and order child tables, `order_offers`, `rider_ride_offers`, `order_parcel_photo`, `order_handover` | orders | `OrderStore.java`, `OrderOfferStore.java`, `RiderRideOfferStore.java`; `V46__customer_order.sql` through `V69__order_handover.sql` |
| `customer_family_member`, `customer_medicine`, `customer_medicine_time`, `customer_dose` | care | `CareStore.java`; `V37__customer_care.sql` |
| `customer_prescription_line` | care U | `CareStore.java:424`. Production insert: not found in code |
| `prescription_upload`, `prescription_upload_line` | prescriptions | `PrescriptionStore.java`; `V40__prescription_upload.sql` |
| `medicine_request` | prescriptions | `MedicineRequestStore.java`; `V41__medicine_request.sql` |
| `rider_profile`, `rider_document`, `rider_photo` | riders | `RiderStore.java`; `V53__rider_profile.sql` |
| `rider_work_rates`, `rider_daily_bonus_stage` | riders | `RiderWorkRatesStore.java`; `V56__rider_work_rates.sql`; `V70__rider_daily_bonus_stages.sql` |
| `rider_wallet`, `rider_wallet_entry`, `rider_cashout` | riders; orders U/C on wallet and entry | `RiderWalletStore.java`; `RiderOrderService.java:337`; `V73__rider_wallet.sql` |
| `device_push_token` | notifications | `PushTokenStore.java:27-57`; `V59__device_push_token.sql` |
| S3 or memory object store | identity, employees, doctors, customer, coupons, prescriptions, riders, orders | `S3StorageClients.java:19-23`; module section 2 `DocumentStore` rows. Bytes are not a SQL table |
| Telinfy SMS, Resend mail | identity | `IdentityConfiguration.java:56-71` |
| Firebase Cloud Messaging | notifications | `FirebaseFcmClient.java`; `docs/modules/notifications.md` section 6 |
| Cashfree | cart C/R; orders C/R | `CashfreePayments.java`; `docs/modules/cart.md` section 2; `docs/modules/orders.md` section 2 |
| Google Routes | orders R | `HttpRoadMatrix.java`; `docs/modules/orders.md` section 2 |

`coupon_redemption` and `customer_prescription` have no production writer in this table. `docs/modules/coupons.md` section 6 and `docs/modules/care.md` section 6 record that.

## Ownership conflicts

These tables have more than one initiating module. The SQL statement for each one lives in a single store class. The second module calls that store or the service around it. That split is how the code is written, and the module docs describe it.

| Table | Writers | Intentional |
| --- | --- | --- |
| `distributor_transaction` | distributors (payments), stock (purchase and return ledger posts) | Yes. Distributors section 6 says the insert serves pay and stock's purchase and return post. |
| `inventory_batch` | stock (purchases, shelf), billing (`CounterStock` decrement and restore) | Yes. Billing section 2 names `CounterStock`. Stock section 2 lists billing. |
| `bill`, `bill_line`, `bill_counter` | billing (counter sale and return), orders (online invoice on pharmacy accept) | Yes. Orders calls `OnlineInvoiceService.create`. Billing lists that call. |
| `customer_cart`, `customer_cart_line`, `customer_cart_pharmacy` | cart (customer routes), prescriptions (add to cart), orders (`clear` after checkout) | Yes. Cart section 2 lists prescriptions and orders. |
| `customer_wallet`, `wallet_entry` | customer (wallet routes), orders (order credit and referral credit) | Yes. Customer section 2 lists orders calling `WalletService`. |
| `rider_wallet`, `rider_wallet_entry` | riders (cash-out and the wallet API), orders (`creditEarn` on delivery) | Yes. Riders section 2 lists orders. |
| `account` | identity (sign-in, staff, profile of the pharmacy), customer (display name and disable) | The call is in production code. Identity section 2 does not name customer as an `IdentityStore` writer. See DEP-003 and DEP-032. |

`pharmacy` is updated by identity. Distributors, offers, stock, employees, departments, wards, and doctors lock the row with `SELECT … FOR UPDATE` while they allocate a code or check the pharmacy. That lock is a read. It is not a second writer.

No `src/main` SQL text writes the same table from two modules. The conflicts above are two modules invoking one store.

Tables with a reader and no production writer: `coupon_redemption` (coupons counts rows; checkout does not insert one) and `customer_prescription` (care reads it; `CareIT` inserts it with test SQL). `customer_prescription_line` is updated by care and has no production insert.
