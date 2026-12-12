import { describe, expect, it } from "vitest";
import { AUTH_SESSION_CLEARED, AUTH_SESSION_STARTED } from "./auth.constants";

describe("auth constants", () => {
  it("matches the auth slice action types", () => {
    expect(AUTH_SESSION_STARTED).toBe("auth/sessionStarted");
    expect(AUTH_SESSION_CLEARED).toBe("auth/sessionCleared");
  });
});
