# 09 Customers

Needs: [02](02-audit-log.md), [03](03-approvals-and-corrections.md).

## Outcome

Support finds any customer in seconds, sees what is needed to help, and can stop abuse. Health data stays closed unless the work needs it.

## Use cases

| Who | When | Why |
|---|---|---|
| Support | A call without an order number | Find the customer by phone |
| Support | Four refused cash deliveries in two weeks | Stop cash orders for this customer |
| Finance | Credit was given twice | Correct it |
| Support | MedMate made a mistake | Give a small goodwill credit |
| Compliance | "Which consents did I give?" | Read the history |
| Sales | Customers stopped ordering | Count them, and invite those who agreed to offers |

## Today

- No list, record or block. Staff see only the name and phone on an order.
- An erased account has no phone or name (`S/domain/identity/Account.java:67`), so it cannot be found by them. Orders and bills stay (`S/application/customer/AccountErasure.java:30`).
- The wallet allows only fixed entries: ₹15 per order, ₹100 for a referral, refund and payment (`M/V43__order_money.sql:8`).
- MedMate Money cannot be spent at checkout at present. See the [audit](../audits/2026-12-23-pharmacy-crm-server.md), section 2.
- Consent changes are stored but nobody can read them (`M/V44__privacy_and_prescriptions.sql:58`).

## Screens and data

**Directory.** Search by full phone number, name or order id. Filters: state, joined date, last order, number of orders, marks. The phone is masked in the list.

**Record.** Tabs:

| Tab | Shows | Who |
|---|---|---|
| Overview | Name, masked phone, joined, state, marks, open order, open case, notes | Support, finance, compliance |
| Orders | All orders with state, value and shop | Support, finance, compliance |
| Cases and disputes | All, with results | Support, finance, compliance |
| Addresses | Label, area and pincode. Full address only for an open order or dispute | Support |
| Wallet | Balance, entries, corrections, referral link | Finance, support reads |
| Coupons | Used, with order and discount | Finance, support reads |
| Consent and requests | Consent history, privacy requests | Compliance |

**Health data is not on this page.** Allergies, blood group, family, medicine reminders and prescriptions are not shown. A pharmacist reaches a prescription only from the review queue or an order. The page says only "Health data exists".

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| CUS-1 | Find and open a customer | Support, Finance, Compliance | Any time | Opens the record | none | No | none, it is a view | P0 |
| CUS-2 | Show the full phone number | Support | To call the customer | Shown for 60 seconds | none | No | `customer.phone_view` | P0 |
| CUS-3 | Stop cash orders | Support | Repeated refusals | Checkout does not offer cash on delivery. While cash is the only method, this has the effect of a block, and the dialog says so | code | No | `customer.cash_stop` | P0 |
| CUS-4 | Block | Support | Abuse, threat, false prescription | No new orders. The customer can sign in, see old orders, write to support and erase the account | code | No | `customer.block` | P0 |
| CUS-5 | End a block or cash stop | Support | It exists. Not the person who set it, unless an admin | Orders work again | text | No | `customer.unblock` | P0 |
| CUS-6 | End all sessions | Support | A lost phone, on the customer's request | All devices are signed out | text | No | `customer.sessions_end` | P1 |
| CUS-7 | Goodwill credit | Support | At most ₹200 per case and ₹500 per customer in 90 days | A wallet entry linked to a case | code | Above these amounts | `wallet.goodwill` | P1 |
| CUS-8 | Correct a wallet entry | Finance | Not corrected fully yet | A linked opposite entry | code | Above the limit | `wallet.correct` | P1 |
| CUS-9 | Open a case for the customer | Support | Any time | See [17](17-support-desk.md) | none | No | `case.open` | P1 |
| CUS-10 | Count or export a segment | Sales | See the rules | Numbers, or a list of customers who agreed to offers | text | Always for an export | `customer.segment_export` | P2 |

## Rules

1. A block has an end date, at most 90 days. An admin can make it permanent. The customer sees a fixed sentence and how to appeal.
2. A block does not touch an order that is already accepted.
3. A blocked phone number stays blocked if the account is erased and created again. Store only a one-way code of the phone number for this. To confirm with a lawyer.
4. The balance never goes below zero. If the credit was spent, the correction takes what is there, and the rest is written off by finance.
5. Goodwill credit is promised only when MedMate Money can be spent. Until then, use a refund from [06](06-refunds-and-disputes.md). Therefore CUS-7 waits for that decision.
6. A mark is a fact, such as "3 refused deliveries in 30 days". Marks end after 180 days.
7. An erased customer appears only through an old order, as "Erased customer".

## Segments (P2)

Fixed list: new without an order, first order in the last 30 days, repeat, no order in 45 days, high value, stopped at the cart. No segment uses health data, such as medicine or illness. An export or message contains only customers with the consent for offers (`M/V16__customer.sql:32`).

## States

`active`, `cash stopped`, `blocked`, `erased`.

## Failure cases

| Case | Behaviour |
|---|---|
| One phone number, whole family | One account. Support asks for the name on the order |
| The customer erases the account during a dispute | The dispute keeps what it needs. See [06](06-refunds-and-disputes.md) |
| Two people block and unblock | The last action counts, and both are in the history |

## Server and data

- Checkout checks the state. Do not use the account's "disabled" value for a block, because it ends all sign-in, including the right to erase.
- A table for restrictions with kind, reason, start, end and person.
- New wallet kinds `goodwill` and `correction`, with a link to the case or the first entry.
- Erasure deletes the customer's own support cases today (`S/application/customer/AccountErasure.java:105`). Keep a case that belongs to an open dispute.

## Acceptance criteria

- **AC-1** Given a customer without orders, when support types the full phone number, then the record opens.
- **AC-2** Given a support account, when it loads a customer, then the server's answer has no allergy, blood group, prescription or medicine.
- **AC-3** Given a blocked customer, when they check out, then it is refused with the fixed sentence, and sign-in and old orders work.
- **AC-4** Given a block for 30 days, when day 31 starts, then ordering works again.
- **AC-5** Given a credit of ₹100 with ₹40 left, when finance corrects it, then the balance is 0, and ₹60 is shown as written off.
- **AC-6** Given goodwill of ₹300 in the last 90 days, when support gives ₹250 more, then a second person must approve.
- **AC-7** Given a pharmacist account, when it opens the customer directory, then the server answers 403.
- **AC-8** Given a segment export, then every row has the consent for offers.

## From the old modules

Taken: directory, record, inactive accounts, wallet correction with one link per entry (06). Changed: pharmacists do not get the directory, corrections can be partial, and a block exists.

## Out of scope

Editing a customer's profile, address or medicines. Placing an order for a customer. Free segment builder.

## Assumptions

- Amounts and periods are starting values and are edited in [21](21-settings.md).

## Open questions

- Will MedMate Money become spendable at checkout? This decides whether goodwill credit is useful.
