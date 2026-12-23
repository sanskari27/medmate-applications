import type { Session } from "@/libs/types";
import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { expensesReducer } from "./expensesSlice";
import { loadExpenses, voidExpenseRequest } from "./expensesThunks";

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
  const next = configureStore({ reducer: { auth: authReducer, expenses: expensesReducer } });
  next.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(next);
  return next;
}
afterEach(() => vi.unstubAllGlobals());

describe("expenses slice", () => {
  it("keeps the list on screen when the reload after a void fails", async () => {
    let calls = 0;
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => {
        calls += 1;
        return calls === 3 ? json({ detail: "Down" }, 500) : json({ expenses: [], total: 0 });
      }),
    );
    const next = store();
    await next.dispatch(loadExpenses({ page: 1, size: 25, from: "2026-01-01", to: "2026-01-31" }));
    await next.dispatch(voidExpenseRequest({ number: "EXP-1", reason: "Typed twice" }));
    expect(next.getState().expenses.save.status).toBe("succeeded");
    expect(next.getState().expenses.list.data).toEqual({ expenses: [], total: 0 });
  });
  it("stores a successful load", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ expenses: [], total: 0 })),
    );
    const next = store();
    await next.dispatch(loadExpenses({ page: 1, size: 25, from: "2026-01-01", to: "2026-01-31" }));
    expect(next.getState().expenses.list.status).toBe("succeeded");
    expect(next.getState().expenses.list.data).toEqual({ expenses: [], total: 0 });
  });
  it("records the problem detail when the load fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    const next = store();
    await next.dispatch(loadExpenses({ page: 1, size: 25, from: "2026-01-01", to: "2026-01-31" }));
    expect(next.getState().expenses.list.status).toBe("failed");
    expect(next.getState().expenses.list.error).toBe(
      "The pharmacy server rejected this request. Try again.",
    );
  });
});
