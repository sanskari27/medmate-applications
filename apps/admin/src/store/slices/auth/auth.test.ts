import { configureStore } from "@reduxjs/toolkit";
import { describe, expect, it, vi } from "vitest";
import { AUTH_SESSION_CLEARED, AUTH_SESSION_STARTED } from "@/libs/constants";
import type { Session } from "@/libs/types";
import { authService } from "@/services/auth";
import { authInitialState } from "./authTypes";
import { authReducer, pinSaved, sessionCleared, sessionStarted } from "./authSlice";
import { savePin, sendOtp, verifyOtp } from "./authThunks";

vi.mock("@/services/auth", () => ({
  authService: {
    sendOtp: vi.fn(),
    verifyOtp: vi.fn(),
    pinLogin: vi.fn(),
    setPin: vi.fn(),
    signOut: vi.fn(),
  },
}));

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "admin",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: null,
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: true,
  },
};

describe("auth actions", () => {
  it("matches the shared session action types", () => {
    expect(sessionStarted.type).toBe(AUTH_SESSION_STARTED);
    expect(sessionCleared.type).toBe(AUTH_SESSION_CLEARED);
  });
});

describe("authReducer", () => {
  it("starts a session and keeps a PIN reset", () => {
    expect(authReducer(undefined, sessionStarted({ session, pinReset: true }))).toEqual({
      ...authInitialState,
      session,
      pinReset: true,
    });
  });

  it("clears the local PIN requirement without replacing the account", () => {
    const started = authReducer(undefined, sessionStarted({ session, pinReset: true }));
    const saved = authReducer(started, pinSaved());
    expect(saved.pinReset).toBe(false);
    expect(saved.session?.account.pinSetupRequired).toBe(false);
    expect(saved.session?.account.displayName).toBe("Ada");
  });

  it("clears the session and the PIN reset flag", () => {
    const started = authReducer(undefined, sessionStarted({ session, pinReset: true }));
    expect(authReducer(started, sessionCleared())).toEqual(authInitialState);
  });

  it("replaces the session when a refresh returns a new token", () => {
    const started = authReducer(undefined, sessionStarted({ session, pinReset: false }));
    const refreshed = authReducer(
      started,
      sessionStarted({ session: { ...session, accessToken: "next" }, pinReset: false }),
    );
    expect(refreshed.session?.accessToken).toBe("next");
    expect(refreshed.pinReset).toBe(false);
  });

  it("ignores a PIN save when nobody is signed in", () => {
    expect(authReducer(authInitialState, pinSaved()).session).toBeNull();
  });

  it("uses the sign-in sentence when verify fails without a detail", () => {
    const failed = authReducer(
      authInitialState,
      verifyOtp.rejected(new Error("down"), "request-1", {
        phone: "9876543210",
        code: "000000",
        purpose: "login",
      }),
    );
    expect(failed.otp.error).toBe("Could not sign in");
  });
});

describe("savePin", () => {
  it("sends the refresh token so this session stays open", async () => {
    vi.mocked(authService.setPin).mockResolvedValue(session.account);
    const store = configureStore({ reducer: { auth: authReducer } });
    store.dispatch(sessionStarted({ session, pinReset: false }));
    await store.dispatch(savePin("1234"));
    expect(authService.setPin).toHaveBeenCalledWith({ pin: "1234", refreshToken: "refresh" });
  });
});

describe("sendOtp", () => {
  it("asks for an admin account on the admin host", async () => {
    vi.stubGlobal("location", { hostname: "admin.medmate.in" });
    try {
      vi.mocked(authService.sendOtp).mockResolvedValue({ mode: "otp" });
      const store = configureStore({ reducer: { auth: authReducer } });
      await store.dispatch(sendOtp({ phone: "9876543210", purpose: "login" }));
      expect(authService.sendOtp).toHaveBeenCalledWith({
        phone: "9876543210",
        accountType: "admin",
        purpose: "login",
      });
    } finally {
      vi.unstubAllGlobals();
    }
  });

  it("stores the OTP mode after a successful send", async () => {
    vi.mocked(authService.sendOtp).mockResolvedValue({ mode: "otp" });
    const store = configureStore({ reducer: { auth: authReducer } });
    await store.dispatch(sendOtp({ phone: "9876543210", purpose: "login" }));
    expect(store.getState().auth.otp).toMatchObject({
      status: "succeeded",
      data: { mode: "otp" },
      error: null,
    });
  });

  it("stores the problem detail when the send fails", async () => {
    vi.mocked(authService.sendOtp).mockRejectedValue({ detail: "Code was not accepted" });
    const store = configureStore({ reducer: { auth: authReducer } });
    await store.dispatch(sendOtp({ phone: "9876543210", purpose: "login" }));
    expect(store.getState().auth.otp).toMatchObject({
      status: "failed",
      error: "Code was not accepted",
    });
  });
});
