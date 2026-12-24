# 08 Pharmacy record

Needs: [07](07-pharmacy-lifecycle.md).

## Outcome

One page tells everything about a pharmacy that the reader is allowed to know, and shows whether the shop is becoming active or going quiet.

## Use cases

| Who | When | Why |
|---|---|---|
| Sales | A shop was approved last week | See which step stops it from taking its first order |
| Support | The shop calls | See its orders, cases, state and last contacts |
| Finance | A question about money | See payouts, holds and corrections |
| Compliance | Before a visit | See documents, licences, disputes and changes |
| Admin | Weekly | Find shops that became quiet |

## Today

- The list has names, phone and state, and only page controls (`S/application/identity/OwnerService.java:123`).
- The record shows profile, documents, block history and activity.
- The activity period buttons have no effect (D39).
- Home shows counts by city, approved shops without sales and shops with many cases.

## Screens and data

**Directory.** Search by name, phone, id. Filters: application state, operation state, city, pincode, online orders on, no order in 14 days, licence ends soon, bank details missing, documents missing. Sort by last online order, joined date, orders in 30 days.

**City.** With one city, a filter is enough. When a city is chosen, the header shows shops by state, features in use, orders today and open cases.

**Record.** Tabs:

| Tab | Shows | Hidden from |
|---|---|---|
| Overview | State, warnings, contacts, activation steps, facts, notes | – |
| Orders | Online orders, acceptance time, refusals, cancels with cause | Sales |
| Profile and changes | Values, proposals, history | Tax numbers from support and sales |
| Documents and licences | Files, dates | Support, sales, pharmacist |
| Money | Payouts, holds, recoveries, commission, bank details (masked) | Support, sales, pharmacist |
| Trading | Counter and online sales, dues, stock value, for the chosen period | Support, sales, pharmacist |
| Stock online | Products on sale online, price against MRP, without stock | – |
| Cases and disputes | All cases and disputes | Sales sees cases only |
| Team | Owner and staff names, roles, state | – |
| Audit | History from [02](02-audit-log.md) | All but compliance and admin |

**Patient data is never on this page.** No names, phones, bills with patients or prescriptions.

## Activation steps

Shown in the overview and as a list for sales. Each step has the date on which it was done.

1. Application approved
2. First sign-in and PIN set
3. Opening stock loaded
4. At least 50 products on sale online
5. Bank details confirmed
6. Location and hours set
7. Online orders switched on
8. First online order delivered
9. Tenth online order delivered

A shop that stays on one step for 7 days appears in the list "Needs help".

## Health facts

Facts, without a score. A score hides the reason.

| Fact | Period |
|---|---|
| Orders received, accepted, refused, not answered | 30 days, compared with the 30 days before |
| Median time to accept | 30 days |
| Cancels caused by the shop | 30 days |
| Disputes per 100 orders, safety events | 90 days |
| Days since the last counter sale and the last online order | Now |
| Share of ordered products that were out of stock | 30 days |
| Open cases, days to licence end | Now |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| REC-1 | Search and filter the directory | Everyone | Signed in | Fields follow the role | none | No | none, it is a view | P1 |
| REC-2 | Choose the activity period | Finance, Compliance | On the Trading tab | The server uses the chosen period | none | No | none, it is a view | P1 |
| REC-3 | Record a contact | Sales, Support | Any time | Date, person spoken to, result, next date | none | No | `pharmacy.contact` | P1 |
| REC-4 | Assign an account owner | Admin | Any time | One person of sales is responsible | none | No | `pharmacy.owner_set` | P1 |
| REC-5 | Stop a price on one product online | Compliance | The online price is above MRP, or clearly wrong | The product is not on sale online at this shop until the price is changed | code | No | `pharmacy.product_stop` | P1 |
| REC-6 | Export the directory | Sales, Finance | At most 5,000 rows | Contact data only | text | No | `pharmacy.export` | P1 |
| REC-7 | Show a full tax or bank number | Finance | One record at a time | Shown for 60 seconds | text | No | `pharmacy.number_view` | P1 |

All actions of [07](07-pharmacy-lifecycle.md) are in the action bar.

## Rules

1. The feature switches of a shop, such as kiosk or loose selling, are read-only here. The owner sets them.
2. Admin does not edit stock, prices, bills or offers of a shop. REC-5 only stops an online sale.
3. Trading data is loaded only when the tab is opened, because it reads up to 12 months of one shop's books.

## Failure cases

| Case | Behaviour |
|---|---|
| Trading data fails to load | The other tabs work, and this one shows the error with "Try again" |
| The shop has no sales yet | Facts show "No sales yet", not zero percent |
| The account owner leaves MedMate | The shop appears in "No account owner" |

## Server and data

- The directory needs a query with filters and a total. Do not load all shops in memory, as the fleet page does (`S/application/oversight/InsightService.java:61`).
- Pass the chosen period to the existing calculation, which takes a window already (`S/application/oversight/InsightService.java:92`).
- Store contacts and the account owner. All other facts come from existing data, except the ones that need [06](06-refunds-and-disputes.md).

## Acceptance criteria

- **AC-1** Given 300 shops, when support types the last digits of a phone number, then nothing appears. When the full number is typed, then the shop appears.
- **AC-2** Given the period "7 days", then the figures differ from "30 days" for a shop with an older sale.
- **AC-3** Given a sales account opens the record, then the server's answer has no sales total, tax number or document.
- **AC-4** Given a shop approved 8 days ago without stock, then it is in "Needs help" with the step "Opening stock loaded".
- **AC-5** Given an online price above MRP, when compliance stops it, then the customer app does not offer that product from that shop, and the shop's own price is unchanged.
- **AC-6** Given any role, then no patient name or phone is on any tab.

## From the old modules

Taken: adoption, activity and missing documents (02), city counts (18), scorecard sections without a score (19), quiet shops (10). Changed: these are tabs and filters, not separate pages.

## Out of scope

Ranking of shops, comparison shown to other shops, opening the shop's console.

## Assumptions

- 50 products online are enough to be useful to a customer. Sales should correct this number.

## Open questions

- May a shop's price differ from MRP upwards in any case? The default is no. To confirm with the pharmacist.
