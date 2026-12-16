# Admin portal upgrade

Implementation docs for the admin app at `apps/admin`. The as-is server behavior stays in `docs/modules/`. This folder is the change to build. Where a sentence here disagrees with `docs/modules/`, this folder is the intended change and `docs/modules/` is what the code does today.

Do not edit `apps/partnerconsole`. Partner console keeps its screens. Server gates that already sit in front of customer online orders may grow a suspend check. They do not add pages to the partner console.

## Decisions

These were confirmed against the current code. Do not reopen them while implementing a module.

| Topic | Build this | Leave this |
| --- | --- | --- |
| Pharmacy hold | Suspend and reinstate, with a reason. Suspend stops new customer online orders. Reinstate clears only that hold. The pharmacy's own `accept_online_orders` value is not changed. The owner account is not disabled. | The current block flow (`block-requests`, `block`, `unblock`) disables the owner account. Remove those buttons from the admin pharmacy screen. Do not delete the server routes in this plan. |
| Rider cashout | A cashout stays `requested` and does not debit the wallet. Finance or admin approves, and the debit happens then. Reject deletes nothing from the balance. | Rows already stored as `requested` were debited at insert time. Do not debit them again. Mark those existing rows `legacy` and show them as already taken. |
| Customer delete | `POST /api/v1/customer/profile/delete` stays immediate. It disables the account and deletes `customer_profile` and `customer_privacy` for that account. Admin can list the disabled account. | No deletion-review queue. Do not restore the deleted profile row. |
| Leads | Website leads stay `new` or `contacted` in `website_leads`. Partner interest stays in `customer_partner_interest`. Admin shows them as two lists. | Do not add qualified, converted, or lost. Do not copy interest rows into leads. |
| Pharmacy reject | The reviewer picks a reason code, sees its title, and writes a comment. The comment stays required. The mail is plain text with a subject, the pharmacy name, the reason title, the comment, and the existing next step. | Do not send HTML mail. The mailer only has a subject and a text body (`ReviewService.Mail`). |
| Customer wallet | Finance or admin posts one reversing entry and a reason. The old entry is not edited. | Do not change referral rules in `WalletRules`. |
| App sections | A section has `published`. The customer app reads published rows only. Existing rows are published by the migration so the app does not go empty. | A save does not publish by itself. |

Pharmacy reject codes:

| Code | Title |
| --- | --- |
| `unreadable_document` | Document is unreadable |
| `name_mismatch` | Name does not match the document |
| `licence_expired` | Licence is expired |
| `incomplete` | Required documents are missing |
| `other` | Other |

The email text is exactly:

```text
{pharmacy name} was not approved.
Reason: {title}
{comment}
You can sign in and submit a new application.
```

Subject stays `Your pharmacy application was not approved`.

Prescription, order-prescription, and medicine-request rejects already store one reason string and push it to the customer. Those three keep that string. They do not use the pharmacy reason catalog.

## Roles

Use the checks in `apps/admin/src/libs/utils/portalAccount/portalAccount.ts`. Staff subtypes are `finance`, `support`, `sales`, `compliance`, and `pharmacist`.

| Check | Who |
| --- | --- |
| Already `canReview` | Admin, compliance |
| Already `canReviewPrescriptions` | Admin, pharmacist |
| Already `canViewOrders` | Admin, pharmacist, support |
| Already `canSupport` | Admin, support |
| Already `canManageCatalog`, `canManageCoupons`, `canPrepareInventory` | Admin, sales |
| Already `canManageUsers` | Admin |
| New `canFinance` | Admin, or staff whose subtypes include `finance` |

A platform admin passes every check. Finance has no extra screen today beyond the money section on Home. `canFinance` is the only new check this plan adds.

## Order

Implement one module per command run. A module starts only when every module it depends on is `done`.

| Order | Module | Depends on | Document |
| --- | --- | --- | --- |
| 1 | Shell | — | [01-shell.md](01-shell.md) |
| 2 | Partner network | Shell | [02-partner-network.md](02-partner-network.md) |
| 3 | Onboarding | Shell, Partner network | [03-onboarding.md](03-onboarding.md) |
| 4 | Orders | Shell | [04-orders.md](04-orders.md) |
| 5 | Clinical review | Shell | [05-clinical.md](05-clinical.md) |
| 6 | Customers | Shell | [06-customers.md](06-customers.md) |
| 7 | Riders | Shell | [07-riders.md](07-riders.md) |
| 8 | Catalog | Shell | [08-catalog.md](08-catalog.md) |
| 9 | Commercial | Customers, Riders, Catalog | [09-commercial.md](09-commercial.md) |
| 10 | Support | Shell, Partner network | [10-support.md](10-support.md) |
| 11 | Platform | Shell | [11-platform.md](11-platform.md) |
| 12 | Exceptions | Orders, Partner network | [12-exceptions.md](12-exceptions.md) |
| 13 | Returns | Shell | [13-returns.md](13-returns.md) |
| 14 | Dues | Shell | [14-dues.md](14-dues.md) |
| 15 | Referrals | Customers | [15-referrals.md](15-referrals.md) |
| 16 | Rider day book | Riders | [16-rider-day-book.md](16-rider-day-book.md) |
| 17 | Staff activity | Shell | [17-staff-activity.md](17-staff-activity.md) |
| 18 | City desk | Shell | [18-city-desk.md](18-city-desk.md) |
| 19 | Pharmacy scorecard | Partner network | [19-pharmacy-scorecard.md](19-pharmacy-scorecard.md) |

## Shared rules for every module

- Admin UI stays in `apps/admin`. Follow the screens, services, and `portalAccount` checks already there.
- Server changes for this plan go in `apps/pharmacy_server`, in the Maven module that already owns the table. Errors stay `ApiProblem` / `ProblemDetail`.
- A new write stores an audit row through the shell audit helper: actor, action, record type, record id, reason, time.
- Reason text is required on suspend, reinstate, wallet reversal, cashout approve, cashout reject, and catalog takedown.
- Do not add a route, status, or table that this folder does not name.
- Do not change partner console copy, routes, or components.
- Clinic and doctor console are out of scope.
