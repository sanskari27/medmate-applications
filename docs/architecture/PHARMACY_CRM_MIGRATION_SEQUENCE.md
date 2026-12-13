# Pharmacy CRM server — migration sequence

New app: `apps/pharmacy_crm_server`. Package: `in.medmate.pharmacy`. One process, two databases later (`pharmacy_crm_server` for the outlet and the mobile app, a second catalog database for the medicine master). It does not import `in.medmate.pharmacy_server` and it does not share that database.

Shape and HTTP envelope follow `JAVA_BACKEND_REFACTOR_ARCHITECTURE.md`: `feature` → `application` → `domain` + `persistence`, with `infrastructure` behind ports. Stack stays Java 21 and Spring Boot 3.5.6 so this rewrite does not also jump frameworks. Persistence is JPA. `ddl-auto=validate`. Flyway owns the schema. Every JSON body from a controller is `ApiResponse`. Actuator health stays the actuator document.

CRM data and mobile data stay separate. The counter patient is a phone on a bill. The mobile customer is an account. The connection is a phone link, written when the numbers match, not a merged row. Stock, the catalog snapshot, and the tax invoice are the other connections, and they stay.

Cycles in the old server are broken with a port instead of a package dependency:

- Cart depends on a prescription-status port. Prescriptions call cart’s service. Cart does not depend on prescriptions.
- Stock depends on a distributor-ledger port. Distributor balance reads go through a purchase-query port owned by stock.
- Orders depend on a rider desk port. Rider delivery counts go through an order-query port owned by orders.

Do not start a row until the row above it has unit tests and integration tests green.

## Sequence

| Seq | Module | Depends on | What couples it | Build this |
| --- | --- | --- | --- | --- |
| 0 | Bootstrap and shared | none | Envelope, principal, clock, security filter, Flyway, ArchUnit | Home, session probe, ShedLock table. `UnregisteredAccountDirectory` stands in until identity |
| 1 | identity | shared | Every module calls the principal and the permission check. Documents, SMS, and mail are ports | Accounts, OTP, PIN, pharmacy application, staff, owners. Replace the unregistered directory |
| 2 | catalog | shared | Own database. Stock, prep, customer, cart, care, and prescriptions search it | Drugs and FMCG master. No pharmacy id |
| 3 | leads | identity | none | Public lead and staff follow-up |
| 4 | support | identity | Oversight reads cases later, through a port if needed | FAQ and cases. One exception handler |
| 5 | departments | identity | Doctors read the tree | Hospital only |
| 6 | employees | identity | Reads the pharmacy name | Staff file. Not a login. PAN and Aadhaar stay off the list payload |
| 7 | doctors | departments, identity | Department must exist | Hospital only |
| 8 | distributors | identity | Stock will post the ledger through this module’s port | Supplier and payments |
| 9 | expenses | identity | Reports read the rows later | Expense book |
| 10 | stock | distributors, catalog | Purchase and return call `postLedger`. Batch quantity changes only here | Shelf, racks, purchases. Billing and orders call a stock port |
| 11 | offers | stock | Billing reads active offers | Counter offers |
| 12 | prep | catalog | No purchase import in this slice | Platform prep sheets |
| 13 | billing | stock, offers | Counter sale, return, and the online invoice orders will call | One money implementation. Online tender is `paid_online`, not patient credit |
| 14 | crm | billing | Patients are loaded from bills by phone | Credit, reminders, loyalty, campaigns. Link table to the customer account when the phone matches |
| 15 | wards | identity | Hospital gate. Discharge is not a tax invoice until billing grows a receipt series | Bed board |
| 16 | customer | catalog, stock, identity | Profile updates the account display name through identity’s port. Nearby reads pharmacy hours | Mobile profile, addresses, wallet, shelf, app sections. Not the CRM patient |
| 17 | coupons | customer | Checkout will call quote and redeem | Insert the redemption. Enforce the use limit |
| 18 | cart | customer, coupons, stock, catalog | Reads prescription status through a port | Cart. No dependency on the prescriptions package |
| 19 | care | customer, catalog | none | Family, doses, saved medicines |
| 20 | prescriptions | customer, catalog, stock, cart | Writes the cart through cart’s service. Notifies through the push port | One prescription decision the order can point at |
| 21 | notifications | identity | Push reads customer privacy and rider profile through ports those modules own | Token store and FCM adapter. Send after commit |
| 22 | riders | identity, notifications | Reads delivered-order counts through the order port, which is empty until orders land | Profile, wallet, presence in Redis, admin review |
| 23 | orders | cart, customer, billing, riders, prescriptions, notifications | Checkout, Cashfree, invoice, ride offers | COD and prepaid. Coupon redemption and wallet debit in the checkout transaction. ShedLock on the offer sweep |
| 24 | reports | billing, stock, expenses, crm, distributors, offers | Read-only queries. No second copy of sale math | 23 reports |
| 25 | dashboard | reports | Calls the report load | Pharmacy home |
| 26 | oversight | reports, dashboard | Read-only insight on support, employees, CRM, and the books | Fleet |

## Gaps closed while migrating, not after

These are the defects the new module must not preserve. Detail is in `docs/architecture/PHARMACY_SERVER_REFACTOR_ARCHITECTURE.md` and `docs/modules/_master-gap-register.md`.

| When | Close |
| --- | --- |
| identity | PIN lockout. OTP send cap. A resend does not reset the guess count. OTP delete and session issue commit together. Licence file is written, the row commits, then the old object is deleted. No JWT secret in the jar |
| billing | Card and UPI online sales store `paid_online`. CRM does not treat them as udhaar |
| coupons | Checkout inserts `coupon_redemption` and enforces the use limit |
| customer | Wallet debit happens in checkout, or the quote stops offering a debit |
| prescriptions | An approved upload is the order’s prescription decision |
| orders | Cancel versus a late payment success has one winner. Ride-offer sweep takes a ShedLock. Rider location is not process memory |
| care | A dose reminder is a row with `run_at`, not a boolean nobody sends |
| all | Tenant queries carry the pharmacy id from the principal. 400, 401, 403, 404, 409, and 500 use `ApiResponse` |

## Done when

ArchUnit passes, Flyway builds an empty database, JaCoCo line and branch coverage for this app is 100% with no skipped tests, Bruno covers the migrated routes, and partner console, admin, and the mobile clients read `ApiResponse`.
