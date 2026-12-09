# Pharmacy server module documentation

Evidence date: 2026-12-08. This folder describes what `apps/pharmacy_server` does. The claims in the module documents were sampled against the code: 2,037 claims checked, 2,037 matched, accuracy 100% (`_verification-report.md`). That sample is 1,769 citations, 25.17% of 7,027, plus all 268 section-4 route headings.

The process is one Spring Boot 3.5.6 application on Java 21. The runnable module is `pharmacy_server_app`. It component-scans `in.medmate.pharmacy_server`, so every feature module on the classpath registers its own controllers. There is no second deployable and no Spring Modulith registry. Parent reactor: `apps/pharmacy_server/pom.xml:20-48`. Entry class: `apps/pharmacy_server/pharmacy_server_app/src/main/java/in/medmate/pharmacy_server/MedmateServerApplication.java`.

## How to read this

Business readers: start with the table below, then a module's section 1 (what it is for) and section 5 (the rules). The decisions that need a person are each module's section 11. The ten fixes that change money, access, or the only copy of a document are in `_master-gap-register.md`.

Engineering readers: `_module-inventory.md` is the map. `_dependency-map.md` is who calls whom and who owns each table. A module's sections 3 through 8 are the files, the routes, the data, and the logs. `_api-catalog.md` is every production route. `_business-rules-catalog.md` is every numbered rule. `_cross-module-inconsistencies.md` is where two modules do the same thing differently.

## Architecture

```mermaid
flowchart LR
  clients[Customer app, pharmacy desk, admin, rider app]
  app[pharmacy_server_app]
  identity[identity filters and accounts]
  features[Feature modules]
  pg[(Postgres medmate_server)]
  med[(Postgres medicine_data)]
  ext[Cashfree, FCM, S3, SMS, mail]

  clients --> app
  app --> identity
  app --> features
  identity --> pg
  features --> pg
  features --> med
  features --> ext
```

On `local` and `prod`, a bearer JWT and a pharmacy-approval gate sit in front of routes that are not on the public list. `OpenSecurityConfig` permits every request only when the profile is not `local`, `prod`, or `identity-it`, and the feature beans are absent on that profile, so those routes are not registered. The default profile does not open the main database. Flyway is off in the default profile and on for `local` and `prod`. Catalog uses a second database. Errors are `ProblemDetail` from `ApiExceptionHandler`, except support, which adds a second advice. Two scheduled jobs run inside the process: ride offers every 2 seconds, and a rider idle sweep every 60 seconds. No queue listener was found. Live rider location is in memory.

External systems the module documents cite: Postgres, the medicine catalog database, S3-compatible uploads, Cashfree, Firebase Cloud Messaging, SMS, and mail. Secret values are named by key and file only. They are not copied into these documents.

## Module index

Owner is not discoverable. The repo has no `CODEOWNERS` file, and these documents did not take an owner from git history. Complexity is the inventory's reading aid: H is auth, money, or order orchestration, or a large module; M is multi-entity; L is a narrow surface. Gap counts are Critical / High / Medium / Low from section 10 of that document. Cross-module splits are not included in the row counts. They are in the gap register under module `cross-module` (0 / 6 / 7 / 4).

| Module | Purpose | Complexity | Gaps (C/H/M/L) | Document |
| --- | --- | --- | --- | --- |
| shared | Errors, paging, day ranges, request ids, push-copy types | L | 0/0/2/10 | [shared.md](shared.md) |
| identity | Accounts, OTP and PIN, onboarding, staff, owners, documents | H | 0/5/9/8 | [identity.md](identity.md) |
| support | FAQs and support cases, plus `/support/stream` | M | 0/1/7/1 | [support.md](support.md) |
| employees | Employee records, photos, and documents | M | 0/3/11/5 | [employees.md](employees.md) |
| distributors | Distributor master and payments | M | 0/3/8/8 | [distributors.md](distributors.md) |
| catalog | Drug and FMCG catalog on its own database | M | 0/2/9/10 | [catalog.md](catalog.md) |
| stock | Purchases, inventory, racks, medicine check | H | 0/5/12/8 | [stock.md](stock.md) |
| offers | In-store offers | L | 0/1/7/9 | [offers.md](offers.md) |
| billing | Counter bills, sales, returns, online invoices | H | 1/2/5/5 | [billing.md](billing.md) |
| crm | Patients, credit, reminders, campaigns, feedback | M | 0/5/11/6 | [crm.md](crm.md) |
| expenses | Expense list, export, and create | L | 0/3/6/8 | [expenses.md](expenses.md) |
| reports | 23 named reports and CSV export | M | 0/4/13/7 | [reports.md](reports.md) |
| dashboard | Pharmacy home figures | L | 0/5/8/6 | [dashboard.md](dashboard.md) |
| leads | Public lead form and staff follow-up | L | 0/0/4/8 | [leads.md](leads.md) |
| departments | Department master for hospital pharmacies | L | 0/0/2/10 | [departments.md](departments.md) |
| wards | Wards and admissions | M | 0/1/8/11 | [wards.md](wards.md) |
| doctors | Doctor master, photo, and documents | M | 0/1/9/8 | [doctors.md](doctors.md) |
| oversight | Fleet and per-pharmacy insights for platform staff | M | 0/1/7/4 | [oversight.md](oversight.md) |
| prep | Inventory preparation sheets and CSV export | L | 0/0/5/7 | [prep.md](prep.md) |
| customer | Profile, addresses, wallet, nearby pharmacies, shelf, app sections | H | 0/3/11/5 | [customer.md](customer.md) |
| coupons | Platform and pharmacy coupons, and cart quotes | M | 0/2/4/6 | [coupons.md](coupons.md) |
| cart | Cart lines, pharmacy, coupon, pay method, delivery | H | 0/1/11/6 | [cart.md](cart.md) |
| orders | Checkout, delivery, Cashfree, ride offers | H | 1/5/10/6 | [orders.md](orders.md) |
| care | Family, dosage, medicines, saved prescriptions | M | 0/7/10/8 | [care.md](care.md) |
| prescriptions | Prescription uploads and medicine requests | M | 0/3/9/6 | [prescriptions.md](prescriptions.md) |
| riders | Rider profile, location, wallet, admin review | H | 0/5/8/7 | [riders.md](riders.md) |
| notifications | Push tokens and FCM send | L | 0/1/7/6 | [notifications.md](notifications.md) |
| app | Process bootstrap, security profile split, actuator, full-process tests | M | 0/2/5/5 | [app.md](app.md) |

## Consolidated references

| Document | What it is |
| --- | --- |
| [_module-inventory.md](_module-inventory.md) | Module rule, sizes, Maven edges, and the route appendix |
| [_api-catalog.md](_api-catalog.md) | 274 production routes: method, path, module, auth, summary |
| [_business-rules-catalog.md](_business-rules-catalog.md) | 887 business rules |
| [_master-gap-register.md](_master-gap-register.md) | 498 gaps, heatmap, and the top 10 fixes |
| [_cross-module-inconsistencies.md](_cross-module-inconsistencies.md) | 13 places modules disagree on errors, money, ids, paging, or logs |
| [_dependency-map.md](_dependency-map.md) | Call graph, 33 edge mismatches, 3 runtime cycles, 7 tables with two writers, CRUD matrix |
| [_verification-report.md](_verification-report.md) | Citation sample. No corrections were required |
| [_glossary.md](_glossary.md) | Domain terms copied from the module glossaries |

## Human follow-up

Every module has open questions in section 11 (172 in total). The ones that change a fix, rather than a wording choice:

- Billing and CRM: should a card or UPI online order be patient credit?
- Orders: when a cancel and a late Cashfree success meet, which one wins?
- Identity: what lock and send cap should PIN and OTP use?
- Care and customer: what must profile delete erase?
- Coupons: is a use limit meant to be enforced?
- Prescriptions: which pharmacy, if any, may open another customer's upload?

## Limits of this set

The fact-check covered 25.17% of citations, spread across all 28 documents, plus every section-4 route heading. A sentence that cites a real line range and describes a different branch in the unsampled 75% can still be wrong. Thirty-eight API-catalog auth cells say to read the module document because the heading text did not state a permission in the first lines. CRM gap rows have an empty impact and recommendation column because that module's gap table has three columns. Unit tests were not executed for this documentation pass.
