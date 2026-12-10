import assert from "node:assert/strict";
import test from "node:test";
import { homePath, roleLabel, roleMismatch, type Account } from "./auth.ts";

function account(role: Account["clinicRole"], type = "clinic"): Account {
  return {
    id: "account-id",
    accountType: type,
    phone: "+919876543210",
    displayName: "Ada",
    clinicId: "clinic-id",
    clinicRole: role,
    verificationStatus: "approved",
    pinSetupRequired: false,
  };
}

test("role check accepts the selected clinic role", () => {
  assert.equal(roleMismatch(account("owner"), "owner"), null);
  assert.equal(roleMismatch(account("staff"), "staff"), null);
});

test("role check names the other clinic role", () => {
  assert.equal(
    roleMismatch(account("owner"), "staff"),
    "This number is a clinic owner. Choose Clinic owner to sign in.",
  );
  assert.equal(
    roleMismatch(account("staff"), "owner"),
    "This number is a staff account. Choose Staff to sign in.",
  );
  assert.equal(
    roleMismatch(account(null, "admin"), "owner"),
    "This number is not a clinic account.",
  );
});

test("home waits for a PIN, then opens the placeholder", () => {
  assert.equal(
    homePath({ ...account("owner"), pinSetupRequired: true }, false),
    "/pin",
  );
  assert.equal(homePath(account("owner"), true), "/pin");
  assert.equal(homePath(account("owner"), false), "/home");
});

test("role labels use clinic wording", () => {
  assert.equal(roleLabel("owner"), "Clinic owner");
  assert.equal(roleLabel("staff"), "Clinic staff");
});
