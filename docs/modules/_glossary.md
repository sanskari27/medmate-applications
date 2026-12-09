# Glossary

Terms are copied from each module document's glossary. The same word can mean a different thing in two modules. Both meanings are kept.

| Term | Module | Meaning |
| --- | --- | --- |
| `/test/*` and `/probe/*` | app | Routes that exist only in test sources |
| `distributors:delete` | distributors | Permission to set `active` to false |
| `employees:delete` | employees | Permission to set status to `inactive`. It does not delete. |
| `flat` | offers | Currency amount off the unit MRP, later capped at MRP by billing. |
| `flat` | coupons | Discount is `discountValue`, capped at the order total. `maxDiscount` is rejected |
| `itemCount` | offers | Computed count. Not a column. |
| `pct` | offers | Percent of MRP, applied later by billing as value divided by 100. |
| `pct` | coupons | Discount is a percent of the rounded order total, optionally capped by `maxDiscount` |
| `riderLive` | app | Actuator health indicator that stays down until online riders and active orders are loaded |
| `rx` | care | The catalog drug flag `prescriptionRequired`, copied onto a line at read time |
| `showInPurchases` | distributors | Stored and returned here. Enforced by stock when a purchase is created |
| `TXN-###` | distributors | A row in `distributor_transaction`. One sequence per pharmacy, shared with stock's purchase and return posts |
| Access token | identity | HS256 JWT, subject = account id |
| Account | identity | A row in `account`. Types: admin, staff, pharmacy, customer, rider |
| Active | offers | Boolean column. Inactive rows stay in the HTTP list and are omitted from `ActiveOffers`. |
| Admitted | wards | Open stay. The only status the list returns, and the only status transfer and discharge accept. |
| App section | customer | A staff-authored home block with a title, banner, image, and category images |
| Audience | shared | `CUSTOMER`, `RIDER`, or `ONLINE_RIDERS`. |
| Audience | notifications | `CUSTOMER` or `RIDER` on the row. `PushAudience.ONLINE_RIDERS` is a send mode, not a stored value. |
| Banner | coupons | Image bytes at `{uploadPrefix}/coupon-banners/{couponId}` |
| Batch | stock | `(pharmacy, product, batch number)` row in `inventory_batch` |
| Bed | wards | The string `<code>-<number>` plus `bed_number`. There is no `bed` table after `V26`. |
| Beds held | wards | The highest `bedsHeld` bed numbers. They cannot be assigned. The maintenance flag is a separate switch. |
| Bill | billing | One invoice in `bill`, counter or online |
| Block state | identity | `clear`, `requested`, `blocked`, computed from `account.disabled` and an open block request |
| Blocked | oversight | The owner account is disabled. Not a verification status |
| Blocker | cart | A string code that makes `checkoutAllowed` false. |
| Board | care | The dosage response: week, today's progress, groups, medicines, one low-stock card |
| Books | reports | One pharmacy's `ReportBooks`: the lists `ReportStore.load` returns |
| Books | oversight | `ReportBooks` loaded for one pharmacy by the reports module |
| Bucket | dashboard | One day or one calendar month inside the selected window. |
| Carrying | orders | `RIDER_ASSIGNED`, `RIDER_ARRIVED_PHARMACY`, `RIDER_ON_THE_WAY`, `RIDER_ARRIVED_CUSTOMER` |
| Cash | dashboard | Not the exact pay mode `credit`. It is not "notes and coins only". |
| Cash-out | riders | A request that debits the wallet and stores a payout destination. Status `requested` only |
| Catalog | stock | The medicine database, separate from the pharmacy database |
| Catalog database | app | `medmate.catalog.*`, medicine catalog, pool from `CatalogConfiguration` |
| Category | expenses | A heading. Eleven names are always offered. Others are whatever was saved. |
| Channel | billing | `counter` or `online` |
| Checkout | orders | One customer submit. `checkout_id` groups the pharmacy slices that came from it |
| Code / `id` | distributors | `DST-###` on the distributor. The JSON field is `id`. The path parameter is `code` |
| Code / JSON `id` | employees | `EMP-001` style identifier, unique per pharmacy, not globally. |
| COGS | reports | Current batch rate times quantity, called the sold batch rate in the P&L note |
| COGS | dashboard | Current batch rate times quantity, negated on a line return. |
| Collection | orders | A Cashfree UPI session opened at the door for COD. It does not move `status` |
| Complete | care | POST that stamps `completed_at`, turns reminders off, and shortens `ends_on` |
| Compliance | riders | The admin check: account type admin, or staff subtype compliance |
| Compliance review | oversight | Verification status `pending_compliance` |
| Coupon | offers | Staff-entered text. JSON `code`. Column `offer.coupon`. Upper case. |
| Course | care | A `customer_medicine` row from `starts_on` through `ends_on`, or open-ended |
| Credentials JSON | notifications | Service-account JSON from `MEDMATE_FCM_CREDENTIALS_JSON`. Not reproduced here. |
| Credit | customer | An integer on `customer_wallet.balance`. 15 for an order, 100 for a referral. Not paise |
| CRM database | catalog | The app's primary Postgres. This module does not query it |
| Customer | customer | `AccountType.CUSTOMER` and not disabled |
| Day range | shared | Two optional calendar dates. A missing end means no bound on that side. |
| Detail | leads | The full JSON object under `lead` |
| Device token | notifications | The FCM registration string stored in `device_push_token.token`. Not an access token. |
| Directory reader | oversight | Enabled admin, or enabled staff with at least one subtype |
| Discharged | wards | Closed stay. Charge stored in `settled_amount`. The JSON field that carries it is `outstanding`. |
| Display name | catalog | Optional label added in V2. Blank input is stored as null. Search can match it |
| Distributor | distributors | A supplier firm for one pharmacy. Identity is `(pharmacy_id, code)` |
| Document label | employees | One of the ten catalog strings, not a unique slot. |
| Document store | riders | Identity's blob store. S3 when a bucket is configured |
| Dormant | oversight | Approved, and no sale after approval |
| Dose | care | One `customer_dose` at a clock time on a date. Status `pending`, `taken`, or `skipped` |
| Drug | catalog | A row in `drugs` plus its child tables. API array name `drug` |
| Dues | dashboard | All-time remaining credit by phone, oldest bill first, not limited to `range`. |
| Earn | riders | A positive ledger row tied to one order. One per rider and order |
| Employee | employees | A row in `employee`. Not an `account` and not pharmacy staff. |
| Exclusive | reports | A purchase amount. Taxable is rate times paid quantity. GST is added on top |
| Expense | expenses | One row in `expense` for one pharmacy. The number looks like `EXP-1001`. |
| Expiring | stock | Positive qty with expiry from the current Asia/Kolkata month through four months ahead |
| Expiring | dashboard | Batch qty above zero whose expiry month is within four months, or already past, or unparseable. |
| Expiring | oversight | On the detail stock card, batches whose expiry month is this month through four months ahead. On the fleet rank, that value plus expired value |
| Export | expenses | A JSON list of every row in the window. Not a CSV response. |
| Extra | billing | The bill-level discount in `extra_type`, `extra_value`, and `extra_amount` |
| Extra | reports | Bill-level `extra_amount`, spread across positive lines |
| Extra | dashboard | `bill.extra`, the bill-level adjustment billing stored separately from unit price. |
| Family relation | care | A member who is not self. Create allows ten relations. `self` is not one of them |
| Fee share | billing | This pharmacy's portion of order-level tax, platform, handling, COD, and instant fees |
| Final review | oversight | Verification status `pending_admin` |
| Fix | riders | The latest coordinates for one rider. Not a history |
| Fleet | oversight | All pharmacies, with counts and top-five ranks |
| FMCG | catalog | The non-drug catalog. API name `fmcg`. Table `otc_fmcg`. The module does not define the acronym |
| Form / type | leads | `contact`, `demo`, `early-access`, or `pharmacy-partner`. The query parameter is `type`. The 400 detail says "Form" |
| Free qty | stock | Units received or returned that are not multiplied into tax or the ledger. They do change on-hand qty |
| Fresh | riders | Recorded no more than 30 seconds ago |
| Goods payable | cart | Merchandise minus discount plus distance delivery, before the flat fees. |
| Goods payable | orders | Merchandise − discount + delivery. Stored on `customer_order_pharmacy.payable` |
| GRN | reports | The purchase `code`, shown as the first column of purchase summary |
| Group | cart | The lines assigned to one pharmacy inside a stack. Coupon and delivery are computed per group. |
| Honeypot | leads | JSON field `companyWebsite`. A non-empty string drops the request |
| Hospital | wards | The only `pharmacy_type` allowed to call these routes. |
| Id / `OFR-` code | offers | Server-assigned identifier. JSON `id`. Path `{code}`. Column `offer.code`. |
| Idle | riders | No fix, or a fix older than 180 seconds, and not on an active order |
| Inclusive | reports | A sale amount that still contains GST. Taxable is backed out with `taxableOf` |
| Inclusive | dashboard | Line amount after the bill-level extra share. This is what net sales add up. |
| Inclusive amount | expenses | `amount` already contains GST. The summary tax is backed out of it. |
| Khata | reports | Per-phone credit balance after returns and FIFO repayments |
| Kolkata day | dashboard | A local date in `Asia/Kolkata`, for both "today" and the dates `ReportStore` derives from timestamps. |
| Kolkata day | care | The date of `Clock` in `Asia/Kolkata`, not the server's default zone |
| Lead | leads | One row in `website_leads` |
| Ledger amount | stock | Whole rupees, half-up, posted to the distributor only when it is at least 1 |
| Ledger amount | reports | Integer rupees stored on a purchase or purchase return |
| LIKE pattern | shared | The needle wrapped for a SQL `LIKE`, with wildcard characters escaped. |
| Line | cart | One product id and a quantity on `customer_cart_line`. |
| Line net | billing | Unit price times qty, after offer and line discount, before the bill extra |
| Low | dashboard | On-hand at or under the product reorder level, including zero. |
| Low stock | care | Supply days of 7 or fewer (`LOW_STOCK_DAYS`) |
| Margin | dashboard | `gross / taxable * 100`, scale 2. The `%` sign is not in the JSON. |
| Medicine catalog database | catalog | The Postgres named `medicine_data` locally, configured as `medmate.catalog.url` |
| Mirror | distributors | A `distributor_transaction` whose type is `purchase` or `return` and whose `reference` is the purchase or return code |
| MRP | catalog | Numeric column `mrp`. The module does not define the acronym. `available` returns it as `price` |
| Nearby | customer | Approved pharmacies within 40 km by haversine. The HTTP list includes pharmacies that do not accept online orders |
| Needle | shared | Trimmed, lowercased search text, used for an exact rank comparison in stock. |
| Net sales | oversight | The name of the sales total. Returns are not subtracted |
| Offer | offers | One row in `offer` for a single pharmacy. In-store discount definition. |
| Offer | billing | An active row from `offer`. Type `pct` is a percent of MRP. Any other type is treated as rupees off MRP |
| Offer | customer | The pharmacy whose online price is shown for a product: nearest in-stock online pharmacy |
| Offer | cart | A pharmacy's online MRP, online price, distance, and available quantity for one product. |
| On hand | stock | `inventory_batch.qty` |
| Online offer | offers | Not a column on `offer` after V12. The partner console uses that name for `/pharmacy/coupons`. |
| Online price | stock | Optional pair `online_mrp` and `online_price` on the product. Customer shelf and cart read this pair |
| Open prescription | care | A saved prescription with at least one line where `scheduled` is false |
| Open profile | app | Any active profiles other than `local`, `prod`, and `identity-it`. Uses `OpenSecurityConfig` and does not open the primary datasource |
| Opening balance | distributors | Integer stored on the firm. Locked after the first transaction row |
| Opening balance | oversight | Sum of `distributor.opening_balance`, treated as a rupee amount with two decimals |
| Outstanding | distributors | Opening plus purchases minus payments minus returns, on the card and the payment cap |
| Outstanding | wards | Computed open charge, or the stored settlement after discharge. |
| Owner | identity | The pharmacy account that `pharmacy.owner_account_id` points at. Role is derived, not stored |
| Owner | employees | `PharmacyRole.OWNER` on the session, which bypasses permission keys. Also a position label that does not do that. |
| Page | shared | A 1-based page index and a size of 1 to 100. Offset is zero-based. |
| Paise split | billing | The line payable in paise, divided across the original units, remainder to the earliest units |
| Partner type | riders | `DELIVERY_PARTNER` or `MEDMATE_EMPLOYEE` |
| Party | expenses | Who was paid. Free text, not a distributor or patient id. |
| Pay mode | wards | `cash`, `upi`, `card`, or `insurance` stored at discharge when the charge is positive. |
| Payable | billing | What the header says the patient paid or owes. Counter: sum of line nets minus extra. Online: the caller's payable, which orders sets to the pharmacy share plus fee share |
| Payable | cart | Goods payable plus tax, platform, handling, COD, and instant fees. |
| Payer | wards | `self` or `insurance` on the admission. Independent of discharge `payMode`. |
| Permission key | identity | A string in `PharmacyPermissions.KEYS`, such as `invoice-settings:update` |
| Pharmacy coupon | coupons | Row owned by one pharmacy. Managed under `/pharmacy/coupons`. Scope is forced to that pharmacy |
| PIN | identity | Four digits, bcrypt in `pin_credential`. Not the OTP |
| Pin | customer | Latitude and longitude on an address. Required since V29 |
| Platform | identity | The `accountType` value `platform` on OTP routes. It means "the one admin or staff row for this phone" |
| Platform | notifications | `IOS` or `ANDROID`, stored and not used at send time. |
| Platform coupon | coupons | Row with `owner_pharmacy_id` null. Managed under `/api/v1/coupons` |
| Prescription / Rx | catalog | Drug boolean `prescription_required`. List filter `prescription`. Available field `rxRequired`. FMCG is always false there |
| Presence | riders | The online flag, in the database and in `RiderLive` |
| Preview | coupons | A customer quote that does not store a use |
| Primary database | app | `spring.datasource.*`, pharmacy data, Hikari pool from `LocalDataSourceConfig` |
| Privacy flag | notifications | `customer_privacy.notifications`. Customer send requires true. |
| Problem detail | shared | The HTTP error body: title, status, detail, and `requestId`. Filter responses also set `type` to `about:blank`. |
| Product id | catalog | Text primary key, at most 80 characters on the HTTP write and id-list paths. Not a UUID |
| Profile | riders | The `rider_profile` row: identity, payout, verification, online flag |
| PTR | reports | The batch `rate` column, shown on stock detail |
| Purchase | stock | A supplier invoice, code `PUR-…`, type `purchase` |
| Push copy | notifications | `PushCopy` wording in shared. Orders also builds `stillLooking` and `order_available`. |
| Push notice | shared | One notification payload: who, audience, title, body, type, subject id, and optional data. |
| Push notice | notifications | `PushNotice` event. Shared defines it. This module delivers it. |
| Rack | stock | A code in `rack`, plus optional primary and alternate slots on the product |
| Ranking range | oversight | Always the trailing 30 Kolkata days, including today |
| Redemption | coupons | A `coupon_redemption` row. This module only counts them |
| Referral code | customer | 8-character code on the wallet. Linking stores `referred_by`. The 100 credits move on the referred customer's first order credit |
| Refresh token | identity | Random hex secret. The database stores its SHA-256 |
| Reorder level | stock | Per product, default 20 on first insert |
| Request id | shared | The correlation value from `X-Request-Id`, or a UUID when the header is missing or unsafe. Attribute name `medmate.requestId`. |
| Request id | app | Header `X-Request-Id`, attribute `medmate.requestId`, MDC `requestId` |
| Return | stock | Stock sent back against one purchase, code `RET-…`, type `return` |
| Return code | billing | `RET-` plus a number, unique per pharmacy |
| Ride offer | offers | Orders-module rider dispatch. Different routes, types, and tables. |
| Ride offer | orders | A row in `rider_ride_offers` for one rider. Not a row in the offers module, which is in-store promotions |
| Rider | riders | An `account` whose type is `RIDER` |
| Saved prescription | care | A `customer_prescription` plus lines. Not an uploaded file |
| Schedule | care | POST that creates medicines from unscheduled lines and marks those lines scheduled |
| Scope `all` | offers | Applies to every product. Stored `product_id` is null. `itemCount` is the inventory product count. |
| Scope `all` | coupons | Quote skips the pharmacy check. Customer list includes the row for every existing pharmacy |
| Scope `product` | offers | Applies to one inventory product id, JSON `target`. |
| Scope `selected` | coupons | Quote and customer list require a `coupon_pharmacy` link |
| Secured profiles | app | `local`, `prod`, `identity-it`. Primary datasource, Flyway, identity security chain, rider-live health |
| Segment | catalog | A category string on `drug_categories` or `otc_fmcg_categories` |
| Selected address | customer | The one `customer_delivery_address` row with `selected` true. Catalog offers, the shelf, cart, and checkout use it |
| Selected stack | cart | The stack whose pharmacy set equals the stored choice, or else the first ranked stack. |
| Self | care | The one family row with relation `self`, created from the account name |
| Shelf | customer | One pharmacy's online-priced, in-stock products, grouped by primary category |
| Sister | wards | The JSON name for the nurse label. |
| Site | leads | `nammamedmate` or `medmatepharmacy` |
| Slice | orders | One pharmacy's share. COD creates the slice rows at checkout. Card and UPI create them after payment |
| Slot | identity | A document name: logo, banner, gst, pan, drug-licence, fssai, trade-licence, pharmacist-certificate, signature |
| Slot | riders | One of the five document kinds |
| Snapshot | reports | A report whose rows ignore the window. Label is `As of today` |
| Spark | dashboard | Seven daily net-sales strings ending today. |
| Stack | cart | A set of at most four pharmacies that together cover every line, plus an assignment of each line to one pharmacy. |
| Staff (pharmacy) | identity | A pharmacy account with a `pharmacy_membership` row and no owned pharmacy |
| Staff (platform) | identity | `account_type` `staff` plus one or more `staff_subtype` rows |
| Stale token | notifications | Firebase `UNREGISTERED` or `INVALID_ARGUMENT`, after which the row is deleted. |
| Standard / instant | cart | How the order is delivered. Instant adds `instant-fee`. It does not change the per-kilometre delivery charge. |
| Statement | distributors | `GET /{code}/payments`. Purchases, payments, and returns |
| Status | leads | `new` or `contacted` |
| Summary | leads | The shorter object in `leads[]`, which still includes phone and email |
| Supply days | care | Estimated days of stock from units on hand, units per dose, weekdays, and times per day |
| Support | leads | `AccountType.STAFF` with `StaffSubtype.SUPPORT` |
| Today | oversight | The clock's date in `Asia/Kolkata` |
| UHID | wards | The admission identity. Uniqueness is per pharmacy among rows with status `admitted`, case-insensitive. |
| Upload queue | care | `prescription_upload` in the prescriptions module. Staff review a file. Care does not read it |
| Verification status | identity | `incomplete`, `pending_compliance`, `pending_admin`, `approved`, `rejected` |
| Verification status | riders | `incomplete`, then `pending` after a complete save, then `approved` or `rejected` |
| Ward | wards | A named, coded unit with a bed count, a daily rate, and a maintenance flag. Not a row in `department`. |
| Wave | orders | `NEAR`, `WIDE`, `GRACE`, or `WIDE_RETRY` on `order_offers` |
| Window | expenses | The `from`/`to` dates. Default is 365 dates ending today in Asia/Kolkata. |
| Window | reports | Inclusive `from` and `to` dates. Default is the current Kolkata month |
| Window | oversight | The selected `7d`, `30d`, or `12m` on the detail route |
| Work rates | riders | One global per-order amount, per-kilometre amount, and daily bonus stages |
| Workplace | employees | Pharmacy name, tagline, address, city, state, owner phone, and logo link, copied onto employee responses for the ID card. |
