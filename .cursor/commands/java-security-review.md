---
description: Review a Spring change for auth, pharmacy scope, and secret leaks
---

# Java security review

Read `springboot-security`. Review the current change. Do not edit unless the user asked to fix the findings.

Check:

- A new route is authenticated, or it is listed on purpose in the security config.
- The new action has a named permission, checked in the application type.
- A pharmacy id used for a write comes from the principal, or the code proves the principal may use the id in the request.
- No password, signing key, or long-lived token was added to source, a fixture, or a committed config file.
- The error body has no stack trace, SQL, or token.
- A test covers the forbidden call, not only the happy path.

Report each finding with the file and the failing check. When nothing fails, say so in one line.
