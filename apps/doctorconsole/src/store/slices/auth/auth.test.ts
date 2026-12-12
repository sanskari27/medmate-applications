import { describe, expect, it, vi } from "vitest";
import type { Account, Session } from "@/services/auth/authTypes";
import * as authService from "@/services/auth";
import { ApiError } from "@/services/http";
import { createAppStore } from "@/store";
import {
  loginWithPin,
  selectPinConfigured,
  sendLoginOtp,
  sendSignupOtp,
  setPin,
  signOut,
  verifyOtp,
} from "./index";

vi.mock("@/services/auth", async (importOriginal) => {
  const actual = await importOriginal<typeof import("@/services/auth")>();
  return {
    ...actual,
    sendSignupOtp: vi.fn(),
    sendLoginOtp: vi.fn(),
    verifyOtp: vi.fn(),
    loginWithPin: vi.fn(),
    setPin: vi.fn(),
    signOut: vi.fn(),
  };
});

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

function session(pinConfigured = false): Session {
  return {
    accessToken: "access-1",
    tokenType: "Bearer",
    expiresIn: 180,
    refreshToken: "refresh-1",
    refreshExpiresIn: 1800,
    account: account(pinConfigured),
  };
}

describe("auth slice", () => {
  it("stores the session when the code is accepted", async () => {
    const next = session(false);
    vi.mocked(authService.verifyOtp).mockResolvedValue(next);
    const store = createAppStore(null);
    await store.dispatch(verifyOtp({ phone: "9886012345", code: "123456", purpose: "login" }));
    expect(store.getState().auth.session).toEqual(next);
    expect(store.getState().auth.verify.status).toBe("succeeded");
  });

  it("stores the fault text when the code is rejected", async () => {
    vi.mocked(authService.verifyOtp).mockRejectedValue(
      new ApiError("An account already uses this phone number.", "phone_taken", 409),
    );
    const store = createAppStore(null);
    await store.dispatch(verifyOtp({ phone: "9886012345", code: "123456", purpose: "login" }));
    expect(store.getState().auth.verify.error).toBe("An account already uses this phone number.");
    expect(store.getState().auth.session).toBeNull();
  });

  it("stores the session after a PIN login", async () => {
    const next = session(true);
    vi.mocked(authService.loginWithPin).mockResolvedValue(next);
    const store = createAppStore(null);
    await store.dispatch(loginWithPin({ phone: "9886012345", pin: "1234" }));
    expect(store.getState().auth.session?.account.pinConfigured).toBe(true);
    expect(selectPinConfigured(store.getState())).toBe(true);
  });

  it("updates the account when the PIN is saved", async () => {
    const current = session(false);
    const saved = session(true);
    vi.mocked(authService.setPin).mockResolvedValue(saved);
    const store = createAppStore(current);
    await store.dispatch(setPin("1234"));
    expect(store.getState().auth.session).toEqual(saved);
    expect(selectPinConfigured(store.getState())).toBe(true);
  });

  it("stores a signup code and a login code", async () => {
    const challenge = {
      phone: "+919886012345",
      purpose: "signup" as const,
      expiresIn: 180,
      pinConfigured: false,
    };
    vi.mocked(authService.sendSignupOtp).mockResolvedValue(challenge);
    const store = createAppStore(null);
    await store.dispatch(
      sendSignupOtp({ displayName: "Ada", email: "ada@example.com", phone: "9886012345" }),
    );
    expect(store.getState().auth.sendOtp).toEqual({
      data: challenge,
      status: "succeeded",
      error: null,
    });

    vi.mocked(authService.sendLoginOtp).mockResolvedValue({ ...challenge, purpose: "login" });
    await store.dispatch(sendLoginOtp("9886012345"));
    expect(store.getState().auth.sendOtp.data?.purpose).toBe("login");
  });

  it("stores the fault when a code cannot be sent", async () => {
    vi.mocked(authService.sendSignupOtp).mockRejectedValue(
      new Error("The phone number is already registered."),
    );
    const store = createAppStore(null);
    await store.dispatch(
      sendSignupOtp({ displayName: "Ada", email: "ada@example.com", phone: "9886012345" }),
    );
    expect(store.getState().auth.sendOtp.error).toBe("The phone number is already registered.");
  });

  it("stores the fault when the PIN is rejected", async () => {
    vi.mocked(authService.loginWithPin).mockRejectedValue(
      new ApiError("That PIN was not accepted.", "pin_not_accepted", 401),
    );
    const store = createAppStore(null);
    await store.dispatch(loginWithPin({ phone: "9886012345", pin: "1234" }));
    expect(store.getState().auth.pinLogin.error).toBe("That PIN was not accepted.");
  });

  it("stores the fault when the PIN cannot be saved", async () => {
    vi.mocked(authService.setPin).mockRejectedValue(
      new ApiError("Choose a different PIN.", "pin_not_accepted", 401),
    );
    const store = createAppStore(session(false));
    await store.dispatch(setPin("1234"));
    expect(store.getState().auth.setPin.error).toBe("Choose a different PIN.");
  });

  it("refuses a PIN when nobody is signed in", async () => {
    const store = createAppStore(null);
    await store.dispatch(setPin("1234"));
    expect(store.getState().auth.setPin.error).toBe(
      "Sign in again. This session was not accepted.",
    );
    expect(authService.setPin).not.toHaveBeenCalled();
  });

  it("stores the fault when sign-out fails", async () => {
    vi.mocked(authService.signOut).mockRejectedValue(new Error("nope"));
    const store = createAppStore(session(true));
    await store.dispatch(signOut());
    expect(store.getState().auth.signOut.error).toBe("nope");
    expect(store.getState().auth.session).toEqual(session(true));
  });

  it("uses a readable sentence when a failure has no text", () => {
    const store = createAppStore(null);
    store.dispatch(sendLoginOtp.rejected(null, "request-id", "9886012345", "   "));
    expect(store.getState().auth.sendOtp.error).toBe(
      "Could not reach the clinic server. Check your connection and try again.",
    );
  });

  it("clears the session on sign-out", async () => {
    vi.mocked(authService.signOut).mockResolvedValue(undefined);
    const store = createAppStore(session(true));
    await store.dispatch(signOut());
    expect(store.getState().auth.session).toBeNull();
    expect(selectPinConfigured(store.getState())).toBe(false);
  });
});
