import assert from "node:assert/strict";
import test from "node:test";
import { message } from "./message.ts";

test("message includes the app name", () => {
  assert.equal(message("doctorconsole"), "Hello from doctorconsole");
});
