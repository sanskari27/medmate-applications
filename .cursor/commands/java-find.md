---
description: Locate the package, table, route, and permission that own a behavior
---

# Java find

Answer where a behavior lives. Do not edit code.

1. Search the app for the route, table name, permission key, and type name the user gave.
2. Report one owner: the package, the Maven module if the app has several, the controller, the permission, and the migration files.
3. When several packages write the same table, list each one. That split is the finding.
4. For `apps/pharmacy_server`, migrations are versioned across module folders. Name the module folder that holds the script.
5. Stop after the map. Do not propose a move unless the user asked for one.
