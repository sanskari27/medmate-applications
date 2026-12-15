import type { Session } from "@/libs/types";
import { configureStore } from "@reduxjs/toolkit";
import { afterEach, describe, expect, it, vi } from "vitest";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import { billingReducer } from "./billingSlice";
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
});
