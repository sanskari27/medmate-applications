# Build plan

Spec: the documents 00 to 23 in this folder. The [README](README.md) holds the role matrix, the shared rules and the owner's decisions. The spec decides; this plan only sets the order. Progress is in the git-ignored folder `.superpowers/sdd/BUILD-PLAN/progress.md`.

## Global constraints

1. Follow the README: role matrix, "Do not build", "Shared rules" and the default answers to Q1 to Q9. Defaults are written so that the owner can change them in one place.
2. Server layers: `feature` → `application` → `domain` → `persistence`, with `infrastructure` for ports and `shared` for the envelope. One package per business area. `ArchitectureTest` must pass. See `.cursor/rules/pharmacy-crm-server.mdc`.
3. Admin app layers: `screens`, `components/{atoms,molecules,organisms}`, `store/slices/<area>`, `services/<area>`, `libs/{types,utils,zod}/<area>`, `routes`. The ESLint boundaries must pass. A component used by one screen lives in `screens/<screen>/components`.
4. Reuse `@medmate/ui` and the shared page patterns of Task 2. No second version of a table, dialog, pill or filter.
5. Schema changes are new Flyway files after the highest existing number. Never edit an existing migration. A migration must work on a database with live rows.
6. Every staff write saves one audit row in the same transaction (from Task 3 on), checks its right in the one role map (Task 1), locks the row that the apps lock, and has one effect per request key.
7. Money in JSON is a string at scale 2. Amounts are never `double`. "Today" comes from `AppClock` in `Asia/Kolkata`.
8. Installed mobile apps and the partner console keep working: do not remove or rename a field or route they read, unless the spec asks for it because it leaks data.
9. The project requires 100% line and branch coverage in both apps. A branch in money, stock, auth or permissions has a test that fails when the branch is removed. Every acceptance criterion of a task has a test that names it.
10. No new dependency, unless the task names it.
11. No commit, push, deploy or publish. No use of the developer's Postgres on port 5433.

## Tasks

### Task 1: One role map
Doc 01: ACC-1, rules 1, 2, 6 and 7, AC-1 to AC-4 and AC-8. Doc 00: D1, D2, D3, D5, D6. The full README matrix for every route that exists today, including "the pharmacist no longer cancels orders" (05, rule 9). Role guide screen. The server sends the rights of the signed-in person, and the menu and routes of the admin app use them. A page without a right names the role that has it. Also cover the branch in `OfferDispatch` (lines 212, 238, 243) that has no test at the baseline.

### Task 2: Page patterns and menu
Doc 04: "Menu", "Page patterns", "Accessibility and screen size", rules 2, 5, 6, 7, AC-5 and AC-8 (keyboard), and "Problems of use" in 00. Build list, record, queue, action dialog, page states and masked value once. Move the existing screens to them.

### Task 3: Audit log
Doc 02: AUD-1, AUD-2, AUD-5, all rules, AC-1 to AC-7. Doc 00: D8 to D12. Every staff write that exists today writes a row.

### Task 4: Email, send log and alert addresses
Doc 20: COM-1, COM-2, the send log, channel health. Doc 01: ACC-14. Doc 00: D38. `spring-boot-starter-mail` is allowed.

### Task 5: Approvals
Doc 03: APR-1 to APR-4, APR-6 and APR-7, reason codes, limits, the 24-hour total, "One admin only" in 01, bank-change hold for riders. Doc 00: D7, D31. APR-5 supplies the shared rule; the ledgers use it in Tasks 7 and 8.

### Task 6: Staff and admin accounts
Doc 01: ACC-2 to ACC-8, ACC-12, ACC-13, urgent removal, bootstrap, AC-5 to AC-12. Doc 00: D4, D10.

### Task 7: Payouts
Doc 12, all P0. Doc 00: D25 to D28. First write the shared ledger design for 06, 12 and 13 into the SDD workspace.

### Task 8: Rider cash and cash-outs
Doc 13, all P0. Doc 00: D29, D30.

### Task 9: Order desk
Doc 05, all P0. Doc 00: D13 to D20.

### Task 10: Refunds and disputes
Doc 06, all P0. Completes ORD-3, the payout hold for a dispute, and lost parcels.

### Task 11: Riders
Doc 10, all P0. Doc 00: D11, D33, D34.

### Task 12: Workspace
Doc 04, the other P0: search, alerts, Today page, notes, assignment, "two people, one record".

### Task 13: Daily close
Doc 14, all P0.

### Task 14: Pharmacy lifecycle
Doc 07, all P0. Doc 00: D9, D21 to D24.

### Task 15: Customers and support desk
Docs 09 and 17, all P0.

### Task 16: Clinical review
Doc 11, all P0. Doc 00: D35 to D37.

### Task 17: Catalogue and the manual recall procedure
Doc 15, all P0. Doc 16, the written procedure.

### Task 18: Coupons and pause switches
Doc 19, all P0, and D32. Doc 21, the P0 switches.

### Task 19: Privacy and breaches
Doc 22, all P0.

### Task 20: Reports and pharmacy record
Docs 23 and 08, P1. Doc 00: D39.

### Task 21: Leads and the rest of the support desk
Docs 18 and 17, P1.

### Task 22: Access, audit and workspace, P1
Docs 01, 02 and 04.

### Task 23: Orders and money, P1
Docs 05, 06, 12, 13 and 14.

### Task 24: Pharmacies, customers, riders and clinical, P1
Docs 07, 09, 10 and 11.

### Task 25: Catalogue, recall, coupons and communications, P1
Docs 15, 16, 19 and 20.

### Task 26: Settings, privacy, P1
Docs 21 and 22.

### Task 27: All P2 actions
Every row marked P2 in 09, 11, 15, 17, 18, 20, 21 and 23. Pharmacy plans stay out: the README says not to build billing before the owner decides the price model.

### Task 28: Partner console and mobile apps
The changes that the documents ask of other clients. The mobile apps are in a second repository; ask the owner before changing it.
