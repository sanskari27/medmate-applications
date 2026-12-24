# 18 Leads and sales

Needs: [01](01-access-and-roles.md).

## Outcome

Every pharmacy that shows interest has one owner in sales, a next step with a date, and a known result. MedMate learns which source brings shops that really sell.

## Use cases

| Who | When | Why |
|---|---|---|
| Sales | Every morning | See whom to call today |
| Sales | A new form arrives | Call within an hour |
| Sales | The shop applied | Follow it until the first order |
| Admin | Monthly | See how many leads became live shops, by source |

## Today

- Website forms are stored with type, site, contact, area, plan and message (`M/V3__website_leads.sql:3`). States: `new` and `contacted`.
- Only support and admin see them. Sales gets access with ACC-1 in [01](01-access-and-roles.md). That is the P0 part.
- Customers can send "partner interest" from the app. It is stored (`M/V16__customer.sql:37`), but no screen shows it.
- Nothing connects a lead with the pharmacy that later applies.

## Two sources, two records

Website leads and partner interest stay separate records, as decided earlier. They come from different people: a pharmacy asks for itself, or a customer recommends a shop. Sales sees both in one work list, with the source marked. Leads of type `contact` that are not from a pharmacy are passed to support.

## Pipeline

| Stage | Meaning | Leaves it when |
|---|---|---|
| New | Nobody has called | A contact is recorded |
| Contacted | Someone spoke or wrote | Interest is clear |
| Interested | A visit or demo is planned or done | The shop applies |
| Applied | Linked with an application | Approved or rejected |
| Live | First online order delivered | – |
| Lost | No interest, or not possible | Can be opened again |

"Applied" and "Live" are set by the system through the link. Nobody sets them by hand.

## Screens and data

| Screen | Shows |
|---|---|
| Work list | Next step today or late, then new ones, oldest first |
| Pipeline | Number and age per stage, by person and area |
| Lead | Contact, source, message, history of contacts, next step, link to the application, notes |
| Partner interest | Pharmacy name, area, phone, date, who recommended it (name only), same shop recommended before |
| Results | Leads, applications, live shops and orders per source and month |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| LED-1 | Take or assign a lead | Sales | Not closed. Only an admin assigns to others | One owner | none | No | `lead.assign` | P1 |
| LED-2 | Record a contact | Sales, Support | Any time | Way, person, result, next step with a date | none | No | `lead.contact` | P1 |
| LED-3 | Change the stage | Sales | Up to "Interested" | – | none | No | `lead.stage` | P1 |
| LED-4 | Mark as lost | Sales | Not live | Leaves the work list | code | No | `lead.lost` | P1 |
| LED-5 | Open again | Sales | Lost | Back to "Contacted" | none | No | `lead.stage` | P1 |
| LED-6 | Link to a pharmacy | Sales | A pharmacy exists | The system proposes a link by phone number | none | No | `lead.link` | P1 |
| LED-7 | Add a lead by hand | Sales | From a visit or call | Source is "field" or "phone" | none | No | `lead.create` | P1 |
| LED-8 | Join two leads | Sales | Same shop | One history | none | No | `lead.join` | P2 |
| LED-9 | Create a lead from partner interest | Sales | The shop is not a partner | A new lead that points to the interest record | none | No | `lead.create` | P1 |
| LED-10 | Export | Sales | At most 5,000 rows | Contact data | text | No | `lead.export` | P2 |

Lost codes: `not_interested`, `no_answer` (after five tries), `no_licence`, `outside_area`, `uses_other_system`, `price`, `duplicate`, `other`.

## Rules

1. One phone number is one open lead. A new form with the same number is added to it.
2. A lead without a next step for 7 days is on top of the work list of its owner. After 14 days, the admin sees it.
3. When a sales person leaves, the leads go to "no owner".
4. A form without consent is used only to answer the question that was asked.
5. A lost lead is deleted 12 months after the last contact. Numbers for the statistics stay. To confirm with a lawyer.
6. The customer who recommended a shop is named to sales, but not to the shop, unless the customer agreed.

## Failure cases

| Case | Behaviour |
|---|---|
| The shop applies with another phone number | No automatic link. Sales links by hand |
| Spam through the form | Mark as `duplicate` or `other`. The form has a limit of 30 per hour and address (`R/application.properties:40`) |
| The shop is outside the service area | Lost with `outside_area`. This list shows where to grow next |

## Server and data

- Add owner, stage, next step and pharmacy link to leads. Extend the allowed states (`S/domain/leads/LeadRules.java:28`, `M/V3__website_leads.sql:29`). Keep `new` and `contacted`.
- A table for contacts, shared with REC-3 in [08](08-pharmacy-record.md), so that the history goes on after approval.
- A read route for partner interest.
- Erasure of a customer deletes their partner interest today (`S/application/customer/AccountErasure.java:103`). A lead that was created from it stays, without the customer's name.

## Acceptance criteria

- **AC-1** Given a sales account, when a form arrives, then it is in the work list within one minute.
- **AC-2** Given a lead with phone X, when a second form with X arrives, then there is still one lead, with two messages.
- **AC-3** Given a lead with phone X, when a pharmacy with owner phone X applies, then the link is proposed, and after confirmation the stage is "Applied".
- **AC-4** Given that pharmacy delivers its first online order, then the stage is "Live", without any action.
- **AC-5** Given a lead is marked as lost without a code, then the server refuses.
- **AC-6** Given partner interest exists, when a finance account asks for the list, then the server answers 403.
- **AC-7** Given a lead created from partner interest, then the interest record is unchanged.

## From the old modules

Taken: partner interest list, separate records, notes on leads (03). Changed: more stages. The earlier decision allowed only two, which does not show what became of a lead.

## Out of scope

Email sequences, scoring of leads, commission for sales people, import from other sales tools.

## Assumptions

- One to three sales people.

## Open questions

- Is there a reward for a customer who recommends a shop? The default is no.
