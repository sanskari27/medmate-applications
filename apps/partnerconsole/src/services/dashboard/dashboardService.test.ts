import type { Session } from "@/libs/types";
import { afterEach, describe, expect, it, vi } from "vitest";
import { configureStore } from "@reduxjs/toolkit";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { readDashboard } from "./dashboardService";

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

describe("readDashboard", () => {
  it("returns the server payload", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({
          range: "7d",
          from: "",
          to: "",
          today: {
            sales: {
              taxable: "0.00",
              cgst: "0.00",
              sgst: "0.00",
              tax: "0.00",
              inclusive: "0.00",
              cogs: "0.00",
              qty: 0,
            },
            purchases: {
              taxable: "0.00",
              cgst: "0.00",
              sgst: "0.00",
              tax: "0.00",
              total: "0.00",
              qty: 0,
            },
            expenses: "0.00",
          },
        }),
      ),
    );
    await expect(readDashboard({ range: "7d" })).resolves.toEqual({
      range: "7d",
      from: "",
      to: "",
      today: {
        sales: {
          taxable: "0.00",
          cgst: "0.00",
          sgst: "0.00",
          tax: "0.00",
          inclusive: "0.00",
          cogs: "0.00",
          qty: 0,
        },
        purchases: {
          taxable: "0.00",
          cgst: "0.00",
          sgst: "0.00",
          tax: "0.00",
          total: "0.00",
          qty: 0,
        },
        expenses: "0.00",
      },
    });
  });

  it("sends a custom from and to window", async () => {
    authed();
    const fetchMock = vi.fn(async (_input: RequestInfo | URL) => json({ range: "custom" }));
    vi.stubGlobal("fetch", fetchMock);
    await readDashboard({ range: "today", from: "2026-12-22", to: "2026-12-22" });
    const input = fetchMock.mock.calls[0]?.[0];
    const url = String(input instanceof Request ? input.url : input);
    expect(url).toContain("range=today");
    expect(url).toContain("from=2026-12-22");
    expect(url).toContain("to=2026-12-22");
  });

  it("throws the problem detail when the server rejects the call", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    await expect(readDashboard({ range: "7d" })).rejects.toMatchObject({
      detail: "The pharmacy server rejected this request. Try again.",
    });
  });
});
