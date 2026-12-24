# 15 Catalogue

Needs: [02](02-audit-log.md).

## Outcome

The shared product list is correct and safe. A dangerous mistake can be taken off the customer app within a minute and undone just as fast. MedMate learns which medicines people want and cannot get.

## Use cases

| Who | When | Why |
|---|---|---|
| Pharmacist | A product shows the wrong strength | Hide it now, correct it, show it again |
| Sales | Somebody overwrote a good entry | Bring back the earlier version |
| Pharmacist | A medicine is restricted | Mark its class, so that rules can use it |
| Sales | 40 customers asked for the same missing medicine | Add it, and tell shops |
| Sales | A new home section for monsoon care | Prepare it as a draft, then publish |

## Today

- Sales and admin create and edit drugs and FMCG products. A change is live at once and overwrites the old values (`S/application/catalog/CatalogWriteService.java:61`).
- A saved change also flows to the shops' stock records (`S/application/catalog/CatalogWriteService.java:72`).
- No hide, history or undo. The schedule class (H, H1, X) is not stored, as the register report itself says (`S/application/reports/ReportMore.java:1077`).
- App sections have a published flag (`M/V16__customer.sql:119`).
- Opening stock sheets belong to the person who made them, and even an admin sees only their own (`S/application/prep/PrepService.java:277`).

## Screens and data

| Screen | Adds |
|---|---|
| Product list | Filters: hidden, class missing, no picture, changed in the last 7 days, not sold by any shop |
| Product | State, class, history with old and new values, shops that sell it, price range against MRP, open recall |
| Checks | Products with a clinical change that waits for a pharmacist |
| Demand | Medicine requests by name, count, result, area. Later also searches without a result |
| App sections | Draft and published, with a preview list |
| Opening stock | All sheets for admin, own sheets for sales, with a state |

## Actions

| Id | Action | Who | Allowed when | Effect | Reason | Second person | Audit | Priority |
|---|---|---|---|---|---|---|---|---|
| CAT-1 | Hide a product | Sales, Pharmacist, Compliance | Visible | Gone from search, sections, shops' online lists and carts. Counter sale goes on with a warning | code | No | `catalog.hide` | P0 |
| CAT-2 | Show it again | Pharmacist | Hidden, no open recall | Visible as before | text | No | `catalog.show` | P0 |
| CAT-3 | Create or change a product | Sales | Any time | Normal fields are live at once. Clinical fields wait for CAT-4 | none | – | `catalog.change` | P0 |
| CAT-4 | Confirm a clinical change | Pharmacist | A change waits | It becomes live | none | This is the second person | `catalog.clinical_confirm` | P0 |
| CAT-5 | Go back to an earlier version | Sales, Pharmacist | A version exists | A new version with the old values | text | As CAT-3 | `catalog.restore` | P0 |
| CAT-6 | Set the schedule class | Pharmacist | Any time | Used in [11](11-clinical-review.md) and [22](22-privacy-and-compliance.md) | none | No | `catalog.class` | P1 |
| CAT-7 | Join two entries of the same product | Sales | Same maker, strength, form and pack | One is hidden and points to the other. Old bills keep their entry | text | A pharmacist, for drugs | `catalog.join` | P2 |
| CAT-8 | Change many products by file | Sales | At most 500 rows, after a preview | Like CAT-3 for each row | text | A pharmacist, for clinical fields | `catalog.change`, marked `bulk` | P2 |
| CAT-9 | Publish or unpublish an app section | Sales | It exists | The customer app shows or hides it | none | No | `section.publish` | P0 |
| CAT-10 | Set the state of an opening stock sheet | Sales | `draft` → `sent` → `loaded` | State only | none | No | `prep.state` | P2 |
| CAT-11 | Close a demand item | Sales | On the demand list | Added, not available, or not allowed to be sold | code | No | `catalog.demand` | P1 |

## Rules

1. **Clinical fields:** name, composition, strength, form, "prescription needed", schedule class, warnings, and use. A change waits for a pharmacist. In danger, hide the product first.
2. **Hide reasons:** `wrong_data`, `banned`, `recall`, `not_for_online`, `picture_problem`, `other`.
3. **Hidden products** stay on old orders and bills. In a cart, the line shows "Not available now". An order that is already placed goes on, unless a recall says otherwise.
4. **Class X** is hidden online by rule. Class H and H1 always need a prescription. To confirm with the pharmacist. A product without a class is treated as "prescription needed", if the present flag says so.
5. **Price above MRP.** The online price of a shop above MRP is not offered to customers. See REC-5 in [08](08-pharmacy-record.md).
6. **Two databases.** The catalogue is separate from the main database. Follow rule 3 in [02](02-audit-log.md). The hidden mark is saved in the catalogue, and the shops' lists check it when they are read, so that a failed copy cannot leave a dangerous product visible.
7. **History starts** with the first change after the release. Earlier values do not exist.

## States

Product: `visible`, `hidden`. A clinical change: `waiting` → `live` or `refused`. Section: `draft`, `published`. Sheet: `draft`, `sent`, `loaded`.

## Failure cases

| Case | Behaviour |
|---|---|
| A product is hidden while a customer pays | Checkout checks again, and names the product |
| A shop has stock of a hidden product | The shop sees the reason in its console. Its stock does not change |
| No pharmacist is there to confirm | The change waits, and the old value stays live |
| A picture is wrong | Hide only the picture, not the product |

## Server and data

- In the catalogue database: hidden mark with reason, person and time; schedule class; a table of versions.
- The customer search and lists leave out hidden products. So do the shop's online list (`M/V38__online_sellable.sql:1`), the cart and checkout.
- Record searches without a result as a word and a count per day, without the customer.
- Demand from requests exists already (`M/V20__prescriptions.sql:69`).

## Acceptance criteria

- **AC-1** Given a visible product, when it is hidden, then within one minute it is absent from the customer's search, sections and every shop's list, and a checkout with it is refused.
- **AC-2** Given a hidden product, when a shop sells it at the counter, then the sale works and shows a warning.
- **AC-3** Given sales changes the strength of a drug, then customers see the old strength until a pharmacist confirms.
- **AC-4** Given a wrong change was saved, when an earlier version is restored, then all fields are equal to that version, and the history has three entries.
- **AC-5** Given a new section, then the customer app does not show it before CAT-9.
- **AC-6** Given 40 requests for "Thyronorm 62.5", then the demand list shows one line with the count 40.
- **AC-7** Given a product under recall, when a pharmacist tries to show it, then the server refuses and names the recall.
- **AC-8** Given an admin opens opening stock, then the sheets of all sales staff are listed.

## From the old modules

Taken: hide and show with reason, publish and unpublish, states of opening stock (08). Changed: history, undo and clinical check are added.

## Out of scope

Prices of shops, stock of shops, automatic import from a drug database.

## Assumptions

- Only products that the shops already sell are in the catalogue.

## Open questions

- Which source gives the schedule class for the existing products? Entering it by hand for the whole list is a large task.
