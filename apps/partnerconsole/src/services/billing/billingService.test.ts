import type { Session } from "@/libs/types";
import { afterEach, describe, expect, it, vi } from "vitest";
import { configureStore } from "@reduxjs/toolkit";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { createBill, readBillCustomer } from "./billingService";

function keyOf(input: RequestInfo | URL, init?: RequestInit) {
  return new Headers(input instanceof Request ? input.headers : init?.headers).get(
    "Idempotency-Key",
  );
}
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
function authed() {
  const store = configureStore({ reducer: { auth: authReducer } });
  store.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(store);
}
afterEach(() => vi.unstubAllGlobals());
describe("createBill", () => {
  it("returns the server payload", async () => {
    authed();
    const keys: Array<string | null> = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        keys.push(keyOf(input, init));
        return json({ bill: { number: "INV-1" } });
      }),
    );
    await expect(
      createBill(
        {
          patientName: "Ada",
          patientPhone: "9886012345",
          prescribedBy: "",
          prescriptionNumber: "",
          tender: "cash",
          discount: { type: "none", value: "0.00" },
          lines: [],
        },
        "draft-1",
      ),
    ).resolves.toEqual({ bill: { number: "INV-1" } });
    expect(keys[0]).toBe("draft-1");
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
      createBill(
        {
          patientName: "Ada",
          patientPhone: "9886012345",
          prescribedBy: "",
          prescriptionNumber: "",
          tender: "cash",
          discount: { type: "none", value: "0.00" },
          lines: [],
        },
        "draft-1",
      ),
    ).rejects.toMatchObject({ detail: "The pharmacy server rejected this request. Try again." });
  });
});
describe("readBillCustomer", () => {
  it("asks the counter lookup for that phone", async () => {
    authed();
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        urls.push(String(input instanceof Request ? input.url : input));
        return json({
          customer: {
            known: true,
            phone: "9886012345",
            name: "Ada",
            creditLimit: "500.00",
            outstanding: "24.00",
          },
        });
      }),
    );
    await expect(readBillCustomer("9886012345")).resolves.toEqual({
      customer: {
        known: true,
        phone: "9886012345",
        name: "Ada",
        creditLimit: "500.00",
        outstanding: "24.00",
      },
    });
    expect(urls[0]).toContain("/pharmacy/bills/customer?phone=9886012345");
  });
});
