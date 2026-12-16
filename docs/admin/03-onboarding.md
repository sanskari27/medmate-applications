# 03 Onboarding

status: pending

order: 3

depends: 01-shell, 02-partner-network

## Outcome

Application review asks for a reason code, a title, and a comment, and the pharmacy email shows all three. Website leads and customer partner interest stay separate lists.

## Current behavior

`/reviews` and `/reviews/:pharmacyId` review pharmacy applications. Reject requires a non-blank comment (`ReviewService`). The comment is stored and mailed as one sentence: `{name} was not approved. {comment} You can sign in and submit a new application.` Subject: `Your pharmacy application was not approved`. Mail is a subject plus text body.

Website leads: `POST /api/v1/leads` is public. Admin list and detail use the leads routes. Status is only `new` or `contacted` (`LeadRules`).

Partner interest: `POST /api/v1/customer/partner-interest` inserts `customer_partner_interest` (`ProfileStore.insertInterest`) with pharmacy name, area, phone, account id, and time. Admin has no screen for it. It is not a website lead.

## Pharmacy reject

Extend the compliance and admin decision body with `reasonCode`. Allowed codes are the table in `docs/admin/README.md`. Any other code is `ApiProblem` 400, detail `Reason is required`. Comment stays required on reject.

Store the code with the decision. `RejectionResponse` gains `reasonCode` and `reasonTitle`. Existing clients that only read `comment` still receive `comment`.

The review detail dialog:

- A select of the five titles. The code is the value.
- A comment field. Empty comment cannot submit.
- A preview of the exact email text from the README, filled with the pharmacy name, the selected title, and the comment.

The mail subject is unchanged. The body is the README template, not the old one-sentence form. Approved mail is unchanged.

Audit `pharmacy.reject` with reason `{code}: {comment}`. Approve writes `pharmacy.approve` with a null reason.

## Leads

Keep `/leads` and `/leads/:leadId`. Status control stays `new` and `contacted` only. Notes use shell `recordType=lead`.

## Partner interest

New route `/partner-interest`, label **Partner interest**, group **Leads**, `canSupport` (same gate as leads).

`GET /api/v1/admin/partner-interest` pages rows from `customer_partner_interest`: created time, pharmacy name, area, phone, customer account id. No status field. No patch route.

The page is a table. No detail route. No convert-to-application action.

## Out of scope

Checklist items stored per document slot. Merging the two lists. New lead statuses.

## Done when

- Reject without a code or without a comment fails with the details above.
- The sent mail body matches the README template for code `licence_expired` and comment `Licence is unreadable`.
- `PATCH` lead status still rejects a value other than `new` or `contacted`.
- Partner interest rows do not appear in `GET` leads.
- `apps/partnerconsole` has no diff.
