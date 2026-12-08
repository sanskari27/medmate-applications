---
description: Add one Spring behavior with permission, migration, tests, and gates
---

# Java feature

Use this for a Spring app other than `apps/pharmacy_server`. For that tree, follow `.cursor/skills/medmate-server/SKILL.md` and do not apply the maintained-app rules below.

1. Read the app's `medmate.json`, base package, permission catalog, and `db/migration` directory.
2. Read `java-springboot`, `spring-boot-rest-api-standards`, and `springboot-tdd`.
3. Put the behavior in the package that already owns that business area. Open a new package only when none fits.
4. Add the permission to the catalog and check it in the application type.
5. If the table changes, add one Flyway script. Follow `.cursor/rules/spring-persistence.mdc`.
6. Add a plain unit test for the rule. Add a `@WebMvcTest` when the route is new. Add a `*IT` when the change writes money, stock, or a row that must exist after commit.
7. When `bruno/<app>/` exists, add a request and reuse its example variables.
8. Run `/java-verify` for that app before calling the work done.

Follow `.cursor/rules/spring-module.mdc`, `spring-api.mdc`, `spring-security.mdc`, and `spring-tests.mdc`.
