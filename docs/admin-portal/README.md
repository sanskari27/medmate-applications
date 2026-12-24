# Admin portal: full control

Status: proposal, not built. Written 24 December 2026 against `apps/admin` and `apps/pharmacy_crm_server` on branch `fix/pre-launch-audit`.

Keep this folder private. It describes weaknesses that exist in the live version.

This set takes the useful ideas from `docs/admin/` and replaces it as the plan to build from. **Do not run `.cursor/commands/admin-portal.md` on the old set.** It targets `apps/pharmacy_server`, which is no longer in the repository, and several of its modules would undo working code. The table at the end shows where each old idea went.

## Goal

MedMate staff can run the whole business from the admin portal: see every record they need, act on every situation, correct every mistake, and prove afterwards who did what and why.

## Principle

"All the controls" means that **every business situation has a named action**. Each action has a role, a reason, an audit row and a way to correct it.

It does not mean that admin can edit any record. A raw "set to delivered" would skip the pharmacy payout, the rider's pay and the customer's reward. A changed bill would no longer match the GST and medicine records.

## Decisions by the owner (23 December 2026)

| Topic | Decision |
|---|---|
| Reach into pharmacy records | Named actions and linked correction entries. Bills, stock and paid records are never edited in place. |
| Money | Finance prepares and pays. A different person, an admin, approves above a limit. Compliance reads only. |
| Refund on a delivered cash order | MedMate refunds the customer first. It then recovers the money from the pharmacy's next payout, or records it against the rider. |
| Earlier documents | Used as input. Every idea that is still useful is included. |

## Documents

Priority is set per action, inside each document.

- **P0**: it is unsafe to take real orders without it.
- **P1**: needed in the first three months.
- **P2**: later.

| # | Document | P0 part | Needs |
|---|---|---|---|
| 00 | [Current state](00-current-state.md) | Read first | – |
| 01 | [Access and roles](01-access-and-roles.md) | Finance and sales rights, admin list and disable | – |
| 02 | [Audit log](02-audit-log.md) | Actor and reason on every write | 01 |
| 03 | [Approvals and corrections](03-approvals-and-corrections.md) | Second approver, reversals, bank-change hold | 01, 02 |
| 04 | [Workspace](04-workspace.md) | Search, stuck-order alert, page patterns | 01 |
| 05 | [Order desk](05-order-desk.md) | Most of it | 02 |
| 06 | [Refunds and disputes](06-refunds-and-disputes.md) | Refund record and recovery | 03, 05, 12, 13 |
| 07 | [Pharmacy lifecycle](07-pharmacy-lifecycle.md) | Pause, lock with reason, safe profile changes | 02 |
| 08 | [Pharmacy record](08-pharmacy-record.md) | None | 07 |
| 09 | [Customers](09-customers.md) | Find and block | 02, 03 |
| 10 | [Riders](10-riders.md) | Suspend, last location | 02, 05, 13 |
| 11 | [Clinical review](11-clinical-review.md) | Oldest first, product search, revoke | 01, 02 |
| 12 | [Payouts](12-payouts.md) | Bank details, expected total, reversal | 03 |
| 13 | [Rider cash](13-rider-cash.md) | Reference, history, correction | 03 |
| 14 | [Daily close](14-daily-close.md) | Daily cash and payout check | 06, 12, 13 |
| 15 | [Catalogue](15-catalog.md) | Hide and undo | 02 |
| 16 | [Recall](16-recall.md) | Written manual procedure | 05, 15, 20 |
| 17 | [Support desk](17-support-desk.md) | Admin can act on a case | 01 |
| 18 | [Leads and sales](18-leads-and-sales.md) | Sales can open leads (in 01) | 01 |
| 19 | [Coupons, offers and referrals](19-coupons-offers-referrals.md) | Who funds a coupon | 03 |
| 20 | [Communications](20-communications.md) | Real email, SMS health | 02 |
| 21 | [Settings and switches](21-settings.md) | Pause switches | 02, 03 |
| 22 | [Privacy and compliance](22-privacy-and-compliance.md) | Assisted data request | 02, 09 |
| 23 | [Reports](23-reports.md) | None | 05, 14 |

## Build order

Build one step at a time. Each step is useful alone. Finish the launch list in [the pre-launch audit](../audits/2026-12-23-pharmacy-crm-server.md) first: backups, alerts and a staging test matter more than any new screen.

| Step | Content | Why now |
|---|---|---|
| 1. Safe base | P0 of 01, 02 and 03, and the email sender (COM-1) of 20 | More power without a trail makes misuse easier and harder to prove. With one admin, the alert replaces the second person, so it must really arrive |
| 2. Fix what is live | The defects in [00](00-current-state.md): order cancel, reassign, delivery code, payout total, cash-out reference | New screens would sit on top of these defects |
| 3. Run the day | P0 of 04, 05, 06, 10, 12, 13 and 14 | Orders, refunds and money close without a spreadsheet |
| 4. Stop harm | P0 of 07, 09, 11, 15, 16, 17, 19, 21 and 22, and the rest of 20 | A bad shop, customer, product or outage can be stopped |
| 5. Grow | P1, starting with 23, 08 and 18 | Founder numbers, activation and sales |
| 6. Later | P2 | Only when real use asks for it |

06, 12 and 13 share one ledger design, so design the three together even if they ship apart. Until 06 ships, the server refuses to cancel an order whose cash is already collected.

## Roles

The five staff roles stay: `finance`, `support`, `sales`, `compliance` and `pharmacist`. One person can hold more than one. A full admin has every right below except where the table says otherwise.

R = read. A = act. P = prepare, another person approves. – = no access.

| Area | Finance | Support | Sales | Compliance | Pharmacist | Admin |
|---|---|---|---|---|---|---|
| Orders | R | A | – | R | R | A |
| Refunds and recovery | P | P | – | R | R, safety calls A | A, approves |
| Pharmacy applications | – | – | – | A, first stage | – | A, final stage |
| Pharmacy basic record | R | R, phone number P | R | A, corrections | R | A |
| Pharmacy tax numbers and documents | R | – | – | A, changes and licences | – | R |
| Pharmacy trading totals | R | – | – | R | – | R |
| Pause a pharmacy | – | A | – | A | – | A |
| Lock or close a pharmacy | P, closing balance | – | – | P | – | A |
| Customers | R, wallet P | A | P, segments only | R | – | A |
| Riders: review | R, bank details only | – | – | A | – | A |
| Riders: suspend | – | A | – | A | – | A |
| Rider rates | P | – | – | R | – | A, approves |
| Prescriptions and medicine requests | – | – | – | R, log only | A | R, assigns work |
| Payouts, rider cash and cash-outs | P | – | – | R | – | A, approves |
| Daily close | P | – | – | R | – | A, signs |
| Catalogue | – | R | A | A, hide only | A, clinical fields and hide | A |
| Recall | – | A, cancels orders and calls | R | A | A | A, closes |
| Support cases and FAQs | R, linked cases | A | – | R | A, cases passed to them | A |
| Leads and partner interest | – | A | A | – | – | A |
| Coupons, offers and referrals | A, funder and referral holds | R | P | – | – | A, approves |
| Announcements | – | P, service notices | P, campaigns | R | – | A, approves |
| Settings and switches | R | R, area pause up to 24 hours A | – | R | – | A |
| Privacy requests and consent | – | P | – | A | – | A |
| Reports | A, own area and the ten numbers | A, own area | A, own area | A, own area | A, own area | A |
| Send log and channel health | – | R, prescriptions and medicine requests without a name | – | R, as support | – | R |
| Audit log | Own actions | Own actions | Own actions | R | Own actions | R |
| Staff and admins | – | – | – | R | – | A |

Two rows change what an admin can do today:

- An admin who is not a registered pharmacist cannot decide a prescription. To decide, the account also needs the `pharmacist` role and a stored registration number. See [11](11-clinical-review.md).
- The person who prepares a payment can never approve it, even as an admin. See [03](03-approvals-and-corrections.md) for a business with one admin.

## Do not build

| Item | Reason | Instead |
|---|---|---|
| Sign in as a pharmacy or a customer | It breaks the proof of who read health data | The pharmacy and customer record pages |
| Edit bills, stock, registers, ledgers or audit rows | They are the pharmacy's and MedMate's legal and money records | Correction entries in [03](03-approvals-and-corrections.md) |
| Free change of order status | It skips stock, cash and payout steps | Named actions in [05](05-order-desk.md) |
| Unlimited wallet credit | Fraud risk | Limited credit with approval in [09](09-customers.md) |
| Raw database console or report builder | Privacy risk | Fixed reports in [23](23-reports.md) |
| Custom role builder | Five roles are enough for a small team | Role map in [01](01-access-and-roles.md) |
| Bulk clinical approval | Each prescription needs a person | Queue with "next" in [11](11-clinical-review.md) |
| Bulk refund | One mistake multiplies | Bulk **cancel** for a recall or an area pause, with a result per order |
| Live rider map | One city, before launch | Last known location and its time |

## Pharmacy plans and subscriptions (P2)

No plan, trial, invoice or paid feature exists for pharmacies today. The only income controls are one commission percentage and customer fees. The website form stores a free-text `plan` (`M/V3__website_leads.sql:22`).

Do not build billing before the owner decides the price model. When that is decided, admin needs: a plan per pharmacy with start and end dates, trial end, invoice, and paid or overdue state. Paid feature limits, automatic reminders for late payment, and self-service upgrades come after the first paying pharmacies. Commission per pharmacy is P1, in [12](12-payouts.md).

## Open questions for the owner

Each document uses the default below and marks it as an assumption.

| # | Question | Default used |
|---|---|---|
| Q1 | Above which amount does money need a second person? | ₹5,000 per payment, editable by admin |
| Q2 | How many people can approve at launch? | Two. With one admin, a 24-hour wait and an alert replace the approval |
| Q3 | What commission do pharmacies pay? | 0%, as today |
| Q4 | Who pays for coupons? | Each coupon names its funder. MedMate is the default for platform coupons |
| Q5 | How is a refund paid? | Cash or bank transfer. MedMate Money cannot be spent at checkout |
| Q6 | A shop accepts and then goes silent. What happens? | Cancel and refund. No move to another shop at first |
| Q7 | Does a rejected licence change stop a live shop? | It pauses online orders only. Counter billing goes on |
| Q8 | Must every prescription decision come from a registered pharmacist? | Yes. To confirm with the pharmacist and a lawyer |
| Q9 | Is the rider insurance promise true? | Unknown. The sign-in screen states it. See [10](10-riders.md) |

## Words used

| Word | Meaning |
|---|---|
| Pharmacy, shop | The partner business. "Shop" is used for the place that packs the order |
| Pause | Stop new online orders. Staff can still sign in and bill |
| Lock | Nobody at the pharmacy can sign in. This is "block" in the current code |
| Close | The pharmacy has left the platform and its balance is settled |
| Suspend | A rider gets no new orders |
| Block | A customer cannot place orders |
| Correction | A new linked entry that cancels all or part of an earlier one |
| Payout | Money MedMate owes a pharmacy |
| Cash-out | Money a rider asks for from the earnings wallet |
| Deposit | Cash a rider hands to MedMate |
| Limit | The amount in Q1 |

## How to read the action tables

Every action has an id, for example `ORD-1`. The columns are:

- **Who**: the roles that can do it. An admin can always do it, unless the text says otherwise.
- **Reason**: `code` means a reason from a fixed list plus a note. `text` means a written reason. `none` means no reason is asked.
- **Second person**: when a different person must approve.
- **Audit**: the action name in the audit log.

File references use short roots:

- `S/` is `apps/pharmacy_crm_server/src/main/java/in/medmate/pharmacy/`
- `M/` is `apps/pharmacy_crm_server/src/main/resources/db/migration/`
- `R/` is `apps/pharmacy_crm_server/src/main/resources/`
- `A/` is `apps/admin/src/`

Table and column names for new data are suggestions. Existing migrations are not edited; new ones start after V49.

## Shared rules

1. The server checks every right. Hiding a button is not a check.
2. An action and its audit row are saved together or not at all. The catalogue is the exception, because it is a second database. See [02](02-audit-log.md).
3. Actions lock the same row that the apps lock, so that staff and an app cannot both win.
4. A repeated request with the same key has one effect.
5. A reason that a customer, rider or pharmacy can read is separate from the internal note.
6. Personal numbers are masked until a person asks to see one, and that view is logged.
7. Legal statements marked "to confirm" need the named professional. This set is not legal or tax advice.
8. `clinic_server` and `doctorconsole` are out of scope.

## Where the old ideas went

| Old module | Taken | Changed or dropped |
|---|---|---|
| 01 Shell | Queue counts, search, command palette, side panel, saved views and notes to [04](04-workspace.md). Audit to [02](02-audit-log.md) | Audit now also covers the writes that exist today. The old module wrote no rows |
| 02 Partner network | Suspend becomes **pause** in [07](07-pharmacy-lifecycle.md). Adoption, activity and missing documents to [08](08-pharmacy-record.md) | Block stays, as **lock**. Removing it would leave no way to shut out a fraudulent shop |
| 03 Onboarding | Reason codes and the message preview to [07](07-pharmacy-lifecycle.md). Partner interest to [18](18-leads-and-sales.md) | Two lead states become a short pipeline. Leads and partner interest stay separate records |
| 04 Orders | Clock per status, links between records and notes to [05](05-order-desk.md) and [04](04-workspace.md) | The ban on cancel and reassign is dropped. Both are live |
| 05 Clinical | Oldest first, waiting time and notes to [11](11-clinical-review.md) | Adds paging, product search and revoke |
| 06 Customers | List, record and wallet correction to [09](09-customers.md) | An erased account has no phone or name any more, so it cannot be found by them |
| 07 Riders | Finance decides cash-outs, wallet on the record and rates to [10](10-riders.md) and [13](13-rider-cash.md) | The new debit-on-approval flow and the `legacy` status are dropped. The live server debits at the request and gives the money back on a rejection |
| 08 Catalogue | Hide and show, publish, opening stock status to [15](15-catalog.md) | The published flag for app sections exists already |
| 09 Commercial | Offers view to [19](19-coupons-offers-referrals.md). Liability to [14](14-daily-close.md) | Coupon use counts exist already |
| 10 Support | FAQ audience to [17](17-support-desk.md). Quiet pharmacies to [08](08-pharmacy-record.md) | Adds reply rights, transfer and reopen |
| 11 Platform | Switches to [21](21-settings.md). Announcements to [20](20-communications.md) | Announcements are delivered. The coupon switch also covers checkout |
| 12 Exceptions | The queue to [04](04-workspace.md) | The `payment_stuck` rule is dropped. It would match nearly every open cash order |
| 13 Returns | Read-only list to [14](14-daily-close.md) | Refunds are added in [06](06-refunds-and-disputes.md) |
| 14 Dues | None | Dropped. "Outstanding" is what patients owe a pharmacy, not what MedMate owes |
| 15 Referrals | List and abuse check to [19](19-coupons-offers-referrals.md) | The link between the two customers is not stored on the entry today |
| 16 Rider day book | Daily statement to [13](13-rider-cash.md) | Uses the live states `requested`, `paid` and `rejected`, and includes bonuses |
| 17 Staff activity | View by person and day to [02](02-audit-log.md) | Export is allowed for admin, and is logged |
| 18 City desk | City filter and counts to [08](08-pharmacy-record.md) | A filter, not a separate page, while there is one city |
| 19 Scorecard | Facts without a score to [08](08-pharmacy-record.md) | A tab on the pharmacy record, not a separate page |
