import { describe, expect, it } from "vitest";
import { ACCOUNT_TYPE, SESSION_STORAGE_KEY } from "./app.constants";

describe("app constants", () => {
  it("names the dispensary session", () => {
    expect(ACCOUNT_TYPE).toBe("pharmacy");
    expect(SESSION_STORAGE_KEY).toBe("medmate.dispensary.session");
  });
});
