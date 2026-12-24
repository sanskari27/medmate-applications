# 04 Workspace

Needs: [01](01-access-and-roles.md). Every other document uses these page patterns.

## Outcome

A person signs in, sees what needs them now, opens it in one click, acts, and moves to the next one. Nobody has to keep looking at a list to notice a problem.

## Use cases

| Who | When | Why |
|---|---|---|
| Support | A customer calls | Type the phone number and see the customer, the order and the case |
| Support | An order stands still at 9 p.m. | Get an alert, not find it by chance |
| Pharmacist | Start of the shift | Work the oldest prescription first and go to the next |
| Finance | Handing over to a colleague | Leave a note on the payout |
| Admin | Any time | See what waits, how long, and who has it |

## Today

- Home counts pharmacies. It shows no work to do and no orders.
- 17 menu items in groups, several with one item (`A/routes/routeConfig.tsx:45`).
- Order search exists. There is no search over other records.
- Filters are lost on Back, records do not link, and there are no internal notes (see [00](00-current-state.md)).
- Only support updates live.
- A person without the right to a page is sent to Home without a message (`A/routes/AppRouter.tsx:113`).

## Menu

Nine groups. Empty groups are hidden. Every item is a real link, so it can open in a new tab. Queue items show a count.

| Group | Items |
|---|---|
| Today | My queue, alerts, approvals |
| Orders | All orders, stuck, refunds and disputes |
| Pharmacies | Directory, applications, profile changes |
| Customers | Directory, privacy requests |
| Riders | Directory, applications |
| Clinical | Uploads, order prescriptions, medicine requests, recalls |
| Money | Payouts, rider cash, cash-outs, daily close |
| Growth and support | Cases, FAQs, leads, partner interest, coupons, announcements |
| Platform | Catalogue, app sections, opening stock, reports, staff, audit log, settings |

## Today page

**My queue** lists work by type, with the number waiting and the age of the oldest. It shows only types that the person can act on.

| Work | Shown to |
|---|---|
| Stuck orders, orders without a rider, silent shops | Support, admin |
| Parcels that must come back | Support, admin |
| Refunds to prepare | Support, finance, admin |
| Payouts, cash-outs and bank changes to handle | Finance, admin |
| Approvals | Admin |
| Applications, profile changes, expiring licences | Compliance, admin |
| Prescriptions and medicine requests | Pharmacist. An admin sees the count |
| Cases without a reply | Support, admin |
| Leads to call today | Sales, admin |
| Privacy requests near the deadline | Compliance, admin |

## Alerts

An alert is for work that gets worse by waiting. It appears in the portal, and for the marked ones also outside it, by the channel in [20](20-communications.md).

| Alert | Default trigger | Outside the portal | Priority |
|---|---|---|---|
| Order has not moved | 30 minutes, the present "stuck" rule (`S/domain/orders/OrderRules.java:487`) | Yes | P0 |
| No rider found | 15 minutes in "assigning rider" | Yes | P0 |
| Order prescription close to expiry | 4 hours before the 24-hour limit | Yes | P0 |
| SMS or push failing | As in [20](20-communications.md) | Yes, by a channel that is not SMS | P0 |
| Rider holds too much cash or for too long | Above the cash limit, or more than 24 hours | No | P1 |
| Approval waits | 4 hours | Yes | P1 |
| Licence expires | 30, 15 and 5 days before | No | P1 |
| Case of priority 1, danger, has no first reply | 10 minutes, by day and night | Yes | P0 |
| Other case has no first reply | The times in [17](17-support-desk.md) | No | P1 |

An alert has one owner. "I have it" stops the reminders for 30 minutes. If nobody takes a P0 alert in 10 minutes, it goes to all admins.

## Search

One field in the header, also opened with `/`.

| Typed | Finds |
|---|---|
| Phone number, full | Customer, rider, pharmacy owner, staff, lead, orders |
| Order id, or its first 8 characters | Order |
| Ticket, for example `TKT-120` | Case |
| Bank reference | Payout or cash-out |
| Two or more letters | Pharmacy, rider or customer name, product |

Results are grouped, limited to 5 per group, and contain only what the role can open. Identity and bank numbers cannot be searched, because they are stored encrypted.

## Page patterns

Build these once, before new screens.

| Pattern | Must have |
|---|---|
| List | Search, filters in the page address, sort, page control with the true total, export where allowed, selection where bulk is allowed |
| Record | Name, state, warnings such as "Paused" or "Bank change on hold", tabs, linked ids, action bar, side area with notes, assignee and history |
| Queue | Oldest first, age, assignee, "take", "next" after a decision |
| Action dialog | What will happen, in plain words with the real amount and people; reason; whether a second person must approve; the button names the action |
| Page states | Loading, empty, error with "Try again", offline, no right with the name of the role that has it |
| Masked value | Last 4 digits, "Show" for the roles that can, logged |

Existing parts to reuse: `DocumentPreview`, `EmptyState`, `ModalDialog`, `PageBar`, `StatusPill` in `A/components/molecules/`.

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| WRK-1 | Search all records | Everyone | Signed in | Shows only what the role can open | none | No | none, it is a view | P0 |
| WRK-2 | Take an alert | Support, Finance, Compliance, Pharmacist | The alert is in their area | The person becomes the owner | none | No | `alert.take` | P0 |
| WRK-3 | Take or assign work | Support, Compliance, Pharmacist, Finance, Sales | The record is in their area. Only an admin assigns to others | The assignee is shown to everybody | none | No | `work.assign` | P0 |
| WRK-4 | Add a note | Everyone | They can open the record | Text up to 2,000 characters, with name and time. It cannot be changed | none | No | `note.add` | P0 |
| WRK-5 | Withdraw a note | The author | Within 15 minutes | The note shows "withdrawn", and the text stays in the audit log | none | No | `note.withdraw` | P1 |
| WRK-6 | Save a view | Everyone | On a list | The filters get a name, for this person | none | No | none, it is personal | P1 |
| WRK-7 | Open a page or record by command | Everyone | Ctrl or Cmd + K | Goes there. It never changes data | none | No | none, it is a view | P1 |
| WRK-8 | Preview a row beside the list | Everyone | On orders, pharmacies and customers | Opens the short record without leaving the list | none | No | none, it is a view | P1 |
| WRK-9 | Bulk assign or export | Everyone with that right | Rows are selected | Shows the count first, and the result per row | none | No | `work.assign`, or the export action | P1 |

## Rules

1. Notes are for staff only. No customer, rider or pharmacy answer contains them. The dialog says so, and warns not to write health details in a note.
2. Every id on a page is a link if the role can open the target.
3. After a decision in a queue, the next oldest open item appears.
4. **Two people, one record.** The page shows who else has it open. If it changed since it was loaded, the server refuses the action and the page shows what changed and keeps the typed text.
5. Lists show "Updated at" with a refresh button. Queues refresh every 30 seconds.
6. All times are India time.
7. Destructive buttons never sit beside the usual next step.

## Accessibility and screen size

WCAG 2.2 AA. All work can be done with the keyboard. Dialogs take the focus, keep it and give it back. Errors are announced. State is never shown by colour alone. Text contrast is at least 4.5:1. The portal works from 768 px; tables keep the first column in view.

## Failure cases

| Case | Behaviour |
|---|---|
| The count service fails | The queue page still opens; the count shows a dash |
| The alert channel fails | The alert stays in the portal and goes to the second channel |
| Two servers run one day | Live updates need a shared channel first. Until then the 30-second refresh is the safe base |

## Server and data

- Tables for notes, assignments and alerts. Cases already store an assignee (`M/V4__support.sql:25`); keep that one for cases.
- A one-minute job raises alerts, in the same way as `S/application/orders/OrderExpiry.java:50`. An alert is unique per record and trigger, so it is not raised twice.
- Search asks each area for an exact phone or id first, and then a name prefix. No separate search engine.

## Acceptance criteria

- **AC-1** Given an order that has not moved for 30 minutes, when one more minute passes, then an alert exists, and a message has left the portal.
- **AC-2** Given nobody takes that alert, when 10 minutes pass, then all admins get it.
- **AC-3** Given a customer's full phone number, when support searches it, then the customer, their orders and their cases appear.
- **AC-4** Given a sales account, when it searches an order id, then no order appears.
- **AC-5** Given filters on the order list, when the person opens an order and goes back, then the filters and page are unchanged. The address opened by a colleague shows the same list.
- **AC-6** Given a note on an order, when the customer's app loads that order, then the note is not in the answer.
- **AC-7** Given two people have one payout open, when the first pays it and the second presses pay, then the second is told who paid and when.
- **AC-8** Given only a keyboard, when a person cancels an order, then every step can be reached, and the focus returns to the order.
- **AC-9** Given a finance account opens the address of a prescription, then the page says that this needs the pharmacist role.

## From the old modules

Taken: queue counts, search, palette, side panel, saved views and notes (01), exceptions queue (12), clock and links (04). Changed: alerts and time limits are included, and saved views come after filters are in the address.

## Out of scope

Chat between staff, mentions in notes, a phone app for staff, custom dashboards.

## Assumptions

- The time limits above are starting values and are edited in [21](21-settings.md).

## Open questions

- Who answers alerts at night?
