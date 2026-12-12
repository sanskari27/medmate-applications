import { describe, expect, it, vi } from "vitest";
import type { Session } from "./authTypes";
import { clearSession, isSession, readSession, writeSession } from "./session";

const session: Session = {
  accessToken: "access-1",
  tokenType: "Bearer",
  expiresIn: 180,
  refreshToken: "refresh-1",
  refreshExpiresIn: 1800,
  account: {
    id: "account-id",
    accountType: "user",
    role: "master",
    phone: "+919876543210",
    email: "ada@example.com",
    displayName: "Ada",
    masterId: "account-id",
    pinConfigured: false,
  },
};

describe("session storage", () => {
  it("writes a session and rejects a body that is not a session", () => {
    clearSession();
    expect(readSession()).toBeNull();
    expect(isSession({ accessToken: "x" })).toBe(false);
    writeSession(session);
    expect(readSession()?.refreshToken).toBe("refresh-1");
    clearSession();
    expect(readSession()).toBeNull();
    expect(isSession(null)).toBe(false);
    expect(isSession("nope")).toBe(false);
    expect(isSession({ accessToken: "a", refreshToken: "b", account: "nope" })).toBe(false);
  });

  it("does nothing when the browser has no session storage", () => {
    const storage = globalThis.sessionStorage;
    vi.stubGlobal("sessionStorage", undefined);
    try {
      expect(readSession()).toBeNull();
      writeSession(session);
      clearSession();
    } finally {
      vi.stubGlobal("sessionStorage", storage);
    }
  });
});
