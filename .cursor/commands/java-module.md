---
description: Add one business area package to a maintained Spring app
---

# Java module

Use this for a Spring app other than `apps/pharmacy_server`. For that tree, follow `.cursor/skills/medmate-server/SKILL.md`.

1. Read `305-frameworks-spring-boot-modulith` and `.cursor/rules/spring-module.mdc`.
2. Name the package after the business area, under the app's existing base package.
3. Add the public types other packages are allowed to call. Keep entities and repositories inside the package.
4. Add a `db/migration` script only when the area needs a table. Use the app's single migration directory.
5. Add that area's permission keys to the app's single permission catalog.
6. Note the package, the tables it owns, and the public types in the app's architecture doc when that doc exists.
7. Do not add a Maven module, a second deployable, or a second `Application` class.
