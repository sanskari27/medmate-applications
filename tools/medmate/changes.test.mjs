import assert from "node:assert/strict";
import test from "node:test";
import { ciAppNames, gatePairs, releaseAppNames } from "./changes.mjs";

const all = ["admin", "clinic_server", "partnerconsole"];

test("a deploy change releases every app", () => {
  assert.deepEqual(
    releaseAppNames([".github/workflows/deploy.yml"], all, {}),
    all,
  );
  assert.deepEqual(releaseAppNames(["tools/medmate/deploy.mjs"], all, {}), all);
});

test("a CI workflow change runs every app gate and does not release", () => {
  assert.deepEqual(releaseAppNames([".github/workflows/ci.yml"], all, {}), []);
  assert.deepEqual(ciAppNames([".github/workflows/ci.yml"], all, {}), all);
});

test("slow gates are scheduled first", () => {
  assert.deepEqual(
    gatePairs([
      { name: "admin", gates: ["format", "lint", "unit"] },
      { name: "clinic_server", gates: ["format", "integration"] },
    ]),
    [
      { app: "clinic_server", gate: "integration" },
      { app: "admin", gate: "unit" },
      { app: "admin", gate: "format" },
      { app: "clinic_server", gate: "format" },
      { app: "admin", gate: "lint" },
    ],
  );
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
