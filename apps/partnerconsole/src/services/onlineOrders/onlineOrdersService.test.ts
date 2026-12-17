import type { Session } from "@/libs/types";
import { afterEach, describe, expect, it, vi } from "vitest";
import { configureStore } from "@reduxjs/toolkit";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { listOnlineOrders, readOnlineAccept, saveOnlineAccept } from "./onlineOrdersService";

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

describe("listOnlineOrders", () => {
  it("returns the server payload", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({
          success: true,
          data: { orders: [], stats: { orders: 0, active: 0, spentOnDelivered: "0.00" } },
        }),
      ),
    );
    await expect(listOnlineOrders()).resolves.toEqual([]);
  });

  it("throws the problem detail when the server rejects the call", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    await expect(listOnlineOrders()).rejects.toMatchObject({
      detail: "The pharmacy server rejected this request. Try again.",
    });
  });
});

describe("online accept", () => {
  it("reads and saves the store flag", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ success: true, data: { accept: false } })),
    );
    await expect(readOnlineAccept()).resolves.toEqual({ accept: false });
    await expect(saveOnlineAccept(true)).resolves.toEqual({ accept: false });
  });
});
