import type { Session } from "@/libs/types";
import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { dashboardReducer } from "./dashboardSlice";
import { loadDashboard } from "./dashboardThunks";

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
  const next = configureStore({
    reducer: { auth: authReducer, dashboard: dashboardReducer },
  });
  next.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(next);
  return next;
}

afterEach(() => {
  vi.unstubAllGlobals();
});

describe("dashboard slice", () => {
  it("stores a successful load", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ range: "7d" })),
    );
    const next = store();
    await next.dispatch(loadDashboard({ range: "7d" }));
    expect(next.getState().dashboard.snapshot.status).toBe("succeeded");
    expect(next.getState().dashboard.snapshot.data).toEqual({ range: "7d" });
  });

  it("records the problem detail when the load fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    const next = store();
    await next.dispatch(loadDashboard({ range: "7d" }));
    expect(next.getState().dashboard.snapshot.status).toBe("failed");
    expect(next.getState().dashboard.snapshot.error).toBe(
      "The pharmacy server rejected this request. Try again.",
    );
  });
});
