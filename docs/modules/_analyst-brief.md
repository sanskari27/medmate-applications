# Analyst brief (Phase 1)

You document one Maven module of `apps/pharmacy_server`. You are read-only except for the single markdown file named in your assignment.

## Ground rules

- Evidence over assumption. Every claim cites a repo-relative path and line range, like `apps/pharmacy_server/pharmacy_server_billing/src/main/java/.../SaleService.java:40-88`. If you cannot verify it, write "Not found in code". Never guess.
- Document what the code does. Where code disagrees with a comment, a name, a skill file, or this inventory, record the disagreement as an inconsistency.
- Mark confidence on non-obvious conclusions: High (read directly), Medium (inferred from usage), Low (inferred from naming or convention).
- Write for business readers and engineers. Section 1 is plain language. Later sections are exact.
- Quote at most 10 lines of code, and only where a paraphrase would hide a rule.
- Redact secrets, tokens, credentials, and PII values. Env var names and file locations are allowed. Do not copy secret values, phone numbers, or tokens from tests if they look like real customer data. Synthetic test fixtures may be described without pasting the value.
- Do not modify Java, SQL, YAML, or any file other than your assigned `docs/modules/<module>.md`.
- Ignore `target/` and generated files. List anything you skip under `files_not_reviewed`.

## System facts you must re-verify, not trust

- Java 21, Spring Boot 3.5.6. Persistence is JDBC (`JdbcClient`), not JPA. Flyway scripts live in the module that owns them.
- The only process is `pharmacy_server_app`. Controllers are picked up by component scan.
- Errors: `ApiProblem` and `ApiExceptionHandler` in `pharmacy_server_shared` produce `ProblemDetail`.
- Auth filters live in `pharmacy_server_identity` (`JwtFilter`, `PharmacyGateFilter`). `OpenSecurityConfig` in the app module is `@Profile("!local & !prod & !identity-it")` and permits every request. On `local`, `prod`, and `identity-it`, find the chain that is actually registered before you describe auth.
- Default profile does not open the main datasource. `local` and `prod` do. Catalog has its own datasource.
- Route list to check: `docs/modules/_module-inventory.md` section "Route appendix". Re-read the controllers. Document any route the appendix missed, and any appendix row you cannot find.

## How to read

Trace each entry point: controller method, validation, rules type, store, external call, response. Follow a call into `shared` or another module when it changes behavior, and cite it as an outbound dependency. Do not document that other module in full.

Read tests and Flyway SQL. Tests are evidence of intended behavior only when they match the production code. If they disagree, record the disagreement.

## IDs

Use uppercase module name: `BR-<MODULE>-001`, `GAP-<MODULE>-001`, `OQ-<MODULE>-001`.

## Required document

Fill every section. If a section does not apply, write `N/A, because <reason>.`

```markdown
# Module: <Name>

## 1. Overview
- Purpose in business terms (2-4 sentences, plain language)
- Technical summary (stack, patterns, key libraries)
- Module owner or team, if discoverable (from CODEOWNERS or git history). If not discoverable: "Not found in code"
- Maturity indicators (tests present? TODO/FIXME count? last significant change if you can see it from git log -1 for the module path)

## 2. Where It Is Used (Consumers and Dependencies)
- Inbound: which routes, endpoints, events, jobs, or other modules invoke this module (cite the call sites)
- Outbound: which modules, databases, caches, queues, and third-party services this module calls
- Dependency table: | Direction | Counterpart | Mechanism (HTTP/function/event/DB) | Purpose | Evidence |
- A mermaid flowchart of the dependency flow

## 3. What It Contains
- File and folder structure with one-line purpose per file
- Key classes, functions, and handlers (name, responsibility, evidence)
- Configuration, environment variables, and feature flags it reads
- Scheduled jobs, listeners, and consumers it owns

## 4. Interfaces: Requests and Responses
For EACH endpoint, handler, event consumer, or public function other modules call:
- Name, method and path (or event/topic name), auth requirement and roles
- Request: headers, path/query params, body schema. For each field: name, type, required/optional, constraints, default
- Response (success): status code, body schema, field types
- Response (errors): every status or error code the code can actually return, with trigger condition and error body shape
- Pagination, sorting, filtering, idempotency, rate limiting, and versioning, if any
- One realistic example request and response (sanitized)

## 5. Business Rules and Validations
Table:
| ID | Rule (plain language) | Type (validation / authorization / calculation / state transition / constraint / default) | Where enforced (layer + file:line) | Failure behavior |
Include input validation, authorization, state transitions, calculations, conditional branches, thresholds, magic numbers, retries, and timeouts.
Note where the same rule is enforced in more than one layer and whether that enforcement matches.

## 6. Data Used and Produced
- Reads: tables, files, APIs, caches, env, with fields used
- Writes: what is created, updated, or deleted, and under what conditions
- Data models: fields, types, relationships, constraints, indexes
- Transactions and consistency: transaction boundaries, locking, rollbacks
- Events or messages published or consumed
- Sensitive data: PII, credentials, financial data, and how it is handled
- Data lineage: Input → Transform → Store → Output

## 7. Logging, Monitoring and Error Handling
- Logger, levels, format
- Table: | Level | Message / event | Location | Context fields logged | Trigger |
- Audit logging present or absent
- Metrics, tracing, correlation or request IDs
- Error handling: try/catch, swallowed errors, retries, fallbacks, custom errors, error-to-response mapping
- Sensitive data in logs (flag with severity)

## 8. Security Considerations
Authentication, authorization, input sanitization, injection risks, secrets handling, access-control gaps.

## 9. Testing and Quality
- Existing tests and what they cover
- Untested critical paths
- Code smells: duplication, oversized functions, dead code, TODO/FIXME/HACK

## 10. Gaps and Inconsistencies
Table:
| ID | Category | Description | Evidence (file:line) | Severity (Critical/High/Med/Low) | Impact | Recommendation |
Check: validation gaps, rule inconsistency, contract mismatch, naming drift, error-handling gaps, logging gaps, data integrity, security gaps, dead code, hardcoded values, missing functionality, performance risks, resilience gaps.

## 11. Open Questions for Business or Engineering
Things code cannot answer. ID each `OQ-<MODULE>-001`.

## 12. Appendix
- Glossary of domain terms used in the module
- List of all files reviewed
```

## Completion contract

After the file is written, your final message to the orchestrator must be this JSON only:

```json
{
  "module": "...",
  "doc_path": "docs/modules/<module>.md",
  "endpoints_count": 0,
  "rules_count": 0,
  "gaps": {"critical": 0, "high": 0, "medium": 0, "low": 0},
  "depends_on": ["..."],
  "used_by": ["..."],
  "unverified_sections": ["..."],
  "files_not_reviewed": ["..."]
}
```
