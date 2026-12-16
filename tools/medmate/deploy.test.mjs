import assert from "node:assert/strict";
import test from "node:test";
import { composeBuild } from "./deploy.mjs";

test("repo-root Dockerfiles are built from the repository", () => {
  assert.deepEqual(composeBuild(".", "admin"), {
    context: "../../..",
    dockerfile: "apps/admin/Dockerfile",
  });
});

test("app Dockerfiles are built from the app directory", () => {
  assert.deepEqual(composeBuild("apps/pharmacy_crm_server", "pharmacy_crm_server"), {
    context: "..",
    dockerfile: "Dockerfile",
  });
});
