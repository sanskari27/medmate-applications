import type { Session } from "@/libs/types";
import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { patientsReducer } from "./patientsSlice";
import { loadPatients } from "./patientsThunks";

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
  const next = configureStore({ reducer: { auth: authReducer, patients: patientsReducer } });
  next.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(next);
  return next;
}
afterEach(() => vi.unstubAllGlobals());

describe("patients slice", () => {
  it("stores a successful load", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ patients: [], total: 0 })),
    );
    const next = store();
    await next.dispatch(loadPatients({ page: 1 }));
    expect(next.getState().patients.list.status).toBe("succeeded");
    expect(next.getState().patients.list.data).toEqual({ patients: [], total: 0 });
  });
  it("records the problem detail when the load fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    const next = store();
    await next.dispatch(loadPatients({ page: 1 }));
    expect(next.getState().patients.list.status).toBe("failed");
    expect(next.getState().patients.list.error).toBe(
      "The pharmacy server rejected this request. Try again.",
    );
  });
});
