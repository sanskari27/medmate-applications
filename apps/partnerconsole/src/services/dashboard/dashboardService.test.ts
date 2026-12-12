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
          today: { netSales: "0", bills: 0, averageBill: "0" },
        }),
      ),
    );
    await expect(readDashboard("7d")).resolves.toEqual({
      range: "7d",
      from: "",
      to: "",
      today: { netSales: "0", bills: 0, averageBill: "0" },
    });
  });

  it("throws the problem detail when the server rejects the call", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    await expect(readDashboard("7d")).rejects.toMatchObject({
      detail: "The pharmacy server rejected this request. Try again.",
    });
  });
});
