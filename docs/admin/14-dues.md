# 14 Dues

status: pending

order: 14

depends: 01-shell

## Outcome

Finance sees what each pharmacy is owed, using the outstanding figure and age buckets oversight already calculates. Admin does not collect the money.

## Current behavior

`InsightRules.score` sets outstanding from `snapshot.dues().outstanding()`. The one-pharmacy insight runs report `receivable-ageing`. `ReportRules.bucket` labels ages `0–30`, `31–60`, `61–90`, and `90+`. `InsightViews.Credit` is `bills`, `outstanding`, and those buckets. Fleet rankings expose a credit rank. Admin Home already shows the top of that rank for finance.

## Screen

`/dues`, nav label **Dues**, group **Operations**. `canFinance` only.

`GET /api/v1/admin/dues` pages pharmacies that have an outstanding amount other than zero, using the same outstanding value `InsightRules.score` produces. Sort by that amount descending. Columns: pharmacy id, name, outstanding. Do not invent a second dues formula and do not sum buckets across pharmacies.

Opening a row loads the existing pharmacy insight and shows `Credit`: bill count, outstanding, and the four buckets. The name links to `/pharmacies/{id}`. If the insight call fails, the row still shows the list outstanding and the panel says the insight could not be loaded, using the problem `detail`.

No record, no reminder, and no write.

## Out of scope

A network total of the four buckets. Patient names and phone numbers. Khata from inside one pharmacy's patient list.

## Done when

- A pharmacy with zero outstanding is absent from the list.
- The panel buckets are only `0–30`, `31–60`, `61–90`, and `90+`.
- A sales account receives 403 on `GET /api/v1/admin/dues`.
- `apps/partnerconsole` has no diff.
