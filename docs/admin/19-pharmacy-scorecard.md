# 19 Pharmacy scorecard

status: pending

order: 19

depends: 02-partner-network

## Outcome

One pharmacy has a single review page of facts the server already stores. There is no score and no weight.

## Current behavior

`GET /pharmacy-insights/{id}` returns the one-pharmacy snapshot: sales, dues, stock, people, offers, and the activity window. Fleet features are the five pharmacy flags. Module 02 adds `suspended` and `suspensionReason` on the owner detail. The pharmacy detail page already links documents, block history, and notes.

## Screen

`/pharmacies/:pharmacyId/scorecard`. The pharmacy detail page links to it as **Scorecard**. It is not a separate nav item. Anyone who can open `/pharmacies/{id}` can open the scorecard.

The page reads the owner detail and the pharmacy insight. It shows only these sections:

| Section | Fields |
| --- | --- |
| Identity | Name, city, verification status |
| Hold | Suspended or not, and the suspension reason when suspended |
| Adoption | Online orders, kiosk, e-invoicing, loose selling, low-stock alerts, each on or off from the pharmacy flags |
| Cases | Open support cases for this pharmacy, using the same open rule as the city desk |
| Sales | Net sales and the activity window the insight already returns |
| Dues | Outstanding and the four age buckets from insight `Credit` |

A missing insight shows the problem `detail` in the sales and dues sections and still shows identity, hold, and adoption. The page has no suspend button, no flag switch, and no numeric score.

## Out of scope

A ranking of pharmacies by a computed score. Editing adoption. Patient-level khata.

## Done when

- The page renders for a pharmacy with no sales and does not show a score.
- Suspend and reinstate are not on this page.
- `apps/partnerconsole` has no diff.
