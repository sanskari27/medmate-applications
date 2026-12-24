# 23 Reports

Needs: [05](05-order-desk.md), [14](14-daily-close.md).

## Outcome

The founder knows in two minutes each morning how the business does, and why. Each team has the few numbers it can influence. Everybody gets the same number for the same question.

## Use cases

| Who | When | Why |
|---|---|---|
| Admin | Every morning | See yesterday, and what is unusual |
| Admin | Monthly | Decide on area, prices and shops |
| Support | Weekly | See the most frequent causes of problems |
| Sales | Weekly | See which shops do not become active |
| Finance | Monthly | Take numbers for the accountant |

## Today

- Home counts pharmacies by state, type and city. It has no orders, customers or riders (`A/screens/dashboard/DashboardPage.tsx:120`).
- "Highest payable" on Home is the sum of the shops' bills (`S/application/oversight/InsightService.java:109`). It is not income of MedMate, and not a payout. **Rename or remove it.**
- The orders, their steps with times, offers to riders, payouts and wallets are stored, so most numbers can be calculated now.

## The ten numbers

One page. Yesterday, the last 7 and 30 days, each compared with the period before. Each number opens the list behind it.

| # | Number | Exact meaning |
|---|---|---|
| 1 | Orders placed | Orders that reached the shop or the pharmacist. A checkout with two shops is two orders |
| 2 | Delivered share | Delivered ÷ orders placed on that day, after all of them ended |
| 3 | Time to deliver | Median minutes from placing to delivery, without the time for the prescription, and with it |
| 4 | Cancelled share, by cause | By the codes of [03](03-approvals-and-corrections.md) |
| 5 | New customers | Customers with their first delivered order |
| 6 | Customers who came back | Customers of 31 to 60 days ago with a further order in the last 30 days ÷ all customers of that time |
| 7 | Active shops | Shops with at least one delivered online order in 7 days, and shops that are live |
| 8 | Active riders | Riders with a delivery on that day, and orders for which no rider was found in 15 minutes |
| 9 | Result per order | Fees + commission − pay for riders − discounts of MedMate − rewards − refunds that MedMate bears |
| 10 | Cash held by riders | Now, and the part that is older than 24 hours |

Number 9 does not contain salaries, SMS, or other costs. The page says so.

## Reports for the teams

| Report | For | Shows | Priority |
|---|---|---|---|
| Order funnel | Support | How many orders reach each state, where they stop, time per state | P1 |
| Causes | Support | Cancels, disputes and cases by cause, shop and area | P1 |
| Shops | Sales, compliance | Activation steps, silent shops, acceptance time | P1 |
| Riders | Support | Offers accepted, refused, not answered; deliveries by hour | P1 |
| Clinical | Pharmacist | Waiting time, decisions, reject codes, revoked | P1 |
| Demand | Sales | Asked for and not available, by area | P1 |
| Money by month | Finance | From closed days of [14](14-daily-close.md) | P1 |
| Coupons | Sales, finance | Cost, new customers, those who came back without a coupon | P1 |
| Customers by first month | Admin | Share that orders again in the following months | P2 |
| Areas | Admin | Orders, customers, shops and time to deliver by pincode | P2 |

## Not possible yet

| Number | What is missing |
|---|---|
| Visitors who do not order | The apps send no events. The cart stores only its present state |
| Searches without a result | Not stored. See [15](15-catalog.md) |
| Hours online per rider | Only the present state is stored |
| Cost per new customer | Source and advertising cost are not stored |

Do not add tracking of customers before the lawyer has confirmed the consent text.

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| REP-1 | Open the ten numbers | Finance | Any time | Read | none | No | none, it is a view | P1 |
| REP-2 | Open a team report | Finance, Support, Sales, Compliance, Pharmacist | Reports of the own area | Read | none | No | none, it is a view | P1 |
| REP-3 | Export a report | Finance, Support, Sales, Compliance, Pharmacist | At most 50,000 rows, no names or phone numbers | CSV file | text | No | `report.export` | P1 |
| REP-4 | Export with personal data | Compliance | A legal ground | See rule 8 in [22](22-privacy-and-compliance.md) | text | Always | `report.export_personal` | P2 |
| REP-5 | Get the ten numbers by email | Admin | Each morning at 8:00 | Numbers only | none | No | none, it is personal | P2 |

## Rules

1. **One meaning.** The definitions above are in the code once and are shown beside each number.
2. **Days are India days**, from midnight to midnight.
3. Reports show no patient, customer or rider names, except the riders' report for support.
4. A group with fewer than 5 customers shows "less than 5" in reports about areas and medicine.
5. Medicine names in "Demand" are never shown together with a customer.
6. A number that is still changing, such as the delivered share of today, is marked.
7. Reports read a daily summary, not the live tables, except for today.

## Failure cases

| Case | Behaviour |
|---|---|
| The nightly summary fails | The page shows the last good day and says so. Alert to admin |
| A correction changes an old month | Closed days stay. The correction is in the month in which it was made |
| Test orders | Shops and customers can be marked as "test" and are left out everywhere |

## Server and data

- A nightly job writes one row per day, shop and area. Use the lock that other jobs use (`S/application/orders/OrderExpiry.java:50`).
- Cancel causes are free text today, so number 4 starts with the codes of [05](05-order-desk.md).
- Number 9 needs the funder of a coupon ([19](19-coupons-offers-referrals.md)) and the recoveries ([06](06-refunds-and-disputes.md)).
- **Before that:** six numbers need no new data: 1, 2, 3, 5, 6 and 10. Build these first.

## Acceptance criteria

- **AC-1** Given a day with 20 orders placed, 17 delivered and 3 cancelled, then the page shows 20 and 85%.
- **AC-2** Given an order placed at 23:50 and delivered at 00:20, then it counts for the day on which it was placed.
- **AC-3** Given any number, when it is opened, then the list has as many rows as the number says.
- **AC-4** Given a sales account, when it asks the server for the ten numbers, then the answer is 403.
- **AC-5** Given an export of the order funnel, then no name, phone or address is in the file.
- **AC-6** Given a shop is marked as test, then its orders are in no number.
- **AC-7** Given the nightly job failed, then the page shows the date of the last good day.
- **AC-8** Given an area with 3 customers, then the report shows "less than 5".

## From the old modules

Taken: city counts as a filter (18). The other old pages with numbers are in [08](08-pharmacy-record.md) and [14](14-daily-close.md).

## Out of scope

A report builder, forecasts, comparison with other companies.

## Assumptions

- Two minutes is realistic if the page has ten numbers and not thirty.

## Open questions

- Which two of the ten decide whether the launch is a success? The proposal is number 2 and number 6.
