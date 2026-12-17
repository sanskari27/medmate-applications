import assert from "node:assert/strict";
import test from "node:test";
import { releaseAppNames } from "./changes.mjs";

const all = ["admin", "clinic_server", "partnerconsole"];

test("a workflow or deploy-tool change releases every app", () => {
  assert.deepEqual(
    releaseAppNames([".github/workflows/deploy.yml"], all, {}),
    all,
  );
  assert.deepEqual(releaseAppNames(["tools/medmate/deploy.mjs"], all, {}), all);
});

test("an app change releases that app", () => {
  assert.deepEqual(
    releaseAppNames(["apps/admin/src/main.tsx", "README.md"], all, {}),
    ["admin"],
  );
});

test("docs and rules release nothing", () => {
  assert.deepEqual(releaseAppNames(["docs/admin/01.md"], all, {}), []);
});
