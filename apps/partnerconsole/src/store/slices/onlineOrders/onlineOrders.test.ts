import type { Session } from "@/libs/types";
import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { onlineOrdersReducer } from "./onlineOrdersSlice";
import { loadOnlineOrders } from "./onlineOrdersThunks";
const session: Session = {
  accessToken: "access",
  refreshToken: "refresh",
  expiresIn: 900,
  account: {
    id: "a",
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
    reducer: { auth: authReducer, onlineOrders: onlineOrdersReducer },
  });
  next.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(next);
  return next;
}
afterEach(() => vi.unstubAllGlobals());
describe("onlineOrders slice", () => {
  it("stores a successful load", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({
          success: true,
          data: { orders: [], stats: { orders: 0, active: 0, spentOnDelivered: "0.00" } },
        }),
      ),
    );
    const next = store();
    await next.dispatch(loadOnlineOrders());
    expect(next.getState().onlineOrders.list.status).toBe("succeeded");
  });
  it("records the problem detail when the load fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    const next = store();
    await next.dispatch(loadOnlineOrders());
    expect(next.getState().onlineOrders.list.status).toBe("failed");
    expect(next.getState().onlineOrders.list.error).toBe(
      "The pharmacy server rejected this request. Try again.",
    );
  });
});
