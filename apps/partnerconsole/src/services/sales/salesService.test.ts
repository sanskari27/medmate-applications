import type { Session } from "@/libs/types";
import { afterEach, describe, expect, it, vi } from "vitest";
import { configureStore } from "@reduxjs/toolkit";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { listSales } from "./salesService";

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

describe("listSales", () => {
  it("returns the server payload", async () => {
    authed();
    let url = "";
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        url = String(input);
        return json({ bills: [], page: 1, size: 25, total: 0 });
      }),
    );
    await expect(
      listSales({
        page: 1,
        size: 25,
        q: "Ada",
        from: "2026-12-18",
        to: "2026-12-18",
        channel: "counter",
        tender: "cash",
        paid: "paid",
      }),
    ).resolves.toEqual({ bills: [], page: 1, size: 25, total: 0 });
    expect(url).toContain("/pharmacy/bills?");
    expect(url).toContain("page=1");
    expect(url).toContain("size=25");
    expect(url).toContain("q=Ada");
    expect(url).toContain("from=2026-12-18");
    expect(url).toContain("to=2026-12-18");
    expect(url).toContain("channel=counter");
    expect(url).toContain("tender=cash");
    expect(url).toContain("paid=paid");
  });

  it("throws the problem detail when the server rejects the call", async () => {
    authed();
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    await expect(listSales({ page: 1, size: 25 })).rejects.toMatchObject({
      detail: "The pharmacy server rejected this request. Try again.",
    });
  });
});
