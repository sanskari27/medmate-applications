import { beforeEach, describe, expect, it, vi } from "vitest";
import { request } from "../http";
import {
  loginWithPin,
  readSession,
  sendLoginOtp,
  sendSignupOtp,
  setPin,
  signOut,
  verifyOtp,
  writeSession,
} from "./authService";
import type { Account, Session } from "./authTypes";

vi.mock("../http", () => ({
  request: vi.fn(),
}));

function account(pinConfigured = false): Account {
  return {
    id: "account-id",
    accountType: "user",
    role: "master",
    phone: "+919876543210",
    email: "ada@example.com",
    displayName: "Ada",
    masterId: "account-id",
    pinConfigured,
  };
}

function session(token = "access-1", pinConfigured = false): Session {
  return {
    accessToken: token,
    tokenType: "Bearer",
    expiresIn: 180,
    refreshToken: "refresh-1",
    refreshExpiresIn: 1800,
    account: account(pinConfigured),
  };
}

describe("auth service", () => {
  beforeEach(() => {
    vi.mocked(request).mockReset();
    sessionStorage.clear();
  });

  it("ignores storage that is not a session", () => {
    sessionStorage.setItem("doctorconsole.session", "{");
    expect(readSession()).toBeNull();
    sessionStorage.setItem("doctorconsole.session", JSON.stringify({ accessToken: "x" }));
    expect(readSession()).toBeNull();
  });

  it("sends signup and login codes", async () => {
    const challenge = {
      phone: "+919886012345",
      purpose: "login" as const,
      expiresIn: 180,
      pinConfigured: true,
    };
    vi.mocked(request).mockResolvedValue({ value: challenge, session: null });
    await sendSignupOtp({
      displayName: "Ada",
      email: "ada@example.com",
      phone: "9886012345",
    });
    expect(request).toHaveBeenCalledWith(
      "/auth/signup/otp",
      { displayName: "Ada", email: "ada@example.com", phone: "9886012345" },
      null,
    );
    await sendLoginOtp("9886012345");
    expect(request).toHaveBeenCalledWith("/auth/login/otp", { phone: "9886012345" }, null);
  });

  it("writes the session after the code is accepted", async () => {
    const next = session();
    vi.mocked(request).mockResolvedValue({ value: next, session: null });
    await verifyOtp({ phone: "9886012345", code: "123456", purpose: "signup" });
    expect(request).toHaveBeenCalledWith(
      "/auth/signup/verify",
      { phone: "9886012345", code: "123456" },
      null,
    );
    expect(readSession()).toEqual(next);
  });

  it("writes the session after a PIN login", async () => {
    const next = session("access-9", true);
    vi.mocked(request).mockResolvedValue({ value: next, session: null });
    await loginWithPin("9886012345", "1234");
    expect(request).toHaveBeenCalledWith(
      "/auth/login/pin",
      { phone: "9886012345", pin: "1234" },
      null,
    );
    expect(readSession()?.accessToken).toBe("access-9");
  });

  it("merges a refreshed session onto the saved account", async () => {
    const current = session("access-1");
    const refreshed = session("access-2");
    vi.mocked(request).mockResolvedValue({
      value: { ...current.account, pinConfigured: true },
      session: refreshed,
    });
    const next = await setPin("1234", current);
    expect(next).toEqual({ ...refreshed, account: { ...current.account, pinConfigured: true } });
    expect(readSession()).toEqual(next);
  });

  it("keeps the current session when refresh did not replace it", async () => {
    const current = session("access-1");
    vi.mocked(request).mockResolvedValue({
      value: { ...current.account, pinConfigured: true },
      session: null,
    });
    const next = await setPin("1234", current);
    expect(next.accessToken).toBe("access-1");
    expect(next.account.pinConfigured).toBe(true);
    expect(readSession()?.account.pinConfigured).toBe(true);
  });

  it("clears the session when sign-out fails", async () => {
    const current = session();
    writeSession(current);
    vi.mocked(request).mockRejectedValue(new Error("nope"));
    await signOut(current);
    expect(request).toHaveBeenCalledWith("/auth/sign-out", { refreshToken: "refresh-1" }, null);
    expect(readSession()).toBeNull();
  });

  it("clears storage when nobody is signed in", async () => {
    writeSession(session());
    await signOut(null);
    expect(request).not.toHaveBeenCalled();
    expect(readSession()).toBeNull();
  });
});
