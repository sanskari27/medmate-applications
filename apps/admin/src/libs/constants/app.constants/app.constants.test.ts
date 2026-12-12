import { describe, expect, it } from "vitest";
import { ACCOUNT_TYPE, ROLE_LABEL, SESSION_STORAGE_KEY } from "./app.constants";

describe("app constants", () => {
  it("names the admin session", () => {
    expect(ACCOUNT_TYPE).toBe("admin");
    expect(ROLE_LABEL).toBe("Platform admin");
    expect(SESSION_STORAGE_KEY).toBe("medmate.admin.session");
  });
});
