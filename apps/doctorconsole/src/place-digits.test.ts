import assert from "node:assert/strict";
import test from "node:test";
import { placeDigits } from "../../../packages/ui/src/place-digits.ts";

test("placeDigits keeps a typed digit and moves focus forward", () => {
  assert.deepEqual(placeDigits("", 6, 0, "4"), { value: "4", focus: 1 });
  assert.deepEqual(placeDigits("12", 6, 2, "3"), { value: "123", focus: 3 });
});

test("placeDigits accepts a pasted code and stops on the last box", () => {
  assert.deepEqual(placeDigits("", 6, 0, "12 34-56"), {
    value: "123456",
    focus: 5,
  });
  assert.deepEqual(placeDigits("", 4, 0, "98765"), { value: "9876", focus: 3 });
});

test("placeDigits drops a cleared digit and closes the gap", () => {
  assert.deepEqual(placeDigits("123456", 6, 2, ""), {
    value: "12456",
    focus: 2,
  });
});
