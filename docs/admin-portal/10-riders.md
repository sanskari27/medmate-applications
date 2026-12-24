# 10 Riders

Needs: [02](02-audit-log.md), [05](05-order-desk.md), [13](13-rider-cash.md).

## Outcome

MedMate can stop a rider safely at any moment, without losing a parcel or cash. It knows who is available, whose papers are valid, and what each rider earned.

## Use cases

| Who | When | Why |
|---|---|---|
| Support | A serious complaint | Stop new orders at once |
| Compliance | A driving licence ended | Stop the rider until the new one is checked |
| Support | No rider accepts orders at 8 p.m. | See who is online and who is busy |
| Finance | A rider asks "why ₹420 today?" | Show the statement |
| Support | A rider had an accident | Secure the parcel, record the event, start the help |

## Today

- Review states: `pending`, `approved`, `rejected`, and `incomplete` before the first submission.
- "Reject" is the only way to stop a rider, and the screen does not offer it for an approved rider (D33). It deletes the location, which blocks the delivery steps (D34).
- After approval, identity numbers and documents are locked, bank details are not (`S/domain/riders/RiderOnboarding.java:262`).
- One pay rate for everybody, plus daily bonus steps (`M/V22__riders.sql:83`). A change overwrites the old rates.
- The last location is stored, one row per rider (`M/V22__riders.sql:71`). There is no history.
- Being online is only a current yes or no. Hours are not stored.

## Screens and data

**Directory.** Search by name or full phone. Filters: state, online, busy, papers end soon, cash above the limit, bank change on hold.

**Availability.** Riders online now: free or busy, area of the last location, time of the last location, cash still allowed. No map.

**Record.** Tabs:

| Tab | Shows | Who |
|---|---|---|
| Overview | State, live order, last location with time, cash held, marks, notes | Support, compliance, finance |
| Documents | Files, numbers (masked), valid until, decisions | Compliance |
| Orders | Delivered, cancelled, refused offers, parcel photos | Support, compliance |
| Money | Statement, held cash, cash-outs, amounts owed. See [13](13-rider-cash.md) | Finance, compliance reads |
| Cases and disputes | All | Support, compliance |
| Decisions | Every review, suspension and rate change | Compliance |

**Statement.** Per day: each delivery with its pay and distance, bonus, cash collected, deposits, cash-outs and corrections.

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| RID-1 | Approve an application | Compliance | `pending`, all documents readable | The rider can go online | none | No | `rider.approve` | P0 |
| RID-2 | Reject an application | Compliance | `pending` | The rider sees the reason and can correct it | code | No | `rider.reject` | P0 |
| RID-3 | Suspend | Support, Compliance | `approved` | No new orders, and offers that wait are withdrawn. A live order continues, or is handled first | code | No | `rider.suspend` | P0 |
| RID-4 | End a suspension | Compliance | Suspended | The rider can go online again | text | No | `rider.reinstate` | P0 |
| RID-5 | Set a rider offline | Support | Online and not busy | The app shows why | none | No | `rider.offline` | P1 |
| RID-6 | Record validity dates | Compliance | Any time | Driving licence, insurance, vehicle registration | none | No | `rider.document_dates` | P1 |
| RID-7 | Ask for a document again | Compliance | Unreadable or ended | Only that document opens for upload | code | No | `rider.document_ask` | P1 |
| RID-8 | Prepare new pay rates | Finance | Start time is in the future | Per order, per km, daily bonus steps. The old rates stay in the history | text | Always | `rider.rates` | P1 |
| RID-9 | Record an accident or injury | Support | Any time | Time, place, order, what happened, who was called. Alerts an admin | text | No | `rider.incident` | P0 |
| RID-10 | End the work relation | Compliance | No live order, no held cash, no open cash-out | The rider cannot sign in. The final statement is saved | code | When the rider owes money | `rider.end` | P1 |
| RID-11 | Show a full identity or bank number | Compliance, Finance (bank only) | One record at a time | Shown for 60 seconds | text | No | `rider.number_view` | P0 |
| RID-12 | End all sessions | Support | Any time, for example a stolen phone | Refresh sessions end now. An access token that is already issued stops within 15 minutes | text | No | `rider.sessions_end` | P0 |
| RID-13 | Move the rider's phone number | Support | Identity checked by a video call and a document | Old sessions end. Both numbers get a message. Cash-outs are on hold for 7 days | text | Always | `rider.phone` | P1 |

## Rules

1. **Suspend is not reject.** Reject is for applications only. The server refuses to reject an approved rider.
2. **Live order.** The suspend dialog shows it. Before pickup, the order goes to another rider by ORD-6. After pickup, choose: let the rider finish, hand over (ORD-7), or take the parcel back (ORD-2 and ORD-4).
3. **Location.** It is kept while the rider has a live order or a parcel, even when suspended. A suspended rider's app still sends it until the parcel is settled.
4. **Held cash.** It stays owed after a suspension. The rider can still deposit it, and an open cash-out waits until the cash is settled.
5. **Papers.** Reminders 30, 15 and 5 days before the end. On the day after, the rider cannot go online.
6. **Rates** apply to orders assigned after the start time. An assigned order keeps its pay, as today.
7. **Location is personal data.** Support sees it only with a live order. Availability shows the area, not the exact place. History is not stored.
8. **Marks** are facts: refused offers, disputes, late deposits, code locked. They never suspend anybody automatically.
9. **Injury.** The sign-in screen promises accident insurance paid by MedMate (see the [audit](../audits/2026-12-23-pharmacy-crm-server.md), section 2). Before launch, either a policy exists and its number and contact are shown in RID-9, or the promise is removed.

## States

`incomplete` → `pending` → `approved` or `rejected`. An approved rider is `active`, `suspended` or `ended`. Keep the two apart.

## Failure cases

| Case | Behaviour |
|---|---|
| The rider accepts an offer in the moment of the suspension | Both lock the rider's row. If the suspension is first, accepting is refused |
| The rider is out of reach with a parcel and cash | Suspend, record the lost parcel (ORD-5) and the shortage (CSH-5 in [13](13-rider-cash.md)) |
| All riders of an area are suspended or offline | Alert "No rider available" |
| The rider's phone is stolen | RID-12 at once. A live order goes on through support by ORD-8 |
| The phone has no signal | The page shows the old position with its time, never as "now" |

## Server and data

- Store a suspension with reason, person and dates. Check it when an offer is made, when it is accepted (`S/application/orders/OfferDispatch.java:138`), and when the rider goes online.
- Do not delete the location in the review (`S/application/riders/RiderAdminService.java:203`) while an order is live.
- A history table for rates with start times.
- The list loads every rider today (`S/application/riders/RiderAdminService.java:143`). Page it.
- Aadhaar: whether MedMate may collect and keep it is to be confirmed with a lawyer. If not, this tab loses the number and the scan.

## Acceptance criteria

- **AC-1** Given an approved rider without an order, when support suspends them, then they get no offer, and going online is refused with the reason.
- **AC-2** Given a rider with a parcel, when they are suspended and "let the rider finish" is chosen, then all delivery steps work and the pay is credited.
- **AC-3** Given an approved rider, when somebody sends "reject", then the server refuses.
- **AC-4** Given a driving licence that ended yesterday, then the rider cannot go online, and compliance has a task.
- **AC-5** Given new rates from tomorrow 06:00, then an order assigned today uses the old rates and one assigned tomorrow at 07:00 uses the new ones.
- **AC-6** Given a rider with a delivery, a bonus and a cash-out on one day, then the statement shows all three, and its total equals the wallet change of that day.
- **AC-7** Given a rider without a live order, when support opens the record, then no exact location is in the server's answer.
- **AC-8** Given a rider changes the bank account, then the record shows "Bank change on hold", and [03](03-approvals-and-corrections.md) applies.
- **AC-9** Given a stolen phone, when support ends all sessions, then the old phone cannot refresh its sign-in, and the live order stays with the rider.

## From the old modules

Taken: rates on the record, wallet entries on the record (07), daily statement (16). Dropped: the note that location is not stored. It is stored now.

## Out of scope

Live map, shift planning, ratings by customers, different rates per area. Those can follow when there are enough riders.

## Assumptions

- Riders are not employees. What follows from this for pay, insurance and deductions is to be confirmed with a lawyer.

## Open questions

- Q9 in the [README](README.md).
- May support suspend, or only compliance? The default is both, because support works at night.
