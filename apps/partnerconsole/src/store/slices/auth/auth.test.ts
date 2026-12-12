import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { AUTH_SESSION_CLEARED, AUTH_SESSION_STARTED } from "@/libs/constants";
import type { Session } from "@/libs/types";
import {
  applicationSubmitted,
  authReducer,
  initialAuthState,
  pinSaved,
  sessionCleared,
  sessionStarted,
} from "./authSlice";
import {
  selectAuth,
  selectCanReadDoctors,
  selectOtpSend,
  selectOtpVerify,
  selectPinLogin,
  selectSession,
  selectSetPin,
  selectSignOut,
} from "./authSelectors";
import { sendOtp } from "./authThunks";

const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "account-id",
    accountType: "pharmacy",
    phone: "+919876543210",
    displayName: "Ada",
    pharmacyId: null,
    pharmacyRole: "owner",
    verificationStatus: "incomplete",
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
      ...initialAuthState,
      session,
      pinReset: true,
    });
  });

  it("stores the account returned when a PIN is saved", () => {
    const started = authReducer(undefined, sessionStarted({ session, pinReset: true }));
    const account = { ...session.account, pinSetupRequired: false, displayName: "Ada Owner" };
    const saved = authReducer(started, pinSaved(account));
    expect(saved.pinReset).toBe(false);
    expect(saved.session?.account).toEqual(account);
  });

  it("records a submitted application on the signed-in account", () => {
    const started = authReducer(undefined, sessionStarted({ session, pinReset: false }));
    const submitted = authReducer(
      started,
      applicationSubmitted({
        status: "pending_compliance",
        rejection: { stage: "compliance", comment: "Missing seal" },
        pinSetupRequired: false,
        displayName: "Care Pharmacy",
      }),
    );
    expect(submitted.session?.account.verificationStatus).toBe("pending_compliance");
    expect(submitted.session?.account.rejection).toEqual({
      stage: "compliance",
      comment: "Missing seal",
    });
    expect(submitted.session?.account.pinSetupRequired).toBe(false);
    expect(submitted.session?.account.displayName).toBe("Care Pharmacy");
  });

  it("clears the session and the PIN reset flag", () => {
    const started = authReducer(undefined, sessionStarted({ session, pinReset: true }));
    expect(authReducer(started, sessionCleared())).toEqual({
      ...initialAuthState,
      session: null,
      pinReset: false,
    });
  });

  it("ignores a PIN save and an application update when nobody is signed in", () => {
    const account = { ...session.account, displayName: "Ada Owner" };
    expect(authReducer(undefined, pinSaved(account)).session).toBeNull();
    expect(
      authReducer(
        undefined,
        applicationSubmitted({
          status: "pending_admin",
          rejection: null,
          pinSetupRequired: false,
          displayName: null,
        }),
      ).session,
    ).toBeNull();
    const started = authReducer(undefined, sessionStarted({ session, pinReset: false }));
    const submitted = authReducer(
      started,
      applicationSubmitted({
        status: "approved",
        rejection: null,
        pinSetupRequired: false,
        displayName: null,
      }),
    );
    expect(submitted.session?.account.displayName).toBe("Ada");
    expect(submitted.session?.account.verificationStatus).toBe("approved");
  });

  it("reads the session and the task states", () => {
    const state = { auth: authReducer(undefined, sessionStarted({ session, pinReset: false })) };
    expect(selectAuth(state).session?.account.id).toBe("account-id");
    expect(selectSession(state)?.accessToken).toBe("access");
    expect(selectCanReadDoctors(state)).toBe(true);
    expect(selectOtpSend(state).status).toBe("idle");
    expect(selectOtpVerify(state).status).toBe("idle");
    expect(selectPinLogin(state).status).toBe("idle");
    expect(selectSetPin(state).status).toBe("idle");
    expect(selectSignOut(state).status).toBe("idle");
    const staff = {
      auth: authReducer(
        undefined,
        sessionStarted({
          session: {
            ...session,
            account: { ...session.account, pharmacyRole: "staff", permissions: ["doctors:read"] },
          },
          pinReset: false,
        }),
      ),
    };
    expect(selectCanReadDoctors(staff)).toBe(true);
    const blocked = {
      auth: authReducer(
        undefined,
        sessionStarted({
          session: {
            ...session,
            account: { ...session.account, pharmacyRole: "staff", permissions: [] },
          },
          pinReset: false,
        }),
      ),
    };
    expect(selectCanReadDoctors(blocked)).toBe(false);
    expect(selectCanReadDoctors({ auth: initialAuthState })).toBe(false);
    const missing = {
      auth: {
        ...initialAuthState,
        session: {
          ...session,
          account: {
            ...session.account,
            pharmacyRole: "staff" as const,
            permissions: undefined as unknown as string[],
          },
        },
      },
    };
    expect(selectCanReadDoctors(missing)).toBe(false);
  });
});

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

describe("sendOtp", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("stores a successful send", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ mode: "otp" })),
    );
    const next = configureStore({ reducer: { auth: authReducer } });
    await next.dispatch(
      sendOtp({ phone: "+919876543210", accountType: "pharmacy", purpose: "login" }),
    );
    expect(next.getState().auth.otpSend.status).toBe("succeeded");
    expect(next.getState().auth.otpSend.data).toEqual({ mode: "otp" });
  });

  it("records the problem detail when the send fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    const next = configureStore({ reducer: { auth: authReducer } });
    await next.dispatch(
      sendOtp({ phone: "+919876543210", accountType: "pharmacy", purpose: "login" }),
    );
    expect(next.getState().auth.otpSend.status).toBe("failed");
    expect(next.getState().auth.otpSend.error).toBe(
      "The pharmacy server rejected this request. Try again.",
    );
  });
});
