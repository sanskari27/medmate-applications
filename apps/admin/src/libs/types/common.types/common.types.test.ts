import { describe, expect, it } from "vitest";
import type { AccountType } from "./common.types";
import * as commonTypes from "./index";

describe("common types", () => {
  it("includes the admin account type", () => {
    const accountType: AccountType = "admin";
    expect(accountType).toBe("admin");
    expect(commonTypes).toBeTypeOf("object");
  });
});
