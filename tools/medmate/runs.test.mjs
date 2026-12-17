import assert from "node:assert/strict";
import test from "node:test";
import { newerRunOwnsDeploy } from "./runs.mjs";

test("a newer queued or successful run owns the deploy", () => {
  const runs = [
    { databaseId: 9, status: "completed", conclusion: "success" },
    { databaseId: 11, status: "queued", conclusion: "" },
  ];
  assert.equal(newerRunOwnsDeploy("10", runs), true);
  assert.equal(newerRunOwnsDeploy("11", runs), false);
});

test("a newer failed run does not skip this one", () => {
  assert.equal(
    newerRunOwnsDeploy("10", [
      { databaseId: 12, status: "completed", conclusion: "failure" },
    ]),
    false,
  );
});
