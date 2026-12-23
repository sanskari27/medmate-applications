import type { Session } from "@/libs/types";
import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { saleHasData } from "./billingSelectors";
import {
  billingReducer,
  initialBillingState,
  linesReplaced,
  patientSet,
  saleCleared,
  walkInSet,
} from "./billingSlice";
import { postBill } from "./billingThunks";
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
  const next = configureStore({ reducer: { auth: authReducer, billing: billingReducer } });
  next.dispatch(sessionStarted({ session, pinReset: false }));
  injectStore(next);
  return next;
}
afterEach(() => vi.unstubAllGlobals());
describe("billing slice", () => {
  it("stores a successful load", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () => json({ bill: { number: "INV-1" } })),
    );
    const next = store();
    await next.dispatch(
      postBill({
        patientName: "Ada",
        patientPhone: "9886012345",
        prescribedBy: "",
        prescriptionNumber: "",
        tender: "cash",
        discount: { type: "none", value: "0.00" },
        lines: [],
      }),
    );
    expect(next.getState().billing.posting.status).toBe("succeeded");
  });
  it("records the problem detail when the load fails", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async () =>
        json({ detail: "The pharmacy server rejected this request. Try again." }, 400),
      ),
    );
    const next = store();
    await next.dispatch(
      postBill({
        patientName: "Ada",
        patientPhone: "9886012345",
        prescribedBy: "",
        prescriptionNumber: "",
        tender: "cash",
        discount: { type: "none", value: "0.00" },
        lines: [],
      }),
    );
    expect(next.getState().billing.posting.status).toBe("failed");
    expect(next.getState().billing.posting.error).toBe(
      "The pharmacy server rejected this request. Try again.",
    );
  });
  it("posts a hospital bill on account", async () => {
    const calls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL) => {
        calls.push(String(input));
        return json({ bill: { number: "INV-H" } });
      }),
    );
    const next = store();
    await next.dispatch(
      postBill({
        hospitalId: "h1",
        patientName: "City Hospital",
        patientPhone: "9886012345",
        prescribedBy: "",
        prescriptionNumber: "",
        tender: "udhaar",
        discount: { type: "none", value: "0.00" },
        lines: [],
      }),
    );
    expect(next.getState().billing.posting.status).toBe("succeeded");
    expect(calls.some((url) => url.includes("/pharmacy/hospitals/h1/bills"))).toBe(true);
  });
  it("keeps one key for a draft until it is posted, cleared, or emptied", async () => {
    const keys: string[] = [];
    let status = 503;
    vi.stubGlobal(
      "fetch",
      vi.fn(async (_input: RequestInfo | URL, init?: RequestInit) => {
        keys.push(new Headers(init?.headers).get("Idempotency-Key")!);
        return json({ bill: { number: "INV-1" } }, status);
      }),
    );
    const next = store();
    const bill = {
      patientName: "Ada",
      patientPhone: "9886012345",
      prescribedBy: "",
      prescriptionNumber: "",
      tender: "cash" as const,
      discount: { type: "none" as const, value: "0.00" },
      lines: [],
    };
    const line = {
      key: "med-a",
      productId: "med-a",
      batchNo: "B1",
      qty: 1,
      discountType: "none" as const,
      discountValue: 0,
    };
    await next.dispatch(postBill(bill));
    next.dispatch(linesReplaced([line]));
    status = 201;
    await next.dispatch(postBill({ ...bill, hospitalId: "h1" }));
    expect(keys[1]).toBe(keys[0]);

    status = 503;
    await next.dispatch(postBill(bill));
    expect(keys[2]).not.toBe(keys[1]);
    next.dispatch(saleCleared());
    await next.dispatch(postBill(bill));
    expect(keys[3]).not.toBe(keys[2]);
    next.dispatch(linesReplaced([]));
    await next.dispatch(postBill(bill));
    expect(keys[4]).not.toBe(keys[3]);
  });
  it("detects any draft left on the sale", () => {
    expect(saleHasData(initialBillingState)).toBe(false);
    expect(saleHasData({ ...initialBillingState, patientName: "  " })).toBe(false);
    expect(
      saleHasData({
        ...initialBillingState,
        lines: [
          {
            key: "med-a",
            productId: "med-a",
            batchNo: "B1",
            qty: 1,
            discountType: "none",
            discountValue: 0,
          },
        ],
      }),
    ).toBe(true);
    expect(saleHasData({ ...initialBillingState, patientName: "Ada" })).toBe(true);
    expect(saleHasData({ ...initialBillingState, patientPhone: "9886012345" })).toBe(true);
    expect(saleHasData({ ...initialBillingState, prescribedBy: "Rao" })).toBe(true);
    expect(saleHasData({ ...initialBillingState, prescriptionNumber: "RX-1" })).toBe(true);
    expect(saleHasData({ ...initialBillingState, discountType: "flat" })).toBe(true);
    expect(saleHasData({ ...initialBillingState, discountValue: 5 })).toBe(true);
    expect(
      saleHasData({
        ...initialBillingState,
        posted: {
          number: "INV-1",
          patientName: "Ada",
          patientPhone: "9886012345",
          prescribedBy: null,
          prescriptionNumber: null,
          tender: "cash",
          soldAt: "2026-12-19T10:00:00Z",
          subtotal: "30.00",
          discount: "0.00",
          payable: "30.00",
          lines: [],
        },
      }),
    ).toBe(true);
  });
  it("clears patient fields for walk-in and restores details mode", () => {
    const next = store();
    next.dispatch(patientSet({ name: "Ada", phone: "9886012345" }));
    next.dispatch(walkInSet(true));
    expect(next.getState().billing.walkIn).toBe(true);
    expect(next.getState().billing.patientName).toBe("");
    expect(next.getState().billing.patientPhone).toBe("");
    next.dispatch(walkInSet(false));
    expect(next.getState().billing.walkIn).toBe(false);
  });
});
