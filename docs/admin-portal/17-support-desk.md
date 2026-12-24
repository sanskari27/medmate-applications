# 17 Support desk

Needs: [01](01-access-and-roles.md).

## Outcome

Every question gets an answer from a known person in a known time. No case gets lost when somebody is ill or leaves.

## Use cases

| Who | When | Why |
|---|---|---|
| Support | Start of the shift | See what waits, with danger and delivery problems first |
| Support | A customer calls | Write the case for them |
| Admin | No support person is there | Answer the case |
| Support | A case needs the pharmacist | Hand it over with a note |
| Support | The customer writes again after "resolved" | Open the case again, not a new one |

## Today

- Cases have the states `waiting`, `open`, `resolved` (`M/V4__support.sql:31`), a subject, a category, an optional order or bill number, and one assignee.
- Support staff claim, reply and resolve. An admin can only read (D3 in [00](00-current-state.md)).
- A case can be claimed only while it waits (`S/domain/support/SupportRules.java:249`). There is no way to pass it on, so the case of an absent person stays with them.
- The list is ordered by creation, newest first, with no filter (`S/application/support/SupportService.java:160`).
- A resolved case cannot be opened again (`S/domain/support/SupportRules.java:255`).
- Staff cannot open a case. FAQs can be read only by staff and approved owners (`S/domain/support/SupportRules.java:87`).

## Screens and data

**Queue.** Views: waiting, mine, no reply yet, customer answered, late, all. Filters: from (customer, rider, pharmacy), category, priority, assignee, has an order.

**Case.** Conversation, internal notes in another colour, and at the side: the person, the linked order with its state, earlier cases, open dispute. Buttons lead to the actions of [05](05-order-desk.md) and [06](06-refunds-and-disputes.md), so support need not search again.

**FAQs.** On their own page. Today they are above the cases.

## Priority and time

| Priority | Examples | First reply | Solved |
|---|---|---|---|
| 1 Danger | Wrong medicine, reaction, accident | 10 minutes | Same day |
| 2 Order is running | Late, no code, rider is not reachable | 15 minutes | 2 hours |
| 3 Money | Refund, payout, cash-out | 4 hours | 2 working days |
| 4 Other | Profile, question, idea | 1 working day | 3 working days |

The system proposes the priority from the category and from the state of the order. Staff can change it. The clock runs in service hours, except for priority 1. Priority 1 also sends an alert outside the portal, by day and night. Name the person who answers it at night before launch.

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| SUP-1 | Take a case | Support | Waiting, or free | The person is the assignee | none | No | `case.take` | P0 |
| SUP-2 | Reply | Support, Pharmacist (cases passed to them) | Not resolved. If someone else has it, a warning appears | The person gets a push message | none | No | `case.reply` | P0 |
| SUP-3 | Resolve | Support | A reply was sent, or a note explains why not | The person is told and can answer for 7 days | code | No | `case.resolve` | P0 |
| SUP-4 | Pass on | Support | Any time | New assignee, or back to the queue, with a note. A pharmacist can get a case and then sees only that case | none | No | `case.transfer` | P0 |
| SUP-5 | Open again | Support | Resolved. It also happens by itself if the person writes within 7 days | The case waits again, with the same person if they are there | none | No | `case.reopen` | P1 |
| SUP-6 | Open a case for somebody | Support | A call or an email | Customer, rider or pharmacy, category, order, text | none | No | `case.open` | P1 |
| SUP-7 | Change category, priority or linked order | Support | Not resolved | The times are calculated again | none | No | `case.change` | P1 |
| SUP-8 | Write an internal note | Support | Any time | See [04](04-workspace.md) | none | No | `note.add` | P0 |
| SUP-9 | Join two cases | Support | Same person | One conversation | none | No | `case.join` | P2 |
| SUP-10 | Create and change FAQs | Support | Any time | Audience: customer, rider, pharmacy. Draft and published | none | No | `faq.change` | P1 |
| SUP-11 | Create and change reply templates | Support | Any time | Texts with fields such as name and order | none | No | `case.template` | P2 |

An admin can do all of these. That is the P0 change.

## Rules

1. **Support people see each other's cases.** A case does not depend on one person.
2. **When a person is disabled**, their cases go back to the queue. See [01](01-access-and-roles.md).
3. **Danger first.** Category "wrong medicine" or "reaction" also creates the safety event of [06](06-refunds-and-disputes.md).
4. **Health details** may be in messages and photos. Opening a photo is a sensitive view in [02](02-audit-log.md).
5. **Audience of FAQs.** Existing entries become "pharmacy". The route that the partner console uses keeps its answer, and only gets one more field.
6. **Identity.** Before support changes anything for a caller, the caller confirms the name and one recent order. For a phone number, see PHA-13 in [07](07-pharmacy-lifecycle.md).
7. **Categories** decide the priority, so they are a fixed list per audience. Free text goes in the subject.
8. After resolving, the person can give 1 to 5 stars. This is P2.

## States

`waiting` → `open` → `resolved` → `waiting` (opened again).

`open` shows whether MedMate or the other side has to answer next.

## Failure cases

| Case | Behaviour |
|---|---|
| Two people answer at the same time | The second sees "Asha has replied" before the message is sent |
| A push message fails | The reply is in the app. The failure is in the send log |
| A pharmacy employee has a problem | They cannot open a case today, only the owner can. Keep this until a pharmacy asks |
| Many cases have the same cause | Send an announcement from [20](20-communications.md), then resolve them with a template |

## Server and data

- Let an admin reply, claim and resolve (`S/domain/support/SupportRules.java:135`, `S/domain/support/SupportRules.java:145`).
- Add priority, time of the first reply, time of the last message and its side.
- Add filters and order to the list.
- Store the opener on behalf of another person: "opened by staff for".
- `resolved` must be allowed to go back to `waiting` (`S/domain/support/SupportRules.java:255`).
- Photos are in Postgres (`M/V4__support.sql:53`). Do not load them in the list.

## Acceptance criteria

- **AC-1** Given an admin account, when it opens a waiting case, then it can take it, reply and resolve it.
- **AC-2** Given a case of an absent person, when a colleague passes it to themselves, then the history shows both names.
- **AC-3** Given a new case "wrong medicine", then it is on top of the queue, and a safety event exists.
- **AC-4** Given a resolved case, when the customer writes on day 3, then the case waits again. On day 8, a new case starts.
- **AC-5** Given a priority 2 case without a reply for 15 minutes, then it is in the view "late", and an alert exists.
- **AC-6** Given an internal note, when the customer loads the case, then the note is not in the answer.
- **AC-7** Given an FAQ for riders, when a customer loads FAQs, then it is absent.
- **AC-8** Given the partner console of today, when it loads FAQs, then it works without a change.

## From the old modules

Taken: audience of FAQs, notes on cases (10). Changed: quiet pharmacies moved to [08](08-pharmacy-record.md), and templates are allowed later.

## Out of scope

Phone system, chat bot, email as a channel for cases, WhatsApp.

## Assumptions

- Service hours are 8:00 to 22:00.

## Open questions

- Which phone number do customers call, and who answers it at night?
