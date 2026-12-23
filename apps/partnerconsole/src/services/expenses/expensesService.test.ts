import type { Session } from "@/libs/types";
import { afterEach, describe, expect, it, vi } from "vitest";
import { configureStore } from "@reduxjs/toolkit";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { createExpense, listExpenses } from "./expensesService";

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

function authed() {
  const store = configureStore({ reducer: { auth: authReducer } });
  store.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(store);
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("listExpenses", () => {
  it("returns the server payload", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ expenses: [], total: 0 })),
    );
    await expect(
      listExpenses({ page: 1, size: 25, from: "2026-01-01", to: "2026-01-31" }),
    ).resolves.toEqual({ expenses: [], total: 0 });
  });

  it("throws the problem detail when the server rejects the call", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    await expect(
      listExpenses({ page: 1, size: 25, from: "2026-01-01", to: "2026-01-31" }),
    ).rejects.toMatchObject({
      detail: "The pharmacy server rejected this request. Try again.",
    });
  });
});

describe("createExpense", () => {
  it("sends an idempotency key", async () => {
    authed();
    let key: string | null = null;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        key = new Headers(input instanceof Request ? input.headers : init?.headers).get(
          "Idempotency-Key",
        );
        return json({ expense: { number: "EXP-1" } }, 201);
      }),
    );
    await createExpense(
      {
        spentOn: "2026-01-01",
        party: "Rent",
        category: "rent",
        customCategory: "",
        paymentMode: "cash",
        amount: "10",
        gst: 0,
        note: "",
      },
      "exp-1",
    );
    expect(key).toBe("exp-1");
  });
});
