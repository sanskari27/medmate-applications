# 00 Current state

What the admin portal does today, and what is wrong with it. Read from the code on 24 December 2026. Nothing was run. File roots are in the [README](README.md).

## What works today

| Area | Admin can | Who, by the server |
|---|---|---|
| Home | See counts of pharmacies by status, type and city | Any staff role |
| Pharmacies | List, open, block and unblock. Staff can ask for a block | Any staff role reads. Only an admin blocks |
| Applications | Approve or reject in two stages | Compliance, then admin |
| Orders | Search, filter, see stuck orders, cancel, find another rider, make a new delivery code, see the parcel photo | Support, pharmacist |
| Order prescriptions | Approve or reject | Pharmacist |
| Prescription uploads, medicine requests | Approve or reject | Pharmacist |
| Riders | Review, open documents, set pay rates and daily bonuses | Compliance |
| Rider cash | See cash held, record a deposit, decide a cash-out | Compliance |
| Payouts | List, export, mark as paid | Compliance |
| Support | Edit FAQs, read cases. Support staff claim, reply and resolve | Support. An admin only reads cases |
| Leads | List, mark as contacted | Support |
| Catalogue, app sections, coupons, opening stock | Create and edit | Sales |
| Staff | Add, change roles, disable | Admin |

A full admin passes every check except claim, reply and resolve on a support case.

## Confirmed defects

These exist now. Fix them before new screens are built on top. "Fixed by" names the document with the new rule.

### Access

| # | Defect | Evidence | Fixed by |
|---|---|---|---|
| D1 | Finance staff are refused payouts, rider cash and cash-outs | `S/application/orders/PayoutService.java:201`, `S/domain/riders/RiderRules.java:118` | [01](01-access-and-roles.md) |
| D2 | Sales staff cannot open leads | `S/domain/leads/LeadRules.java:138` | [01](01-access-and-roles.md) |
| D3 | A full admin cannot claim, reply to or resolve a support case | `S/domain/support/SupportRules.java:135` | [17](17-support-desk.md) |
| D4 | An admin account cannot be listed or disabled in the product. New admins come only from the bootstrap token | `S/application/identity/StaffService.java:67`, `S/application/identity/AuthService.java:296` | [01](01-access-and-roles.md) |
| D5 | Every staff role can read the trading totals of all pharmacies. The screen hides them from some roles, but the server sends them | `S/application/oversight/InsightHome.java:86`, `A/screens/dashboard/fleetSections.ts:37` | [01](01-access-and-roles.md) |
| D6 | Every staff role can open pharmacy documents | `S/domain/identity/AccessPolicy.java:53` | [01](01-access-and-roles.md) |
| D7 | One compliance user can approve a rider, set the pay rate, record the rider's cash and pay the cash-out | `S/domain/identity/AccessPolicy.java:28` | [03](03-approvals-and-corrections.md) |

### Audit

| # | Defect | Evidence | Fixed by |
|---|---|---|---|
| D8 | There is no general audit log | No such table in `M/` | [02](02-audit-log.md) |
| D9 | A direct block or unblock saves no reason, person or time | `S/application/identity/OwnerService.java:206` | [07](07-pharmacy-lifecycle.md) |
| D10 | A change of staff roles saves no person and no old value | `S/application/identity/StaffService.java:99` | [02](02-audit-log.md) |
| D11 | A change of rider rates overwrites the old rates and saves no person | `S/application/riders/RiderAdminService.java:255` | [10](10-riders.md) |
| D12 | The log of who opened health records is written, but no code reads it | `S/persistence/privacy/HealthAccessRepository.java:7` | [02](02-audit-log.md) |

### Orders

| # | Defect | Evidence | Fixed by |
|---|---|---|---|
| D13 | Cancelling a cash order after the rider took the money records no refund. The dialog says "The customer gets back what they paid" | `S/domain/orders/OrderRules.java:239`, `A/screens/order-detail/components/OrderActions/OrderActions.tsx:17` | [05](05-order-desk.md), [06](06-refunds-and-disputes.md) |
| D14 | Cancelling after pickup puts the items back in stock at once, while the rider still has the parcel | `S/application/orders/OrderCancellation.java:55` | [05](05-order-desk.md) |
| D15 | The pharmacy is not told that its order was cancelled | `S/application/notifications/PharmacyNotice.java:23` | [05](05-order-desk.md) |
| D16 | "Find another rider" clears the old rider and does not record who it was. The same rider can get the offer again. The customer is told "The pharmacy accepted your order" a second time | `S/application/orders/AdminOrderService.java:228`, `S/application/orders/OfferDispatch.java:92`, `S/domain/orders/OrderRules.java:459` | [05](05-order-desk.md) |
| D17 | Support and pharmacist staff see the delivery code, which proves delivery. A new code is only written to the server log, and the customer gets no message | `S/application/orders/AdminOrderService.java:122`, `S/application/orders/AdminOrderService.java:244` | [05](05-order-desk.md) |
| D18 | The reason that staff type is saved as the order's status note, which the customer's order also contains | `S/application/orders/OrderBook.java:49`, `S/application/orders/OrderViews.java:250` | [05](05-order-desk.md) |
| D19 | The person and note behind each step are stored, but the order page shows only the status and time | `S/application/orders/OrderViews.java:184` | [05](05-order-desk.md) |
| D20 | An order that a shop accepted never expires. Only orders that wait for payment, prescription or confirmation do | `S/application/orders/OrderExpiry.java:45` | [05](05-order-desk.md) |

### Pharmacies

| # | Defect | Evidence | Fixed by |
|---|---|---|---|
| D21 | A live pharmacy's profile change is in use before anyone reviews it | `S/domain/identity/Pharmacy.java:171` | [07](07-pharmacy-lifecycle.md) |
| D22 | Rejecting that change marks the whole pharmacy as rejected. The old values do not come back | `S/domain/identity/Pharmacy.java:198` | [07](07-pharmacy-lifecycle.md) |
| D23 | A block signs out the whole shop. Orders it has accepted stay open with nobody to pack them | `S/infrastructure/security/JwtAuthenticationFilter.java:101`, `S/application/identity/OwnerService.java:207` | [07](07-pharmacy-lifecycle.md) |
| D24 | No date is stored for the validity of a drug licence | `M/V2__identity.sql:34` | [07](07-pharmacy-lifecycle.md) |

### Money

| # | Defect | Evidence | Fixed by |
|---|---|---|---|
| D25 | "Mark as paid" does not send the total that staff transferred. A return recorded in between changes the amount without a warning | `S/application/orders/PayoutService.java:127` | [12](12-payouts.md) |
| D26 | One bank reference can cover payouts of several pharmacies | `S/domain/orders/PayoutRules.java:61` | [12](12-payouts.md) |
| D27 | A paid payout cannot be corrected, and a later return is refused | `M/V47__payouts.sql:17`, `S/application/orders/PayoutService.java:80` | [12](12-payouts.md) |
| D28 | Pharmacy bank details for payouts are not stored | [Audit, section 3](../audits/2026-12-23-pharmacy-crm-server.md) | [12](12-payouts.md) |
| D29 | A cash-out is marked as paid without a bank reference. A decided cash-out disappears from the only list | `S/application/riders/RiderWalletService.java:189` | [13](13-rider-cash.md) |
| D30 | A wrong cash deposit cannot be corrected. Only positive amounts are accepted | `S/domain/riders/RiderRules.java:339` | [13](13-rider-cash.md) |
| D31 | An approved rider can change bank details without a review. Identity numbers are locked, bank details are not | `S/domain/riders/RiderOnboarding.java:262` | [03](03-approvals-and-corrections.md) |
| D32 | Every coupon discount lowers the pharmacy's payout, whoever created the coupon | `S/application/orders/PayoutService.java:68` | [19](19-coupons-offers-referrals.md) |

### Riders, clinical and messages

| # | Defect | Evidence | Fixed by |
|---|---|---|---|
| D33 | The only way to stop an approved rider is "reject". The server accepts it, but the screen does not offer it | `S/domain/riders/RiderRules.java:223`, `A/libs/utils/riders/model/model.ts:133` | [10](10-riders.md) |
| D34 | Rejecting a rider deletes the location that the "arrived" steps need. A parcel on the way can get stuck | `S/application/riders/RiderAdminService.java:203`, `S/application/orders/RiderTripService.java:273` | [10](10-riders.md) |
| D35 | Prescription queues load only the newest 100 rows. The people who wait longest are the ones that disappear | `S/application/prescriptions/PrescriptionService.java:216`, `S/application/orders/AdminOrderService.java:153` | [11](11-clinical-review.md) |
| D36 | To approve a prescription upload, the pharmacist types product ids by hand, although a product search exists on the server (`S/feature/catalog/CatalogSearchController.java:19`) | `A/screens/prescription-detail/PrescriptionDetailPage.tsx:293` | [11](11-clinical-review.md) |
| D37 | A decided prescription cannot be revoked | `S/application/prescriptions/PrescriptionService.java:232` | [11](11-clinical-review.md) |
| D38 | No email leaves the server. The only mail sender writes the subject to the log, so an applicant never hears the decision | `S/infrastructure/identity/RecordingMailSender.java:15` | [20](20-communications.md) |
| D39 | The buttons for 7 days, 30 days and 12 months on a pharmacy's activity do not reach the server, which always uses 30 days | `A/screens/pharmacy-detail/components/PharmacyActivity/PharmacyActivity.tsx:11`, `S/application/oversight/InsightService.java:92` | [08](08-pharmacy-record.md) |

## What admin cannot do at all

| Need | State |
|---|---|
| Find a customer who has no order | No admin route or screen |
| Block a customer | Only pharmacy owners and staff accounts can be disabled |
| Refund a delivered order | Only the pharmacy can record a return |
| Correct a deposit, a payout or a wallet credit | No correction entry exists |
| Pause online orders for one shop, one area or the platform | Not in the code |
| Change fees, commission, limits or the service area | Set in the server's settings or in code. See [21](21-settings.md) |
| Hide a harmful product, or recall a batch | Not in the code |
| Send a notice to pharmacies, riders or customers | Not in the code |
| See partner interest from the customer app | Stored, but no screen shows it (`S/application/customer/CustomerProfileService.java:129`) |
| Read orders, sales and delivery numbers for the platform | Home counts pharmacies, not orders |

## Problems of use

| Problem | Evidence |
|---|---|
| Filters are not in the page address, so Back loses them and a view cannot be shared | `A/screens/orders/OrdersPage.tsx:72` |
| The pharmacy list has no search, filter or sort | `A/screens/pharmacies/PharmaciesPage.tsx:57` |
| Records do not link to each other. The order page shows the customer id as plain text | `A/screens/order-detail/OrderDetailPage.tsx:535` |
| Menu items are buttons, so they cannot open in a new tab | `A/components/organisms/Sidebar/Sidebar.tsx:85` |
| Bulk actions exist only on Payouts, and export only on Payouts and opening stock | `A/screens/payouts/PayoutsPage.tsx:79` |

Not confirmed, to check when 04 is built: colour contrast of the amber label, and keyboard focus in the confirm dialog. The designer calculated both from the code.

## Useful things that already exist

| Need | Reuse |
|---|---|
| Append-only log | The health access log, `S/application/privacy/HealthAccessLog.java:14` |
| Two-step approval | Block request and decision, `S/application/identity/OwnerService.java:145` |
| Correction by an opposite entry | Supplier payment reversal, `M/V48__daily_operations.sql:13` |
| One-effect requests | The key on cash deposits, `M/V49__cash_deposit_once.sql:1` |
| Scheduled work that runs once | `S/application/orders/OrderExpiry.java:50` |
| CSV export | `S/application/orders/PayoutService.java:103` |
| Order search | `S/application/orders/AdminOrderService.java:88` |
| Owner of a case | `assignee_id`, `M/V4__support.sql:25` |

## Limits that shape the plan

| Limit | Effect |
|---|---|
| The server runs as one process, and live connections sit in its memory | Alerts and live queues work only while there is one server |
| The catalogue is a second database | A catalogue change and its audit row cannot be one transaction |
| Parcel and support photos are in Postgres | Never load them in a list |
| Installed apps contain fixed text for pincodes and rewards | Some settings need an app release first |
| Online payment is switched off | Refunds are for cash orders. Card refunds wait for a real gateway |
