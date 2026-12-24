# Pending before launch: pharmacy_crm_server and its four apps

Updated: 23 December 2026. Scope: `pharmacy_crm_server`, `partnerconsole`, `admin`, `pharmacycustomer`, `pharmacyrider`.

This list holds only what is still open after the pre-launch audit. The fixes are on branch `fix/pre-launch-audit` here and in the mobile repository. They are not deployed, so the live version still has the problems that the branch fixes. Keep this document private until then.

Numbers such as B6 and H46 are the finding numbers of the original audit.

## 1. Must be done before launch

| # | Item | What is needed |
|---|---|---|
| 1 | Review and merge | Review the changes in both repositories, then commit and merge them. |
| 2 | Migrations | Run V42 to V49 on a copy of the production data. They have only run on empty and test databases. |
| 3 | Backups (H46) | Set up backups of both databases and test a restore. A rollback of the server does not undo migrations. |
| 4 | Alerts and error tracker (H46) | Nothing reports a failure today. At least watch health, error rate, database connections and disk space. |
| 5 | Staging test | Use all four apps against a running server. Include a phone for camera, background location, push and sign-in renewal. |
| 6 | Rate limits behind Caddy (B1) | In staging, confirm that two clients get separate limits. |
| 7 | Real services | Test real SMS, S3 and Firebase calls. Tests use stand-ins. |
| 8 | Prescription register (B13) | A pharmacist must confirm it. The catalogue has no H, H1 or X data, so the register lists every prescription medicine. |
| 9 | GST pack | A chartered accountant must approve it. Until then it is a working paper, not for filing. |

### Production settings

| Setting | Note |
|---|---|
| `MEDMATE_DATA_KEY` | Required. 32 random bytes in base64 (`openssl rand -base64 32`). Keep a copy outside the server. If it is lost, stored Aadhaar, PAN and bank numbers cannot be read again. |
| `MEDMATE_SMS_API_KEY`, `S3_BUCKET` | Required. The server does not start without them. |
| `FCM_CREDENTIALS_JSON` | Without it, no push message is sent. |
| `PAYOUT_COMMISSION_PERCENT` | The default is 0. |
| `JAVA_TOOL_OPTIONS` | Set the Java heap to fit the memory of the host. Also set a memory limit for the container. |
| Admin bootstrap token | Remove it after the first use. |

Deploy the server first, then the web consoles, then the mobile apps.

## 2. Decisions

| # | Question | Now |
|---|---|---|
| 1 | What commission do pharmacies pay? | 0% |
| 2 | Who pays for online coupons? | They lower the pharmacy's payout |
| 3 | Are the cash on delivery limits right? | ₹5,000 per order, 3 open orders per customer |
| 4 | Is delivery free (H28)? | Always free |
| 5 | Which pincodes are served? | `560xxx` only |
| 6 | May `finance` staff see payouts and rider cash? | Only admin and compliance |
| 7 | Is "Accident insurance while you ride, paid by MedMate" true? | Shown on the rider sign-in screen |
| 8 | May customers spend MedMate Money at checkout? | No, and the app says so |

## 3. Not built

| Item | State |
|---|---|
| Online payment (B6) | CARD and UPI are switched off. A real Cashfree integration needs create, refund, webhook, confirm, `environment` and a daily reconciliation. |
| Push on iOS (H16) | Neither mobile app registers for it. |
| Referral code | The invite asks friends to use a code, but the customer app has no screen to enter one. |
| Rider app | No sign-out. The bell button does nothing. |
| Pharmacy bank details | Payouts do not hold them. Finance needs them from another source. |
| Old orders | Orders delivered before the release get no payout row. |
| Stuck-order alert (B5) | Admin has a "Stuck" filter for orders without a change for 30 minutes. Nothing sends an alert. |
| Recheck details | The reviewer sees that a live shop is being rechecked, but not what changed. |
| Pharmacy reminders and campaigns | They are stored but never sent. |
| Patient records | A pharmacy cannot correct a name or remove a record. One phone number means one chart for the family. |
| Day close | Opening cash can be counted once per day. There is no closing step. |

## 4. Known limits

| Item | State |
|---|---|
| One container (H45) | Each deploy stops all four apps for a short time. Sockets work in one process only. |
| Public search | No limit per IP address. |
| Uploads | No malware scan. Parcel and support photos are stored in Postgres. Some uploads to S3 run inside a database transaction. |
| Error codes | Most errors carry a general code, so the apps show the message text. |
| Supplier ledger | Whole rupees only. Paise are rounded. |
| Returned stock | It goes back on sale. Use a "damaged" stock adjustment for goods that cannot be sold. |
| Rider offers | The nearest riders can be asked again before riders who are further away. |
| Repeated write-off | If a stock adjustment times out and the page is reloaded, sending it again can remove the stock twice. |
| Repeated cash deposit | The same risk exists if staff close the form after a lost answer and open a new one. |
| Data key | There is one key and no way to change it yet. |
| Load | Not tested on production hardware. |
