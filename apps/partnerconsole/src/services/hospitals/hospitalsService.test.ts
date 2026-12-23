import type { Session } from "@/libs/types";
import { afterEach, describe, expect, it, vi } from "vitest";
import { configureStore } from "@reduxjs/toolkit";
import { authReducer, sessionStarted } from "@/store/slices/auth/authSlice";
import { injectStore } from "@/services/http";
import {
  createHospital,
  createHospitalBill,
  listHospitals,
  readHospital,
  repayHospital,
  updateHospital,
} from "./hospitalsService";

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

describe("hospital requests", () => {
  it("lists, reads, saves, repays, and posts a bill", async () => {
    authed();
    const calls: { url: string; method: string; key: string | null }[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input instanceof Request ? input.url : input);
        const headers = new Headers(input instanceof Request ? input.headers : init?.headers);
        calls.push({
          url,
          method: input instanceof Request ? input.method : (init?.method ?? "GET"),
          key: headers.get("Idempotency-Key"),
        });
        if (url.includes("/bills")) return json({ bill: { number: "INV-H" } }, 201);
        if (url.includes("/repayments")) return json({ repayment: { code: "HR-001" } }, 201);
        if (url.includes("/pharmacy/hospitals/h1")) return json({ hospital: { id: "h1" } });
        return json({ hospitals: [] });
      }),
    );
    await expect(listHospitals("")).resolves.toEqual({ hospitals: [] });
    await expect(listHospitals("city")).resolves.toEqual({ hospitals: [] });
    await expect(readHospital("h1")).resolves.toEqual({ hospital: { id: "h1" } });
    await createHospital({ name: "City", phone: "9886012345", contactName: "Neel", gstin: "" });
    await updateHospital("h1", {
      name: "City",
      phone: "9886012345",
      contactName: "Neel",
      gstin: "",
    });
    await repayHospital("h1", { amount: "10.00", mode: "cash" }, "pay-1");
    await createHospitalBill(
      "h1",
      {
        patientName: "City",
        patientPhone: "9886012345",
        prescribedBy: "",
        prescriptionNumber: "",
        tender: "udhaar",
        discount: { type: "none", value: "0.00" },
        lines: [],
      },
      "draft-1",
    );
    expect(calls[0]?.url.includes("q=")).toBe(false);
    expect(calls[1]?.url).toContain("q=city");
    expect(calls.find((call) => call.url.includes("/repayments"))?.key).toBe("pay-1");
    expect(calls.find((call) => call.url.includes("/bills"))).toMatchObject({
      method: "POST",
      key: "draft-1",
    });
  });
});
