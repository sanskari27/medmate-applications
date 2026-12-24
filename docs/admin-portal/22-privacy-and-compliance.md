# 22 Privacy and compliance

Needs: [02](02-audit-log.md), [09](09-customers.md).

This document describes tools. It is not legal advice. Every line marked "to confirm" needs the named professional before launch.

## Outcome

MedMate can answer a person's request about their data, an inspector's question about a medicine, and a data breach, in time and with proof.

## Use cases

| Who | When | Why |
|---|---|---|
| Compliance | "Send me all data you have about me" | Collect it and answer in time |
| Compliance | A customer lost the phone and wants to be deleted | Do it for them, after checking who they are |
| Compliance | "Who read my prescription?" | Show the views |
| Compliance | A laptop with an export was stolen | Record the breach and act in the legal time |
| Compliance | An inspector asks for prescription sales of one shop | Show what the shop must show |

## Today

- A customer can erase the account in the app. Orders, bills and dispensed prescriptions stay (`S/application/customer/AccountErasure.java:30`). It is refused while an order is open.
- Staff cannot do it for the customer.
- Consent changes are stored with a time (`M/V44__privacy_and_prescriptions.sql:58`), but nobody can read them. They are deleted with the account row, which itself stays after an erasure.
- Views of health records are stored, but nobody can read them.
- The shop's register lists all prescription medicines, because the schedule class is unknown (`S/application/reports/ReportMore.java:1077`).
- There is no place for a complaint to the grievance officer, a breach, or rules for how long data is kept.

## Screens and data

| Screen | Shows |
|---|---|
| Requests | Person, type, received, due date, state, assignee |
| Request | Identity check, what was found, answer, documents |
| Consent | History per person: which consent, yes or no, when |
| Views | From [02](02-audit-log.md), by person concerned |
| Breaches | What happened, when it was found, data, people affected, steps, who was told |
| Retention | Type of data, how long, legal ground, last deletion run |
| Papers | Contracts, legal opinions, licences and policies of MedMate, with end dates |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| PRV-1 | Record a request | Support, Compliance | By phone, email or app | Type: see, correct, erase, take back consent, complaint. The due date is set | none | No | `privacy.request` | P0 |
| PRV-2 | Confirm the identity | Support, Compliance | Before any data is given or erased | Code to the registered phone. If the phone is lost: a video call, and two facts about old orders | text | No | `privacy.identity` | P0 |
| PRV-3 | Erase for the customer | Compliance | Identity confirmed, no open order | The same erasure as in the app. An open dispute keeps the contact that it needs | text | Always | `privacy.erase` | P0 |
| PRV-4 | Create the copy of a person's data | Compliance | Identity confirmed | A file, only through the app or a link that ends after 7 days | none | Always | `privacy.export` | P1 |
| PRV-5 | Correct data | Compliance | Identity confirmed | Name, email, birthday. Health data only by the customer | text | No | `privacy.correct` | P1 |
| PRV-6 | Close a request | Compliance | It is answered | With the answer that was sent | code | No | `privacy.close` | P0 |
| PRV-7 | Record a breach | Everyone | At once, when somebody sees it | Alert to all admins and compliance. The clock starts | text | No, urgent | `breach.open` | P0 |
| PRV-8 | Record a step in a breach | Compliance | It is open | Time and person | none | No | `breach.step` | P0 |
| PRV-9 | Close a breach | Admin | The authority and the people were told, or a lawyer said that this is not needed | Report | text | Not the person who recorded it | `breach.close` | P0 |
| PRV-10 | Read the consent history | Compliance | Any time | – | none | No | none, it is a view | P1 |
| PRV-11 | Open a shop's prescription register | Compliance | An inspection or a safety event, with a case | Read-only. Patient names are masked, and shown one by one | text | No | `register.view` | P1 |
| PRV-12 | Start a legal hold | Compliance | A court case or inspection | The data concerned is not deleted | text | No | `retention.hold` | P1 |

## Rules

1. **Due dates.** A first answer within 48 hours, and a full answer within 30 days. To confirm with a lawyer: the periods of the DPDP Act 2023 and its rules, and of the rules for e-commerce on complaints.
2. **Breach.** Tell the lawyer in the first hour. Which authority must be told, and how quickly, is to be confirmed **before launch** and written on the breach page. CERT-In and the Data Protection Board are the two to ask about.
3. **Grievance officer.** One named person, with name, email and phone in all apps. Requests of type "complaint" go to this person. To confirm with a lawyer.
4. **What stays after an erasure:** orders, bills, returns, dispensed prescriptions, money entries, audit rows, and disputes that are open. The answer to the customer says so in plain words.
5. **Consent.** It is separate for each purpose. Taking it back is as easy as giving it, and works at once.
6. **Children and family members.** Family profiles can contain data of children. To confirm with a lawyer: consent of a parent.
7. **The pharmacy's patients** are the pharmacy's data. A request about them goes to the pharmacy, and MedMate helps. MedMate staff do not open patient charts.
8. **Exports** with personal data have the name of the person who made them on each page, end after 7 days, and are counted in the audit log.

## How long data is kept

Proposals, all to confirm with the lawyer and the chartered accountant:

| Data | Keep |
|---|---|
| Orders, bills, returns, money entries, audit rows | 8 years |
| Dispensed prescriptions and registers | As the drug rules say. At least 3 years is assumed |
| Prescription files that were never used | 180 days |
| Rider documents | 1 year after the end of the work, money entries as above |
| Support cases | 3 years |
| Leads that were lost | 12 months |
| Send log | 180 days |
| Rider location | Only the last one, deleted 24 hours after the last order |

A nightly job deletes, and writes how many rows. It never touches data on legal hold.

## Questions for professionals before launch

| Question | Who |
|---|---|
| On which legal basis may MedMate offer and deliver medicine online? | Lawyer |
| May MedMate collect and keep riders' Aadhaar numbers and scans? | Lawyer |
| Is the shops' register complete without the classes H, H1 and X? | Pharmacist |
| Do GST TCS, income tax TDS and GST on commission apply? | Chartered accountant |
| Does MedMate need its own food licence for supplements? | Lawyer |
| Which duties apply for a breach, and in which time? | Lawyer |

Store the written answers in "Papers".

## States

Request: `new` → `identity check` → `in work` → `answered`. Also `refused`, with the reason.

Breach: `open` → `contained` → `told` → `closed`.

## Failure cases

| Case | Behaviour |
|---|---|
| Somebody asks for another person's data | The identity check fails. The request is refused, and the real owner gets a message |
| Erasure during a dispute | It goes on, as in [09](09-customers.md). The dispute keeps the contact until it is closed, and the customer is told so |
| The customer registers again with the same phone | A new account. The old orders do not come back |
| Compliance is on holiday | An admin gets the requests that are 5 days before the due date |

## Server and data

- Tables for requests, breaches, retention runs, holds and papers.
- The erasure takes the account of the signed-in customer only (`S/application/customer/AccountErasure.java:86`). Add a way for staff that calls the same steps.
- Read routes for consent and views.
- Do not add a new copy of health data for this. The export reads the data when it is made.

## Acceptance criteria

- **AC-1** Given a request to erase by phone, when the identity is not confirmed, then PRV-3 is not possible.
- **AC-2** Given a confirmed request without open orders, when it is approved, then the result is the same as an erasure in the app, and the bill still exists.
- **AC-3** Given a request received on 1 March, then its due date is 31 March, and 5 days before it, an alert exists.
- **AC-4** Given a customer changed the consent for offers twice, then the history shows both changes with times.
- **AC-5** Given a breach is recorded by a support person, then admins and compliance have an alert within a minute.
- **AC-6** Given a legal hold on an order, when the nightly job runs, then nothing of this order is deleted.
- **AC-7** Given compliance opens a register, then the names are masked, and each name that is shown has an audit row.
- **AC-8** Given a data copy was made, when 8 days have passed, then its link does not work.

## From the old modules

Taken: erasure stays immediate and is not put in a queue (README, 06). That still holds in the app. The queue here is only for people who cannot use the app.

## Out of scope

Tools for the pharmacies' own legal duties, except the read-only register. Cookie notices of the websites.

## Assumptions

- All periods in this document are proposals.

## Open questions

- Who is the grievance officer?
- Who is the lawyer, and can they be reached at the weekend?
