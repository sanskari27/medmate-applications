import { describe, expect, it } from "vitest";
import { ACCOUNT_TYPE, BILLING_STORAGE_KEY, SESSION_STORAGE_KEY } from "./app.constants";

describe("app constants", () => {
  it("names the dispensary session", () => {
    expect(ACCOUNT_TYPE).toBe("pharmacy");
    expect(SESSION_STORAGE_KEY).toBe("medmate.dispensary.session");
    expect(BILLING_STORAGE_KEY).toBe("medmate.dispensary.billing");
  });
});
