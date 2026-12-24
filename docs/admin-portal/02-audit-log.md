# 02 Audit log

Needs: [01](01-access-and-roles.md).

## Outcome

For any change made by MedMate staff, an admin can answer who did it, when, on which record, why, and what the values were before. For sensitive personal data, compliance can also answer who looked at it.

## Use cases

| Who | When | Why |
|---|---|---|
| Admin | A pharmacy asks "who blocked us?" | Answer in one search |
| Compliance | A customer asks who saw their prescription | Show every view |
| Admin | A staff member is suspected | See one person's day |
| Finance | A payout amount is disputed | See each step and its time |
| Admin | A setting broke something | See the old value and put it back |

## Today

There is no general log. Some features store the last person who acted. The gaps:

| Write | Stored | Missing |
|---|---|---|
| Application decision | Person, time, comment | What changed in a recheck |
| Block after a request | Person, time, reason of the request | Reason of the decision |
| Direct block, unblock | Nothing | Everything |
| Staff create, roles, disable | Nothing about who did it | Everything |
| Order cancel, reassign | Person, reason, time | The page does not show them |
| New delivery code | A server log line | A stored row, a reason |
| Rider review | Latest decision only | History |
| Rider rates | The new values | Person, old values |
| Payout paid | Person, reference, time | The page does not show the person |
| Cash deposit, cash-out | Person, time | Receipt, reference, reason |
| Coupon, FAQ, app section | Nothing about who did it | Everything |
| Catalogue product | First and last editor (`R/db/catalog/V5__catalog_audit.sql:16`) | Old values |

Reads: views of prescriptions and patient records are logged (`M/V44__privacy_and_prescriptions.sql:44`), but nobody can read the log. Views of rider identity scans, bank numbers and pharmacy documents are not logged.

## What is written

### Every change by staff

| Field | Content |
|---|---|
| Time | Server time |
| Person | Account id, plus the name and roles at that time |
| Action | Name from the documents in this set, for example `payout.approve` |
| Record | Type and id |
| Before and after | Only the fields that changed. Secret fields are masked, never copied in full |
| Reason | Code and note, when the action asks for one |
| Approval | Id of the approval request, if there was one |
| Mark | `single_admin`, `urgent`, `bulk` or `system` |
| Request | Request id and network address |

### Sensitive views

A row is written each time staff open one of these: prescription file, health profile, patient record, rider identity scan, a full PAN, Aadhaar or bank number, pharmacy document, support photo, or an export that contains personal data.

Opening a list or a masked record writes no row. A log that records everything hides what matters.

## Screens

| Screen | Shows |
|---|---|
| Audit log | Table with filters: person, action, record type, record id, date, mark. Opens the record |
| Row detail | Before and after, side by side |
| History tab on each record | The rows for that record, newest first |
| Staff activity | One person or everyone on one day, grouped by person, with counts |
| Sensitive views | Who opened what, by person or by the customer or rider concerned |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| AUD-1 | Write a row for every staff change, including those that exist today | System | Each change | The change and its row are saved together | none | No | the action's own name | P0 |
| AUD-2 | Read the audit log | Compliance | Any time | Filters and paging | none | No | none, it is a list | P0 |
| AUD-3 | Read your own actions | Finance, Support, Sales, Pharmacist | Any time | Own rows only | none | No | none, it is a list | P1 |
| AUD-4 | Show before and after | Compliance | A row has values | Side by side | none | No | none, it is a view | P1 |
| AUD-5 | Read sensitive views | Compliance | Any time | List by person or by subject | none | No | `audit.views_read` | P0 |
| AUD-6 | Export audit rows | Admin | At most 50,000 rows | CSV file | text | No | `audit.export` | P1 |
| AUD-7 | Staff activity for a day | Compliance | Any time | Grouped by person | none | No | none, it is a view | P1 |

## Rules

1. Rows can only be added. The database account of the server has no right to change or delete them, and a trigger refuses it as well.
2. If the row cannot be saved, the change does not happen.
3. **Catalogue.** It is a second database, so one transaction cannot cover both. Write a row `started` before the change and `done` after it. A nightly check lists rows that stayed `started`.
4. The log never contains a full identity number, bank number, delivery code, PIN or sign-in code.
5. Rows have no link that deletes them when the record goes. The health access log already works this way.
6. Work done by the system, such as an expired order, uses the person "System".
7. Nobody is told that their own rows were read, but reading sensitive views is itself logged.
8. Rows are kept for at least eight years. The period is to be confirmed with the chartered accountant and a lawyer.

## Failure cases

| Case | Behaviour |
|---|---|
| A bulk action touches 40 orders | One row per order, with one shared bulk id |
| An action is refused | No row, except a refused approval and a refused view of sensitive data |
| The record was erased at the customer's request | The row stays, with the account id only |
| The log grows large | Partition by month. Reads always need a date range, at most 92 days |

## Server and data

- One table, for example `staff_audit`, in the main database, with one small writer that every service calls. The pattern exists in `S/application/privacy/HealthAccessLog.java:14`.
- Keep `health_access_log` as it is. Its allowed kinds cover only prescriptions and patients (`M/V44__privacy_and_prescriptions.sql:52`). Add the other kinds.
- No history is created for the past. The first row marks the date from which the log is complete.

## Acceptance criteria

- **AC-1** Given an admin locks a pharmacy with a reason, when the audit log is opened, then one row shows the person, the time, the pharmacy, the reason and the change from unlocked to locked.
- **AC-2** Given each staff write in documents 01 to 23, when an automated test runs it, then exactly one audit row exists per changed record. Catalogue changes have two, `started` and `done`, by rule 3.
- **AC-3** Given the audit row cannot be saved, when a payout is marked as paid, then the payout is still due.
- **AC-4** Given a person with direct use of the server's database account, when they try to change or delete a row, then the database refuses.
- **AC-5** Given a pharmacist opens a prescription file, when compliance searches by that customer, then the view is listed with person and time.
- **AC-6** Given a rider's bank number is changed, when the row is opened, then only the last four digits are visible.
- **AC-7** Given a support account, when it opens the audit log address, then the server answers 403.
- **AC-8** Given a day in India time, when staff activity is opened for it, then rows from 23:59 the day before are absent.

## From the old modules

Taken: the table and the read route (01), grouping by person and day with links to records (17). Changed: existing writes are covered from the first day, values before and after are stored, and compliance can read the log.

## Out of scope

Changes made by pharmacies in their own console. Those need their own document. Recording screens or keystrokes.

## Assumptions

- Eight years is long enough. To confirm.

## Open questions

- Should a pharmacy owner see the actions that MedMate staff took on their shop? The default is no.
