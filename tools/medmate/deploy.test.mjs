import assert from "node:assert/strict";
import test from "node:test";
import {
  appHosts,
  composeBuild,
  healthUrl,
  nextRelease,
  renderCaddySite,
  renderCompose,
  runtimePlan,
  shouldTakeDeploy,
} from "./deploy.mjs";
import path from "node:path";
import { fileURLToPath } from "node:url";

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

test("a newer run id wins and a rerun of the same id proceeds", () => {
  assert.equal(shouldTakeDeploy("10", "9"), true);
  assert.equal(shouldTakeDeploy("10", "10"), true);
  assert.equal(shouldTakeDeploy("9", "10"), false);
  assert.equal(shouldTakeDeploy("x", ""), false);
});

test("pharmacy health is the actuator and other apps are the root", () => {
  assert.equal(healthUrl("pharmacy_crm_server", "10.0.0.8", 8082), "http://10.0.0.8:8082/actuator/health");
  assert.equal(healthUrl("admin", "10.0.0.9", 3205), "http://10.0.0.9:3205/");
});

test("a release keeps the other apps and remembers the images that were running", () => {
  assert.deepEqual(
    nextRelease({ current: { admin: "a", clinic_server: "c" } }, { admin: "a2" }, { admin: "a" }),
    {
      previous: { admin: "a" },
      current: { admin: "a2", clinic_server: "c" },
    },
  );
});

test("a pulled image is not built on the server", () => {
  const yaml = renderCompose(
    { config: { name: "admin", database: false } },
    null,
    "ghcr.io/sanskari27/medmate-applications/admin:abc",
  );
  assert.match(yaml, /image: ghcr.io\/sanskari27\/medmate-applications\/admin:abc/);
  assert.doesNotMatch(yaml, /build:/);
});

test("an app serves its main domain and any extra domains", () => {
  assert.deepEqual(appHosts({ domain: "admin.medmate.in" }), ["admin.medmate.in"]);
  assert.deepEqual(
    appHosts({ domain: "admin.medmate.in", domains: ["team.medmate.in"] }),
    ["admin.medmate.in", "team.medmate.in"],
  );
});

test("a Caddy site for an extra host still proxies to the same app", () => {
  const body = renderCaddySite(
    { name: "admin", port: 3205 },
    "team.medmate.in",
  );
  assert.match(body, /^team\.medmate\.in \{/);
  assert.match(body, /reverse_proxy admin:3205/);
});

test("runtime plans match the Dockerfiles", async () => {
  const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
  assert.deepEqual(await runtimePlan(repoRoot, "admin"), {
    context: ".",
    file: "apps/admin/Dockerfile",
  });
  assert.deepEqual(await runtimePlan(repoRoot, "pharmacy_crm_server"), {
    context: "apps/pharmacy_crm_server",
    file: "apps/pharmacy_crm_server/Dockerfile",
  });
});
