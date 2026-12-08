---
description: Change a table through one Flyway migration
---

# Java migration

Use this for a Spring app other than `apps/pharmacy_server`. For that tree, follow `.cursor/skills/medmate-server/SKILL.md` and leave its per-module migration folders as they are.

1. Read `313-frameworks-spring-db-migrations-flyway` and `.cursor/rules/spring-persistence.mdc`.
2. Find the highest `V` number in the app's single `db/migration` directory. The new file is the next number. Do not renumber an applied script.
3. Write one script for this change. Adding a column and dropping the old one are two scripts, and the drop waits until no code reads the old column.
4. Update the entity and repository in the package that owns the table. Do not map that table from a second package.
5. Add a `*IT` that applies the migration and reads the new shape back.
6. Do not set `ddl-auto` to `update` or `create`.
