# 10 Support

status: pending

order: 10

depends: 01-shell, 02-partner-network

## Outcome

Support keeps one inbox for the cases it already has, and can tag an FAQ for partner, customer, or rider. Quiet pharmacies use the dormant list oversight already returns.

## Current behavior

`/support` and `/support/cases/:caseId` are behind `canSupport` (admin, support). The support module stores FAQs and cases. Case messages already render on `SupportCasePage`. Oversight fleet payload includes open ticket ranks and a dormant count (`board.dormant`, `board.quiet`) on the dashboard.

Leads stay in module 03.

## Cases

Keep the case thread. Add shell notes, `recordType=support_case`, which module 01 already allows.

Do not merge partner cases and customer cases into a new table. If the case payload already has a source or account type, show it on the row. If it does not, do not add a source column.

## FAQs

Add `audience` on the FAQ row: `partner`, `customer`, or `rider`. Existing rows migrate to `partner`.

The FAQ dialog gains that choice, required on save. The public or in-app FAQ read for a given app filters to its audience when that read exists. If a client today loads every FAQ from one route, keep returning every row from that route and add `audience` on each item. Do not hide `partner` rows from a route the partner console already uses. Filtering is for a new query param `audience` that clients may send. Partner console is not changed to send it.

## Quiet pharmacies

On `/support`, add a section **Approved with no sale**. It lists `board.quiet` from the fleet payload the dashboard already loads: name linking to `/pharmacies/{id}`. The same data stays on the dashboard. This section is a second view for support, not a new metric.

## Out of scope

A new case type. Reply macros. Sending the FAQ audience into the customer or rider app binary.

## Done when

- An FAQ saved without an audience fails validation in the dialog and on the server.
- An existing FAQ still returned to the current unfiltered FAQ GET has `audience` `partner`.
- `apps/partnerconsole` has no diff.
