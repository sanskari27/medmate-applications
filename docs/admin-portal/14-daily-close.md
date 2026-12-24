# 14 Daily close

Needs: [06](06-refunds-and-disputes.md), [12](12-payouts.md), [13](13-rider-cash.md).

## Outcome

Every evening, finance can say: the cash we should have is the cash we have. A difference is found the same day, has an owner, and has an explanation.

## Use cases

| Who | When | Why |
|---|---|---|
| Finance | Every evening | Compare orders, rider cash and the cash box |
| Finance | Every morning | Compare bank transfers with payments in the portal |
| Admin | Weekly | See what MedMate owes and is owed |
| Chartered accountant | Monthly | Get complete numbers for tax work |

## Today

Nothing compares these numbers. The payout list can be exported. The rider cash page shows balances without history. Counter returns of pharmacies are not visible to admin.

## Screens and data

**Day.** For one date in India time:

| Check | Left side | Right side |
|---|---|---|
| C1 Cash collected | Amount due of cash orders with payment `PAID` | Collections in rider accounts |
| C2 Cash held | Held yesterday + collected − deposited − given back ± corrections − shortages | Held today |
| C3 Cash box | In the box yesterday + cash deposits and repayments − cash refunds − cash banked | Cash counted in the box |
| C4 Delivered orders | Delivered orders per shop | Payout rows created |
| C5 Payments to shops | Payments marked as paid | Bank transfers |
| C6 Cash-outs | Cash-outs marked as paid | Bank transfers |
| C7 Refunds | Refunds marked as paid | Bank transfers and cash given |
| C8 Rider pay | Delivered orders × agreed pay + bonus | Wallet entries |

C1, C2, C4 and C8 compare data in the system and run by themselves. C3, C5, C6 and C7 need a number from outside: the counted cash, or the bank statement as a CSV file. Deposits by bank or UPI, and cash banked, are matched with the bank statement by CLO-2.

**Liabilities.** Now, and at the end of any closed day:

| Line | Source |
|---|---|
| Owed to pharmacies, payable and on hold | [12](12-payouts.md) |
| Owed by pharmacies | [12](12-payouts.md) |
| Rider wallets, and cash-outs that wait | [13](13-rider-cash.md) |
| Cash held by riders, and owed by riders | [13](13-rider-cash.md) |
| Refunds approved and not paid | [06](06-refunds-and-disputes.md) |
| Customers' MedMate Money | [09](09-customers.md) |

Each number opens the list behind it.

**Returns at the counter.** Read-only list from the shops' tills: shop, return code, bill number, amount, time, and the items with quantity. No patient name.

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| CLO-1 | Enter the counted cash | Finance | The day is open | Compared with C3 | none | No | `close.count` | P0 |
| CLO-2 | Mark a bank transfer as seen | Finance | A payment, cash-out or refund is paid, or a deposit or banked cash is recorded | One by one, or by the bank file | none | No | `close.bank_seen` | P0 |
| CLO-3 | Explain a difference | Finance | A check does not match | Text, amount, and the person who follows it up | text | No | `close.explain` | P0 |
| CLO-4 | Close the day | Finance | Each difference has an explanation | Numbers are fixed. Later corrections go to the day on which they are made | none | An admin signs when the difference is above ₹500, or when all differences of the last 30 days together are above ₹500 | `close.day` | P0 |
| CLO-5 | Open a closed day again | Admin | The next day is not closed | Only for a wrong count | text | No | `close.reopen` | P1 |
| CLO-6 | Load a bank file | Finance | A CSV file of the bank | Matches by reference and amount, and lists the rest | none | No | `close.bank_file` | P1 |
| CLO-7 | Export the month | Finance | All days of the month are closed | See the tax pack | text | No | `close.export` | P1 |
| CLO-8 | Record cash banked | Finance | Not more than the cash in the box | Amount, date, photo of the bank slip. It lowers the expected cash in the box | none | No | `close.cash_banked` | P0 |

## Rules

1. The close is a check, not a lock on business. Orders and deposits go on.
2. A closed day does not change. A mistake is corrected with a new entry on the present day.
3. A day that is not closed by noon of the next day raises an alert.
4. A difference is never hidden by rounding. Show the paise.
5. **Manual start.** Until these screens exist, finance does the P0 checks C1, C2, C3 and C5 in a spreadsheet each evening. The exports for this must exist first.

## Tax pack (P1, inputs only)

One file per month with: orders by shop and tax rate, commission, fees charged to customers, discounts by funder, returns, refunds, payments. It is a working paper for the chartered accountant and not a return for filing. Which taxes apply to MedMate is the first question to ask. See rule 9 in [12](12-payouts.md).

## States of a day

`open` → `closed` → `opened again` → `closed`.

## Failure cases

| Case | Behaviour |
|---|---|
| A delivery at 23:58 with the deposit after midnight | Collected today, held today, deposited tomorrow. C2 matches on both days |
| An order from before the payouts release | C4 lists it as "no payout row", with the link to PAY-11 |
| The bank file is loaded twice | Known lines are skipped |
| The bank shows a transfer that the portal does not know | It stays in "unknown transfers" until finance explains it |

## Server and data

- Tables for closed days with their numbers, differences and bank lines.
- The held cash at the end of a day can be calculated from the entries, because they have a time (`M/V43__order_money.sql:23`).
- Counter returns are in `sale_return` and `sale_return_line` (`M/V13__billing.sql:91`).
- A nightly job runs the automatic checks and raises alerts through [04](04-workspace.md).

## Acceptance criteria

- **AC-1** Given a day in which all entries fit, when the automatic checks run, then C1, C2, C4 and C8 show no difference.
- **AC-2** Given a delivered order without a payout row, then C4 shows a difference of 1 and names the order.
- **AC-3** Given ₹2,000 in the box yesterday, deposits of ₹10,000, a cash refund of ₹500 and ₹8,000 banked, when finance counts ₹3,400 instead of ₹3,500, then the day cannot be closed without an explanation.
- **AC-4** Given a difference of ₹600, when finance closes the day, then an admin must sign.
- **AC-5** Given a closed day, when a deposit of that day is corrected, then the closed numbers stay, and the correction is on today's list.
- **AC-6** Given a bank file with 10 transfers of which 9 match, then one is listed as unknown.
- **AC-7** Given the return list, then no patient name or phone is in the server's answer.
- **AC-8** Given any closed day, then the number for each liability equals the sum of the list behind it.
- **AC-9** Given a difference of ₹60 on each of the last 9 days, then the ninth day needs the signature of an admin.

## From the old modules

Taken: liabilities (09), counter returns with their lines (13). Dropped: the dues page (14), because it shows patients' debts to shops. It is in the Trading tab of [08](08-pharmacy-record.md), as a total.

## Out of scope

Bookkeeping, balance sheet, filing of taxes, a link to accounting software.

## Assumptions

- One place receives all cash.

## Open questions

- Which bank is used, and which file format does it give?
- Is ₹500 the right amount for a signature?
