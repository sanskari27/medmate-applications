import type { Session } from "@/libs/types";
import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { salesReducer } from "./salesSlice";
import { loadSales } from "./salesThunks";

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
  const next = configureStore({ reducer: { auth: authReducer, sales: salesReducer } });
  next.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(next);
  return next;
}
afterEach(() => vi.unstubAllGlobals());

describe("sales slice", () => {
  it("stores a successful load", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ bills: [] })),
    );
    const next = store();
    await next.dispatch(loadSales({ page: 2, size: 25, q: "Ada" }));
    expect(next.getState().sales.list.status).toBe("succeeded");
    expect(next.getState().sales.list.data).toEqual({ bills: [] });
    expect(next.getState().sales.query).toEqual({ page: 2, size: 25, q: "Ada" });
  });
  it("records the problem detail when the load fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    const next = store();
    await next.dispatch(loadSales({ page: 1, size: 25 }));
    expect(next.getState().sales.list.status).toBe("failed");
    expect(next.getState().sales.list.error).toBe(
      "The pharmacy server rejected this request. Try again.",
    );
  });
});
