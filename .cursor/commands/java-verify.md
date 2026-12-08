---
description: Run one Spring app's quality gates and fix failures
---

# Java verify

1. Name the app under `apps/` that this task changed. If the task only changed `.cursor/` or docs, stop. There is no app gate.
2. Follow `.cursor/rules/quality-gates.mdc`. Read `qualityGates` from that app's `medmate.json` and run only those gates, in the order that rule lists.
3. For `apps/pharmacy_server`, use the commands already in that rule.
4. For another Java app, run the Makefile targets that match those gate names when the Makefile has them: `make format`, `make format-check`, `./mvnw -B -DskipTests compile`, `make test`, `make package`. Use `make verify` only when the selected gates include both unit and integration.
5. When that app is missing from `quality-gates.mdc`, add its commands to that rule in the same change that adds its `medmate.json`.
6. Fix the cause of a failure, then re-run that gate and every later gate.
7. Report each gate as passed, or stop at the first failure you could not fix.
