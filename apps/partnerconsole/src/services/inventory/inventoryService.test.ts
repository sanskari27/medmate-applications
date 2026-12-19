import type { Session } from "@/libs/types";
import { afterEach, describe, expect, it, vi } from "vitest";
import { configureStore } from "@reduxjs/toolkit";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { listInventory, setReorderLevel } from "./inventoryService";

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

describe("listInventory", () => {
  it("returns the server payload", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ total: 0, products: [] })),
    );
    await expect(listInventory()).resolves.toEqual({ total: 0, products: [] });
  });

  it("throws the problem detail when the server rejects the call", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    await expect(listInventory()).rejects.toMatchObject({
      detail: "The pharmacy server rejected this request. Try again.",
    });
  });
});

describe("setReorderLevel", () => {
  it("patches the product reorder level", async () => {
    authed();
    const fetchMock = vi.fn(async () => json({ product: { productId: "DR100", reorderLevel: 2 } }));
    vi.stubGlobal("fetch", fetchMock);
    await expect(setReorderLevel("DR100", 2)).resolves.toEqual({
      product: { productId: "DR100", reorderLevel: 2 },
    });
    const [url, init] = fetchMock.mock.calls[0] as unknown as [string, RequestInit];
    expect(String(url)).toContain("/pharmacy/inventory/DR100");
    expect(init.method).toBe("PATCH");
    expect(JSON.parse(String(init.body))).toEqual({ reorderLevel: 2 });
  });
});
