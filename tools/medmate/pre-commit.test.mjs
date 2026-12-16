import assert from "node:assert/strict";
import path from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";
import { affectedAppNames, packageDependents } from "./pre-commit.mjs";

const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");

test("maps staged app files to that app", () => {
  assert.deepEqual(
    affectedAppNames(["apps/admin/src/main.tsx", "docs/admin/01.md"], {}),
    ["admin"],
  );
});

test("maps a shared package to the apps that depend on it", () => {
  assert.deepEqual(
    affectedAppNames(["packages/ui/src/index.ts"], {
      ui: ["partnerconsole", "admin"],
    }),
    ["admin", "partnerconsole"],
  );
});

test("ignores files outside apps and packages", () => {
  assert.deepEqual(
    affectedAppNames(["README.md", ".cursor/rules/quality-gates.mdc"], {}),
    [],
  );
});

test("admin, partnerconsole, and doctorconsole depend on packages/ui", async () => {
  const dependents = await packageDependents(repoRoot);
  assert.deepEqual([...dependents.ui].sort(), [
    "admin",
    "doctorconsole",
    "partnerconsole",
  ]);
});
