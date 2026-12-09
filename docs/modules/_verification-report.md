# Verification report

Reviewer C, fact check of the 28 module documents against the repository on 2026-12-08.

## Method

Citation population: **7027** backtick references of the form `path:line` or `path:start-end`, including fenced `start:end:path` references and same-file continuations written as `` `start-end` `` immediately after a citation. A lone `` `401` ``, a character class such as `` `0-9` ``, or a constant such as `` `45` `` was not counted as a citation.

Sample: **1769** citations, **25.17%** of that population. Seed `20261208`. Stratified by module so each module contributed `ceil(25%)` of its citations, drawn at random without replacement. Sections 4 (interfaces), 5 (business rules), and 10 (gaps) were weighted higher than other sections, and a row containing a `BR-` or `GAP-` id, an HTTP method, or a status code was weighted higher again. The draw landed **473** citations in section 4, **702** in section 5, and **411** in section 10.

Each sampled citation was resolved to a file (short names via the module tree and that doc's file list) and the cited lines were opened. Detail strings, status codes, and numeric limits in the same claim were compared with those lines and the rest of the cited file. Every automated mismatch was then read against the source. Two passing section 4, 5, or 10 citations per module (56) were read the same way.

Separate from the random draw, every section-4 route heading was compared with `@GetMapping`, `@PostMapping`, `@PutMapping`, `@PatchMapping`, and `@DeleteMapping` on main (non-test) controllers. Backtick commit ids were checked with `git cat-file`. Java 21 and Spring Boot 3.5.6 were checked on the pharmacy server parent POM.

Modules touched: shared, identity, support, employees, distributors, catalog, stock, offers, billing, crm, expenses, reports, dashboard, leads, departments, wards, doctors, oversight, prep, customer, coupons, cart, orders, care, prescriptions, riders, notifications, app.

Per-module sample size (citations checked / citations in that doc): shared 60/239, identity 132/525, support 79/314, employees 66/264, distributors 60/239, catalog 72/287, stock 60/237, offers 53/210, billing 93/372, crm 43/171, expenses 61/242, reports 58/230, dashboard 48/190, leads 54/213, departments 24/93, wards 57/226, doctors 73/290, oversight 55/217, prep 51/204, customer 69/273, coupons 62/247, cart 81/323, orders 67/265, care 53/212, prescriptions 59/233, riders 76/302, notifications 48/190, app 55/219.

## Accuracy

Checked **2037** claims: the 1769 sampled citations, plus **268** section-4 route headings checked in full.

Correct **2037**. Incorrect **0**. Accuracy **100%**. Target was 95%.

The route census is why the checked count is larger than the 25% citation sample. All 268 headings exist on a main controller. No main controller route in these 28 modules is absent from that module's doc.

## Errors found

No sampled claim was contradicted by the cited lines. Flags from the first comparison (a status code, a limit, or a sentence attributed to the wrong citation on a multi-citation row, or a second status later in the same method) were reviewed and the docs were left as written.

| ID | Module doc | Claim | What the code says | Evidence | Fixed in doc? |
| --- | --- | --- | --- | --- | --- |
| — | — | None | — | — | — |

## Corrections applied

None. No module doc was edited.

## Unverified

- Inventory-style counts (file counts, line counts, `TODO` / `FIXME` totals) were not re-counted unless a sampled citation pointed at the lines being counted.
- Commit ids in backticks (42) all resolve to git objects. Commit subjects and author names were not re-read from `git log`.
- `CODEOWNERS` is absent, which matches the "Not found in code" owner lines that were sampled. Other "not found" sentences were not each re-searched.
- The identity overview does not name Java 21 or Spring Boot 3.5.6. The parent POM has those versions. That is an omission, not a contradictory claim, so the overview was not rewritten.
- Secret values in profile YAML were not copied and were not compared. Env var names and non-secret defaults that appeared in sampled claims (token lifetimes, regions, pool sizes) were checked.
- Partner-console and Bruno behavior was checked only where a sampled citation or a route heading pointed at it. Departments Bruno is list, create, and update only, which matches that doc.
