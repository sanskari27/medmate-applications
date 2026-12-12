import type { Session } from "@/libs/types";
import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { profileReducer } from "./profileSlice";
import { saveProfile } from "./profileThunks";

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
    verificationStatus: "approved",
    rejection: null,
    subtypes: [],
    permissions: [],
    pinSetupRequired: false,
  },
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json" },
  });
}

function store() {
  const next = configureStore({ reducer: { auth: authReducer, profile: profileReducer } });
  next.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(next);
  return next;
}

afterEach(() => vi.unstubAllGlobals());

describe("profile slice", () => {
  it("stores a successful load", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ pharmacyId: "p", status: "approved", rejection: null, pinSetupRequired: false }),
      ),
    );
    const next = store();
    await next.dispatch(saveProfile(new FormData()));
    expect(next.getState().profile.save.status).toBe("succeeded");
    expect(next.getState().profile.save.data).toEqual({
      pharmacyId: "p",
      status: "approved",
      rejection: null,
      pinSetupRequired: false,
    });
  });

  it("records the problem detail when the load fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    const next = store();
    await next.dispatch(saveProfile(new FormData()));
    expect(next.getState().profile.save.status).toBe("failed");
    expect(next.getState().profile.save.error).toBe(
      "The pharmacy server rejected this request. Try again.",
    );
  });
});
